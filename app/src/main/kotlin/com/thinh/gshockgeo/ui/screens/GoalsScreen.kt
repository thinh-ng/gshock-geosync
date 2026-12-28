package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.ItemList

@Composable
fun GoalsScreen(model: WatchModel) {
    ItemList {
        SettingNumber(model, "Steps a day", WatchSettings.dailySteps, 1_000..50_000)
        // The watch counts in 100 m.
        SettingNumber(model, "Distance a month, km", WatchSettings.monthlyDistance, 1..999, unit = 10)
        SettingNumber(model, "Active minutes a month", WatchSettings.monthlyMinutes, 1..10_000)
    }
}
