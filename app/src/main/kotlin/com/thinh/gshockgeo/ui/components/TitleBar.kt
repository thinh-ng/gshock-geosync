package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look

private const val BACK_ARROW = "M15 5l-7 7 7 7"

/** Null [onBack] leaves the arrow out. */
@Composable
fun TitleBar(title: String, onBack: (() -> Unit)?) {
    Row(
        Modifier
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Lines the arrow up with the text below: its touch area is wider than its drawing.
        if (onBack != null) IconButton(BACK_ARROW, "Back", Modifier.offset(x = (-12).dp), onBack)
        Text(title, Modifier.semantics { heading() }, Look.title)
    }
}
