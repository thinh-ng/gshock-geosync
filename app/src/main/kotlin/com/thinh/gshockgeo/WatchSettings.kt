package com.thinh.gshockgeo

/**
 * One setting inside a record on the watch, as a number: switches are 0 or 1, times are minutes, dates are
 * yyyymmdd. [write] changes only its own bytes; the rest of the record goes back as the watch sent it.
 */
class Setting(
    val key: String,
    val record: Byte,
    private val size: Int,
    private val read: (ByteArray) -> Int,
    private val write: (ByteArray, Int) -> Unit,
) {
    fun of(frame: ByteArray): Int? = if (frame.size >= size && frame[0] == record) read(frame) else null

    fun applied(frame: ByteArray, value: Int): ByteArray {
        val changed = frame.copyOf()
        write(changed, value)
        return changed
    }
}

/** Record layouts as documented by Gadgetbridge's GBX-100 support. */
object WatchSettings {
    const val BASIC: Byte = 0x13
    const val ALARM_1: Byte = 0x15
    const val ALARMS_2_TO_4: Byte = 0x16
    const val GOALS: Byte = 0x43
    const val PROFILE: Byte = 0x45
    val RECORDS = listOf(BASIC, ALARM_1, ALARMS_2_TO_4, GOALS, PROFILE)

    private const val BASIC_BYTES = 11
    private const val GOALS_BYTES = 11
    private const val PROFILE_BYTES = 10

    private const val ALARM_BYTES = 4
    private const val ALARM_ON = 0x40
    private const val ALARM_SNOOZE = 0x10

    class Alarm(val on: Setting, val snooze: Setting, val time: Setting)

    val alarms: List<Alarm> = (0..3).map(::alarm)

    val hours24 = switch("hours24", BASIC, BASIC_BYTES, mask = 0x01)

    // On the watch these two bits mean "off".
    val buttonSound = switch("button_sound", BASIC, BASIC_BYTES, mask = 0x02, inverted = true)
    val autoLight = switch("auto_light", BASIC, BASIC_BYTES, mask = 0x04, inverted = true)

    val buttonVibration = Setting(
        "button_vibration",
        BASIC,
        BASIC_BYTES,
        read = { if (it[10] == 0.toByte()) 0 else 1 },
        write = { frame, value -> frame[10] = value.toByte() },
    )

    val female = switch("female", PROFILE, PROFILE_BYTES, mask = 0x01)
    val rightWrist = switch("right_wrist", PROFILE, PROFILE_BYTES, mask = 0x02)
    val heightCm = profileNumber("height", 3, 2)
    val weightKg = profileNumber("weight", 5, 4)
    val birthDate = profileNumber("birth", 7, 6, 8, 9)

    val dailySteps = goal("daily_steps", at = 1)

    /** In units of 100 m. */
    val monthlyDistance = goal("monthly_distance", at = 6)
    val monthlyMinutes = goal("monthly_minutes", at = 9)

    /** In the order queued changes are applied: an alarm turned off clears its snooze last. */
    val all: List<Setting> = alarms.flatMap { listOf(it.time, it.snooze, it.on) } + listOf(
        hours24,
        buttonSound,
        autoLight,
        buttonVibration,
        female,
        rightWrist,
        heightCm,
        weightKg,
        birthDate,
        dailySteps,
        monthlyDistance,
        monthlyMinutes,
    )

    /** Alarm 1 has a record of its own; the other three follow each other in the second one. */
    private fun alarm(index: Int): Alarm {
        val record = if (index == 0) ALARM_1 else ALARMS_2_TO_4
        val start = if (index == 0) 1 else 1 + (index - 1) * ALARM_BYTES
        val size = start + ALARM_BYTES
        val hour = start + 2
        val minute = start + 3
        return Alarm(
            on = Setting(
                "alarm$index.on",
                record,
                size,
                read = { it.bit(start, ALARM_ON) },
                write = { frame, value ->
                    frame.setBit(start, ALARM_ON, value)
                    // The watch's own OFF has no snooze.
                    if (value == 0) frame.setBit(start, ALARM_SNOOZE, 0)
                },
            ),
            snooze = Setting(
                "alarm$index.snooze",
                record,
                size,
                read = { it.bit(start, ALARM_SNOOZE) },
                write = { frame, value -> frame.setBit(start, ALARM_SNOOZE, value) },
            ),
            time = Setting(
                "alarm$index.time",
                record,
                size,
                read = { it[hour] * 60 + it[minute] },
                write = { frame, value ->
                    frame[hour] = (value / 60).toByte()
                    frame[minute] = (value % 60).toByte()
                },
            ),
        )
    }

    /** One bit of a record's first byte. */
    private fun switch(key: String, record: Byte, size: Int, mask: Int, inverted: Boolean = false): Setting {
        fun flip(value: Int) = if (inverted) 1 - value else value
        return Setting(
            key,
            record,
            size,
            read = { flip(it.bit(1, mask)) },
            write = { frame, value -> frame.setBit(1, mask, flip(value)) },
        )
    }

    private fun goal(key: String, at: Int) = Setting(
        key,
        GOALS,
        GOALS_BYTES,
        read = { it.word(at) },
        write = { frame, value -> frame.setWord(at, value) },
    )

    /** [at] lists the bytes from the highest digits down. */
    private fun profileNumber(key: String, vararg at: Int) = Setting(
        key,
        PROFILE,
        PROFILE_BYTES,
        read = { it.digits(at) },
        write = { frame, value -> frame.setDigits(at, value) },
    )

    private fun ByteArray.bit(at: Int, mask: Int): Int = if (this[at].toInt() and mask != 0) 1 else 0

    private fun ByteArray.setBit(at: Int, mask: Int, value: Int) {
        val byte = this[at].toInt()
        this[at] = (if (value != 0) byte or mask else byte and mask.inv()).toByte()
    }

    private fun ByteArray.word(at: Int): Int = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)

    private fun ByteArray.setWord(at: Int, value: Int) {
        this[at] = value.toByte()
        this[at + 1] = (value shr 8).toByte()
    }

    /** The profile holds two decimal digits per byte, inverted. */
    private fun ByteArray.digits(at: IntArray): Int = at.fold(0) { sum, i ->
        val byte = this[i].toInt().inv() and 0xFF
        sum * 100 + (byte shr 4) * 10 + (byte and 0x0F)
    }

    private fun ByteArray.setDigits(at: IntArray, value: Int) {
        var rest = value
        for (i in at.reversed()) {
            val two = rest % 100
            this[i] = ((two / 10 shl 4) or (two % 10)).inv().toByte()
            rest /= 100
        }
    }
}
