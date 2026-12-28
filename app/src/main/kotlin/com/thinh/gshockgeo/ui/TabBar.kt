package com.thinh.gshockgeo.ui

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.components.Icon
import com.thinh.gshockgeo.ui.components.Text

private enum class Tab(val page: Page, val label: String, val icon: String) {
    WATCH(Page.HOME, "Watch", "M18 12a6 6 0 1 1-12 0a6 6 0 1 1 12 0M12 9v3l2 1M9 6l1-4h4l1 4M9 18l1 4h4l1-4"),
    TIDE(Page.TIDE, "Tide", "M2 9c3 0 3-3 5-3s3 3 5 3 3-3 5-3 2 3 5 3M2 17c3 0 3-3 5-3s3 3 5 3 3-3 5-3 2 3 5 3"),
    ACTIVITY(Page.ACTIVITY, "Activity", "M5 20v-6M12 20V5M19 20V10"),
    SETTINGS(
        Page.SETTINGS,
        "Settings",
        "M4 7h9M19 7h1M4 17h1M11 17h9M19 7a3 3 0 1 1-6 0a3 3 0 1 1 6 0M11 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0",
    ),
}

@Composable
fun TabBar(page: Page, onOpen: (Page) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Look.well)
            .navigationBarsPadding(),
    ) {
        for (tab in Tab.entries) {
            val chosen = page == tab.page || page.parent == tab.page
            TabButton(tab, chosen, Modifier.weight(1f)) { onOpen(tab.page) }
        }
    }
}

@Composable
private fun TabButton(tab: Tab, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (chosen) Look.accent else Look.soft
    val weight = if (chosen) FontWeight.SemiBold else FontWeight.Normal
    Column(
        modifier
            .heightIn(min = 64.dp)
            .selectable(chosen, role = Role.Tab, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon, color)
        Text(tab.label, style = Look.tab.copy(color = color, fontWeight = weight))
    }
}
