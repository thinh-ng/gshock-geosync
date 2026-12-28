package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Exported because the Bluetooth stack sends these from its own process, which a non-exported receiver
 * never hears. The manifest requires the sender to hold BLUETOOTH_CONNECT.
 */
class WatchConnectedReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        if (device?.name?.startsWith("CASIO") != true) return
        if (WatchSession.isOwnConnection() || !AppSettings.autoSync(context)) return
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> FileLog.i("watch disconnected")
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                FileLog.i("watch connected")
                CheckAlarm.scheduleNext(context)
                // G-SHOCK MOVE rewrites location and tide during its own connect sequence; let it finish, then repair.
                SyncJob.request(context, full = true, reason = "watch connected", delayMillis = RECONNECT_DELAY_MILLIS)
            }
        }
    }

    private companion object {
        const val RECONNECT_DELAY_MILLIS = 30_000L
    }
}
