package com.thinh.gshockgeo

import android.content.Context
import android.content.SharedPreferences

/**
 * One setting inside a record on the watch, as a number: switches are 0 or 1, times are minutes, dates are
 * yyyymmdd. [write] changes only its own bytes; the rest of the record goes back as the watch sent it.
 */
class Setting(val key: String, val record: Byte, private val size: Int, private val read: (ByteArray) -> Int, private val write: (ByteArray, Int) -> Unit) {
    fun of(frame: ByteArray): Int? = if (frame.size >= size && frame[0] == record) read(frame) else null
    fun applied(frame: ByteArray, value: Int): ByteArray = frame.copyOf().also { write(it, value) }
}

/** Record layouts as documented by Gadgetbridge's GBX-100 support. */
object WatchSettings {
    const val BASIC: Byte = 0x13
    const val ALARM_1: Byte = 0x15
    const val ALARMS_2_TO_4: Byte = 0x16
    const val GOALS: Byte = 0x43
    const val PROFILE: Byte = 0x45
    val RECORDS = listOf(BASIC, ALARM_1, ALARMS_2_TO_4, GOALS, PROFILE)

    private const val ALARM_ON = 0x40
    private const val ALARM_SNOOZE = 0x10

    class Alarm(val on: Setting, val snooze: Setting, val time: Setting)

    val alarms = (0..3).map { i ->
        val record = if (i == 0) ALARM_1 else ALARMS_2_TO_4
        val at = if (i == 0) 1 else 1 + (i - 1) * 4
        val size = at + 4
        Alarm(
            // The watch's own OFF has no snooze.
            on = Setting("alarm$i.on", record, size, { it.bit(at, ALARM_ON) }) { f, v -> f.setBit(at, ALARM_ON, v); if (v == 0) f.setBit(at, ALARM_SNOOZE, 0) },
            snooze = Setting("alarm$i.snooze", record, size, { it.bit(at, ALARM_SNOOZE) }) { f, v -> f.setBit(at, ALARM_SNOOZE, v) },
            time = Setting("alarm$i.time", record, size, { it[at + 2] * 60 + it[at + 3] }) { f, v -> f[at + 2] = (v / 60).toByte(); f[at + 3] = (v % 60).toByte() },
        )
    }

    val hours24 = Setting("hours24", BASIC, 11, { it.bit(1, 0x01) }) { f, v -> f.setBit(1, 0x01, v) }
    // On the watch these two bits mean "off".
    val buttonSound = Setting("button_sound", BASIC, 11, { 1 - it.bit(1, 0x02) }) { f, v -> f.setBit(1, 0x02, 1 - v) }
    val autoLight = Setting("auto_light", BASIC, 11, { 1 - it.bit(1, 0x04) }) { f, v -> f.setBit(1, 0x04, 1 - v) }
    val buttonVibration = Setting("button_vibration", BASIC, 11, { if (it[10] == 0.toByte()) 0 else 1 }) { f, v -> f[10] = v.toByte() }

    val female = Setting("female", PROFILE, 10, { it.bit(1, 0x01) }) { f, v -> f.setBit(1, 0x01, v) }
    val rightWrist = Setting("right_wrist", PROFILE, 10, { it.bit(1, 0x02) }) { f, v -> f.setBit(1, 0x02, v) }
    val heightCm = Setting("height", PROFILE, 10, { it.digits(3, 2) }) { f, v -> f.setDigits(v, 3, 2) }
    val weightKg = Setting("weight", PROFILE, 10, { it.digits(5, 4) }) { f, v -> f.setDigits(v, 5, 4) }
    val birthDate = Setting("birth", PROFILE, 10, { it.digits(7, 6, 8, 9) }) { f, v -> f.setDigits(v, 7, 6, 8, 9) }

    val dailySteps = Setting("daily_steps", GOALS, 11, { it.word(1) }) { f, v -> f.setWord(1, v) }
    /** In units of 100 m. */
    val monthlyDistance = Setting("monthly_distance", GOALS, 11, { it.word(6) }) { f, v -> f.setWord(6, v) }
    val monthlyMinutes = Setting("monthly_minutes", GOALS, 11, { it.word(9) }) { f, v -> f.setWord(9, v) }

    val all = alarms.flatMap { listOf(it.on, it.time, it.snooze) } + listOf(
        hours24, buttonSound, autoLight, buttonVibration, female, rightWrist, heightCm, weightKg, birthDate,
        dailySteps, monthlyDistance, monthlyMinutes,
    )

    private fun ByteArray.bit(at: Int, mask: Int) = if (this[at].toInt() and mask != 0) 1 else 0
    private fun ByteArray.setBit(at: Int, mask: Int, on: Int) {
        this[at] = (if (on != 0) this[at].toInt() or mask else this[at].toInt() and mask.inv()).toByte()
    }

    private fun ByteArray.word(at: Int) = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)
    private fun ByteArray.setWord(at: Int, value: Int) {
        this[at] = value.toByte()
        this[at + 1] = (value shr 8).toByte()
    }

    /** The profile holds two decimal digits per byte, inverted. [at] lists the bytes from the highest digits down. */
    private fun ByteArray.digits(vararg at: Int) = at.fold(0) { sum, i ->
        val byte = this[i].toInt().inv() and 0xFF
        sum * 100 + (byte shr 4) * 10 + (byte and 0x0F)
    }

    private fun ByteArray.setDigits(value: Int, vararg at: Int) {
        var rest = value
        for (i in at.reversed()) {
            val two = rest % 100
            this[i] = ((two / 10 shl 4) or (two % 10)).inv().toByte()
            rest /= 100
        }
    }
}

/** What the watch last said it holds, and the changes still to be sent. */
object SettingsStore {
    private const val PREFS = "watch_settings"
    private const val PENDING = "pending:"
    private const val RECORD = "record:"

    fun value(context: Context, setting: Setting): Int? {
        val prefs = context.prefs()
        return pending(prefs, setting) ?: record(prefs, setting.record)?.let(setting::of)
    }

    @Synchronized
    fun change(context: Context, setting: Setting, value: Int) = context.prefs().edit().putInt(PENDING + setting.key, value).apply()

    fun pendingCount(context: Context) = context.prefs().let { prefs -> WatchSettings.all.count { pending(prefs, it) != null } }

    /** Reads every record from the watch, so changes made with its buttons show in the app. */
    suspend fun readAll(context: Context, link: WatchLink) {
        for (record in WatchSettings.RECORDS) link.read(byteArrayOf(record))?.let { save(context, it) }
    }

    /** Returns false when the watch did not take a change; it stays queued. */
    suspend fun sendPending(context: Context, link: WatchLink): Boolean {
        val prefs = context.prefs()
        val changes = WatchSettings.all.mapNotNull { setting -> pending(prefs, setting)?.let { setting to it } }
        var allTaken = true
        for ((record, group) in changes.groupBy { it.first.record }) {
            val before = link.read(byteArrayOf(record))
            if (before == null || group.any { (setting, _) -> setting.of(before) == null }) {
                FileLog.i("record %02x cannot be changed: ${before?.hex()}".format(record))
                allTaken = false
                continue
            }
            val wanted = group.fold(before) { frame, (setting, value) -> setting.applied(frame, value) }
            if (!wanted.contentEquals(before)) link.write(wanted)
            val after = link.read(byteArrayOf(record))
            FileLog.i("settings ${group.joinToString { it.first.key }}: ${before.hex()} -> ${after?.hex()}")
            if (after != null && after.contentEquals(wanted)) {
                save(context, after)
                forget(context, group)
            } else {
                allTaken = false
            }
        }
        return allTaken
    }

    /** Keeps a change that the user has made again since. */
    @Synchronized
    private fun forget(context: Context, sent: List<Pair<Setting, Int>>) {
        val prefs = context.prefs()
        val edit = prefs.edit()
        sent.filter { (setting, value) -> pending(prefs, setting) == value }.forEach { edit.remove(PENDING + it.first.key) }
        edit.apply()
    }

    fun clear(context: Context) = context.prefs().edit().clear().apply()

    private fun save(context: Context, frame: ByteArray) = context.prefs().edit().putString(RECORD + frame[0], frame.hex()).apply()

    private fun record(prefs: SharedPreferences, record: Byte): ByteArray? =
        prefs.getString(RECORD + record, null)?.split(' ')?.map { it.toInt(16).toByte() }?.toByteArray()

    private fun pending(prefs: SharedPreferences, setting: Setting): Int? =
        if (prefs.contains(PENDING + setting.key)) prefs.getInt(PENDING + setting.key, 0) else null

    private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
