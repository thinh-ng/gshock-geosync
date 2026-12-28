package com.thinh.gshockgeo.ui

import android.content.Context
import com.thinh.gshockgeo.AppSettings
import com.thinh.gshockgeo.CasioData
import com.thinh.gshockgeo.CasioZones
import com.thinh.gshockgeo.Cities
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.CityName
import com.thinh.gshockgeo.Moon
import com.thinh.gshockgeo.SunTimes
import com.thinh.gshockgeo.TideCurve
import com.thinh.gshockgeo.TidePort
import com.thinh.gshockgeo.TidePorts
import com.thinh.gshockgeo.WatchSync
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

/** A place whose tide and sun can be shown. */
class Spot(val name: String, val lat: Double, val lon: Double, val zone: ZoneId, val port: TidePort?, val tablesMissing: Boolean) {
    val curve: TideCurve? by lazy { port?.curve() }

    /** Minutes after local midnight; null in polar day and night. */
    fun sun(date: LocalDate): Pair<Int, Int>? {
        val offset = date.atTime(12, 0).atZone(zone).offset.totalSeconds / 60
        val (rise, set) = SunTimes.minutes(lat, lon, date) ?: return null
        return (rise + offset).toInt().mod(1440) to (set + offset).toInt().mod(1440)
    }

    fun moonAge(date: LocalDate) = Moon.age(date.atTime(12, 0).atZone(zone).toInstant())

    companion object {
        fun of(context: Context, city: City) = at(context, city.name, city.lat, city.lon, ZoneId.of(city.zone))

        /** Where the watch is, or null before the phone was ever located. */
        fun ofWatch(context: Context): Spot? {
            val here = WatchSync.target(context) ?: return null
            val zone = ZoneId.systemDefault()
            val name = Cities.near(Cities.all(context), here.latitude, here.longitude, zone)?.name ?: CityName.lookup(context, here.latitude, here.longitude)
            return at(context, name, here.latitude, here.longitude, zone)
        }

        private fun at(context: Context, name: String, lat: Double, lon: Double, zone: ZoneId): Spot {
            val nearest = TidePorts.nearest(context, lat, lon)?.takeIf { (_, meters) -> meters <= WatchSync.PORT_RADIUS_METERS }?.first
            return Spot(name, lat, lon, zone, nearest, tablesMissing = TidePorts.all(context).isEmpty())
        }
    }
}

/** The name the watch shows for a city, and the key under which the user's own name is kept. */
class Named(val key: String, val city: String, val plainName: String, val watchName: String, val zone: ZoneId)

class Overview(val spot: Spot?, val home: Named, val world: Named, val worldIsAutomatic: Boolean, val zonesMissing: Boolean) {
    companion object {
        /** Reads the city list and Casio's tables; call it off the main thread. */
        fun load(context: Context): Overview {
            val zone = ZoneId.systemDefault()
            val here = WatchSync.target(context)
            val homeCity = here?.let { Cities.near(Cities.all(context), it.latitude, it.longitude, zone) }
            val home = if (homeCity != null) named(context, homeCity) else {
                val name = here?.let { CityName.lookup(context, it.latitude, it.longitude) } ?: CasioZones.find(context)?.name ?: CityName.ofZone(TimeZone.getDefault())
                Named("", name, name, name, zone)
            }
            val (onWatch, worldZone) = AppSettings.world(context)
            // Without Casio's table the watch cannot be given the chosen city.
            val chosen = AppSettings.worldCity(context)?.takeIf { it.zone == worldZone.id }
            val world = if (chosen != null) named(context, chosen) else {
                val own = if (worldZone.rawOffset == 0) "(UTC)" else "SAIGON"
                Named(own, if (worldZone.rawOffset == 0) "UTC" else "Vietnam", own, onWatch.name, worldZone.toZoneId())
            }
            return Overview(Spot.ofWatch(context), home, world, chosen == null, zonesMissing = CasioZones.find(context) == null)
        }

        private fun named(context: Context, city: City) =
            Named(city.key, city.name, CityName.toWatchText(city.name), AppSettings.watchName(context, city), ZoneId.of(city.zone))
    }
}

fun hasTables(context: Context) = CasioData.hasTides(context) to CasioData.hasZones(context)

/** "Vietnam, UTC+7". */
fun describe(city: City): String {
    val offset = ZoneId.of(city.zone).rules.getOffset(java.time.Instant.now())
    val hours = if (offset == ZoneOffset.UTC) "UTC" else "UTC" + offset.id.removeSuffix(":00").replace(Regex("([+-])0"), "$1")
    return "${java.util.Locale.Builder().setRegion(city.country).build().getDisplayCountry(java.util.Locale.ENGLISH)}, $hours"
}
