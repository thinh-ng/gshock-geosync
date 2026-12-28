package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Spot
import com.thinh.gshockgeo.ui.clockText
import com.thinh.gshockgeo.ui.components.LcdFact
import com.thinh.gshockgeo.ui.components.MoonPicture
import java.time.LocalDate

/** Sun and moon of one day, for inside an LCD panel. */
@Composable
fun SunAndMoon(spot: Spot, date: LocalDate, hours24: Boolean) {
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
        LcdFact("Moon", Modifier.weight(1f)) { MoonPicture(spot.moonPhase(date), spot.moonFlipped) }
    }
}
