package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.CityName
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.NamedCity
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.clockText
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.SectionTitle
import com.thinh.gshockgeo.ui.components.Text
import com.thinh.gshockgeo.ui.components.TextField
import com.thinh.gshockgeo.ui.minutesIn

@Composable
fun CityHeader(city: NamedCity, detail: String, hours24: Boolean) {
    val time = clockText(currentTime().minutesIn(city.zone), hours24)
    Column(Modifier.padding(top = 14.dp)) {
        Text(time, style = Look.bigNumber)
        Text(detail, style = Look.small)
    }
}

/** Lets the user give the city another name on the watch, when there is a city to name. */
@Composable
fun WatchNameField(model: WatchModel, city: NamedCity) {
    if (city.key.isEmpty()) return
    val label = "Name on the watch"
    SectionTitle(label)
    TextField(city.watchName, label, Modifier.fillMaxWidth()) { model.setWatchName(city.key, it) }
    Note("Up to ${CityName.MAX_LENGTH} characters, without accents. Clear it to go back to ${city.plainName}.")
}
