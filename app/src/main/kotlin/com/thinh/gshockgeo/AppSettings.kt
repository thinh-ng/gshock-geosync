package com.thinh.gshockgeo

import android.content.Context
import java.time.ZoneId
import java.util.TimeZone

/** The choices kept on the phone. What the watch itself holds is in [WatchSettings]. */
object AppSettings {
    private const val PREFS = "settings"
    val INTERVALS = listOf(15, 30, 60)

    fun autoSync(context: Context) = context.prefs().getBoolean("auto_sync", true)

    fun setAutoSync(context: Context, on: Boolean) {
        context.prefs().edit().putBoolean("auto_sync", on).apply()
        FileLog.i("auto sync ${if (on) "on" else "off"}")
        if (on) SyncJob.request(context, full = true, reason = "auto sync on") else SyncJob.cancel(context)
        CheckAlarm.scheduleNext(context)
    }

    fun intervalMinutes(context: Context) = context.prefs().getInt("interval", 60)
    fun setIntervalMinutes(context: Context, minutes: Int) = context.prefs().edit().putInt("interval", minutes).apply()

    /** Null is the automatic choice: Vietnam abroad and UTC at UTC+7. */
    fun worldCity(context: Context): City? =
        context.prefs().getString("world", null)?.let { Cities.byKey(Cities.all(context), it) }

    fun setWorldCity(context: Context, city: City?) = context.prefs().edit().putString("world", city?.key).apply()

    fun watchName(context: Context, city: City) = watchName(context, city.key, city.name)

    fun watchName(context: Context, key: String, name: String): String =
        context.prefs().getString("name:$key", null) ?: CityName.toWatchText(name).take(CityName.MAX_LENGTH)

    /** A blank name goes back to the city's own. */
    fun setWatchName(context: Context, key: String, name: String) {
        val text = CityName.toWatchText(name).take(CityName.MAX_LENGTH).trim()
        context.prefs().edit().apply { if (text.isEmpty()) remove("name:$key") else putString("name:$key", text) }.apply()
    }

    /** What world time should hold on the watch, and the zone it follows. */
    fun world(context: Context): Pair<WatchCity, TimeZone> {
        val chosen = worldCity(context)
        if (chosen != null) {
            val zone = TimeZone.getTimeZone(chosen.zone)
            CasioZones.find(context, zone)?.let { return it.copy(name = watchName(context, chosen)) to zone }
            FileLog.i("no Casio city for ${chosen.zone}, world time stays automatic")
        }
        val automatic = WatchCity.worldFor(ZoneId.systemDefault())
        val zone = TimeZone.getTimeZone(if (automatic.id == WatchCity.UTC.id) "UTC" else "Asia/Ho_Chi_Minh")
        return automatic.copy(name = watchName(context, automatic.name, automatic.name)) to zone
    }

    private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
