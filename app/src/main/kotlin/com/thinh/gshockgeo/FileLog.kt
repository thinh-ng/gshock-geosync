package com.thinh.gshockgeo

import android.content.Context
import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Logcat plus a file that survives reboots, in the app's external files folder where adb can read it on a release build. */
object FileLog {
    private const val TAG = "GShockGeo"
    private const val FILE = "sync.log"
    private const val OLD_FILE = "sync.old.log"
    private const val MAX_BYTES = 512 * 1024L

    @Synchronized
    fun i(context: Context, message: String) {
        Log.i(TAG, message)
        try {
            val folder = context.getExternalFilesDir(null) ?: return
            val file = File(folder, FILE)
            if (file.length() > MAX_BYTES) file.renameTo(File(folder, OLD_FILE))
            file.appendText("${LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)} $message\n")
        } catch (e: java.io.IOException) {
            Log.w(TAG, "log file: $e")
        }
    }
}
