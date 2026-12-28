package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class WatchNotFound(message: String) : Exception(message)

/** The only way to the watch: one user at a time, over G-SHOCK MOVE's connection when there is one, else over our own. */
@SuppressLint("MissingPermission")
object WatchSession {
    private const val SCAN_MILLIS = 30_000L
    // Android reports a connection a moment after it was made.
    private const val OWN_EVENT_MILLIS = 10_000L

    private val mutex = Mutex()
    private var held: WatchLink? = null
    @Volatile private var keepOpen = false
    @Volatile private var ownUntil = 0L

    /** Runs [block] with the watch. Throws [WatchNotFound] when it is not in range or not paired. */
    suspend fun <T> use(context: Context, block: suspend (WatchLink) -> T): T = mutex.withLock {
        val kept = held
        held = null
        if (kept != null && !kept.isAlive) close(kept)
        val link = kept?.takeIf { it.isAlive } ?: connect(context)
        var done = false
        try {
            block(link).also { done = true }
        } catch (e: TimeoutCancellationException) {
            // It is a CancellationException, which would end the caller's coroutine without an error.
            throw IllegalStateException("the watch did not answer in time", e)
        } finally {
            if (done && keepOpen && link.isAlive) held = link else close(link)
        }
    }

    /** Keeps the connection between uses, while the app is on screen. */
    fun keepOpen() {
        keepOpen = true
    }

    fun letGo() {
        keepOpen = false
    }

    /** Closes a kept connection, unless the app is back on screen by now. */
    suspend fun closeIdle() = mutex.withLock {
        if (!keepOpen) {
            held?.let(::close)
            held = null
        }
    }

    /** True for the connect and disconnect events that this app causes; a check must not follow from its own connection. */
    fun isOwnConnection() = SystemClock.elapsedRealtime() < ownUntil

    fun pairedWatch(context: Context): BluetoothDevice? =
        runCatching { manager(context).adapter?.bondedDevices?.firstOrNull { it.name?.startsWith("CASIO") == true } }.getOrNull()

    private suspend fun connect(context: Context): WatchLink {
        val shared = manager(context).getConnectedDevices(BluetoothProfile.GATT).firstOrNull { it.name?.startsWith("CASIO") == true }
        if (shared != null) return WatchLink.open(context, shared, own = false)
        val paired = pairedWatch(context) ?: throw WatchNotFound("no watch is paired")
        ownUntil = Long.MAX_VALUE
        try {
            // Connecting to the paired record itself times out: it has the wrong address type.
            val found = scan(context, ScanFilter.Builder().setDeviceAddress(paired.address).build()) ?: throw WatchNotFound("watch not found")
            return WatchLink.open(context, found, own = true)
        } catch (e: Throwable) {
            ownUntil = SystemClock.elapsedRealtime() + OWN_EVENT_MILLIS
            throw e
        }
    }

    /** For pairing: a watch that shows CONNECT, whether or not it was paired before. */
    suspend fun <T> withNewWatch(context: Context, block: suspend (WatchLink) -> T): T = mutex.withLock {
        ownUntil = Long.MAX_VALUE
        var link: WatchLink? = null
        try {
            val found = scan(context, ScanFilter.Builder().setDeviceName(WATCH_NAME).build()) ?: throw WatchNotFound("no watch found")
            link = WatchLink.open(context, found, own = true)
            block(link)
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("the watch did not answer in time", e)
        } finally {
            link?.let(::close) ?: run { ownUntil = SystemClock.elapsedRealtime() + OWN_EVENT_MILLIS }
        }
    }

    private fun close(link: WatchLink) {
        link.close()
        if (link.own) ownUntil = SystemClock.elapsedRealtime() + OWN_EVENT_MILLIS
    }

    /** The filter also lets the scan run while the screen is off. */
    private suspend fun scan(context: Context, filter: ScanFilter): BluetoothDevice? {
        val scanner = manager(context).adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: throw WatchNotFound("Bluetooth is off")
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        val started = SystemClock.elapsedRealtime()
        val device = withTimeoutOrNull(SCAN_MILLIS) {
            suspendCancellableCoroutine { continuation ->
                val callback = object : ScanCallback() {
                    override fun onScanResult(type: Int, result: ScanResult) {
                        scanner.stopScan(this)
                        if (continuation.isActive) continuation.resume(result.device)
                    }

                    override fun onScanFailed(code: Int) {
                        if (continuation.isActive) continuation.resumeWithException(IllegalStateException("scan failed, code $code"))
                    }
                }
                continuation.invokeOnCancellation { runCatching { scanner.stopScan(callback) } }
                scanner.startScan(listOf(filter), settings, callback)
            }
        }
        val seconds = (SystemClock.elapsedRealtime() - started) / 1000
        FileLog.i(if (device == null) "scan found no watch in $seconds s" else "scan found the watch after $seconds s")
        return device
    }

    private fun manager(context: Context) = context.getSystemService(BluetoothManager::class.java)

    private const val WATCH_NAME = "CASIO GBX-100"
}
