package com.thinh.gshockgeo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.ui.Look
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val EDGE_POINTS = 48

/** The moon as it looks in the sky. [phase] is 0 at new moon and 0.5 at full moon. */
@Composable
fun MoonPicture(phase: Double, flipped: Boolean, modifier: Modifier = Modifier) {
    val litPercent = ((1 - cos(2 * PI * phase)) * 50).roundToInt()
    Canvas(modifier.size(28.dp).semantics { contentDescription = "Moon, $litPercent% lit" }) {
        val radius = size.minDimension / 2
        drawCircle(Look.ink, radius)
        // A dark rim stays visible around a full moon.
        drawPath(litPart(phase, flipped, center, radius - 2.dp.toPx()), Look.moonlight)
    }
}

/** The area between the moon's bright edge and the line where its night starts. */
private fun litPart(phase: Double, flipped: Boolean, center: Offset, radius: Float): Path {
    val growing = phase < 0.5
    val side = if (growing != flipped) 1 else -1
    val nightLine = cos(2 * PI * phase)
    val angles = (0..EDGE_POINTS).map { PI * it / EDGE_POINTS }

    fun point(angle: Double, width: Double) = Offset(
        center.x + (side * width * sin(angle) * radius).toFloat(),
        center.y - (cos(angle) * radius).toFloat(),
    )
    val outline = angles.map { point(it, 1.0) } + angles.reversed().map { point(it, nightLine) }
    return Path().apply {
        moveTo(outline.first().x, outline.first().y)
        for (corner in outline.drop(1)) lineTo(corner.x, corner.y)
        close()
    }
}
