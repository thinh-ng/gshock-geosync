package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.Cities
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.ui.components.ButtonItem
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.SearchField
import com.thinh.gshockgeo.ui.regionText

/** The search field and about three results. */
private val FIRST_RESULTS = 280.dp

@Composable
fun CitySearch(label: String, onPick: (City) -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val found by rememberLoaded(query) {
        if (query.isBlank()) null else Cities.search(Cities.all(context), query)
    }

    val view = remember { BringIntoViewRequester() }
    val firstResults = with(LocalDensity.current) { Size(1f, FIRST_RESULTS.toPx()).toRect() }
    // The keyboard would cover them.
    LaunchedEffect(found) {
        if (found != null) view.bringIntoView(firstResults)
    }

    Column(Modifier.bringIntoViewRequester(view)) {
        SearchField(query, label) { query = it }
        val cities = found
        when {
            cities == null -> Note("Covers every place with 15,000 or more people.")
            cities.isEmpty() -> Note("No match. Try a larger place nearby.")
            else -> CityList(cities, onPick)
        }
    }
}

@Composable
private fun CityList(cities: List<City>, onPick: (City) -> Unit) {
    ItemList(Modifier.padding(top = 8.dp)) {
        for (city in cities) {
            ButtonItem(city.name, regionText(city), onClick = { onPick(city) })
        }
    }
}
