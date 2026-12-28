package com.thinh.gshockgeo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.StepDay
import com.thinh.gshockgeo.StepLog
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.BarChart
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.Segments
import com.thinh.gshockgeo.ui.components.Text
import com.thinh.gshockgeo.ui.countText
import kotlin.math.roundToInt

private val SPANS = listOf(7 to "7 days", 30 to "30 days")

@Composable
fun ActivityScreen(model: WatchModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.readSteps() }
    var span by rememberSaveable { mutableIntStateOf(7) }
    val loaded by rememberLoaded(model.revision) { StepLog.days(context, 30) }
    val days = loaded ?: return
    val goal = settingValue(model, WatchSettings.dailySteps)?.takeIf { it > 0 }

    TodaySteps(days.last(), goal)
    Segments(SPANS, chosen = span) { span = it }
    StepHistory(days.takeLast(span), goal)
    Note("Read from the watch once a day and when you open this page. It stays on the phone.")
}

@Composable
private fun TodaySteps(today: StepDay, goal: Int?) {
    val goalText = goal?.let { ", goal ${countText(it)}" }.orEmpty()
    Column(Modifier.padding(top = 14.dp, bottom = 16.dp)) {
        Text(countText(today.steps), style = Look.bigNumber)
        Text("steps today$goalText", style = Look.small)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            if (goal != null) {
                val percent = (today.steps * 100.0 / goal).roundToInt()
                Figure("Goal", "$percent%", Modifier.weight(1f))
            }
            Figure("Energy", "${today.calories} kcal", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = Look.small.copy(color = Look.text))
        Text(value, style = Look.title)
    }
}

@Composable
private fun StepHistory(days: List<StepDay>, goal: Int?) {
    val steps = days.map { it.steps }
    // A day without data is a day the app did not read, not a day without steps.
    val average = steps.filter { it > 0 }.ifEmpty { listOf(0) }.average().roundToInt()
    BarChart(steps, goal, description = "Steps per day, average $average")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("${days.size - 1} days ago", style = Look.small)
        Text("Average ${countText(average)}", style = Look.small)
        Text("Today", style = Look.small)
    }
}
