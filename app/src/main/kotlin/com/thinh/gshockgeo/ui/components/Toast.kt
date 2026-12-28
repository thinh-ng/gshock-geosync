package com.thinh.gshockgeo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look
import kotlinx.coroutines.delay

private const val SHOWN_MILLIS = 3_000L

class Message(val text: String)

/** Shows each new [message] for a moment; the same text said twice is two messages. */
@Composable
fun Toast(message: Message?, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf<Message?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(message) {
        if (message == null || message === shown) return@LaunchedEffect
        shown = message
        visible = true
        delay(SHOWN_MILLIS)
        visible = false
    }
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        ToastBox(shown?.text.orEmpty())
    }
}

@Composable
private fun ToastBox(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .background(Look.text, Look.corner)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text, style = Look.body.copy(color = Look.well))
    }
}
