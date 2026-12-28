package com.thinh.gshockgeo

import android.content.Context
import java.time.ZoneId
import java.util.TimeZone

/** The city for world time and the time zone it follows. [chosen] is null while the app picks the city itself. */
class WorldTime(val city: WatchCity, val zone: TimeZone, val chosen: City? = null)

/** The choices kept on the phone. What the watch itself holds is in [WatchSettings]. */
object AppSettings {
    private const val PREFS = "settings"
    val INTERVALS = listOf(15, 30, 60)

    fun autoSync(context: Context) = context.prefs().getBoolean("auto_sync", true)

    fun setAutoSync(context: Context, on: Boolean) {
        context.prefs().edit().putBoolean("auto_sync", on).apply()
        FileLog.i("auto sync ${if (on) "on" else "off"}")
        if (on) {
            SyncJob.request(context, full = true, reason = "auto sync on")
        } else {
            SyncJob.cancel(context)
            Lookout.stop(context)
        }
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
        val edit = context.prefs().edit()
        if (text.isEmpty()) edit.remove("name:$key") else edit.putString("name:$key", text)
        edit.apply()
    }

    /** What world time should hold on the watch. */
    fun world(context: Context): WorldTime {
        val chosen = worldCity(context) ?: return automaticWorld(context)
        val zone = TimeZone.getTimeZone(chosen.zone)
        val city = CasioZones.find(context, zone)
        if (city == null) {
            FileLog.i("no Casio city for ${chosen.zone}, world time stays automatic")
            return automaticWorld(context)
        }
        return WorldTime(city.copy(name = watchName(context, chosen)), zone, chosen)
    }

    private fun automaticWorld(context: Context): WorldTime {
        val city = WatchCity.worldFor(ZoneId.systemDefault())
        val zone = TimeZone.getTimeZone(if (city.id == WatchCity.UTC.id) "UTC" else "Asia/Ho_Chi_Minh")
        return WorldTime(city.copy(name = watchName(context, city.name, city.name)), zone)
    }

    private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
