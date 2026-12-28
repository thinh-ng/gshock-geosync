package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look

enum class ButtonTone(val fill: Color, val edge: Color, val text: Color) {
    MAIN(fill = Look.accent, edge = Look.accent, text = Look.onAccent),
    QUIET(fill = Color.Transparent, edge = Look.accent, text = Look.accent),
    DANGER(fill = Look.danger, edge = Look.danger, text = Color.White),
}

@Composable
fun Button(text: String, tone: ButtonTone = ButtonTone.QUIET, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(Look.corner)
            .background(tone.fill)
            .border(1.dp, tone.edge, Look.corner)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Look.strong.copy(color = tone.text))
    }
}

@Composable
fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Side by side choices, one of them chosen. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 46.dp)
            .clip(Look.corner)
            .border(1.dp, Look.outline, Look.corner),
    ) {
        for ((value, label) in options) {
            Segment(label, value == chosen, Modifier.weight(1f)) { onChoose(value) }
        }
    }
}

@Composable
private fun Segment(label: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fill = if (chosen) Look.accent else Color.Transparent
    val style = if (chosen) Look.strong.copy(color = Look.onAccent) else Look.body
    Box(
        modifier
            .fillMaxHeight()
            .background(fill)
            .selectable(chosen, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = style)
    }
}
