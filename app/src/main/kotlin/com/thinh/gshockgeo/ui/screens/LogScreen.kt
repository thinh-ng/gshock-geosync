package com.thinh.gshockgeo.ui.screens

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.AppSettings
import com.thinh.gshockgeo.CheckAlarm
import com.thinh.gshockgeo.FileLog
import com.thinh.gshockgeo.PhoneState
import com.thinh.gshockgeo.WatchSync
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.agoText
import com.thinh.gshockgeo.ui.clockText
import com.thinh.gshockgeo.ui.components.Button
import com.thinh.gshockgeo.ui.components.ButtonRow
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.SectionTitle
import com.thinh.gshockgeo.ui.components.Text
import com.thinh.gshockgeo.ui.components.ValueItem
import com.thinh.gshockgeo.ui.minutesIn
import java.time.Instant
import java.time.ZoneId

private const val SHOWN_LINES = 200

@Composable
fun LogScreen(shareLog: () -> Unit) {
    val context = LocalContext.current
    val now = currentTime()
    val status = remember(now) { WatchSync.status(context) }
    val size = FileLog.size()
    val lines by rememberLoaded(size) { FileLog.tail(SHOWN_LINES).joinToString("\n") }

    ItemList {
        ValueItem("Last check", status.verdict?.let { "$it, ${agoText(status.verdictAt, now)}" } ?: "None yet")
        ValueItem("Next look at the phone", nextCheckText(context, now))
        ValueItem("Watch station", status.station ?: "None sent yet")
        ValueItem("Watch location", status.location ?: "None sent yet")
        ValueItem("Phone location", status.here ?: "Never found")
        for ((name, value) in PhoneState.describe(context)) {
            ValueItem(name.replaceFirstChar { it.uppercase() }, value)
        }
    }
    SectionTitle("Log")
    ButtonRow {
        Button("Share log", onClick = shareLog)
    }
    Text(lines.orEmpty(), Modifier.padding(top = 12.dp), Look.log)
}

private fun nextCheckText(context: Context, now: Instant): String {
    if (!AppSettings.autoSync(context)) return "Auto sync is off"
    val next = Instant.ofEpochMilli(CheckAlarm.nextAfter(now.toEpochMilli()))
    return clockText(next.minutesIn(ZoneId.systemDefault()), hours24 = true)
}
