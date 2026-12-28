package com.thinh.gshockgeo.ui

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.Pairing

enum class Page(val title: String, val parent: Page? = null) {
    HOME("GBX-100"),
    TIDE("Tide"),
    ACTIVITY("Activity"),
    SETTINGS("Settings"),
    PLACE("Choose a place", TIDE),
    HOME_TIME("Home time", SETTINGS),
    WORLD("World time", SETTINGS),
    ALARMS("Alarms", SETTINGS),
    SOUND("Sound and vibration", SETTINGS),
    DISPLAY("Display and light", SETTINGS),
    PROFILE("Profile", SETTINGS),
    GOALS("Goals", SETTINGS),
    PAIRING("Pairing", SETTINGS),
    TABLES("Casio's tables", SETTINGS),
    LOG("Phone check and log", SETTINGS),
}

/** The page on screen and where Back goes. */
class Navigation(page: MutableState<Page>, cameFrom: MutableState<Page>) {
    var page by page
        private set

    // A page can be reached from the watch tab as well as from its parent.
    private var cameFrom by cameFrom

    /** The place on the tide page; null is where the watch is. */
    var tidePlace by mutableStateOf<City?>(null)
        private set

    fun open(to: Page) {
        cameFrom = page
        page = to
    }

    fun openTab(to: Page) {
        page = to
    }

    fun showTide(place: City?) {
        tidePlace = place
        page = Page.TIDE
    }

    fun back() {
        page = if (page.parent == null) Page.HOME else cameFrom
    }
}

@Composable
fun rememberNavigation(): Navigation {
    val page = rememberSaveable { mutableStateOf(Page.HOME) }
    val cameFrom = rememberSaveable { mutableStateOf(Page.HOME) }
    return remember { Navigation(page, cameFrom) }
}
