package com.thinh.gshockgeo

import android.content.Context
import android.location.Location
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One tide station from Casio's bundled 60-component table (Asia, Americas, Japan, Oceania). */
class TidePort(
    val id: Int,
    val name: String,
    val latitude: Double,
    /** The watch's longitude column; its sign is flipped for most non-Japan ports. */
    private val watchLongitude: Double,
    val longitude: Double,
    private val z0: Double,
    private val graphPattern: Int,
    private val amplitudes: List<Double>,
    private val phases: List<Double>,
    private val hcT: Int,
    private val phaseHours: Int,
) {
    fun distanceMeters(lat: Double, lon: Double): Float {
        val result = FloatArray(1)
        Location.distanceBetween(lat, lon, latitude, longitude, result)
        return result[0]
    }

    /** The 1009-byte record the official app uploads (Port60ComponentTideInfo.getWriteData). */
    fun record(zone: ZoneRule): ByteArray {
        val buf = ByteBuffer.allocate(1009).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(LIST_NO)
        buf.put(name.toByteArray(Charsets.UTF_8).copyOf(18))
        buf.putDouble(latitude).putDouble(watchLongitude)
        // The app takes these from Casio's tz database at the port; the phone's zone is the same place.
        buf.put(zone.offsetQuarters.toByte()).put(zone.dstQuarters.toByte()).put(zone.dstRule.toByte())
        buf.putDouble(z0)
        buf.putShort(graphPattern.toShort())
        repeat(60) { buf.putDouble(amplitudes.getOrElse(it) { 0.0 }) }
        repeat(60) { buf.putDouble(phases.getOrElse(it) { 0.0 }) }
        buf.put(hcT.toByte())
        return buf.array()
    }

    fun curve() = TideCurve(z0, amplitudes, phases, phaseHours)

    /** This station's tide under another id, name and position; the watch takes sunrise/sunset from the position. */
    fun relocated(id: Int, name: String, lat: Double, lon: Double) =
        TidePort(id, name, lat, -lon, lon, z0, graphPattern, amplitudes, phases, hcT, phaseHours)

    companion object {
        private const val LIST_NO: Byte = 2

        /** A point with no tide, for inland locations. */
        fun flat(id: Int, name: String, lat: Double, lon: Double) =
            TidePort(id, name, lat, -lon, lon, 0.0, 0, emptyList(), emptyList(), 0, 0)
    }
}

/** Casio's station table, from [CasioData]. */
object TidePorts {
    // Stations are sparse: some beach towns' nearest station is 80 km up the coast.
    private const val REACH_METERS = 100_000f

    // The table's HcT column: stations marked 7 have phases in UTC, the others (Japan, US) on the station's clock.
    private const val UTC_PHASES = 7

    @Volatile
    private var cache: List<TidePort>? = null

    /** Empty when Casio's table cannot be read; then the tide is flat. */
    fun all(context: Context): List<TidePort> {
        cache?.let { return it }
        val ports = CasioData.table(context, "port_60_component_tide.txt", CasioData.TIDES_COPY, ::parse)
        if (ports.isNotEmpty()) cache = ports
        return ports
    }

    fun byId(context: Context, id: Int): TidePort? = all(context).firstOrNull { it.id == id }

    /** The nearest station, or null when it is too far away for its tide to mean anything here. */
    fun inReach(context: Context, lat: Double, lon: Double): TidePort? {
        val nearest = all(context).minByOrNull { it.distanceMeters(lat, lon) } ?: return null
        return nearest.takeIf { it.distanceMeters(lat, lon) <= REACH_METERS }
    }

    fun forget() {
        cache = null
    }

    fun parse(lines: Sequence<String>): List<TidePort> = lines.drop(1).mapNotNull { line ->
        val f = splitCsv(line)
        if (f.size < 133) return@mapNotNull null
        runCatching {
            TidePort(
                id = f[1].toInt(),
                name = f[2].trim(),
                latitude = f[3].toDouble(),
                watchLongitude = f[4].toDouble(),
                longitude = f[130].toDouble(),
                z0 = f[5].toDouble(),
                graphPattern = graphPatternNumber(f[8].trim()),
                amplitudes = (9 until 69).map { f[it].toDouble() },
                phases = (69 until 129).map { f[it].toDouble() },
                hcT = f[129].toInt(),
                phaseHours = if (f[129].toInt() == UTC_PHASES) 0 else f[6].toDouble().toInt(),
            )
        }.getOrNull()
    }.toList()

    /** "10D" -> 104: letters A..I become digits 1..9, as the official app does. Throws on anything else. */
    private fun graphPatternNumber(pattern: String): Int {
        if (pattern.isEmpty()) return 0
        return pattern.map { if (it in 'A'..'I') '1' + (it - 'A') else it }.joinToString("").toInt()
    }

    /** Comma split that keeps quoted names such as "PORT, BAY" intact. */
    private fun splitCsv(line: String): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        for (c in line) {
            when {
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> fields += current.toString().also { current.clear() }
                else -> current.append(c)
            }
        }
        fields += current.toString()
        return fields
    }
}
