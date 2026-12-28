package com.thinh.gshockgeo.ui

import androidx.compose.foundation.layout.height
import com.thinh.gshockgeo.TideCurve
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val STEPS = 96

/** One day of tide at one place. [heights] run evenly from midnight to midnight; empty means a flat tide. */
class TideDay(
    val start: Instant,
    val end: Instant,
    val zone: ZoneId,
    val heights: List<Double>,
    val extremes: List<TideCurve.Extreme>,
) {
    fun minutes(at: Instant): Int = at.minutesIn(zone)

    /** How far into the day [now] is, from 0 to 1, or null on another day. */
    fun progress(now: Instant): Float? {
        if (now < start || now >= end) return null
        return Duration.between(start, now).toMillis().toFloat() / Duration.between(start, end).toMillis()
    }

    companion object {
        /** Calculates the whole day; call it off the main thread. */
        fun of(curve: TideCurve?, date: LocalDate, zone: ZoneId): TideDay {
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant()
            if (curve == null) return TideDay(start, end, zone, emptyList(), emptyList())
            val step = Duration.between(start, end).dividedBy(STEPS.toLong())
            val heights = (0..STEPS).map { curve.height(start.plus(step.multipliedBy(it.toLong()))) }
            return TideDay(start, end, zone, heights, curve.extremes(start, end))
        }
    }
}
