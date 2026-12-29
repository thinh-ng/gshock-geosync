package com.thinh.gshockgeo

import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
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

    @Test fun `a city in Xinjiang keeps its name on both clocks`() {
        for (zone in listOf("Asia/Shanghai", "Asia/Urumqi")) {
            assertEquals("Urumqi", near(43.80, 87.60, zone))
            assertEquals("Kashgar", near(39.47, 75.99, zone))
        }
    }

    @Test fun `every city is on the clock used there`() {
        fun zone(name: String, country: String) = cities.single { it.name == name && it.country == country }.zone
        assertEquals("Asia/Shanghai", zone("Urumqi", "CN"))
        assertEquals("Asia/Shanghai", zone("Kashgar", "CN"))
        assertEquals("Asia/Ulaanbaatar", zone("Uliastay", "MN"))
        assertEquals("America/Matamoros", zone("Ciudad Rio Bravo", "MX"))
        assertEquals("America/Indiana/Vincennes", zone("Vincennes", "US"))
        assertEquals(emptyList<City>(), cities.filter { it.zone == "Asia/Urumqi" })
    }

    @Test fun `no city has a zone that Android 13 may lack`() {
        val tooNew = setOf("Europe/Kyiv", "America/Ciudad_Juarez", "America/Coyhaique")
        assertEquals(emptyList<City>(), cities.filter { it.zone in tooNew })
    }

    @Test fun `search ignores accents and case and puts large cities first`() {
        assertEquals("Sao Paulo", Cities.search(cities, "são pau").first().name)
        assertEquals("London", Cities.search(cities, "london").first().name)
        assertEquals("GB", Cities.search(cities, "london").first().country)
        assertTrue(Cities.search(cities, "đà nẵng").any { it.name == "Da Nang" })
        assertEquals(emptyList<City>(), Cities.search(cities, "  "))
    }

    @Test fun `moon phase follows known new and full moons`() {
        val newMoon = Moon.phase(Instant.parse("2026-08-12T17:37:00Z"))
        assertEquals(0.0, minOf(newMoon, 1 - newMoon), 0.03)
        assertEquals(0.5, Moon.phase(Instant.parse("2026-12-24T01:28:00Z")), 0.03)
    }

    /** The table's columns with one M2 wave: `<TimeDiff>` at 6, phases from 69, `<HcT>` at 129. */
    private fun station(timeDiff: String, phaseKind: String, m2Phase: String): TidePort {
        val fields = MutableList(133) { "0" }
        val m2 = TideCurve.NAMES.indexOf("M2")
        mapOf(1 to "1", 2 to "TEST", 6 to timeDiff, 8 to "10D", 9 + m2 to "100", 69 + m2 to m2Phase, 129 to phaseKind)
            .forEach { (at, value) -> fields[at] = value }
        return TidePorts.parse(sequenceOf("header", fields.joinToString(","))).single()
    }

    @Test fun `phases are on the station's clock for US and Japanese stations and in UTC for the others`() {
        fun firstHigh(port: TidePort) =
            port.curve().extremes(winter, winter.plus(1, ChronoUnit.DAYS)).first { it.high }.at

        // San Juan is in both of Casio's sources; M2 moves 28.984 degrees an hour.
        val us = firstHigh(station("-4", "6", "264.2"))
        val other = firstHigh(station("-4", "7", "20.1"))
        assertTrue(ChronoUnit.MINUTES.between(us, other).let { abs(it) } <= 4)
        assertEquals(firstHigh(station("9", "3", "0")), firstHigh(station("9", "1", "0")))
        assertTrue(ChronoUnit.HOURS.between(firstHigh(station("9", "3", "0")), firstHigh(station("9", "7", "0"))) != 0L)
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
    private fun payload(steps: List<Int>, calories: List<Int>, total: Int, utcHour: Int): ByteArray {
        fun word(v: Int) = listOf(v and 0xFF, v shr 8 and 0xFF)
        val body =
            listOf(26, 12, 28, utcHour, 20) + word(total and 0xFFFF) + word(total ushr 16) + word(300) +
                listOf(0, 0, 0, 0, 0) +
                listOf(4) + word(steps.size * 2) + steps.flatMap(::word) + listOf(5) + word(calories.size * 2) +
                calories.flatMap(::word)
        return (word(body.size) + body).map { it.inv().toByte() }.toByteArray()
    }

    private val hanoi = ZoneId.of("Asia/Ho_Chi_Minh")
    private val now = ZonedDateTime.of(2026, 12, 28, 10, 21, 0, 0, hanoi)

    private fun hour(ofDay: Int, steps: Int, calories: Int) =
        StepHour(now.toLocalDate().atTime(ofDay, 0).atZone(hanoi).toInstant(), steps, calories)

    @Test fun `hours run back from the time in the header`() {
        val report = StepLog.parse(
            payload(listOf(500, 0xFFFE, 700), listOf(20, 255, 30), 1_500, 3),
            hanoi,
        )!!
        assertEquals(1_500, report.stepsToday)
        assertEquals(300, report.caloriesToday)
        assertEquals(
            listOf(
                hour(9, 500, 20),
                hour(8, 0, 0),
                hour(7, 700, 30),
            ),
            report.hours,
        )
    }

    @Test fun `a header sent by the watch at 22_46 in Hanoi reads as that`() {
        val raw = bytesOf("ef ff e5 f3 e3 f0 d1 7d c5 ff ff 3e fe 35 f8 f5 fd ff")
        val report = StepLog.parse(raw, hanoi)!!
        assertEquals("2026-12-28T22:46", report.at.toLocalDateTime().toString())
        assertEquals(listOf(14_978, 449, 0), listOf(report.stepsToday, report.caloriesToday, report.hours.size))
    }

    @Test fun `an hour the watch sent without steps counts as 0`() {
        val raw = bytesOf("e5 ff e5 f3 e3 ef f9 7d c5 ff ff 3e fe 35 f8 f5 fd ff fb fd ff 01 00 fa fd ff 01 00")
        assertEquals(listOf(hour(22, 0, 0)), StepLog.parse(raw, hanoi)!!.hours)
    }

    @Test fun `no steps today is not a huge number`() =
        assertEquals(0, StepLog.parse(payload(emptyList(), emptyList(), -2, 3), hanoi)!!.stepsToday)

    @Test fun `short or impossible data is refused`() {
        assertNull(StepLog.parse(ByteArray(5), hanoi))
        assertNull(StepLog.parse(ByteArray(40), hanoi))
    }

    @Test fun `data cut off on the way is refused`() {
        val whole = payload(listOf(500, 700), listOf(20, 30), 1_500, 3)
        assertNull(StepLog.parse(whole.copyOf(20), hanoi))
        assertNull(StepLog.parse(whole.copyOf(whole.size - 1), hanoi))
    }

    @Test fun `the same hour read in another time zone is still the same hour`() {
        val sent = payload(listOf(500), listOf(20), 500, 3)
        val before = StepLog.parse(sent, hanoi)!!
        val after = StepLog.parse(sent, ZoneId.of("Asia/Tokyo"))!!
        assertEquals(before.hours, after.hours)
    }

    @Test fun `the watch's own total wins for its day`() {
        val today = LocalDate.of(2026, 12, 28)
        val hours =
            listOf(hour(8, 700, 30), hour(8, 900, 40).let { it.copy(start = it.start.minus(1, ChronoUnit.DAYS)) })
        assertEquals(listOf(0, 900, 1_500), StepLog.days(hours, now, 3, StepDay(today, 1_500, 60)).map { it.steps })
        assertEquals(listOf(900, 700), StepLog.days(hours, now, 2, StepDay(today, 600, 20)).map { it.steps })
    }
}
