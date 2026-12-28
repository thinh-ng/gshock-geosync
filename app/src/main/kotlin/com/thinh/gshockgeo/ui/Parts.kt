package com.thinh.gshockgeo.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime

private val corner = RoundedCornerShape(4.dp)

@Composable
fun Words(text: String, style: TextStyle = Look.body, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
fun Section(text: String) = Words(text, Look.section, Modifier.padding(top = 24.dp, bottom = 8.dp).semantics { heading() })

@Composable
fun Note(text: String) = Words(text, Look.note, Modifier.padding(vertical = 8.dp))

@Composable
fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Look.line))

/** Rows between hairlines; every row draws the line below itself. */
@Composable
fun Rows(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth()) {
    Line()
    content()
}

@Composable
fun Item(title: String, detail: String = "", modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Words(title)
            if (detail.isNotEmpty()) Words(detail, Look.small)
        }
        end()
    }
    Line()
}

@Composable
fun Value(text: String) = Words(text, Look.body.copy(color = Look.soft, textAlign = TextAlign.End), Modifier.widthIn(max = 190.dp), maxLines = 2)

@Composable
fun LinkItem(title: String, detail: String = "", value: String = "", onClick: () -> Unit) =
    Item(title, detail, Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Value(value)
        Words("›", Look.title.copy(color = Look.soft))
    }

/** Null [on] means the watch has not been read yet. */
@Composable
fun SwitchItem(title: String, on: Boolean?, detail: String = "", onChange: (Boolean) -> Unit) =
    if (on == null) Item(title, detail) { Value(UNREAD) }
    else Item(title, detail, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) { SwitchMark(on) }

@Composable
private fun SwitchMark(on: Boolean) = Box(
    Modifier.size(52.dp, 32.dp).background(if (on) Look.accent else Look.well, corner).border(2.dp, if (on) Look.accent else Look.outline, corner),
    Alignment.CenterStart,
) {
    val size = if (on) 20.dp else 16.dp
    Box(Modifier.offset(x = if (on) 26.dp else 8.dp).size(size).background(if (on) Look.onAccent else Look.outline, RoundedCornerShape(3.dp)))
}

/** A boxed value that opens a picker. */
@Composable
fun PickItem(title: String, value: String?, detail: String = "", onClick: () -> Unit) =
    if (value == null) Item(title, detail) { Value(UNREAD) }
    else Item(title, detail, Modifier.clickable(role = Role.Button, onClick = onClick)) { Boxed { Words(value) } }

@Composable
private fun Boxed(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(
    modifier.heightIn(min = 44.dp).background(Look.well, corner).border(1.dp, Look.outline, corner).padding(horizontal = 12.dp),
    Alignment.CenterStart,
) { content() }

/** Commits when the user presses Done or leaves the field; a number outside [range] goes back to the old one. */
@Composable
fun NumberItem(title: String, value: Int?, range: IntRange, onRefused: (String) -> Unit, onChange: (Int) -> Unit) {
    if (value == null) return Item(title) { Value(UNREAD) }
    Item(title, "${range.first} to ${range.last}") {
        Entry(value.toString(), title, Modifier.width(92.dp), KeyboardType.Number, TextAlign.End) { typed ->
            val number = typed.trim().toIntOrNull()
            if (number != null && number in range) onChange(number) else onRefused("Enter a number from ${range.first} to ${range.last}")
        }
    }
}

@Composable
fun Entry(
    value: String, label: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, align: TextAlign = TextAlign.Start,
    onCommit: (String) -> Unit,
) {
    var draft by remember(value) { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    fun commit() {
        val typed = draft ?: return
        draft = null
        if (typed != value) onCommit(typed)
    }
    Boxed(modifier) {
        BasicTextField(
            draft ?: value, { draft = it },
            Modifier.fillMaxWidth().semantics { contentDescription = label }.onFocusChanged { if (!it.isFocused) commit() },
            textStyle = Look.body.copy(textAlign = align), singleLine = true, cursorBrush = SolidColor(Look.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}

@Composable
fun SearchBox(query: String, label: String, onChange: (String) -> Unit) {
    Words(label, modifier = Modifier.padding(bottom = 4.dp))
    Boxed(Modifier.fillMaxWidth()) {
        BasicTextField(
            query, onChange, Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = Look.body, singleLine = true, cursorBrush = SolidColor(Look.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
    }
}

enum class Tone { MAIN, QUIET, DANGER }

@Composable
fun Press(text: String, tone: Tone = Tone.QUIET, onClick: () -> Unit) {
    val fill = when (tone) { Tone.MAIN -> Look.accent; Tone.QUIET -> Color.Transparent; Tone.DANGER -> Look.danger }
    val ink = when (tone) { Tone.MAIN -> Look.onAccent; Tone.QUIET -> Look.accent; Tone.DANGER -> Color.White }
    Box(
        Modifier.clip(corner).background(fill).border(1.dp, if (tone == Tone.QUIET) Look.accent else fill, corner)
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 18.dp),
        Alignment.Center,
    ) { Words(text, Look.strong.copy(color = ink)) }
}

@Composable
fun Actions(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)

@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 46.dp).clip(corner).border(1.dp, Look.outline, corner)) {
        for ((value, label) in options) {
            val on = value == chosen
            Box(
                Modifier.weight(1f).fillMaxHeight().background(if (on) Look.accent else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onChoose(value) }.padding(vertical = 12.dp),
                Alignment.Center,
            ) { Words(label, if (on) Look.strong.copy(color = Look.onAccent) else Look.body) }
        }
    }

const val UNREAD = "Not read yet"

fun pickTime(context: Context, minutes: Int, onPick: (Int) -> Unit) =
    TimePickerDialog(context, { _, h, m -> onPick(h * 60 + m) }, minutes / 60, minutes % 60, DateFormat.is24HourFormat(context)).show()

fun pickDate(context: Context, date: LocalDate, onPick: (LocalDate) -> Unit) =
    DatePickerDialog(context, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) }, date.year, date.monthValue - 1, date.dayOfMonth).show()

fun <T> pickOne(context: Context, title: String, options: List<Pair<T, String>>, chosen: T, onPick: (T) -> Unit) {
    AlertDialog.Builder(context).setTitle(title)
        .setSingleChoiceItems(options.map { it.second }.toTypedArray(), options.indexOfFirst { it.first == chosen }) { dialog, i ->
            dialog.dismiss()
            onPick(options[i].first)
        }.show()
}

/** "06:30", or "6:30 am" when the watch shows 12-hour time. */
fun clockText(minutes: Int, hours24: Boolean): String {
    val time = LocalTime.of(minutes.mod(1440) / 60, minutes.mod(1440) % 60)
    if (hours24) return "%02d:%02d".format(time.hour, time.minute)
    return "%d:%02d %s".format((time.hour + 11) % 12 + 1, time.minute, if (time.hour < 12) "am" else "pm")
}
