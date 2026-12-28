package com.thinh.gshockgeo.ui

import android.content.Context
import com.thinh.gshockgeo.AppSettings
import com.thinh.gshockgeo.CasioZones
import com.thinh.gshockgeo.Cities
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.CityName
import com.thinh.gshockgeo.SyncTarget
import com.thinh.gshockgeo.WatchCity
import com.thinh.gshockgeo.WorldTime
import java.time.ZoneId
import java.util.TimeZone

/** A city as the watch shows it. [key] is where the user's own name is kept; empty when there is none to keep. */
class NamedCity(val key: String, val city: String, val plainName: String, val watchName: String, val zone: ZoneId)

/** What the watch shows for home and world time. */
class Overview(
    val spot: Spot?,
    val home: NamedCity,
    val world: NamedCity,
    val worldIsAutomatic: Boolean,
    val zonesMissing: Boolean,
) {
    companion object {
        /** Reads the city list and Casio's tables; call it off the main thread. */
        fun load(context: Context): Overview {
            val world = AppSettings.world(context)
            // Without Casio's table the watch cannot be given the chosen city.
            val chosen = AppSettings.worldCity(context)?.takeIf { it.zone == world.zone.id }
            return Overview(
                spot = Spot.ofWatch(context),
                home = home(context),
                world = if (chosen != null) named(context, chosen) else automatic(world),
                worldIsAutomatic = chosen == null,
                zonesMissing = CasioZones.find(context) == null,
            )
        }

        private fun home(context: Context): NamedCity {
            val zone = ZoneId.systemDefault()
            val here = SyncTarget.location(context)
            if (here != null) {
                val city = Cities.near(Cities.all(context), here.latitude, here.longitude, zone)
                if (city != null) return named(context, city)
                return unlisted(CityName.lookup(context, here.latitude, here.longitude), zone)
            }
            val name = CasioZones.find(context)?.name ?: CityName.ofZone(TimeZone.getDefault())
            return unlisted(name, zone)
        }

        private fun automatic(world: WorldTime): NamedCity {
            val isUtc = world.zone.rawOffset == 0
            val name = if (isUtc) WatchCity.UTC.name else WatchCity.VIETNAM.name
            return NamedCity(
                key = name,
                city = if (isUtc) "UTC" else "Vietnam",
                plainName = name,
                watchName = world.city.name,
                zone = world.zone.toZoneId(),
            )
        }

        private fun named(context: Context, city: City) = NamedCity(
            key = city.key,
            city = city.name,
            plainName = CityName.toWatchText(city.name),
            watchName = AppSettings.watchName(context, city),
            zone = ZoneId.of(city.zone),
        )

        private fun unlisted(name: String, zone: ZoneId) =
            NamedCity(key = "", city = name, plainName = name, watchName = name, zone = zone)
    }
}
