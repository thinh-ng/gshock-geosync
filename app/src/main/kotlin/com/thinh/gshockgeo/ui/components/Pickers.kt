package com.thinh.gshockgeo.ui.components

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import java.time.LocalDate

/** Times are minutes after midnight. */
fun pickTime(context: Context, minutes: Int, onPick: (Int) -> Unit) {
    val hours24 = DateFormat.is24HourFormat(context)
    TimePickerDialog(context, { _, hour, minute -> onPick(hour * 60 + minute) }, minutes / 60, minutes % 60, hours24)
        .show()
}

/** Android counts months from 0. */
fun pickDate(context: Context, date: LocalDate, onPick: (LocalDate) -> Unit) {
    DatePickerDialog(
        context,
        { _, year, month, day -> onPick(LocalDate.of(year, month + 1, day)) },
        date.year,
        date.monthValue - 1,
        date.dayOfMonth,
    ).show()
}

fun <T> pickOne(context: Context, title: String, options: List<Pair<T, String>>, chosen: T, onPick: (T) -> Unit) {
    val labels = options.map { it.second }.toTypedArray()
    val chosenIndex = options.indexOfFirst { it.first == chosen }
    AlertDialog.Builder(context)
        .setTitle(title)
        .setSingleChoiceItems(labels, chosenIndex) { dialog, index ->
            dialog.dismiss()
            onPick(options[index].first)
        }
        .show()
}
