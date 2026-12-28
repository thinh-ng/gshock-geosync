package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look

// A day without steps still shows where its bar would be.
private const val SMALLEST_BAR = 0.01f

/** One bar per value; those that reach [goal] stand out. [description] is what a screen reader says. */
@Composable
fun BarChart(values: List<Int>, goal: Int?, description: String) {
    val top = maxOf(values.max(), goal ?: 0, 1)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(130.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (value in values) {
            val height = (value.toFloat() / top).coerceAtLeast(SMALLEST_BAR)
            val reached = goal != null && value >= goal
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(height)
                    .background(if (reached) Look.accent else Look.bar),
            )
        }
    }
}
