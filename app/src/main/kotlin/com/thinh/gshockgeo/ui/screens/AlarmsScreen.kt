package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.clockText
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.PickItem
import com.thinh.gshockgeo.ui.components.SectionTitle
import com.thinh.gshockgeo.ui.components.pickTime

@Composable
fun AlarmsScreen(model: WatchModel) {
    WatchSettings.alarms.forEachIndexed { i, alarm ->
        SectionTitle("Alarm ${i + 1}")
        AlarmItems(model, alarm)
    }
}

@Composable
private fun AlarmItems(model: WatchModel, alarm: WatchSettings.Alarm) {
    val context = LocalContext.current
    val hours24 = showsHours24(model)
    val time = settingValue(model, alarm.time)
    val isOn = settingValue(model, alarm.on) == 1
    ItemList {
        PickItem("Time", time?.let { clockText(it, hours24) }) {
            pickTime(context, time ?: 0) { model.change(alarm.time, it) }
        }
        SettingSwitch(model, "On", alarm.on)
        if (isOn) SettingSwitch(model, "Snooze", alarm.snooze, "Every 5 minutes, up to 7 times")
    }
}
