package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.ItemList

@Composable
fun GoalsScreen(model: WatchModel) {
    ItemList {
        SettingNumber(model, "Daily steps", WatchSettings.dailySteps, 1_000..50_000)
        // The watch counts in 100 m.
        SettingNumber(model, "Monthly distance (km)", WatchSettings.monthlyDistance, 1..999, unit = 10)
        SettingNumber(model, "Monthly active minutes", WatchSettings.monthlyMinutes, 1..10_000)
    }
}
