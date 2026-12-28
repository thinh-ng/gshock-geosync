package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent

/**
 * Lets Android wake the app when the watch comes back. A watch without a phone shows itself for 5 s every 5 minutes,
 * and when a button is pressed, so a short scan mostly misses it.
 */
@SuppressLint("MissingPermission")
object Lookout {
    const val ACTION = "com.thinh.gshockgeo.WATCH_SEEN"

    fun start(context: Context) {
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        // Starting again while it runs changes nothing.
        val code = scanner(context)?.startScan(listOf(WatchSession.WATCH_FILTER), settings, wakeUp(context)) ?: return
        FileLog.i(if (code == 0) "waiting for the watch to come back" else "cannot wait for the watch, code $code")
    }

    fun stop(context: Context) {
        // Fails when Bluetooth was turned off meanwhile; the scan is over then too.
        runCatching { scanner(context)?.stopScan(wakeUp(context)) }
    }

    /** Null when Android reports a problem or another device. */
    fun seenWatch(context: Context, intent: Intent): BluetoothDevice? {
        val key = BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT
        return intent.getParcelableArrayListExtra(key, ScanResult::class.java)
            ?.firstOrNull { WatchSession.isPairedWatch(context, it) }
            ?.device
    }

    private fun scanner(context: Context) =
        context.getSystemService(BluetoothManager::class.java).adapter?.bluetoothLeScanner

    // Mutable, because Android adds the scan result to it.
    private fun wakeUp(context: Context): PendingIntent {
        val intent = Intent(context, SyncReceiver::class.java).setAction(ACTION)
        return PendingIntent.getBroadcast(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }
}
