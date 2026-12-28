package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.LinkItem
import com.thinh.gshockgeo.ui.components.Note

/** Null is where the watch is. */
@Composable
fun PlaceScreen(onPick: (City?) -> Unit) {
    ItemList {
        LinkItem("Where the watch is") { onPick(null) }
    }
    Note("This changes the phone's tide view only.")
    CitySearch("City", onPick)
}
