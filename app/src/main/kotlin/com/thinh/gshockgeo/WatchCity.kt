package com.thinh.gshockgeo

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import android.icu.util.TimeZone as IcuTimeZone

private const val QUARTER_MILLIS = 15 * 60_000

/** Offsets in quarter hours. The watch switches to daylight saving itself, from Casio's rule number; 0 is no rule. */
data class ZoneRule(val offsetQuarters: Int, val dstQuarters: Int, val dstRule: Int) {
    companion object {
        /** The phone's offset right now, for when Casio's table cannot be read. */
        fun currentOffset(zone: TimeZone = TimeZone.getDefault()) =
            ZoneRule(zone.getOffset(System.currentTimeMillis()) / QUARTER_MILLIS, 0, 0)
    }
}

/** A city for one of the watch's two time slots. */
data class WatchCity(val id: Int, val zone: ZoneRule, val name: String) {
    /** `1e <slot> <id lo> <id hi> <offset> <dst offset> <dst rule>` */
    fun zoneFrame(slot: Byte): ByteArray = byteArrayOf(
        WatchProtocol.CLASS_ZONE, slot, id.toByte(), (id shr 8).toByte(),
        zone.offsetQuarters.toByte(), zone.dstQuarters.toByte(), zone.dstRule.toByte(),
    )

    fun nameFrame(slot: Byte): ByteArray = WatchProtocol.nameFrame(slot, name)

    companion object {
        private val HOME_OFFSET: ZoneOffset = ZoneOffset.ofHours(7)

        // The bytes G-SHOCK MOVE writes for the phone's zone Asia/Saigon.
        val VIETNAM = WatchCity(0x765A, ZoneRule(28, 4, 0), "SAIGON")
        // As the watch holds it out of the box.
        val UTC = WatchCity(0, ZoneRule(0, 0, 0), "(UTC)")

        /** World time is Vietnam abroad and UTC at UTC+7. */
        fun worldFor(zone: ZoneId, now: Instant = Instant.now()): WatchCity =
            if (zone.rules.getOffset(now) == HOME_OFFSET) UTC else VIETNAM
    }
}

/** Casio's table of Android time zones: `City No,TimeZone,DST Diff,DST Rule,OS Time Zone,City Name,IATA code`. */
object CasioZones {
    class Row(val zoneId: String, val city: WatchCity)

    @Volatile private var cache: List<Row>? = null

    fun forget() {
        cache = null
    }

    /** The Casio city that keeps this zone's time, or null when Casio's table cannot be read. */
    fun find(context: Context, zone: TimeZone = TimeZone.getDefault()): WatchCity? {
        val rows = cache ?: CasioData.table(context, "dst_city_ht.txt", CasioData.ZONES_COPY, ::parse).also { if (it.isNotEmpty()) cache = it }
        return choose(rows, zone, System.currentTimeMillis()) { a, b -> IcuTimeZone.getCanonicalID(a) == IcuTimeZone.getCanonicalID(b) }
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
        val stand = rows.firstOrNull { it.city.zone.dstRule == 0 && it.city.zone.offsetQuarters * QUARTER_MILLIS == offset }
        return stand?.city?.copy(name = own?.city?.name ?: CityName.ofZone(zone))
    }

    private fun agrees(casio: ZoneRule, zone: TimeZone) =
        casio.offsetQuarters * QUARTER_MILLIS == zone.rawOffset && (casio.dstRule != 0) == zone.observesDaylightTime()

    fun parse(lines: Sequence<String>): List<Row> = lines.drop(1).mapNotNull { line ->
        val f = line.split(',')
        runCatching {
            val rule = ZoneRule((f[1].toDouble() * 4).toInt(), (f[2].toDouble() * 4).toInt(), f[3].toInt())
            Row(f[4].trim(), WatchCity(f[0].toInt(), rule, f[5].trim()))
        }.getOrNull()
    }.toList()
}
