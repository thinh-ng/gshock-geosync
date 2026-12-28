package com.thinh.gshockgeo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.components.TitleBar
import com.thinh.gshockgeo.ui.components.Toast
import com.thinh.gshockgeo.ui.screens.ActivityScreen
import com.thinh.gshockgeo.ui.screens.AlarmsScreen
import com.thinh.gshockgeo.ui.screens.DisplayScreen
import com.thinh.gshockgeo.ui.screens.GoalsScreen
import com.thinh.gshockgeo.ui.screens.HomeScreen
import com.thinh.gshockgeo.ui.screens.HomeTimeScreen
import com.thinh.gshockgeo.ui.screens.LogScreen
import com.thinh.gshockgeo.ui.screens.PairingScreen
import com.thinh.gshockgeo.ui.screens.PlaceScreen
import com.thinh.gshockgeo.ui.screens.ProfileScreen
import com.thinh.gshockgeo.ui.screens.SettingsScreen
import com.thinh.gshockgeo.ui.screens.SoundScreen
import com.thinh.gshockgeo.ui.screens.TablesScreen
import com.thinh.gshockgeo.ui.screens.TideScreen
import com.thinh.gshockgeo.ui.screens.WorldTimeScreen

/** The whole app: title, the page, tabs. */
@Composable
fun AppFrame(model: WatchModel, openBluetooth: () -> Unit, shareLog: () -> Unit) {
    val navigation = rememberNavigation()
    val page = navigation.page
    BackHandler(page != Page.HOME) { navigation.back() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Look.case)
            .statusBarsPadding(),
    ) {
        TitleBar(page.title, onBack = if (page.parent == null) null else navigation::back)
        Box(
            Modifier
                .weight(1f)
                .imePadding(),
        ) {
            // A key per page, so each one opens scrolled to its top.
            key(page) {
                ScrollingColumn { PageContent(navigation, model, openBluetooth, shareLog) }
            }
            Toast(model.message, Modifier.align(Alignment.BottomCenter))
        }
        // The keyboard leaves little room for the page.
        if (!isTyping()) TabBar(page, onOpen = navigation::openTab)
    }
}

@Composable
private fun isTyping(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

@Composable
private fun ScrollingColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        content = content,
    )
}

@Composable
private fun PageContent(navigation: Navigation, model: WatchModel, openBluetooth: () -> Unit, shareLog: () -> Unit) {
    when (navigation.page) {
        Page.HOME -> HomeScreen(model, navigation::open)
        Page.TIDE -> TideScreen(model, navigation.tidePlace, navigation::open)
        Page.PLACE -> PlaceScreen(navigation::showTide)
        Page.ACTIVITY -> ActivityScreen(model)
        Page.SETTINGS -> SettingsScreen(model, navigation::open)
        Page.HOME_TIME -> HomeTimeScreen(model)
        Page.WORLD -> WorldTimeScreen(model)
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
