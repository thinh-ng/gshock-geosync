package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.AppSettings
import com.thinh.gshockgeo.SettingsStore
import com.thinh.gshockgeo.WatchSync
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.Page
import com.thinh.gshockgeo.ui.Reach
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.agoText
import com.thinh.gshockgeo.ui.components.Button
import com.thinh.gshockgeo.ui.components.ButtonTone
import com.thinh.gshockgeo.ui.components.Text
import java.time.Instant

/** How the last check went, with the button that fits the state. */
@Composable
fun SyncStatus(model: WatchModel, now: Instant, open: (Page) -> Unit) {
    val context = LocalContext.current
    val status = remember(now, model.revision) { WatchSync.status(context) }
    val waiting = remember(now, model.revision) { SettingsStore.pendingCount(context) }
    val autoSync = remember(model.revision) { AppSettings.autoSync(context) }
    val interval = remember(model.revision) { AppSettings.intervalMinutes(context) }
    val lastSynced = if (status.syncedAt == 0L) "Never synced" else "Last synced ${agoText(status.syncedAt, now)}"

    val title: String
    val detail: String
    when {
        model.reach == Reach.BLUETOOTH_OFF -> {
            title = "Bluetooth is off"
            detail = if (waiting == 0) "Turn it on to reach the watch" else waitingText(waiting)
        }

        model.reach == Reach.NOT_PAIRED -> {
            title = "No watch paired"
            detail = "Pair your GBX-100 to start"
        }

        model.reach == Reach.AWAY -> {
            title = "Watch not found"
            detail = "Press any button on the watch. ${if (waiting == 0) lastSynced else waitingText(waiting)}"
        }

        model.reach == Reach.CONNECTING -> {
            title = "Looking for the watch"
            detail = lastSynced
        }

        !autoSync -> {
            title = "Auto sync is off"
            detail = "The watch runs on its own"
        }

        status.needsSync -> {
            title = "Not checked yet"
            detail = status.verdict?.replaceFirstChar { it.uppercase() } ?: lastSynced
        }

        else -> {
            title = "Watch is in sync"
            detail = "Checked ${agoText(status.syncedAt, now)}, every $interval min"
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Look.strong)
            Text(detail, style = Look.small)
        }
        StatusButton(model, autoSync, open)
    }
}

private fun waitingText(count: Int): String =
    if (count == 1) "1 change waiting for the watch" else "$count changes waiting for the watch"

@Composable
private fun StatusButton(model: WatchModel, autoSync: Boolean, open: (Page) -> Unit) {
    when (model.reach) {
        Reach.NOT_PAIRED -> Button("Pair", ButtonTone.MAIN) { open(Page.PAIRING) }
        Reach.BLUETOOTH_OFF, Reach.AWAY -> Button("Try again") { model.connect() }
        Reach.CONNECTING -> Unit
        Reach.CONNECTED -> Button(if (autoSync) "Sync now" else "Sync once") { model.syncNow() }
    }
}
