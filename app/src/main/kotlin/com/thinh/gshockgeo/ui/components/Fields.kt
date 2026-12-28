package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look

@Composable
fun FieldBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .background(Look.well, Look.corner)
            .border(1.dp, Look.outline, Look.corner)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        content()
    }
}

/** Commits when the user presses Done or leaves the field. */
@Composable
fun TextField(value: String, label: String, modifier: Modifier = Modifier, onCommit: (String) -> Unit) {
    CommitField(value, label, modifier, KeyboardType.Text, TextAlign.Start, onCommit)
}

/** Commits like [TextField], with null for text that is no whole number. */
@Composable
fun NumberField(value: Int, label: String, modifier: Modifier = Modifier, onCommit: (Int?) -> Unit) {
    CommitField(value.toString(), label, modifier, KeyboardType.Number, TextAlign.End) { typed ->
        onCommit(typed.trim().toIntOrNull())
    }
}

@Composable
private fun CommitField(
    value: String,
    label: String,
    modifier: Modifier,
    keyboard: KeyboardType,
    align: TextAlign,
    onCommit: (String) -> Unit,
) {
    var draft by remember(value) { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current

    fun commit() {
        val typed = draft ?: return
        draft = null
        if (typed != value) onCommit(typed)
    }

    // Leaving the page removes the field without a focus change.
    val commitLatest by rememberUpdatedState(::commit)
    DisposableEffect(Unit) {
        onDispose { commitLatest() }
    }

    FieldBox(modifier) {
        BasicTextField(
            value = draft ?: value,
            onValueChange = { draft = it },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = label }
                .onFocusChanged { if (!it.isFocused) commit() },
            textStyle = Look.body.copy(textAlign = align),
            singleLine = true,
            cursorBrush = SolidColor(Look.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}

@Composable
fun SearchField(query: String, label: String, onChange: (String) -> Unit) {
    Text(label, Modifier.padding(bottom = 4.dp))
    FieldBox(Modifier.fillMaxWidth()) {
        BasicTextField(
            value = query,
            onValueChange = onChange,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = label },
            textStyle = Look.body,
            singleLine = true,
            cursorBrush = SolidColor(Look.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
    }
}
