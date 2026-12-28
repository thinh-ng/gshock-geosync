package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look
import com.thinh.gshockgeo.ui.TideDay
import com.thinh.gshockgeo.ui.clockText
import java.time.Instant

@Composable
fun TideGraph(day: TideDay, now: Instant, hours24: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val description = describe(day, hours24)
    Canvas(modifier.semantics { contentDescription = description }) {
        val plot = TidePlot(day.heights, size.width, base = size.height - 20.dp.toPx(), top = 14.dp.toPx())
        drawTide(plot)
        drawHours(plot, measurer, hours24)
        day.progress(now)?.let { drawNow(plot, it) }
    }
}

private fun describe(day: TideDay, hours24: Boolean): String {
    if (day.heights.isEmpty()) return "Flat tide"
    return day.extremes.joinToString(prefix = "Tide: ") { extreme ->
        val kind = if (extreme.high) "high" else "low"
        "$kind ${clockText(day.minutes(extreme.at), hours24)}"
    }
}

/** Places heights between [top] and [base], in pixels. A flat tide is drawn as a level line. */
private class TidePlot(heights: List<Double>, val width: Float, val base: Float, private val top: Float) {
    private val heights = heights.ifEmpty { listOf(0.0, 0.0) }
    private val lowest = this.heights.min()
    private val range = this.heights.max() - lowest

    val points: List<Offset> = this.heights.mapIndexed { i, height ->
        Offset(width * i / (this.heights.size - 1), y(height))
    }

    fun pointAt(progress: Float) = Offset(width * progress, points[(progress * (points.size - 1)).toInt()].y)

    private fun y(height: Double): Float {
        if (range <= 0) return base * 0.6f
        val bottom = base * 0.72f
        return (bottom - (height - lowest) / range * (bottom - top)).toFloat()
    }
}

private fun DrawScope.drawTide(plot: TidePlot) {
    val line = Path().apply {
        moveTo(plot.points.first().x, plot.points.first().y)
        for (point in plot.points.drop(1)) lineTo(point.x, point.y)
    }
    val area = Path().apply {
        addPath(line)
        lineTo(plot.width, plot.base)
        lineTo(0f, plot.base)
        close()
    }
    drawPath(area, Look.ink.copy(alpha = 0.2f))
    drawPath(line, Look.ink, style = Stroke(2.5.dp.toPx()))
}

private fun DrawScope.drawHours(plot: TidePlot, measurer: TextMeasurer, hours24: Boolean) {
    drawLine(Look.ink.copy(alpha = 0.35f), Offset(0f, plot.base), Offset(plot.width, plot.base), 1.dp.toPx())
    for (hour in 0..18 step 6) {
        val corner = Offset(plot.width * hour / 24 + 2.dp.toPx(), plot.base + 3.dp.toPx())
        drawText(measurer, clockText(hour * 60, hours24), corner, Look.lcdAxis)
    }
}

private fun DrawScope.drawNow(plot: TidePlot, progress: Float) {
    val point = plot.pointAt(progress)
    drawLine(Look.inkNow, Offset(point.x, 0f), Offset(point.x, plot.base), 2.dp.toPx())
    drawCircle(Look.inkNow, 5.dp.toPx(), point)
}
