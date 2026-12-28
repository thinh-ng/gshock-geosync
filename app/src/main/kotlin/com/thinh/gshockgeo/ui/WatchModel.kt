package com.thinh.gshockgeo.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thinh.gshockgeo.AppSettings
import com.thinh.gshockgeo.CasioData
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.FileLog
import com.thinh.gshockgeo.Pairing
import com.thinh.gshockgeo.Setting
import com.thinh.gshockgeo.SettingsStore
import com.thinh.gshockgeo.StepLog
import com.thinh.gshockgeo.SyncJob
import com.thinh.gshockgeo.WatchLink
import com.thinh.gshockgeo.WatchNotFound
import com.thinh.gshockgeo.WatchSession
import com.thinh.gshockgeo.WatchSync
import com.thinh.gshockgeo.ui.components.Message
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Reach { BLUETOOTH_OFF, NOT_PAIRED, CONNECTING, CONNECTED, AWAY }

class WatchModel(private val app: Application) : AndroidViewModel(app) {
    var reach by mutableStateOf(Reach.CONNECTING)
        private set
    var pairing by mutableStateOf(false)
        private set
    var message by mutableStateOf<Message?>(null)
        private set

    /** Grows with every change to what the screens show from storage. */
    var revision by mutableIntStateOf(0)
        private set
    private var pairingWork: Job? = null
    private var onScreen = false

    init {
        viewModelScope.launch {
            var syncedAt = WatchSync.status(app).syncedAt
            WatchSync.checks.drop(1).collect {
                revision++
                val reached = WatchSync.status(app).syncedAt != syncedAt
                syncedAt = WatchSync.status(app).syncedAt
                if (reached && onScreen && reach == Reach.AWAY) connect()
            }
        }
    }

    fun say(text: String) {
        message = Message(text)
    }

    fun onScreen() {
        onScreen = true
        WatchSession.keepOpen()
        connect()
    }

    /** Outlives the screen: the connection has to be closed after it is gone. */
    fun offScreen() {
        onScreen = false
        WatchSession.letGo()
        closing.launch { WatchSession.closeIdle() }
    }

    fun connect() {
        WatchSync.lookAgain(app)
        viewModelScope.launch {
            talk { link ->
                SettingsStore.sendPending(app, link)
                SettingsStore.readAll(app, link)
                true
            }
        }
    }

    fun change(setting: Setting, value: Int) {
        SettingsStore.change(app, setting, value)
        revision++
        viewModelScope.launch {
            val sent = talk { SettingsStore.sendPending(app, it) }
            say(changeResult(sent == true))
        }
    }

    private fun changeResult(sent: Boolean): String = when {
        sent -> "Sent to the watch"
        reach == Reach.BLUETOOTH_OFF -> "Saved. Turn on Bluetooth to send it"
        reach == Reach.NOT_PAIRED -> "Saved. Pair a watch to send it"
        reach == Reach.AWAY -> "Saved. It will be sent when the watch is back in range"
        else -> "The watch did not accept the change. The app will try again"
    }

    fun readSteps() {
        viewModelScope.launch { talk { StepLog.fetch(app, it) } }
    }

    fun syncNow() {
        SyncJob.request(app, full = true, reason = WatchSync.BY_HAND)
        say("Syncing with the watch")
    }

    fun setAutoSync(on: Boolean) {
        AppSettings.setAutoSync(app, on)
        revision++
        say(if (on) "Auto sync is on" else "Auto sync is off")
    }

    fun setInterval(minutes: Int) {
        AppSettings.setIntervalMinutes(app, minutes)
        revision++
    }

    fun setWorldCity(city: City?) {
        AppSettings.setWorldCity(app, city)
        placeChanged()
    }

    fun setWatchName(key: String, name: String) {
        AppSettings.setWatchName(app, key, name)
        placeChanged()
    }

    private fun placeChanged() {
        revision++
        if (AppSettings.autoSync(app)) {
            SyncJob.request(app, full = true, reason = "name or city changed")
            say("Sending to the watch")
        } else {
            say("Saved. Press Sync once on the Watch page to send it")
        }
    }

    fun pair() {
        pairing = true
        pairingWork = viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) { Pairing.pair(app) }
                say("Watch paired")
                connect()
                if (AppSettings.autoSync(app)) SyncJob.request(app, full = true, reason = "paired")
            } catch (e: CancellationException) {
                throw e
            } catch (e: WatchNotFound) {
                say("No watch found. Check that it shows CONNECT")
            } catch (e: Exception) {
                FileLog.i("pairing failed: $e")
                say("Pairing failed. Start again on the watch")
            } finally {
                pairing = false
            }
        }
    }

    fun stopPairing() {
        pairingWork?.cancel()
    }

    /** False when the user has to do it in the phone's Bluetooth settings. */
    fun unpair(): Boolean {
        val removed = Pairing.unpair(app)
        if (removed) reach = Reach.NOT_PAIRED
        revision++
        return removed
    }

    fun exportTables(to: Uri) = moveTables("Data exported") {
        app.contentResolver.openOutputStream(to)!!.use { CasioData.export(app, it) }
    }

    fun importTables(from: Uri) = moveTables("Data imported") {
        app.contentResolver.openInputStream(from)!!.use { CasioData.import(app, it) }
    }

    private fun moveTables(done: String, work: () -> Unit) {
        try {
            work()
            say(done)
        } catch (e: Exception) {
            FileLog.i("tables: $e")
            say("Failed: ${e.message}")
        }
        revision++
    }

    private suspend fun <T> talk(block: suspend (WatchLink) -> T): T? {
        if (!WatchSession.isBluetoothOn(app)) {
            reach = Reach.BLUETOOTH_OFF
            return null
        }
        if (!WatchSession.isPaired(app)) {
            reach = Reach.NOT_PAIRED
            return null
        }
        if (reach != Reach.CONNECTED) reach = Reach.CONNECTING
        return try {
            val answer = withContext(Dispatchers.Default) { WatchSession.use(app, block) }
            reach = Reach.CONNECTED
            answer
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e !is WatchNotFound) FileLog.i("watch: $e")
            reach = Reach.AWAY
            null
        } finally {
            revision++
        }
    }

    private companion object {
        val closing = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
