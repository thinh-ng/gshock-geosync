package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.thinh.gshockgeo.Setting
import com.thinh.gshockgeo.SettingsStore
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.NumberItem
import com.thinh.gshockgeo.ui.components.PickItem
import com.thinh.gshockgeo.ui.components.SwitchItem
import com.thinh.gshockgeo.ui.components.pickOne

/** What the watch holds, or the change still waiting for it; null before the watch was first read. */
@Composable
fun settingValue(model: WatchModel, setting: Setting): Int? {
    val context = LocalContext.current
    return remember(model.revision, setting) { SettingsStore.value(context, setting) }
}

@Composable
fun showsHours24(model: WatchModel): Boolean = settingValue(model, WatchSettings.hours24) != 0

@Composable
fun SettingSwitch(model: WatchModel, title: String, setting: Setting, detail: String = "") {
    val value = settingValue(model, setting)
    SwitchItem(title, on = value?.let { it == 1 }, detail) { on ->
        model.change(setting, if (on) 1 else 0)
    }
}

/** [unit] is how many of the watch's own units one shown unit holds. */
@Composable
fun SettingNumber(model: WatchModel, title: String, setting: Setting, range: IntRange, unit: Int = 1) {
    val value = settingValue(model, setting)
    NumberItem(title, value?.let { it / unit }, range, onRefuse = model::say) { number ->
        model.change(setting, number * unit)
    }
}

@Composable
fun SettingChoice(model: WatchModel, title: String, setting: Setting, zero: String, one: String) {
    val context = LocalContext.current
    val options = listOf(0 to zero, 1 to one)
    val value = settingValue(model, setting)
    PickItem(title, value?.let { if (it == 1) one else zero }) {
        pickOne(context, title, options, chosen = value ?: 0) { model.change(setting, it) }
    }
}
