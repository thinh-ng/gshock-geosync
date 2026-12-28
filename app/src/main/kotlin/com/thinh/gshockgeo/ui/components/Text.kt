package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look

@Composable
fun Text(text: String, modifier: Modifier = Modifier, style: TextStyle = Look.body, maxLines: Int = Int.MAX_VALUE) {
    BasicText(text, modifier, style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        Modifier
            .padding(top = 24.dp, bottom = 8.dp)
            .semantics { heading() },
        Look.section,
    )
}

@Composable
fun Note(text: String) {
    Text(text, Modifier.padding(vertical = 8.dp), Look.note)
}
