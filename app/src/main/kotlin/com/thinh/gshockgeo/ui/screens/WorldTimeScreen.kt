package com.thinh.gshockgeo.ui.screens

import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.ButtonItem
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.SectionTitle
import com.thinh.gshockgeo.ui.components.Text

@Composable
fun WorldTimeScreen(model: WatchModel) {
    val loaded by rememberOverview(model)
    val overview = loaded ?: return
    val world = overview.world
    val how = if (overview.worldIsAutomatic) ", chosen automatically" else ""

    CityHeader(world, world.city + how, showsHours24(model))
    WatchNameField(model, world)
    SectionTitle("Change city")
    ItemList {
        ButtonItem(
            title = "Automatic",
            detail = "Vietnam when abroad, UTC when in Vietnam's time zone",
            onClick = { model.setWorldCity(null) },
        ) {
            if (overview.worldIsAutomatic) Text("✓", style = Look.strong.copy(color = Look.accent))
        }
    }
    Spacer(Modifier.height(16.dp))
    if (overview.zonesMissing) {
        Note(
            "Other cities need Casio's time zones, which are not on this phone. Import them in Settings, Casio's tables.",
        )
    } else {
        CitySearch("Search any city", model::setWorldCity)
    }
}
