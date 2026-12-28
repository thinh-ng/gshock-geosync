package com.thinh.gshockgeo.ui

import android.content.Context
import com.thinh.gshockgeo.Cities
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.CityName
import com.thinh.gshockgeo.Moon
import com.thinh.gshockgeo.SunTimes
import com.thinh.gshockgeo.SyncTarget
import com.thinh.gshockgeo.TideCurve
import com.thinh.gshockgeo.TidePort
import com.thinh.gshockgeo.TidePorts
import java.time.LocalDate
import java.time.ZoneId

/** Sunrise and sunset in minutes after local midnight. */
class SunDay(val rise: Int, val set: Int)

/** A place whose tide and sun can be shown. */
class Spot(
    val name: String,
    val zone: ZoneId,
    val port: TidePort?,
    val tablesMissing: Boolean,
    private val lat: Double,
    private val lon: Double,
) {
    val curve: TideCurve? by lazy { port?.curve() }

    /** Null in polar day and night. */
    fun sun(date: LocalDate): SunDay? {
        val (rise, set) = SunTimes.minutes(lat, lon, date) ?: return null
        val offsetMinutes = noon(date).offset.totalSeconds / 60

        fun local(minutes: Double) = (minutes + offsetMinutes).toInt().mod(24 * 60)
        return SunDay(local(rise), local(set))
    }

    fun moonPhase(date: LocalDate): Double = Moon.phase(noon(date).toInstant())

    /** South of the equator the moon is seen upside down. */
    val moonFlipped = lat < 0

    private fun noon(date: LocalDate) = date.atTime(12, 0).atZone(zone)

    companion object {
        fun of(context: Context, city: City): Spot = at(context, city.name, city.lat, city.lon, ZoneId.of(city.zone))

        /** Where the watch is, or null before the phone was ever located. */
        fun ofWatch(context: Context): Spot? {
            val here = SyncTarget.location(context) ?: return null
            val zone = ZoneId.systemDefault()
            val city = Cities.near(Cities.all(context), here.latitude, here.longitude, zone)
            val name = city?.name ?: CityName.lookup(context, here.latitude, here.longitude)
            return at(context, name, here.latitude, here.longitude, zone)
        }

        private fun at(context: Context, name: String, lat: Double, lon: Double, zone: ZoneId): Spot = Spot(
            name = name,
            zone = zone,
            port = TidePorts.inReach(context, lat, lon),
            tablesMissing = TidePorts.all(context).isEmpty(),
            lat = lat,
            lon = lon,
        )
    }
}
