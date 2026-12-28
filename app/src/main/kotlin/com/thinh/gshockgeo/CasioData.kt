package com.thinh.gshockgeo

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Casio's tables are Casio's data, so they are not shipped here: they are read from the G-SHOCK MOVE app
 * installed on the same phone, and a private copy is kept so a Casio update or uninstall does not take
 * them away.
 */
object CasioData {
    const val TIDES_COPY = "tide_table.csv"
    const val ZONES_COPY = "zone_table.csv"
    private const val CASIO_APP = "com.casio.gshockmove"

    /**
     * The parsed table, or an empty list when neither source has a usable one. [name] is matched anywhere in
     * the APK, so a reshuffle of Casio's asset folders does not break it.
     */
    fun <T> table(context: Context, name: String, copyName: String, parse: (Sequence<String>) -> List<T>): List<T> {
        val copy = File(context.filesDir, copyName)

        fun parseBytes(bytes: ByteArray): List<T> = bytes.inputStream().bufferedReader(Charsets.UTF_8).useLines(parse)
        try {
            val bytes = readFromApp(context, name)
            val rows = parseBytes(bytes)
            if (rows.isNotEmpty()) {
                copy.writeBytes(bytes)
                return rows
            }
        } catch (e: Exception) {
            FileLog.i("$name from G-SHOCK MOVE: $e")
        }
        return try {
            val rows = parseBytes(copy.readBytes())
            FileLog.i("$name: ${rows.size} rows from the saved copy")
            rows
        } catch (e: Exception) {
            FileLog.i("$name saved copy: $e")
            emptyList()
        }
    }

    fun moveInstalled(context: Context): Boolean = try {
        context.packageManager.getApplicationInfo(CASIO_APP, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun hasTides(context: Context) = File(context.filesDir, TIDES_COPY).exists()

    fun hasZones(context: Context) = File(context.filesDir, ZONES_COPY).exists()

    fun export(context: Context, output: OutputStream) = ZipOutputStream(output).use { zip ->
        for (name in listOf(TIDES_COPY, ZONES_COPY)) {
            val copy = File(context.filesDir, name)
            check(copy.exists()) { "$name is not saved on this phone" }
            zip.putNextEntry(ZipEntry(name))
            copy.inputStream().use { it.copyTo(zip) }
        }
    }

    /** Takes nothing unless both tables are in the file and readable. */
    fun import(context: Context, input: InputStream) {
        val files = ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }
                .filter { it.name == TIDES_COPY || it.name == ZONES_COPY }
                .associate { it.name to zip.readBytes() }
        }
        val tides = files[TIDES_COPY] ?: error("the file has no tide stations")
        val zones = files[ZONES_COPY] ?: error("the file has no time zones")
        check(TidePorts.parse(tides.decodeToString().lineSequence()).isNotEmpty()) {
            "the tide stations cannot be read"
        }
        check(CasioZones.parse(zones.decodeToString().lineSequence()).isNotEmpty()) { "the time zones cannot be read" }
        File(context.filesDir, TIDES_COPY).writeBytes(tides)
        File(context.filesDir, ZONES_COPY).writeBytes(zones)
        TidePorts.forget()
        CasioZones.forget()
    }

    private fun readFromApp(context: Context, name: String): ByteArray {
        val apk = context.packageManager.getApplicationInfo(CASIO_APP, 0).sourceDir
        return ZipFile(apk).use { zip ->
            val entry = zip.entries().asSequence().firstOrNull { it.name.endsWith("/$name") }
                ?: error("no $name in $apk")
            zip.getInputStream(entry).readBytes()
        }
    }
}
