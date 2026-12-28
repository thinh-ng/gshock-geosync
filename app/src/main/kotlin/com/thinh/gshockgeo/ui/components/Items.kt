package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look

const val UNREAD = "Not read yet"

/** Items between hairlines; every item draws the line below itself. */
@Composable
fun ItemList(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Line()
        content()
    }
}

@Composable
private fun Line() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Look.line),
    )
}

/** The base of every row: a title, an optional detail under it, and whatever [end] puts on the right. */
@Composable
fun Item(
    title: String,
    modifier: Modifier = Modifier,
    detail: String = "",
    end: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (detail.isNotEmpty()) Text(detail, style = Look.small)
        }
        end()
    }
    Line()
}

@Composable
fun ValueItem(title: String, value: String, detail: String = "") {
    Item(title, detail = detail) { ValueText(value) }
}

@Composable
fun ButtonItem(title: String, detail: String = "", onClick: () -> Unit, end: @Composable RowScope.() -> Unit = {}) {
    Item(title, Modifier.clickable(role = Role.Button, onClick = onClick), detail, end)
}

@Composable
fun LinkItem(title: String, detail: String = "", value: String = "", onClick: () -> Unit) {
    ButtonItem(title, detail, onClick) {
        ValueText(value)
        Text("›", style = Look.title.copy(color = Look.soft))
    }
}

/** Null [on] means the watch has not been read yet. */
@Composable
fun SwitchItem(title: String, on: Boolean?, detail: String = "", onChange: (Boolean) -> Unit) {
    if (on == null) return ValueItem(title, UNREAD, detail)
    val toggle = Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)
    Item(title, toggle, detail) { SwitchMark(on) }
}

/** A boxed value that opens a picker. */
@Composable
fun PickItem(title: String, value: String?, detail: String = "", onClick: () -> Unit) {
    if (value == null) return ValueItem(title, UNREAD, detail)
    ButtonItem(title, detail, onClick) {
        FieldBox { Text(value) }
    }
}

/** A number outside [range] goes back to the old one. */
@Composable
fun NumberItem(title: String, value: Int?, range: IntRange, onRefuse: (String) -> Unit, onChange: (Int) -> Unit) {
    if (value == null) return ValueItem(title, UNREAD)
    val limits = "${range.first} to ${range.last}"
    Item(title, detail = limits) {
        NumberField(value, title, Modifier.width(92.dp)) { number ->
            if (number != null && number in range) {
                onChange(number)
            } else {
                onRefuse("Enter a number from $limits")
            }
        }
    }
}

@Composable
private fun ValueText(text: String) {
    val style = Look.body.copy(color = Look.soft, textAlign = TextAlign.End)
    Text(text, Modifier.widthIn(max = 190.dp), style, maxLines = 2)
}

@Composable
private fun SwitchMark(on: Boolean) {
    val fill = if (on) Look.accent else Look.well
    val edge = if (on) Look.accent else Look.outline
    Box(
        Modifier
            .size(width = 52.dp, height = 32.dp)
            .background(fill, Look.corner)
            .border(2.dp, edge, Look.corner),
        contentAlignment = Alignment.CenterStart,
    ) {
        SwitchThumb(on)
    }
}

@Composable
private fun SwitchThumb(on: Boolean) {
    val color = if (on) Look.onAccent else Look.outline
    Box(
        Modifier
            .offset(x = if (on) 26.dp else 8.dp)
            .size(if (on) 20.dp else 16.dp)
            .background(color, RoundedCornerShape(3.dp)),
    )
}
