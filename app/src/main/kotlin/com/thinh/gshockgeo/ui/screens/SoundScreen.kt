package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.Button
import com.thinh.gshockgeo.ui.components.ItemList

@Composable
fun SoundScreen(model: WatchModel) {
    ItemList {
        SettingSwitch(model, "Button sound", WatchSettings.buttonSound)
        SettingSwitch(model, "Button vibration", WatchSettings.buttonVibration)
    }
}
