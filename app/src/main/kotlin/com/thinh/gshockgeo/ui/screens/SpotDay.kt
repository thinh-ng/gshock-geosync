package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.Moon
import com.thinh.gshockgeo.ui.Spot
import com.thinh.gshockgeo.ui.TideDay
import com.thinh.gshockgeo.ui.clockText
import com.thinh.gshockgeo.ui.components.LcdFact
import com.thinh.gshockgeo.ui.components.TideGraph
import java.time.Instant
import java.time.LocalDate

/** Tide, sun and moon of one day, for inside an LCD panel. */
@Composable
fun SpotDay(spot: Spot, date: LocalDate, now: Instant, hours24: Boolean, graphHeight: Dp) {
    val day by rememberLoaded(spot, date) { TideDay.of(spot.curve, date, spot.zone) }
    val graphSize = Modifier.fillMaxWidth().height(graphHeight)
    // The box keeps the space while the graph is being calculated.
    Box(graphSize) {
        day?.let { TideGraph(it, now, hours24, graphSize) }
    }
    SunAndMoon(spot, date, hours24)
}

@Composable
private fun SunAndMoon(spot: Spot, date: LocalDate, hours24: Boolean) {
    val sun = remember(spot, date) { spot.sun(date) }
    val sunrise = sun?.let { clockText(it.rise, hours24) }
    val sunset = sun?.let { clockText(it.set, hours24) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        LcdFact("Sunrise", sunrise ?: "None", Modifier.weight(1f))
        LcdFact("Sunset", sunset ?: "None", Modifier.weight(1f))
        LcdFact("Moon age", "%.1f".format(spot.moonAge(date)), Modifier.weight(1f))
    }
}
