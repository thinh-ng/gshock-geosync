package com.thinh.gshockgeo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.cancel

/**
 * Wakes the app at :00, :15, :30 and :45 while auto sync is on. Each alarm sets the next one; boot, updates and
 * reconnects restart the chain.
 */
object CheckAlarm {
    const val ACTION = "com.thinh.gshockgeo.CHECK"
    const val EXTRA_DUE = "due"
    private const val QUARTER_MILLIS = 15 * 60_000L

    fun scheduleNext(context: Context) {
        val due = nextAfter(System.currentTimeMillis())
        val intent = Intent(context, SyncReceiver::class.java).setAction(ACTION).putExtra(EXTRA_DUE, due)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getBroadcast(context, 0, intent, flags)
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (!AppSettings.autoSync(context)) return alarms.cancel(pending)
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pending)
        } else {
            FileLog.i("exact alarms not allowed, checks will run late")
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pending)
        }
    }

    // Every time zone is a whole number of quarters from UTC, so UTC quarters are local quarters.
    fun nextAfter(millis: Long): Long = (millis / QUARTER_MILLIS + 1) * QUARTER_MILLIS

    /** The checks between these only look at the phone. */
    fun isFullCheck(due: Long, everyMinutes: Int): Boolean {
        val minute = Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).minute
        return minute % everyMinutes == 0
    }
}
