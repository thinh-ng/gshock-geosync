package com.thinh.gshockgeo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.City
import kotlinx.coroutines.delay

enum class Page(val title: String, val parent: Page? = null) {
    HOME("GBX-100"), TIDE("Tide"), ACTIVITY("Activity"), SETTINGS("Settings"),
    PLACE("Choose a place", TIDE),
    HOME_TIME("Home time", SETTINGS), WORLD("World time", SETTINGS), ALARMS("Alarms", SETTINGS), SOUND("Sound and vibration", SETTINGS),
    DISPLAY("Display and light", SETTINGS), PROFILE("Profile", SETTINGS), GOALS("Goals", SETTINGS),
    PAIRING("Pairing", SETTINGS), TABLES("Casio's tables", SETTINGS), LOG("Phone check and log", SETTINGS),
}

/** Icons are 24 by 24 line drawings. */
private enum class Tab(val page: Page, val label: String, val icon: String) {
    WATCH(Page.HOME, "Watch", "M18 12a6 6 0 1 1-12 0a6 6 0 1 1 12 0M12 9v3l2 1M9 6l1-4h4l1 4M9 18l1 4h4l1-4"),
    TIDE(Page.TIDE, "Tide", "M2 9c3 0 3-3 5-3s3 3 5 3 3-3 5-3 2 3 5 3M2 17c3 0 3-3 5-3s3 3 5 3 3-3 5-3 2 3 5 3"),
    ACTIVITY(Page.ACTIVITY, "Activity", "M5 20v-6M12 20V5M19 20V10"),
    SETTINGS(Page.SETTINGS, "Settings", "M4 7h9M19 7h1M4 17h1M11 17h9M19 7a3 3 0 1 1-6 0a3 3 0 1 1 6 0M11 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0"),
}

private const val BACK_ICON = "M15 5l-7 7 7 7"

@Composable
fun AppFrame(model: WatchModel, openBluetooth: () -> Unit, shareLog: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    // Where Back goes: a page can be reached from the watch tab as well as from its parent.
    var cameFrom by rememberSaveable { mutableStateOf(Page.HOME) }
    var tidePlace by remember { mutableStateOf<City?>(null) }
    fun open(to: Page) {
        cameFrom = page
        page = to
    }
    fun back() {
        page = if (page.parent == null) Page.HOME else cameFrom
    }
    BackHandler(page != Page.HOME) { back() }

    Column(Modifier.fillMaxSize().background(Look.case).statusBarsPadding()) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            if (page.parent != null) Box(
                Modifier.offset(x = (-12).dp).size(48.dp).clickable(role = Role.Button, onClick = ::back).semantics { contentDescription = "Back" }, Alignment.Center,
            ) { Icon(BACK_ICON, Look.text) }
            Words(page.title, Look.title, Modifier.semantics { heading() })
        }
        Box(Modifier.weight(1f).imePadding()) {
            key(page) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                    when (page) {
                        Page.HOME -> HomeScreen(model, ::open)
                        Page.TIDE -> TideScreen(model, tidePlace, ::open)
                        Page.PLACE -> PlaceScreen { tidePlace = it; page = Page.TIDE }
                        Page.ACTIVITY -> ActivityScreen(model)
                        Page.SETTINGS -> SettingsScreen(model, ::open)
                        Page.HOME_TIME -> HomeTimeScreen(model)
                        Page.WORLD -> WorldScreen(model)
                        Page.ALARMS -> AlarmsScreen(model)
                        Page.SOUND -> SoundScreen(model)
                        Page.DISPLAY -> DisplayScreen(model)
                        Page.PROFILE -> ProfileScreen(model)
                        Page.GOALS -> GoalsScreen(model)
                        Page.PAIRING -> PairingScreen(model, openBluetooth)
                        Page.TABLES -> TablesScreen(model)
                        Page.LOG -> LogScreen(shareLog)
                    }
                }
            }
            Toast(model.message, Modifier.align(Alignment.BottomCenter))
        }
        Row(Modifier.fillMaxWidth().background(Look.well).navigationBarsPadding()) {
            for (tab in Tab.entries) {
                val chosen = page == tab.page || page.parent == tab.page
                val color = if (chosen) Look.accent else Look.soft
                Column(
                    Modifier.weight(1f).heightIn(min = 64.dp).selectable(chosen, role = Role.Tab) { page = tab.page },
                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Icon(tab.icon, color)
                    Words(tab.label, Look.tab.copy(color = color, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal))
                }
            }
        }
    }
}

@Composable
private fun Icon(data: String, color: Color) {
    val path = remember(data) { PathParser().parsePathString(data).toPath() }
    Canvas(Modifier.size(24.dp)) {
        scale(size.width / 24, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path, color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun Toast(message: Message?, modifier: Modifier) {
    var shown by remember { mutableStateOf<Message?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(message) {
        if (message == null || message === shown) return@LaunchedEffect
        shown = message
        visible = true
        delay(3_000)
        visible = false
    }
    AnimatedVisibility(visible, modifier, fadeIn(), fadeOut()) {
        Box(
            Modifier.fillMaxWidth().padding(16.dp).background(Look.text, RoundedCornerShape(4.dp)).padding(16.dp, 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) { Words(shown?.text.orEmpty(), Look.body.copy(color = Look.well)) }
    }
}
