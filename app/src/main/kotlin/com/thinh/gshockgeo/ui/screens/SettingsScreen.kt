package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.thinh.gshockgeo.AppSettings
import com.thinh.gshockgeo.ui.Page
import com.thinh.gshockgeo.ui.Reach
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.LinkItem
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.PickItem
import com.thinh.gshockgeo.ui.components.SectionTitle
import com.thinh.gshockgeo.ui.components.SwitchItem
import com.thinh.gshockgeo.ui.components.pickOne

private val INTERVALS = AppSettings.INTERVALS.map { it to "$it min" }
private val WATCH_PAGES = listOf(Page.ALARMS, Page.SOUND, Page.DISPLAY, Page.PROFILE, Page.GOALS)

@Composable
fun SettingsScreen(model: WatchModel, open: (Page) -> Unit) {
    val overview by rememberOverview(model)
    val worldDetail = if (overview?.worldIsAutomatic == true) "Automatic" else ""
    val pairedWatch = when (model.reach) {
        Reach.BLUETOOTH_OFF -> "Bluetooth is off"
        Reach.NOT_PAIRED -> "Not paired"
        else -> "GBX-100"
    }

    AutoSync(model)
    SectionTitle("Time and place")
    ItemList {
        LinkItem("Home time", "Follows the phone", overview?.home?.watchName.orEmpty()) { open(Page.HOME_TIME) }
        LinkItem("World time", worldDetail, overview?.world?.watchName.orEmpty()) { open(Page.WORLD) }
    }
    SectionTitle("Watch")
    ItemList {
        for (page in WATCH_PAGES) LinkItem(page.title) { open(page) }
    }
    SectionTitle("App")
    ItemList {
        LinkItem(Page.PAIRING.title, value = pairedWatch) { open(Page.PAIRING) }
        LinkItem(Page.TABLES.title) { open(Page.TABLES) }
        LinkItem(Page.LOG.title) { open(Page.LOG) }
    }
}

@Composable
private fun AutoSync(model: WatchModel) {
    val context = LocalContext.current
    val on = remember(model.revision) { AppSettings.autoSync(context) }
    val interval = remember(model.revision) { AppSettings.intervalMinutes(context) }
    ItemList {
        SwitchItem("Auto sync", on, "Keeps time, world time, sun location and tide right", model::setAutoSync)
        if (on) {
            PickItem("Check every", "$interval min", "Connects, corrects, disconnects") {
                pickOne(context, "Check every", INTERVALS, interval, model::setInterval)
            }
        }
    }
    if (!on) {
        Note(
            "No background checks and no Bluetooth connection. " +
                "Changing a setting below still connects once to send it.",
        )
    }
}
