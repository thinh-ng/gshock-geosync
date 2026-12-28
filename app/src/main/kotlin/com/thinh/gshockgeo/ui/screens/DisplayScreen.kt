package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.ItemList

@Composable
fun DisplayScreen(model: WatchModel) {
    ItemList {
        SettingSwitch(model, "Auto light", WatchSettings.autoLight, "Lights up when you turn your wrist")
        SettingSwitch(model, "24-hour time", WatchSettings.hours24)
    }
}
