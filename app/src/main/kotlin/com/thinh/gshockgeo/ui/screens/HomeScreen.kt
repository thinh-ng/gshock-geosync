package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.Overview
import com.thinh.gshockgeo.ui.Page
import com.thinh.gshockgeo.ui.SHORT_DAY
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.clockText
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.Lcd
import com.thinh.gshockgeo.ui.components.LcdLine
import com.thinh.gshockgeo.ui.components.LinkItem
import com.thinh.gshockgeo.ui.components.SectionTitle
import com.thinh.gshockgeo.ui.components.Text
import com.thinh.gshockgeo.ui.components.UNREAD
import com.thinh.gshockgeo.ui.minutesIn
import java.time.Instant
import java.time.ZonedDateTime

@Composable
fun HomeScreen(model: WatchModel, open: (Page) -> Unit) {
    val now = currentTime()
    val overview by rememberOverview(model)
    val hours24 = showsHours24(model)

    overview?.let { WatchFace(it, now, hours24) }
    SyncStatus(model, now, open)
    SectionTitle("On the watch")
    ItemList {
        LinkItem("Alarms", value = alarmsText(model, hours24)) { open(Page.ALARMS) }
        LinkItem("World time", value = overview?.world?.watchName.orEmpty()) { open(Page.WORLD) }
    }
}

@Composable
private fun alarmsText(model: WatchModel, hours24: Boolean): String {
    val switches = WatchSettings.alarms.map { settingValue(model, it.on) }
    val times = WatchSettings.alarms.map { settingValue(model, it.time) }
    if (switches.any { it == null }) return UNREAD
    val timesOn = times.filterIndexed { i, _ -> switches[i] == 1 }.filterNotNull().sorted()
    if (timesOn.isEmpty()) return "All off"
    return timesOn.joinToString { clockText(it, hours24) }
}

@Composable
private fun WatchFace(overview: Overview, now: Instant, hours24: Boolean) {
    val home = now.atZone(overview.home.zone)
    val worldTime = clockText(now.minutesIn(overview.world.zone), hours24)
    Lcd {
        LcdLine(overview.home.watchName, SHORT_DAY.format(home))
        LargeClock(home, hours24)
        LcdLine(overview.world.watchName, worldTime)
        overview.spot?.let { SpotDay(it, home.toLocalDate(), now, hours24, graphHeight = 120.dp) }
    }
}

@Composable
private fun LargeClock(time: ZonedDateTime, hours24: Boolean) {
    val text = clockText(time.hour * 60 + time.minute, hours24)
    val digits = text.substringBefore(' ')
    val half = text.substringAfter(' ', missingDelimiterValue = "")
    Row(
        Modifier.padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(digits, Modifier.alignByBaseline(), Look.clock)
        Text("%02d".format(time.second), Modifier.alignByBaseline(), Look.seconds)
        if (half.isNotEmpty()) Text(half, Modifier.alignByBaseline(), Look.lcdText)
    }
}
