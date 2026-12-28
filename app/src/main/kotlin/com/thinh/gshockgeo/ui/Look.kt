package com.thinh.gshockgeo.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thinh.gshockgeo.R

/** Colors and type of the prototype's watch-like look: a resin case around a reflective LCD. */
object Look {
    val case = Color(0xFF22282A)
    val well = Color(0xFF191E20)
    val line = Color(0xFF434C4E)
    val text = Color(0xFFF1F4EF)
    val soft = Color(0xFFB3BDB8)
    val outline = Color(0xFF8B9793)
    val accent = Color(0xFF6FC6E6)
    val onAccent = Color(0xFF0B1C23)
    val danger = Color(0xFFB3362B)
    val warning = Color(0xFFF0B95A)
    val bar = Color(0xFF5B6668)

    val lcd = Color(0xFFB7C1B0)
    val lcdFrame = Color(0xFF101415)
    val ink = Color(0xFF161B18)
    val inkSoft = Color(0xFF2F3833)
    val inkNow = Color(0xFF0A5F86)
    val moonlight = Color(0xFFF4F6E9)

    val corner = RoundedCornerShape(4.dp)

    private val barlow = FontFamily(
        Font(R.font.barlow_regular, FontWeight.Normal),
        Font(R.font.barlow_medium, FontWeight.Medium),
        Font(R.font.barlow_semibold, FontWeight.SemiBold),
    )

    private val oxanium = FontFamily(oxanium(FontWeight.SemiBold), oxanium(FontWeight.Bold))

    /** One file holds every weight. */
    @OptIn(ExperimentalTextApi::class)
    private fun oxanium(weight: FontWeight) =
        Font(R.font.oxanium, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

    val body = TextStyle(text, 16.sp, fontFamily = barlow, lineHeight = 22.sp)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val small = body.copy(color = soft, fontSize = 14.sp, lineHeight = 19.sp)
    val note = body.copy(color = soft, fontSize = 15.sp)
    val tab = body.copy(color = soft, fontSize = 13.sp, lineHeight = 16.sp)
    val log = TextStyle(soft, 13.sp, fontFamily = FontFamily.Monospace, lineHeight = 19.sp)

    private fun digital(size: Int, weight: FontWeight = FontWeight.SemiBold, color: Color = text) =
        TextStyle(color, size.sp, weight, fontFamily = oxanium, fontFeatureSettings = "tnum")

    val title = digital(22)
    val section = digital(17)
    val number = digital(22)
    val bigNumber = digital(34).copy(lineHeight = 39.6.sp)
    val clock = digital(72, FontWeight.Bold, ink)
    val seconds = digital(32, FontWeight.Bold, ink)
    val lcdText = digital(16, color = ink)
    val lcdFact = digital(21, color = ink)
    val lcdLabel = body.copy(color = ink, fontSize = 14.sp, lineHeight = 18.sp)
    val lcdAxis = body.copy(color = inkSoft, fontSize = 13.sp, lineHeight = 15.sp)
}
