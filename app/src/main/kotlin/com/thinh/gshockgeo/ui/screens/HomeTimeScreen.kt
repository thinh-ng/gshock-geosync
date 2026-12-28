package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.Note

@Composable
fun HomeTimeScreen(model: WatchModel) {
    val overview by rememberOverview(model)
    val home = overview?.home ?: return
    CityHeader(home, "${home.city}, the nearest city to the phone", showsHours24(model))
    WatchNameField(model, home)
    Note("Home time follows the phone's time zone. To set it on the watch by hand, turn off Auto sync.")
}
