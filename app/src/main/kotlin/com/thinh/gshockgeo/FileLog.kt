package com.thinh.gshockgeo

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Logcat plus a file that survives reboots, in the app's external files folder where adb can read it on a
 * release build.
 */
object FileLog {
    private const val TAG = "GShockGeo"
    private const val FILE = "sync.log"
    private const val OLD_FILE = "sync.old.log"

    // A day of checks is under 60 KB, so one full file holds more than 30 days.
    private const val MAX_BYTES = 2 * 1024 * 1024L

    // With the offset, so lines from two time zones can be put in order.
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssxxx")

    private var folder: File? = null

    fun init(context: Context) {
        folder = context.getExternalFilesDir(null)
    }

    @Synchronized
    fun i(message: String) {
        Log.i(TAG, message)
        val file = File(folder ?: return, FILE)
        try {
            if (file.length() > MAX_BYTES) file.renameTo(File(folder, OLD_FILE))
            file.appendText("${ZonedDateTime.now().format(TIME)} $message\n")
        } catch (e: IOException) {
            Log.w(TAG, "log file: $e")
        }
    }

    @Synchronized
    fun readAll(): String = listOf(OLD_FILE, FILE)
        .map { File(folder, it) }
        .filter { it.exists() }
        .joinToString("") { it.readText() }

    fun size(): Long = File(folder, FILE).length()

    /** The newest lines, newest first. */
    @Synchronized
    fun tail(lines: Int): List<String> {
        val file = File(folder, FILE)
        return if (file.exists()) file.readLines().takeLast(lines).reversed() else emptyList()
    }
}
