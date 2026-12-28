package com.thinh.gshockgeo

import java.time.Duration
import java.time.Instant

/** Days since new moon, from the mean lunar month; within about half a day of the true age. */
object Moon {
    private const val MONTH_DAYS = 29.530588
    private val NEW_MOON: Instant = Instant.parse("2000-01-06T18:14:00Z")

    fun age(at: Instant): Double = (Duration.between(NEW_MOON, at).toMinutes() / 1440.0).mod(MONTH_DAYS)

    fun phase(age: Double): String = when (age) {
        in 1.5..<6.0 -> "Waxing crescent"
        in 6.0..<9.0 -> "First quarter"
        in 9.0..<13.3 -> "Waxing gibbous"
        in 13.3..<16.3 -> "Full moon"
        in 16.3..<20.5 -> "Waning gibbous"
        in 20.5..<23.7 -> "Last quarter"
        in 23.7..<28.0 -> "Waning crescent"
        else -> "New moon"
    }
}
