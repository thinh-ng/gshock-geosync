package com.thinh.gshockgeo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.TideCurve
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One day of tide at one place. [heights] run evenly from midnight to midnight; empty means a flat tide. */
class TideDay(val start: Instant, val end: Instant, val zone: ZoneId, val heights: List<Double>, val extremes: List<TideCurve.Extreme>) {
    fun minutes(at: Instant) = at.atZone(zone).toLocalTime().toSecondOfDay() / 60

    companion object {
        private const val STEPS = 96

        fun of(curve: TideCurve?, date: LocalDate, zone: ZoneId): TideDay {
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant()
            val step = Duration.between(start, end).dividedBy(STEPS.toLong())
            val heights = curve?.let { (0..STEPS).map { i -> it.height(start.plus(step.multipliedBy(i.toLong()))) } }.orEmpty()
            return TideDay(start, end, zone, heights, curve?.extremes(start, end).orEmpty())
        }
    }
}

@Composable
fun TideGraph(day: TideDay, now: Instant, hours24: Boolean, height: Dp) {
    val measurer = rememberTextMeasurer()
    val spoken = if (day.heights.isEmpty()) "Flat tide" else day.extremes.joinToString(prefix = "Tide: ") {
        "${if (it.high) "high" else "low"} ${clockText(day.minutes(it.at), hours24)}"
    }
    Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = spoken }) {
        val base = size.height - 20.dp.toPx()
        val top = 14.dp.toPx()
        val low = day.heights.minOrNull() ?: 0.0
        val range = ((day.heights.maxOrNull() ?: 0.0) - low).takeIf { it > 0 }
        fun y(tide: Double) = if (range == null) base * 0.6f else (base * 0.72f - ((tide - low) / range * (base * 0.72f - top))).toFloat()
        val heights = day.heights.ifEmpty { listOf(0.0, 0.0) }

        val line = Path()
        heights.forEachIndexed { i, tide ->
            val x = size.width * i / (heights.size - 1)
            if (i == 0) line.moveTo(x, y(tide)) else line.lineTo(x, y(tide))
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, base)
            lineTo(0f, base)
            close()
        }
        drawPath(area, Look.ink.copy(alpha = 0.2f))
        drawPath(line, Look.ink, style = Stroke(2.5.dp.toPx()))
        drawLine(Look.ink.copy(alpha = 0.35f), Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
        for (hour in 0..18 step 6) {
            drawText(measurer, clockText(hour * 60, hours24), Offset(size.width * hour / 24 + 2.dp.toPx(), base + 3.dp.toPx()), Look.lcdAxis)
        }
        if (now >= day.start && now < day.end) {
            val part = Duration.between(day.start, now).toMillis().toFloat() / Duration.between(day.start, day.end).toMillis()
            val x = size.width * part
            drawLine(Look.inkNow, Offset(x, 0f), Offset(x, base), 2.dp.toPx())
            drawCircle(Look.inkNow, 5.dp.toPx(), Offset(x, y(heights[(part * (heights.size - 1)).toInt()])))
        }
    }
}
