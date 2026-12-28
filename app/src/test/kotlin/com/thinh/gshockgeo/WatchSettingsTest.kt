package com.thinh.gshockgeo

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchSettingsTest {
    private fun bytes(hex: String) = hex.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    private fun samples() = mapOf(
        WatchSettings.BASIC to bytes("13 85 22 33 44 55 66 77 88 99 01 aa"),
        WatchSettings.ALARM_1 to bytes("15 80 40 06 1e"),
        WatchSettings.ALARMS_2_TO_4 to bytes("16 50 40 07 0f 00 40 0c 00 40 40 15 1e"),
        WatchSettings.GOALS to bytes("43 40 1f 11 22 33 58 02 44 58 02 55"),
        WatchSettings.PROFILE to bytes("45 f0 8f fe 9a ff 6f e6 fa ea"),
    )

    @Test fun `alarms are read as the watch stores them`() {
        val (first, second, third, fourth) = WatchSettings.alarms
        val frames = samples()
        assertEquals(0, first.on.of(frames.getValue(0x15)))
        assertEquals(6 * 60 + 30, first.time.of(frames.getValue(0x15)))
        assertEquals(
            listOf(1, 1, 7 * 60 + 15),
            listOf(second.on, second.snooze, second.time).map { it.of(frames.getValue(0x16)) },
        )
        assertEquals(
            listOf(0, 0, 12 * 60),
            listOf(third.on, third.snooze, third.time).map { it.of(frames.getValue(0x16)) },
        )
        assertEquals(
            listOf(1, 0, 21 * 60 + 30),
            listOf(fourth.on, fourth.snooze, fourth.time).map { it.of(frames.getValue(0x16)) },
        )
    }

    @Test fun `turning an alarm off also turns its snooze off and keeps unknown bits`() {
        val alarm = WatchSettings.alarms[0]
        val on = alarm.snooze.applied(alarm.on.applied(bytes("15 80 40 06 1e"), 1), 1)
        assertArrayEquals(bytes("15 d0 40 06 1e"), on)
        assertArrayEquals(bytes("15 80 40 06 1e"), alarm.on.applied(on, 0))
    }

    @Test fun `profile digits are inverted`() {
        val profile = samples().getValue(WatchSettings.PROFILE)
        assertEquals(170, WatchSettings.heightCm.of(profile))
        assertEquals(65, WatchSettings.weightKg.of(profile))
        assertEquals(19900515, WatchSettings.birthDate.of(profile))
    }

    @Test fun `every setting reads back what was written and touches no other setting`() {
        val values =
            mapOf(
                "height" to 183,
                "weight" to 102,
                "birth" to 20011231,
                "daily_steps" to 12_345,
                "monthly_distance" to 990,
                "monthly_minutes" to 1_234,
            )
        for (setting in WatchSettings.all) {
            val before = samples().getValue(setting.record)
            val new = values[setting.key] ?: if (setting.key.endsWith("time")) 5 * 60 + 45 else 1 - setting.of(before)!!
            val after = setting.applied(before, new)
            assertEquals(setting.key, new, setting.of(after))
            assertEquals(before.size, after.size)
            for (other in WatchSettings.all) {
                val linked = other.key == setting.key.replace(".on", ".snooze")
                if (other.record == setting.record && other !== setting &&
                    !linked
                ) {
                    assertEquals("${setting.key} changed ${other.key}", other.of(before), other.of(after))
                }
            }
        }
    }

    @Test fun `a record of another kind or a short one has no value`() {
        assertNull(WatchSettings.hours24.of(bytes("13 01")))
        assertNull(WatchSettings.hours24.of(samples().getValue(WatchSettings.PROFILE)))
    }

    @Test fun `a queued snooze does not come back when the alarm is turned off`() {
        val alarm = WatchSettings.alarms[0]
        val queued = mapOf(alarm.snooze to 1, alarm.on to 0)
        val sent = WatchSettings.all.filter { it in queued }
            .fold(bytes("15 40 40 06 1e")) { frame, setting -> setting.applied(frame, queued.getValue(setting)) }
        assertEquals(0, alarm.on.of(sent))
        assertEquals(0, alarm.snooze.of(sent))
    }
}
