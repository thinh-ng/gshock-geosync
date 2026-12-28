package com.thinh.gshockgeo

import android.content.Context
import android.content.SharedPreferences

/** What the watch last said it holds, and the changes still to be sent. */
object SettingsStore {
    private const val PREFS = "watch_settings"
    private const val PENDING = "pending:"
    private const val RECORD = "record:"

    private class Change(val setting: Setting, val value: Int)

    fun value(context: Context, setting: Setting): Int? {
        val prefs = context.prefs()
        return pending(prefs, setting) ?: record(prefs, setting.record)?.let(setting::of)
    }

    @Synchronized
    fun change(context: Context, setting: Setting, value: Int) =
        context.prefs().edit().putInt(PENDING + setting.key, value).apply()

    fun pendingCount(context: Context): Int = changes(context).size

    /** Reads every record from the watch, so changes made with its buttons show in the app. */
    suspend fun readAll(context: Context, link: WatchLink) {
        for (record in WatchSettings.RECORDS) {
            val frame = link.read(byteArrayOf(record))
            if (frame != null) save(context, frame)
        }
    }

    /** Returns false when the watch did not take a change; it stays queued. */
    suspend fun sendPending(context: Context, link: WatchLink): Boolean {
        var allTaken = true
        for ((record, changes) in changes(context).groupBy { it.setting.record }) {
            if (!send(context, link, record, changes)) allTaken = false
        }
        return allTaken
    }

    private suspend fun send(context: Context, link: WatchLink, record: Byte, changes: List<Change>): Boolean {
        val before = link.read(byteArrayOf(record))
        if (before == null || changes.any { it.setting.of(before) == null }) {
            FileLog.i("record %02x cannot be changed: ${before?.hex()}".format(record))
            return false
        }
        val wanted = changes.fold(before) { frame, change -> change.setting.applied(frame, change.value) }
        if (!wanted.contentEquals(before)) link.write(wanted)
        val after = link.read(byteArrayOf(record))
        FileLog.i("settings ${changes.joinToString { it.setting.key }}: ${before.hex()} -> ${after?.hex()}")
        if (after == null || !after.contentEquals(wanted)) return false
        save(context, after)
        forget(context, changes)
        return true
    }

    /** Keeps a change that the user has made again since. */
    @Synchronized
    private fun forget(context: Context, sent: List<Change>) {
        val prefs = context.prefs()
        val edit = prefs.edit()
        for (change in sent) {
            if (pending(prefs, change.setting) == change.value) edit.remove(PENDING + change.setting.key)
        }
        edit.apply()
    }

    fun clear(context: Context) = context.prefs().edit().clear().apply()

    private fun changes(context: Context): List<Change> {
        val prefs = context.prefs()
        return WatchSettings.all.mapNotNull { setting -> pending(prefs, setting)?.let { Change(setting, it) } }
    }

    private fun save(context: Context, frame: ByteArray) =
        context.prefs().edit().putString(RECORD + frame[0], frame.hex()).apply()

    private fun record(prefs: SharedPreferences, record: Byte): ByteArray? =
        prefs.getString(RECORD + record, null)?.let(::bytesOf)

    private fun pending(prefs: SharedPreferences, setting: Setting): Int? {
        val key = PENDING + setting.key
        return if (prefs.contains(key)) prefs.getInt(key, 0) else null
    }

    private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
