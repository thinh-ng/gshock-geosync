package com.thinh.gshockgeo

import android.content.Context
import android.icu.util.TimeZone as IcuTimeZone
import androidx.compose.foundation.layout.Row
import java.util.TimeZone

/** Casio's table of Android time zones: `City No,TimeZone,DST Diff,DST Rule,OS Time Zone,City Name,IATA code`. */
object CasioZones {
    class Row(val zoneId: String, val city: WatchCity)

    @Volatile private var cache: List<Row>? = null

    fun forget() {
        cache = null
    }

    /** The Casio city that keeps this zone's time, or null when Casio's table cannot be read. */
    fun find(context: Context, zone: TimeZone = TimeZone.getDefault()): WatchCity? =
        choose(rows(context), zone, System.currentTimeMillis()) { a, b ->
            IcuTimeZone.getCanonicalID(a) == IcuTimeZone.getCanonicalID(b)
        }

    private fun rows(context: Context): List<Row> {
        cache?.let { return it }
        val rows = CasioData.table(context, "dst_city_ht.txt", CasioData.ZONES_COPY, ::parse)
        if (rows.isNotEmpty()) cache = rows
        return rows
    }

    /**
     * Casio's own row where it matches Android's rules. Some rows are out of date and some differ (Urumqi is
     * UTC+8 to Casio, UTC+6 to Android); there the city is one without daylight saving at the phone's offset,
     * under the zone's name. Its different id is what shows that G-SHOCK MOVE put its own city back.
     */
    fun choose(rows: List<Row>, zone: TimeZone, now: Long, sameZone: (String, String) -> Boolean): WatchCity? {
        val own = rows.firstOrNull { it.zoneId == zone.id } ?: rows.firstOrNull { sameZone(it.zoneId, zone.id) }
        if (own != null && agrees(own.city.zone, zone)) return own.city
        val offset = zone.getOffset(now)
        val standIn = rows.map { it.city }.firstOrNull { city ->
            city.zone.dstRule == 0 && city.zone.offsetQuarters * QUARTER_MILLIS == offset
        }
        return standIn?.copy(name = own?.city?.name ?: CityName.ofZone(zone))
    }

    private fun agrees(casio: ZoneRule, zone: TimeZone) =
        casio.offsetQuarters * QUARTER_MILLIS == zone.rawOffset && (casio.dstRule != 0) == zone.observesDaylightTime()

    fun parse(lines: Sequence<String>): List<Row> =
        lines.drop(1).mapNotNull { line -> runCatching { parseRow(line) }.getOrNull() }.toList()

    private fun parseRow(line: String): Row {
        val fields = line.split(',')
        val rule = ZoneRule(
            offsetQuarters = (fields[1].toDouble() * 4).toInt(),
            dstQuarters = (fields[2].toDouble() * 4).toInt(),
            dstRule = fields[3].toInt(),
        )
        return Row(fields[4].trim(), WatchCity(fields[0].toInt(), rule, fields[5].trim()))
    }
}
