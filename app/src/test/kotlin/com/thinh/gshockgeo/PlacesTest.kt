package com.thinh.gshockgeo

import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesTest {
    private val cities = File("src/main/assets/cities.tsv").useLines { Cities.parse(it) }
    private val winter = Instant.parse("2026-12-28T00:00:00Z")

    private fun near(lat: Double, lon: Double, zone: String) =
        Cities.near(cities, lat, lon, ZoneId.of(zone), winter)?.name

    @Test fun `every city has a zone Java knows and a name the watch can show`() {
        for (zone in cities.map { it.zone }.distinct()) ZoneId.of(zone)
        assertEquals(emptyList<City>(), cities.filter { CityName.toWatchText(it.name).isBlank() })
        assertEquals("two cities share a key", cities.size, cities.map { it.key }.distinct().size)
    }

    @Test fun `a suburb reads as its city`() = assertEquals("Hanoi", near(21.04, 105.90, "Asia/Ho_Chi_Minh"))

    @Test fun `the city near a border is on the phone's clock`() {
        // On the Paraguay-Argentina border: Encarnacion and Posadas face each other, one hour apart in winter time.
        val july = Instant.parse("2023-07-01T00:00:00Z")

        fun city(zone: String) = Cities.near(cities, -27.35, -55.88, ZoneId.of(zone), july)?.country
        assertEquals("AR", city("America/Argentina/Buenos_Aires"))
        assertEquals("PY", city("America/Asuncion"))
    }

    @Test fun `search ignores accents and case and puts large cities first`() {
        assertEquals("Sao Paulo", Cities.search(cities, "são pau").first().name)
        assertEquals("London", Cities.search(cities, "london").first().name)
        assertEquals("GB", Cities.search(cities, "london").first().country)
        assertTrue(Cities.search(cities, "đà nẵng").any { it.name == "Da Nang" })
        assertEquals(emptyList<City>(), Cities.search(cities, "  "))
    }

    @Test fun `moon age follows known new and full moons`() {
        assertTrue(Moon.age(Instant.parse("2026-08-12T17:37:00Z")).let { it < 1 || it > 28.5 })
        assertEquals("Full moon", Moon.phase(Moon.age(Instant.parse("2026-12-24T01:28:00Z"))))
    }

    private fun curve(vararg waves: Pair<String, Double>, hours: Int = 0) =
        TideCurve(1.0, TideCurve.NAMES.map { waves.toMap()[it] ?: 0.0 }, List(60) { 0.0 }, hours)

    @Test fun `there are 60 different constituents`() = assertEquals(60, TideCurve.NAMES.distinct().size)

    @Test fun `a lunar tide has two highs a day, 12 h 25 min apart`() {
        val highs = curve("M2" to 1.0).extremes(winter, winter.plus(10, ChronoUnit.DAYS)).filter { it.high }
        val gap = ChronoUnit.MINUTES.between(highs.first().at, highs.last().at).toDouble() / (highs.size - 1)
        assertEquals(745.2, gap, 1.0)
    }

    @Test fun `a solar tide peaks at midnight and noon on the station's clock`() {
        val highs = curve("S2" to 1.0, hours = 7).extremes(winter, winter.plus(1, ChronoUnit.DAYS)).filter { it.high }
        assertEquals(listOf("05:00", "17:00"), highs.map { it.at.atZone(ZoneId.of("UTC")).toLocalTime().toString() })
    }

    @Test fun `spring tides come at new and full moon`() {
        val curve = curve("M2" to 1.0, "S2" to 0.5)

        fun range(day: String) = Instant.parse(day).let { d ->
            (0..150).map { curve.height(d.plus(it * 10L, ChronoUnit.MINUTES)) }.let { it.max() - it.min() }
        }
        assertTrue(range("2026-08-12T12:00:00Z") > 2.7)
        assertTrue(range("2026-08-20T00:00:00Z") < 1.6)
    }

    @Test fun `the diurnal tide K1 repeats after a sidereal day`() {
        val curve = curve("K1" to 1.0)
        val later = winter.plus(86_164, ChronoUnit.SECONDS)
        assertTrue(abs(curve.height(winter) - curve.height(later)) < 0.001)
    }
}

class StepLogTest {
    private fun payload(steps: List<Int>, calories: List<Int>, total: Int, hour: Int): ByteArray {
        fun word(v: Int) = listOf(v and 0xFF, v shr 8 and 0xFF)
        val body =
            listOf(26, 12, 28, hour, 20) + word(total and 0xFFFF) + word(total ushr 16) + word(300) +
                listOf(0, 0, 0, 0, 0) +
                listOf(4) + word(steps.size * 2) + steps.flatMap(::word) + listOf(5) + word(calories.size * 2) +
                calories.flatMap(::word)
        return (word(body.size) + body).map { it.inv().toByte() }.toByteArray()
    }

    private val local = LocalDateTime.of(2026, 12, 28, 10, 21)

    @Test fun `hours run back from the time in the header`() {
        val report = StepLog.parse(
            payload(listOf(500, 0xFFFE, 700), listOf(20, 255, 30), 1_500, 10),
            local,
            local.minusHours(7),
        )!!
        assertEquals(1_500, report.stepsToday)
        assertEquals(300, report.caloriesToday)
        assertEquals(
            listOf(
                StepHour(LocalDateTime.of(2026, 12, 28, 9, 0), 500, 20),
                StepHour(LocalDateTime.of(2026, 12, 28, 8, 0), 0, 0),
                StepHour(LocalDateTime.of(2026, 12, 28, 7, 0), 700, 30),
            ),
            report.hours,
        )
    }

    @Test fun `a header in UTC is moved to local time`() =
        assertEquals(10, StepLog.parse(payload(listOf(1), listOf(1), 1, 3), local, local.minusHours(7))!!.at.hour)

    @Test fun `no steps today is not a huge number`() =
        assertEquals(0, StepLog.parse(payload(emptyList(), emptyList(), -2, 10), local, local)!!.stepsToday)

    @Test fun `short or impossible data is refused`() {
        assertNull(StepLog.parse(ByteArray(5), local, local))
        assertNull(StepLog.parse(ByteArray(40), local, local))
    }

    @Test fun `the watch's own total wins for its day`() {
        val today = LocalDate.of(2026, 12, 28)
        val hours = listOf(StepHour(today.atTime(8, 0), 700, 30), StepHour(today.minusDays(1).atTime(8, 0), 900, 40))
        assertEquals(listOf(0, 900, 1_500), StepLog.days(hours, today, 3, StepDay(today, 1_500, 60)).map { it.steps })
        assertEquals(listOf(900, 700), StepLog.days(hours, today, 2, StepDay(today, 600, 20)).map { it.steps })
    }
}
