package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Reach
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.Button
import com.thinh.gshockgeo.ui.components.ButtonRow
import com.thinh.gshockgeo.ui.components.ButtonTone
import com.thinh.gshockgeo.ui.components.Item
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.Text

private val STEPS = listOf(
    "Keep the watch within a metre of the phone.",
    "On the watch, hold (A) for 2 seconds.",
    "Choose PAIRING, then CONNECT.",
)

@Composable
fun PairingScreen(model: WatchModel, openBluetooth: () -> Unit) {
    when {
        model.pairing -> LookingForWatch(model)
        model.reach == Reach.BLUETOOTH_OFF -> BluetoothOff(model)
        model.reach == Reach.NOT_PAIRED -> PairingSteps(model)
        else -> PairedWatch(model, openBluetooth)
    }
}

@Composable
private fun LookingForWatch(model: WatchModel) {
    Note("Looking for a watch that shows CONNECT…")
    ButtonRow {
        Button("Stop looking") { model.stopPairing() }
    }
}

@Composable
private fun BluetoothOff(model: WatchModel) {
    Note("Bluetooth is off. Turn it on to reach the watch.")
    ButtonRow {
        Button("Try again") { model.connect() }
    }
}

@Composable
private fun PairingSteps(model: WatchModel) {
    STEPS.forEachIndexed { i, step ->
        Text("${i + 1}. $step", Modifier.padding(vertical = 6.dp))
    }
    ButtonRow {
        Button("Find watch", ButtonTone.MAIN) { model.pair() }
    }
}

@Composable
private fun PairedWatch(model: WatchModel, openBluetooth: () -> Unit) {
    var asking by remember { mutableStateOf(false) }

    fun unpair() {
        asking = false
        if (model.unpair()) {
            model.say("Watch unpaired")
        } else {
            model.say("Unpair the watch in the phone's Bluetooth settings")
            openBluetooth()
        }
    }

    ItemList {
        Item("CASIO GBX-100", detail = "Paired with this phone")
    }
    if (asking) {
        Note("The app stops syncing until you pair again, and so does G-SHOCK MOVE. The settings on the watch stay.")
        ButtonRow {
            Button("Unpair watch", ButtonTone.DANGER) { unpair() }
            Button("Keep it") { asking = false }
        }
    } else {
        ButtonRow {
            Button("Unpair watch") { asking = true }
        }
    }
}
