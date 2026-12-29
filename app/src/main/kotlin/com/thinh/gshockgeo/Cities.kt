package com.thinh.gshockgeo

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class City(
    val name: String,
    val lat: Double,
    val lon: Double,
    val population: Long,
    val country: String,
    val zone: String,
) {
    /** Tells apart cities of the same name; stored in settings. */
    val key get() = "$name|$lat|$lon"

    fun distanceKm(toLat: Double, toLon: Double): Double {
        val dLat = Math.toRadians(toLat - lat)
        val dLon = Math.toRadians(toLon - lon)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(toLat)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_KM * asin(sqrt(a.coerceAtMost(1.0)))
    }

    private companion object {
        const val EARTH_KM = 6371.0
    }
}

/** GeoNames' cities of 15,000+ people, bundled in assets. */
object Cities {
    // A city farther away has visibly different sunrise and sunset times, so its name would mislead.
    private const val RADIUS_KM = 50.0

    // Weights population against distance, so the outskirts of Hanoi (Gia Lam, 300k at 3 km) still
    // read "HANOI" (8M at 10 km), while a town far from any big city keeps its own name.
    private const val DISTANCE_OFFSET_KM = 5.0

    // A phone in Xinjiang can be on either one. The list has only the official one, Beijing time (Asia/Shanghai).
    private val CHINESE_CLOCKS = setOf("Asia/Shanghai", "Asia/Urumqi")

    @Volatile private var cache: List<City>? = null

    /** Reading the list takes a moment; call it off the main thread. */
    fun all(context: Context): List<City> {
        cache?.let { return it }
        val cities = context.assets.open("cities.tsv").bufferedReader().useLines(::parse)
        cache = cities
        return cities
    }

    fun parse(lines: Sequence<String>): List<City> = lines.filter { it.isNotBlank() }.map(::parseCity).toList()

    private fun parseCity(line: String): City {
        val fields = line.split('\t')
        return City(
            name = fields[0],
            lat = fields[1].toDouble(),
            lon = fields[2].toDouble(),
            population = fields[3].toLong(),
            country = fields[4],
            zone = fields[5],
        )
    }

    fun byKey(cities: List<City>, key: String): City? = cities.firstOrNull { it.key == key }

    /** The city a place is known by. Only cities on [zone]'s clock count, so near a border the name fits the time shown. */
    fun near(cities: List<City>, lat: Double, lon: Double, zone: ZoneId, now: Instant = Instant.now()): City? {
        val offset = zone.rules.getOffset(now)

        fun keepsTime(city: City) = (zone.id in CHINESE_CLOCKS && city.zone in CHINESE_CLOCKS) ||
            ZoneId.of(city.zone).rules.getOffset(now) == offset

        fun prominence(city: City) = city.population / (city.distanceKm(lat, lon) + DISTANCE_OFFSET_KM).pow(2)
        return cities.filter { it.distanceKm(lat, lon) <= RADIUS_KM && keepsTime(it) }.maxByOrNull(::prominence)
    }

    /** Names that start with [query] first, larger cities first within each group. */
    fun search(cities: List<City>, query: String, limit: Int = 40): List<City> {
        val wanted = CityName.toWatchText(query)
        if (wanted.isEmpty()) return emptyList()
        val (starting, containing) = cities.map { it to CityName.toWatchText(it.name) }
            .filter { (_, name) -> wanted in name }
            .partition { (_, name) -> name.startsWith(wanted) }
        val ranked = listOf(starting, containing).flatMap { group ->
            group.map { (city, _) -> city }.sortedByDescending { it.population }
        }
        return ranked.take(limit)
    }
}
