package com.thinh.gshockgeo

import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchingTest {
    private val december = Instant.parse("2026-12-27T00:00:00Z").toEpochMilli()
    private val july = Instant.parse("2026-07-01T00:00:00Z").toEpochMilli()

    private val rows = CasioZones.parse(
        """
        City No,TimeZone,DST Diff,DST Rule,OS Time Zone,City Name,IATA code
        30242,7,1,0,Asia/Bangkok,BANGKOK,BKK
        30298,7,1,0,Asia/Saigon,SAIGON,SGN
        30302,8,1,0,Asia/Shanghai,SHANGHAI,SHA
        30315,8,1,0,Asia/Urumqi,URUMQI,URC
        30275,5.5,1,0,Asia/Kolkata,KOLKATA,CCU
        30272,5.75,1,0,Asia/Kathmandu,KATHMANDU,KTM
        30900,6,1,0,Asia/Dhaka,DHAKA,DAC
        30167,-5,1,1,America/New_York,NEW YORK,NYC
        30200,-3.5,1,1,America/St_Johns,ST JOHNS,YYT
        30352,10,1,4,Australia/Sydney,SYDNEY,SYD
        30439,0,1,2,Europe/London,LONDON,LON
        30573,0,0,0,UTC,UTC,UTC
        """.trimIndent().lineSequence(),
    )

    private fun home(zone: String, now: Long = december) =
        CasioZones.choose(rows, TimeZone.getTimeZone(zone), now) { a, b ->
            setOf(a, b) == setOf("Asia/Saigon", "Asia/Ho_Chi_Minh")
        }!!

    private fun world(zone: String, now: Long = december) =
        WatchCity.worldFor(ZoneId.of(zone), Instant.ofEpochMilli(now))

    /** The watch as this app leaves it in [zone]. */
    private fun watchIn(zone: String, now: Long = december): WatchClock {
        val blank =
            WatchClock(bytes("1d 00 01 02 02 5a 76 00 00 ff ff ff ff ff 00"), bytes("1f 00"), bytes("1f 01"), null)
        val home = home(zone, now)
        val world = world(zone, now)
        return WatchClock(
            blank.dstStateFor(home, world, TimeZone.getTimeZone(zone), now),
            home.nameFrame(WatchProtocol.HOME_TIME),
            world.nameFrame(WatchProtocol.WORLD_TIME),
            null,
        )
    }

    private fun WatchClock.differencesIn(zone: String, now: Long = december) =
        differences(home(zone, now), world(zone, now), true)

    private fun bytes(hex: String) = hex.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test fun `world time is UTC at UTC+7 and Vietnam elsewhere`() {
        for (zone in listOf("Asia/Saigon", "Asia/Ho_Chi_Minh", "Asia/Bangkok")) assertEquals(WatchCity.UTC, world(zone))
        for (zone in listOf("Asia/Shanghai", "Asia/Urumqi", "Europe/London", "America/New_York", "UTC")) {
            assertEquals(
                WatchCity.VIETNAM,
                world(zone),
            )
        }
    }

    @Test fun `every switch is noticed and settles after one write`() {
        val zones = listOf(
            "Asia/Saigon", "Asia/Bangkok", "Asia/Shanghai", "Asia/Urumqi", "Asia/Kolkata", "Asia/Kathmandu",
            "America/New_York", "America/St_Johns", "Australia/Sydney", "Europe/London", "UTC",
        )
        for (from in zones) {
            for (to in zones) {
                val differences = watchIn(from).differencesIn(to)
                assertEquals("$from -> $to: $differences", from != to, "home time" in differences)
                if (from == to) assertEquals(emptyList<String>(), differences)
            }
        }
    }

    @Test fun `a renamed zone finds Casio's row`() = assertEquals("SAIGON", home("Asia/Ho_Chi_Minh").name)

    @Test fun `offsets of quarter hours and west of UTC reach the watch`() {
        fun offset(zone: String) = home(zone).zoneFrame(WatchProtocol.HOME_TIME)[4].toInt()
        assertEquals(22, offset("Asia/Kolkata"))
        assertEquals(23, offset("Asia/Kathmandu"))
        assertEquals(-20, offset("America/New_York"))
        assertEquals(-14, offset("America/St_Johns"))
    }

    @Test fun `the watch follows the phone's clock where Casio's row is wrong`() {
        val urumqi = home("Asia/Urumqi")
        assertEquals(ZoneRule(24, 4, 0), urumqi.zone)
        assertEquals("URUMQI", urumqi.name)
    }

    @Test fun `G-SHOCK MOVE putting its own Urumqi back is noticed`() {
        val ours = watchIn("Asia/Urumqi")
        val casioId = 30315
        val state = ours.dstState.copyOf().also {
            it[5] = casioId.toByte()
            it[6] = (casioId shr 8).toByte()
        }
        assertEquals(
            listOf("home time"),
            WatchClock(state, ours.homeName, ours.worldName, null).differencesIn("Asia/Urumqi"),
        )
    }

    @Test fun `daylight saving is on only in its season`() {
        assertEquals(3, watchIn("Australia/Sydney", december).dstState[3].toInt())
        assertEquals(2, watchIn("Australia/Sydney", july).dstState[3].toInt())
        assertEquals(2, watchIn("Europe/London", december).dstState[3].toInt())
        assertEquals(3, watchIn("Europe/London", july).dstState[3].toInt())
    }

    @Test fun `the watch changing to or from daylight saving itself is not a difference`() =
        assertEquals(emptyList<String>(), watchIn("Europe/London", december).differencesIn("Europe/London", july))

    @Test fun `daylight saving left on is repaired where there is none`() {
        val held = watchIn("Asia/Saigon")
        for (at in 3..4) {
            val state = held.dstState.copyOf().also { it[at] = 3 }
            assertEquals(
                listOf("daylight saving"),
                WatchClock(state, held.homeName, held.worldName, null).differencesIn("Asia/Saigon"),
            )
        }
    }

    @Test fun `blank names are noticed`() {
        val held = watchIn("Asia/Shanghai")
        val blank = ByteArray(18) { -1 }
        val clock = WatchClock(held.dstState, bytes("1f 00") + blank, bytes("1f 01") + blank, null)
        assertEquals(listOf("home time", "world time"), clock.differencesIn("Asia/Shanghai"))
    }

    @Test fun `without Casio's table home time is left alone`() {
        val held = watchIn("Asia/Saigon")
        val state = held.dstStateFor(null, WatchCity.VIETNAM, TimeZone.getTimeZone("Asia/Shanghai"), december)
        assertArrayEquals(held.dstState.copyOfRange(0, 7), state.copyOfRange(0, 7))
        assertEquals(listOf("world time"), held.differences(null, WatchCity.VIETNAM, true))
    }

    @Test fun `a chosen world city with daylight saving settles after one write`() {
        for ((zone, now) in listOf(
            "America/New_York" to july,
            "America/New_York" to december,
            "Australia/Sydney" to december,
        )) {
            val home = home("Asia/Saigon")
            val world = home(zone, now).copy(name = "MOM")
            val blank =
                WatchClock(bytes("1d 00 01 02 02 5a 76 00 00 ff ff ff ff ff 00"), bytes("1f 00"), bytes("1f 01"), null)
            val state =
                blank.dstStateFor(home, world, TimeZone.getTimeZone("Asia/Saigon"), now, TimeZone.getTimeZone(zone))
            val held =
                WatchClock(
                    state,
                    home.nameFrame(WatchProtocol.HOME_TIME),
                    world.nameFrame(WatchProtocol.WORLD_TIME),
                    null,
                )
            assertEquals(emptyList<String>(), held.differences(home, world, true))
            assertEquals(if (now == july || zone.startsWith("Aus")) 3 else 2, state[4].toInt())
        }
    }

    @Test fun `our own home name replaces Casio's`() {
        val held = watchIn("Asia/Saigon")
        assertEquals(
            listOf("home time"),
            held.differences(home("Asia/Saigon").copy(name = "HANOI"), WatchCity.UTC, true),
        )
    }

    @Test fun `the interval decides which quarters read the watch`() {
        fun full(every: Int) = (0..3).count { CheckAlarm.isFullCheck(december + it * 15 * 60_000L, every) }
        assertEquals(listOf(4, 2, 1), AppSettings.INTERVALS.map(::full))
    }

    @Test fun `alarms land on quarters and only the hour is a full check`() {
        assertEquals(december + 15 * 60_000, CheckAlarm.nextAfter(december))
        assertEquals(december + 15 * 60_000, CheckAlarm.nextAfter(december + 1))
        assertEquals(
            listOf(true, false, false, false),
            (0..3).map { CheckAlarm.isFullCheck(december + it * 15 * 60_000L, 60) }.sortedDescending(),
        )
    }

    @Test fun `checks never overlap and a full check is never lost`() {
        val now = 1_000_000L
        val full = SyncJob.Request(true, "full", now)
        val quarter = SyncJob.Request(false, "quarter", now)
        val due = SyncJob.Request(false, "due", now - 1)
        val later = SyncJob.Request(true, "later", now + 60_000)
        assertEquals(SyncJob.Action.QUEUE, SyncJob.decide(true, null, full, now))
        assertEquals(SyncJob.Action.SKIP, SyncJob.decide(true, null, quarter, now))
        assertEquals(SyncJob.Action.QUEUE, SyncJob.decide(false, due, full, now))
        assertEquals(SyncJob.Action.SKIP, SyncJob.decide(false, later, quarter, now))
        assertEquals(SyncJob.Action.SCHEDULE, SyncJob.decide(false, later, full, now))
        assertEquals(SyncJob.Action.SCHEDULE, SyncJob.decide(false, null, quarter, now))
        assertEquals("the delay for G-SHOCK MOVE survives", now + 60_000, full.after(later).notBefore)
    }

    @Test fun `sunrise moves between Xinjiang cities and is undefined in polar night`() {
        assertTrue(SunTimes.shiftMinutes(43.825, 87.6, 39.47, 75.99) > 20)
        assertEquals(null, SunTimes.minutes(69.65, 18.96, java.time.LocalDate.of(2026, 12, 27)))
        assertNotEquals(null, SunTimes.minutes(21.03, 105.85, java.time.LocalDate.of(2026, 12, 27)))
    }
}
