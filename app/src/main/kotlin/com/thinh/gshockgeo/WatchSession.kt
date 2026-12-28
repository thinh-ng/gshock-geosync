package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import android.os.SystemClock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class WatchNotFound(message: String) : Exception(message)

/**
 * The only way to the watch: one user at a time, over G-SHOCK MOVE's connection when there is one, else over our own.
 */
@SuppressLint("MissingPermission")
object WatchSession {
    private const val WATCH_NAME = "CASIO GBX-100"

    /**
     * Android's address filter misses the watch, whose address is of the random type, and its name filter misses it
     * because the watch pads its name with zeros. Other devices can match this one too.
     */
    val WATCH_FILTER: ScanFilter = ScanFilter.Builder()
        .setServiceUuid(ParcelUuid.fromString("00001804-0000-1000-8000-00805f9b34fb"))
        .build()

    private const val SCAN_MILLIS = 30_000L

    // Android reports a connection a moment after it was made.
    private const val OWN_EVENT_MILLIS = 10_000L
    private const val CLOSING_MILLIS = 3_000L

    private val mutex = Mutex()
    private var held: WatchLink? = null

    @Volatile
    private var keepOpen = false

    @Volatile
    private var ownUntil = 0L

    /** Runs [block] with the watch. Throws [WatchNotFound] when it is not in range or not paired. */
    suspend fun <T> use(context: Context, block: suspend (WatchLink) -> T): T = mutex.withLock {
        val link = takeHeld() ?: connect(context)
        var done = false
        try {
            val result = failOnTimeout { block(link) }
            done = true
            result
        } finally {
            if (done && keepOpen && link.isAlive) held = link else close(link)
        }
    }

    private fun takeHeld(): WatchLink? {
        val link = held ?: return null
        held = null
        if (link.isAlive) return link
        close(link)
        return null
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

    /**
     * True for the connect and disconnect events that this app causes; a check must not follow from its own connection.
     */
    fun isOwnConnection(): Boolean = SystemClock.elapsedRealtime() < ownUntil

    fun isBluetoothOn(context: Context): Boolean = manager(context).adapter?.isEnabled == true

    fun isPaired(context: Context): Boolean = pairedWatches(context).isNotEmpty()

    /**
     * Every pairing the phone holds: a watch that is paired again gets a new address, and its old pairing stays.
     * Empty also while Bluetooth is off or the app may not use it.
     */
    fun pairedWatches(context: Context): List<BluetoothDevice> = try {
        manager(context).adapter?.bondedDevices.orEmpty().filter { it.isCasio() }
    } catch (_: SecurityException) {
        emptyList()
    }

    private suspend fun connect(context: Context): WatchLink {
        if (!isBluetoothOn(context)) throw WatchNotFound("Bluetooth is off")
        if (isOwnConnection()) awaitClosed(context)
        connectedWatch(context)?.let { return WatchLink.open(context, it, own = false) }
        if (!isPaired(context)) throw WatchNotFound("no watch is paired")
        // Connecting to the paired record itself times out: it has the wrong address type.
        try {
            return connectOwn(context) { isPairedWatch(context, it) }.also { Lookout.stop(context) }
        } catch (e: Exception) {
            if (e !is CancellationException && AppSettings.autoSync(context)) Lookout.start(context)
            throw e
        }
    }

    fun isPairedWatch(context: Context, seen: ScanResult): Boolean =
        pairedWatches(context).any { it.address == seen.device.address }

    /** Connects to a watch that [Lookout] saw, and keeps the connection for the check that follows. */
    suspend fun catchSeen(context: Context, seen: BluetoothDevice): Boolean {
        // Whoever has the watch now connects by itself.
        if (!mutex.tryLock()) return false
        try {
            if (held?.isAlive != true && connectedWatch(context) == null) held = openOwn(context, seen)
            Lookout.stop(context)
            return true
        } finally {
            mutex.unlock()
        }
    }

    private fun connectedWatch(context: Context): BluetoothDevice? =
        manager(context).getConnectedDevices(BluetoothProfile.GATT).firstOrNull { it.isCasio() }

    /** Our own connection stays listed for a moment after it was closed, and would pass for G-SHOCK MOVE's. */
    private suspend fun awaitClosed(context: Context) {
        withTimeoutOrNull(CLOSING_MILLIS) {
            while (connectedWatch(context) != null) delay(100)
        }
    }

    /** For pairing: a watch that shows CONNECT, whether or not it was paired before. */
    suspend fun <T> withNewWatch(context: Context, block: suspend (WatchLink) -> T): T = mutex.withLock {
        val link = connectOwn(context) { it.scanRecord?.deviceName?.startsWith(WATCH_NAME) == true }
        try {
            failOnTimeout { block(link) }
        } finally {
            close(link)
        }
    }

    private suspend fun connectOwn(context: Context, accept: (ScanResult) -> Boolean): WatchLink {
        val found = scan(context, accept) ?: throw WatchNotFound("watch not found")
        return openOwn(context, found)
    }

    private suspend fun openOwn(context: Context, found: BluetoothDevice): WatchLink {
        // Only from here on: a connection made during the scan is G-SHOCK MOVE's.
        ownUntil = Long.MAX_VALUE
        try {
            return WatchLink.open(context, found, own = true)
        } catch (e: Throwable) {
            endOwnConnection()
            throw e
        }
    }

    private fun close(link: WatchLink) {
        link.close()
        if (link.own) endOwnConnection()
    }

    private fun endOwnConnection() {
        ownUntil = SystemClock.elapsedRealtime() + OWN_EVENT_MILLIS
    }

    private suspend fun scan(context: Context, accept: (ScanResult) -> Boolean): BluetoothDevice? {
        val adapter = manager(context).adapter?.takeIf { it.isEnabled }
        val scanner = adapter?.bluetoothLeScanner ?: throw WatchNotFound("Bluetooth is off")
        val started = SystemClock.elapsedRealtime()
        val device = withTimeoutOrNull(SCAN_MILLIS) { scanner.awaitFirst(accept) }
        val seconds = (SystemClock.elapsedRealtime() - started) / 1000
        FileLog.i(if (device == null) "scan found no watch in $seconds s" else "scan found the watch after $seconds s")
        return device
    }

    /** The filter also lets the scan run while the screen is off. */
    private suspend fun BluetoothLeScanner.awaitFirst(accept: (ScanResult) -> Boolean): BluetoothDevice =
        suspendCancellableCoroutine { continuation ->
            val callback = object : ScanCallback() {
                override fun onScanResult(type: Int, result: ScanResult) {
                    if (!accept(result)) return
                    stopScan(this)
                    if (continuation.isActive) continuation.resume(result.device)
                }

                override fun onScanFailed(code: Int) {
                    if (!continuation.isActive) return
                    continuation.resumeWithException(IllegalStateException("scan failed, code $code"))
                }
            }
            // Stopping fails when Bluetooth was turned off meanwhile; the scan is over then too.
            continuation.invokeOnCancellation { runCatching { stopScan(callback) } }
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            startScan(listOf(WATCH_FILTER), settings, callback)
        }

    private fun manager(context: Context) = context.getSystemService(BluetoothManager::class.java)
}

@SuppressLint("MissingPermission")
fun BluetoothDevice.isCasio(): Boolean = name?.startsWith("CASIO") == true
