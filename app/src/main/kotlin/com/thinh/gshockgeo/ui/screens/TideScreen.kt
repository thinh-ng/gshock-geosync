package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.ui.FULL_DATE
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.Page
import com.thinh.gshockgeo.ui.SHORT_DAY
import com.thinh.gshockgeo.ui.Spot
import com.thinh.gshockgeo.ui.TideDay
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.clockText
import com.thinh.gshockgeo.ui.components.Button
import com.thinh.gshockgeo.ui.components.Item
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.Lcd
import com.thinh.gshockgeo.ui.components.LinkItem
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.PickItem
import com.thinh.gshockgeo.ui.components.SectionTitle
import com.thinh.gshockgeo.ui.components.Text
import com.thinh.gshockgeo.ui.components.TideGraph
import com.thinh.gshockgeo.ui.components.pickDate
import com.thinh.gshockgeo.ui.minutesIn
import java.time.Instant
import java.time.LocalDate

/** Null [place] is where the watch is. */
@Composable
fun TideScreen(model: WatchModel, place: City?, open: (Page) -> Unit) {
    val context = LocalContext.current
    val now = currentTime()
    val hours24 = showsHours24(model)
    val loaded by rememberLoaded(place, model.revision) {
        if (place == null) Spot.ofWatch(context) else Spot.of(context, place)
    }
    val watchPlace by rememberLoaded(model.revision) { Spot.ofWatch(context)?.name }
    var daysAhead by rememberSaveable { mutableLongStateOf(0L) }

    val spot = loaded
    ItemList {
        LinkItem(
            title = spot?.name ?: "Choose a place",
            detail = placeText(located = spot != null, chosen = place != null, watchPlace),
        ) { open(Page.PLACE) }
    }
    if (spot == null) return

    val today = now.atZone(spot.zone).toLocalDate()
    val date = today.plusDays(daysAhead)
    DayPicker(date, daysAhead) { daysAhead = it.toEpochDay() - today.toEpochDay() }
    Lcd(Modifier.padding(top = 12.dp)) {
        DayGraph(spot, date, now, hours24)
        SunAndMoon(spot, date, hours24)
    }
    HighAndLow(spot, date, hours24)
    if (daysAhead != 0L) Button("Back to today") { daysAhead = 0 }
}

private fun placeText(located: Boolean, chosen: Boolean, watchPlace: String?): String = when {
    !located -> "The phone has not been located yet"
    !chosen -> "Where the watch is now"
    watchPlace == null -> "Shown on the phone only"
    else -> "Shown on the phone only, the watch stays on $watchPlace"
}

@Composable
private fun DayGraph(spot: Spot, date: LocalDate, now: Instant, hours24: Boolean) {
    val day by rememberLoaded(spot, date) { TideDay.of(spot.curve, date, spot.zone) }
    val graphSize = Modifier.fillMaxWidth().height(170.dp)
    // The box keeps the space while the graph is being calculated.
    Box(graphSize) {
        day?.let { TideGraph(it, now, hours24, graphSize) }
    }
}

@Composable
private fun DayPicker(date: LocalDate, daysAhead: Long, onPick: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val name = when (daysAhead) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        else -> SHORT_DAY.format(date)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button("Earlier") { onPick(date.minusDays(1)) }
        Text(name, style = Look.strong)
        Button("Later") { onPick(date.plusDays(1)) }
    }
    PickItem("Go to date", FULL_DATE.format(date)) { pickDate(context, date, onPick) }
}

@Composable
private fun HighAndLow(spot: Spot, date: LocalDate, hours24: Boolean) {
    SectionTitle("High and low")
    if (spot.tablesMissing) {
        return Note("Casio's tide stations are not on this phone. Import them in Settings, Casio's tables.")
    }
    if (spot.port == null) {
        return Note("No usable tide station within 100 km, so the tide is flat here.")
    }
    val loaded by rememberLoaded(spot, date) { TideDay.of(spot.curve, date, spot.zone) }
    val day = loaded
    ItemList {
        for (extreme in day?.extremes.orEmpty()) {
            val time = clockText(extreme.at.minutesIn(spot.zone), hours24)
            Item(if (extreme.high) "High tide" else "Low tide") { Text(time, style = Look.number) }
        }
    }
    Note(
        "From station ${spot.port.name}. This is the phone's own calculation. Do not rely on it for safety.",
    )
}
