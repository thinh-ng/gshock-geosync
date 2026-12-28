package com.thinh.gshockgeo

import java.time.Duration
import java.time.Instant

/** Where the moon is in its month, from the mean lunar month; within about half a day of the true phase. */
object Moon {
    private const val MONTH_DAYS = 29.530588
    private val NEW_MOON: Instant = Instant.parse("2000-01-06T18:14:00Z")

    /** 0 is new moon, 0.5 is full moon. */
    fun phase(at: Instant): Double = (Duration.between(NEW_MOON, at).toMinutes() / 1440.0 / MONTH_DAYS).mod(1.0)
}
