package com.thinh.gshockgeo.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.thinh.gshockgeo.CasioData
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.Button
import com.thinh.gshockgeo.ui.components.ButtonRow
import com.thinh.gshockgeo.ui.components.ButtonTone
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.ValueItem
import kotlinx.coroutines.launch

private const val ZIP = "application/zip"

@Composable
fun TablesScreen(model: WatchModel) {
    val context = LocalContext.current
    val hasTides = remember(model.revision) { CasioData.hasTides(context) }
    val hasZones = remember(model.revision) { CasioData.hasZones(context) }
    val export = rememberLauncherForActivityResult(CreateDocument(ZIP)) { uri ->
        if (uri != null) model.exportTables(uri)
    }
    val import = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) model.importTables(uri)
    }

    ItemList {
        ValueItem("Tide stations", savedText(hasTides))
        ValueItem("Time zones", savedText(hasZones))
    }
    Note(
        "Copied from G-SHOCK MOVE. Before you change phones, export it to a file and import that file on the new phone.",
    )
    ButtonRow {
        if (hasTides && hasZones) {
            Button("Export file", ButtonTone.MAIN) { export.launch("mycasio-tables.zip") }
        }
        Button("Import file") { import.launch(arrayOf(ZIP)) }
    }
}

private fun savedText(saved: Boolean) = if (saved) "Saved" else "Missing"
