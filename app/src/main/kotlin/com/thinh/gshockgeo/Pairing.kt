package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

/** Pairs a watch the way Gadgetbridge does. Untested on a watch. */
@SuppressLint("MissingPermission")
object Pairing {
    private const val WATCH_NAME: Byte = 0x23
    private const val APP_INFORMATION: Byte = 0x22
    private const val SERVICE_DISCOVERY: Byte = 0x47
    private const val BOND_REQUEST: Byte = 0x02
    private const val STEP_MILLIS = 30_000L

    suspend fun pair(context: Context) {
        WatchSession.withNewWatch(context) { link ->
            link.read(byteArrayOf(WATCH_NAME)) ?: error("the watch did not give its name")
            link.write(byteArrayOf(APP_INFORMATION) + appId(context) + 2)
            val request = link.awaitNotification(WatchProtocol.ALL_FEATURES, STEP_MILLIS) { it.size > 1 && it[0] == SERVICE_DISCOVERY }
            FileLog.i("pairing: watch answered ${request?.hex()}")
            // Without the time the watch shows "failed".
            link.write(WatchProtocol.timeFrame())
            if (request != null && request[1] == BOND_REQUEST) {
                try {
                    // Starts the bonding; the watch never confirms the write itself.
                    link.write(byteArrayOf(0x00, 0x01))
                } catch (e: TimeoutCancellationException) {
                    FileLog.i("pairing: bond request not confirmed")
                }
            }
            val bonded = withTimeoutOrNull(STEP_MILLIS) { while (link.device.bondState != BluetoothDevice.BOND_BONDED) delay(500) }
            checkNotNull(bonded) { "the phone and watch did not pair" }
        }
        FileLog.i("watch paired")
        WatchSync.requireSync(context)
    }

    /** False when Android does not allow it; the user then unpairs in the phone's Bluetooth settings. */
    fun unpair(context: Context): Boolean {
        val watch = WatchSession.pairedWatch(context) ?: return true
        val removed = runCatching { BluetoothDevice::class.java.getMethod("removeBond").invoke(watch) as Boolean }
            .onFailure { FileLog.i("unpair: $it") }.getOrDefault(false)
        if (removed) {
            FileLog.i("watch unpaired")
            SettingsStore.clear(context)
        }
        return removed
    }

    /** Ten bytes by which the watch knows this phone's app. */
    private fun appId(context: Context): ByteArray {
        val prefs = context.getSharedPreferences("pairing", Context.MODE_PRIVATE)
        val hex = prefs.getString("app_id", null) ?: Random.nextBytes(10).hex().also { prefs.edit().putString("app_id", it).apply() }
        return hex.split(' ').map { it.toInt(16).toByte() }.toByteArray()
    }
}
