package com.thinh.gshockgeo

import android.bluetooth.BluetoothGattCharacteristic
import android.content.Context
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Steps and calories the watch counted in the hour that starts at [hour], on the phone's clock. */
data class StepHour(val hour: LocalDateTime, val steps: Int, val calories: Int)

class StepReport(val at: LocalDateTime, val stepsToday: Int, val caloriesToday: Int, val hours: List<StepHour>)

class StepDay(val date: LocalDate, val steps: Int, val calories: Int)

/** The watch's step counter: hourly history that the watch hands over, kept in a file on the phone. */
object StepLog {
    private const val FILE = "steps.tsv"
    private const val CATEGORY: Byte = 0x11
    private const val CMD_REQUEST: Byte = 0x00
    private const val CMD_ABORT: Byte = 0x03
    private const val CMD_DONE: Byte = 0x04
    private const val REPLY_MILLIS = 30_000L
    private const val HEADER_BYTES = 18
    private const val STEPS = 0x04
    private const val CALORIES = 0x05

    /**
     * The watch drops its history once it is told "done". While G-SHOCK MOVE is installed the read is ended
     * with "abort", so that MOVE can still collect it.
     */
    suspend fun fetch(context: Context, link: WatchLink): Boolean {
        context.prefs().edit().putLong("tried_at", System.currentTimeMillis()).apply()
        link.enableNotify(WatchProtocol.DATA_REQUEST)
        link.enableNotify(WatchProtocol.CONVOY)
        link.drain(WatchProtocol.CONVOY)
        link.send(CMD_REQUEST)
        val payload = link.awaitNotification(WatchProtocol.CONVOY, REPLY_MILLIS) { it.isNotEmpty() }
        val report = payload?.let { parse(it, LocalDateTime.now(), LocalDateTime.now(ZoneOffset.UTC)) }
        if (report == null) {
            FileLog.i("no usable step data: ${payload?.hex()?.take(80)}")
            link.send(CMD_ABORT)
            return false
        }
        save(context, report)
        link.send(if (CasioData.moveInstalled(context)) CMD_ABORT else CMD_DONE)
        FileLog.i("steps today ${report.stepsToday}, ${report.hours.size} hours read")
        return true
    }

    private suspend fun WatchLink.send(command: Byte) =
        write(WatchProtocol.DATA_REQUEST, byteArrayOf(command, CATEGORY, 0, 0, 0), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)

    /**
     * Inverted bytes: length, date and hour, today's steps and calories, then one block of hourly steps and
     * one of calories, newest hour first. Whether the date is local or UTC is not documented, so the clock
     * nearer to it is taken.
     */
    fun parse(raw: ByteArray, local: LocalDateTime, utc: LocalDateTime): StepReport? {
        val data = ByteArray(raw.size) { raw[it].toInt().inv().toByte() }
        fun byte(i: Int) = data[i].toInt() and 0xFF
        fun word(i: Int) = byte(i) or (byte(i + 1) shl 8)
        if (data.size < HEADER_BYTES) return null
        val stamp = runCatching { LocalDateTime.of(2000 + byte(2), byte(3), byte(4), byte(5), byte(6)) }.getOrNull() ?: return null
        val toLocal = listOf(local, utc).minBy { Duration.between(it, stamp).abs() }.let { Duration.between(it, local) }
        val at = stamp.plus(toLocal)
        val total = word(7) or (word(9) shl 16)

        val blocks = mutableMapOf<Int, List<Int>>()
        var i = HEADER_BYTES
        while (i + 3 <= data.size) {
            val type = byte(i)
            val end = minOf(i + 3 + word(i + 1), data.size)
            blocks[type] = (i + 3..end - 2 step 2).map { word(it).takeIf { count -> count != NO_COUNT } ?: 0 }
            i = maxOf(end, i + 3)
        }
        val thisHour = at.withMinute(0).withSecond(0).withNano(0)
        val steps = blocks[STEPS].orEmpty()
        val calories = blocks[CALORIES].orEmpty()
        val hours = steps.mapIndexed { n, count -> StepHour(thisHour.minusHours(n + 1L), count, if (count > 0) calories.getOrElse(n) { 0 } else 0) }
        return StepReport(at, if (total == NO_TOTAL) 0 else total, word(11).takeIf { it != NO_COUNT } ?: 0, hours)
    }

    private const val NO_COUNT = 0xFFFE
    private const val NO_TOTAL = -2

    @Synchronized
    private fun save(context: Context, report: StepReport) {
        val known = load(context).associateBy { it.hour }.toMutableMap()
        for (hour in report.hours) known.merge(hour.hour, hour) { a, b -> if (b.steps > a.steps) b else a }
        file(context).writeText(known.values.sortedBy { it.hour }.joinToString("") { "${it.hour}\t${it.steps}\t${it.calories}\n" })
        context.prefs().edit().putString("day", report.at.toLocalDate().toString())
            .putInt("steps", report.stepsToday).putInt("calories", report.caloriesToday)
            .apply()
    }

    fun triedAt(context: Context) = context.prefs().getLong("tried_at", 0)

    /** The last [count] days, oldest first; a day without data has 0 steps. */
    fun days(context: Context, count: Int): List<StepDay> {
        val prefs = context.prefs()
        return days(load(context), LocalDate.now(ZoneId.systemDefault()), count, StepDay(
            runCatching { LocalDate.parse(prefs.getString("day", null)) }.getOrDefault(LocalDate.MIN), prefs.getInt("steps", 0), prefs.getInt("calories", 0),
        ))
    }

    /** The hourly blocks lag behind the watch's own total, so [counted] wins for its day when it is higher. */
    fun days(hours: List<StepHour>, today: LocalDate, count: Int, counted: StepDay): List<StepDay> {
        val byDate = hours.groupBy { it.hour.toLocalDate() }
        return (count - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { date ->
            val day = byDate[date].orEmpty()
            val sum = StepDay(date, day.sumOf { it.steps }, day.sumOf { it.calories })
            if (counted.date == date && counted.steps > sum.steps) counted else sum
        }
    }

    @Synchronized
    private fun load(context: Context): List<StepHour> {
        val file = file(context)
        if (!file.exists()) return emptyList()
        return file.readLines().map { line -> line.split('\t').let { StepHour(LocalDateTime.parse(it[0]), it[1].toInt(), it[2].toInt()) } }
    }

    private fun file(context: Context) = File(context.filesDir, FILE)
    private fun Context.prefs() = getSharedPreferences("steps", Context.MODE_PRIVATE)
}
