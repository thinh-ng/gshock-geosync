package com.thinh.gshockgeo

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import java.time.Instant
import java.time.ZoneId

/** Logs every process start with how the previous process ended, the only trace a kill leaves. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        FileLog.init(this)
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        val exit =
            getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()
        FileLog.i("app started, version $version, previous exit: ${exit?.let(::describe) ?: "none recorded"}")
    }

    private fun describe(exit: ApplicationExitInfo): String {
        val reason = when (exit.reason) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> "crash"
            ApplicationExitInfo.REASON_ANR -> "not responding"
            ApplicationExitInfo.REASON_USER_REQUESTED -> "stopped by the user"
            ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "app updated"
            else -> "reason ${exit.reason}"
        }
        val at = Instant.ofEpochMilli(exit.timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime().withNano(0)
        return listOfNotNull(reason, exit.description, "at $at").joinToString(" ")
    }
}
