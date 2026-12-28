package com.thinh.gshockgeo

import android.bluetooth.BluetoothGattCharacteristic
import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Steps and calories the watch counted in the hour that starts at [start]. */
data class StepHour(val start: Instant, val steps: Int, val calories: Int)

class StepReport(val at: ZonedDateTime, val stepsToday: Int, val caloriesToday: Int, val hours: List<StepHour>)

class StepDay(val date: LocalDate, val steps: Int, val calories: Int)

/** The watch's step counter: hourly history that the watch hands over, kept in a file on the phone. */
object StepLog {
    private const val FILE = "steps.tsv"
    private const val CATEGORY: Byte = 0x11
    private const val CMD_REQUEST: Byte = 0x00
    private const val CMD_ABORT: Byte = 0x03
    private const val CMD_DONE: Byte = 0x04
    private const val REPLY_MILLIS = 30_000L
    private const val LENGTH_BYTES = 2
    private const val HEADER_BYTES = 18
    private const val BLOCK_HEADER_BYTES = 3
    private const val NO_COUNT = 0xFFFE
    private const val NO_TOTAL = -2
    private const val STEPS = 0x04
    private const val CALORIES = 0x05

    /**
     * The watch drops its history once it is told "done". While G-SHOCK MOVE is installed the read is ended
     * with "abort", so that MOVE can still collect it.
     */
    suspend fun fetch(context: Context, link: WatchLink): Boolean {
        context.prefs().edit().putLong("tried_at", System.currentTimeMillis()).apply()
        var saved = false
        read(link) { payload ->
            val report = payload?.let { parse(it, ZoneId.systemDefault()) }
            if (report == null) {
                FileLog.i("no usable step data: ${payload?.hex()?.take(80)}")
                return@read CMD_ABORT
            }
            save(context, report)
            saved = true
            FileLog.i("steps today ${report.stepsToday}, ${report.hours.size} hours read")
            if (CasioData.moveInstalled(context)) CMD_ABORT else CMD_DONE
        }
        return saved
    }

    /** The raw step data, left on the watch. */
    suspend fun peek(link: WatchLink): ByteArray? {
        var data: ByteArray? = null
        read(link) { payload ->
            data = payload
            CMD_ABORT
        }
        return data
    }

    /**
     * [use] returns the command that ends the read. It is sent whatever happens: a read left open blocks every
     * later one until the watch disconnects.
     */
    private suspend fun read(link: WatchLink, use: (ByteArray?) -> Byte) {
        link.enableNotify(WatchProtocol.DATA_REQUEST)
        link.enableNotify(WatchProtocol.CONVOY)
        link.drain(WatchProtocol.CONVOY)
        var ending = CMD_ABORT
        try {
            start(link)
            ending = use(link.awaitNotification(WatchProtocol.CONVOY, REPLY_MILLIS) { it.isNotEmpty() })
        } finally {
            withContext(NonCancellable) { end(link, ending) }
        }
    }

    private suspend fun start(link: WatchLink) {
        try {
            link.send(CMD_REQUEST)
        } catch (_: IllegalStateException) {
            // Refused while an earlier read, perhaps of an app that was killed, is still open.
            end(link, CMD_ABORT)
            link.send(CMD_REQUEST)
        }
    }

    private suspend fun end(link: WatchLink, command: Byte) {
        try {
            link.send(command)
        } catch (e: IllegalStateException) {
            FileLog.i("step read not closed: ${e.message}")
        }
    }

    private suspend fun WatchLink.send(command: Byte) {
        val frame = byteArrayOf(command, CATEGORY, 0, 0, 0)
        write(WatchProtocol.DATA_REQUEST, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    }

    /**
     * Inverted bytes: length, date and hour, today's steps and calories, then one block of hourly steps and
     * one of calories, newest hour first. The date is in UTC, whatever the watch shows. Null when bytes are
     * missing: hours that were cut off must stay on the watch.
     */
    fun parse(raw: ByteArray, zone: ZoneId): StepReport? {
        if (raw.size < HEADER_BYTES) return null
        val data = Payload(raw)
        if (raw.size < LENGTH_BYTES + data.word(0)) return null
        val at = data.stamp()?.atOffset(ZoneOffset.UTC)?.atZoneSameInstant(zone) ?: return null

        val blocks = data.blocks()
        val thisHour = at.truncatedTo(ChronoUnit.HOURS).toInstant()
        val calories = blocks[CALORIES].orEmpty()
        val hours = blocks[STEPS].orEmpty().mapIndexed { i, steps ->
            val burned = if (steps > 0) calories.getOrElse(i) { 0 } else 0
            StepHour(thisHour.minus(i + 1L, ChronoUnit.HOURS), steps, burned)
        }
        val total = data.word(7) or (data.word(9) shl 16)
        return StepReport(at, if (total == NO_TOTAL) 0 else total, data.count(11), hours)
    }

    private class Payload(raw: ByteArray) {
        private val data = ByteArray(raw.size) { raw[it].toInt().inv().toByte() }

        private fun byte(at: Int): Int = data[at].toInt() and 0xFF

        fun word(at: Int): Int = byte(at) or (byte(at + 1) shl 8)

        fun count(at: Int): Int = word(at).takeIf { it != NO_COUNT } ?: 0

        /** Null when the bytes are no date. */
        fun stamp(): LocalDateTime? = try {
            LocalDateTime.of(2000 + byte(2), byte(3), byte(4), byte(5), byte(6))
        } catch (_: DateTimeException) {
            null
        }

        /** The hourly counts by block type. A block is its type, its length in two bytes, then two bytes per hour. */
        fun blocks(): Map<Int, List<Int>> {
            val blocks = mutableMapOf<Int, List<Int>>()
            var at = HEADER_BYTES
            while (at + BLOCK_HEADER_BYTES <= data.size) {
                val start = at + BLOCK_HEADER_BYTES
                val end = minOf(start + word(at + 1), data.size)
                blocks[byte(at)] = (start..end - 2 step 2).map(::count)
                at = end
            }
            return blocks
        }
    }

    @Synchronized
    private fun save(context: Context, report: StepReport) {
        val known = load(context).associateBy { it.start }.toMutableMap()
        for (hour in report.hours) {
            known.merge(hour.start, hour) { old, new -> if (new.steps > old.steps) new else old }
        }
        val lines = known.values.sortedBy { it.start }.map { "${it.start}\t${it.steps}\t${it.calories}\n" }
        val file = file(context)
        val stream = file.startWrite()
        stream.write(lines.joinToString("").toByteArray())
        file.finishWrite(stream)
        context.prefs().edit()
            .putString("day", report.at.toLocalDate().toString())
            .putInt("steps", report.stepsToday)
            .putInt("calories", report.caloriesToday)
            .apply()
    }

    fun triedAt(context: Context) = context.prefs().getLong("tried_at", 0)

    /** The last [count] days, oldest first; a day without data has 0 steps. */
    fun days(context: Context, count: Int): List<StepDay> {
        val prefs = context.prefs()
        val day = prefs.getString("day", null)?.let(LocalDate::parse) ?: LocalDate.MIN
        val counted = StepDay(day, prefs.getInt("steps", 0), prefs.getInt("calories", 0))
        return days(load(context), ZonedDateTime.now(), count, counted)
    }

    /** The hourly blocks lag behind the watch's own total, so [counted] wins for its day when it is higher. */
    fun days(hours: List<StepHour>, now: ZonedDateTime, count: Int, counted: StepDay): List<StepDay> {
        val byDate = hours.groupBy { it.start.atZone(now.zone).toLocalDate() }
        return (count - 1 downTo 0).map { daysAgo ->
            val date = now.toLocalDate().minusDays(daysAgo.toLong())
            val day = byDate[date].orEmpty()
            val sum = StepDay(date, day.sumOf { it.steps }, day.sumOf { it.calories })
            if (counted.date == date && counted.steps > sum.steps) counted else sum
        }
    }

    @Synchronized
    private fun load(context: Context): List<StepHour> {
        val file = file(context)
        if (!file.baseFile.exists()) return emptyList()
        return file.readFully().decodeToString().lines().filter { it.isNotEmpty() }.map { line ->
            val (hour, steps, calories) = line.split('\t')
            StepHour(startOf(hour), steps.toInt(), calories.toInt())
        }
    }

    /** Version 1.6 wrote local times. */
    private fun startOf(text: String): Instant {
        if (text.endsWith('Z')) return Instant.parse(text)
        return LocalDateTime.parse(text).atZone(ZoneId.systemDefault()).toInstant()
    }

    /** Written whole or not at all, also when Android ends the app midway. */
    private fun file(context: Context) = AtomicFile(File(context.filesDir, FILE))

    private fun Context.prefs() = getSharedPreferences("steps", Context.MODE_PRIVATE)
}
