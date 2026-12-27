package com.thinh.gshockgeo

import android.content.Context
import java.io.File
import java.util.zip.ZipFile

/**
 * Casio's tables are Casio's data, so they are not shipped here: they are read from the G-SHOCK MOVE app
 * installed on the same phone, and a private copy is kept so a Casio update or uninstall does not take
 * them away.
 */
object CasioData {
    private const val CASIO_APP = "com.casio.gshockmove"

    /**
     * The parsed table, or an empty list when neither source has a usable one. [name] is matched anywhere in
     * the APK, so a reshuffle of Casio's asset folders does not break it.
     */
    fun <T> table(context: Context, name: String, copyName: String, parse: (Sequence<String>) -> List<T>): List<T> {
        val copy = File(context.filesDir, copyName)
        fun parseBytes(bytes: ByteArray): List<T> = bytes.inputStream().bufferedReader(Charsets.UTF_8).useLines(parse)
        val fromApp = runCatching {
            val bytes = readFromApp(context, name)
            parseBytes(bytes).also { if (it.isNotEmpty()) copy.writeBytes(bytes) }
        }.onFailure { FileLog.i("$name from G-SHOCK MOVE: $it") }.getOrDefault(emptyList())
        if (fromApp.isNotEmpty()) return fromApp
        return runCatching { parseBytes(copy.readBytes()) }
            .onSuccess { FileLog.i("$name: ${it.size} rows from the saved copy") }
            .onFailure { FileLog.i("$name saved copy: $it") }
            .getOrDefault(emptyList())
    }

    private fun readFromApp(context: Context, name: String): ByteArray {
        val apk = context.packageManager.getApplicationInfo(CASIO_APP, 0).sourceDir
        return ZipFile(apk).use { zip ->
            val entry = zip.entries().asSequence().firstOrNull { it.name.endsWith("/$name") } ?: error("no $name in $apk")
            zip.getInputStream(entry).readBytes()
        }
    }
}
