package com.thinh.gshockgeo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.TimeZone

/** The check alarm, boot, app updates and time zone changes land here; the work happens in [SyncJob]. */
class SyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CheckAlarm.scheduleNext(context)
        if (!AppSettings.autoSync(context)) return
        when (intent.action) {
            CheckAlarm.ACTION -> {
                val due = intent.getLongExtra(CheckAlarm.EXTRA_DUE, System.currentTimeMillis())
                onAlarm(context, due)
            }

            Intent.ACTION_BOOT_COMPLETED -> {
                FileLog.i("phone restarted")
                SyncJob.request(context, full = true, reason = "restart", delayMillis = BOOT_DELAY_MILLIS)
            }

            Intent.ACTION_MY_PACKAGE_REPLACED -> SyncJob.request(context, full = true, reason = "app update")

            Intent.ACTION_TIMEZONE_CHANGED -> {
                FileLog.i("time zone changed to ${TimeZone.getDefault().id}")
                // G-SHOCK MOVE moves home time to the new zone within a minute; this check follows it.
                val delayMillis = if (CasioData.moveInstalled(context)) ZONE_CHANGE_DELAY_MILLIS else 0
                SyncJob.request(context, full = true, reason = "time zone", delayMillis)
            }
        }
    }

    private fun onAlarm(context: Context, due: Long) {
        val lateSeconds = (System.currentTimeMillis() - due) / 1000
        if (lateSeconds >= LATE_SECONDS) FileLog.i("check alarm came $lateSeconds s late")
        val full = CheckAlarm.isFullCheck(due, AppSettings.intervalMinutes(context))
        SyncJob.request(context, full, reason = if (full) "regular" else "quarter")
    }

    private companion object {
        const val ZONE_CHANGE_DELAY_MILLIS = 2 * 60_000L

        // Time for the watch to reconnect.
        const val BOOT_DELAY_MILLIS = 60_000L
        const val LATE_SECONDS = 60
    }
}
