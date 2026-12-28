package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look

/** A panel that looks like the watch's own display. */
@Composable
fun Lcd(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .border(5.dp, Look.lcdFrame, RoundedCornerShape(14.dp))
            .padding(4.dp)
            .background(Look.lcd, RoundedCornerShape(10.dp))
            .padding(16.dp),
        content = content,
    )
}

/** Two texts at the two ends of a line. */
@Composable
fun LcdLine(start: String, end: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(start, style = Look.lcdText)
        Text(end, style = Look.lcdText)
    }
}

@Composable
fun LcdFact(label: String, value: String, modifier: Modifier = Modifier) {
    LcdFact(label, modifier) { Text(value, style = Look.lcdFact) }
}

@Composable
fun LcdFact(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier) {
        Text(label, style = Look.lcdLabel)
        content()
    }
}
