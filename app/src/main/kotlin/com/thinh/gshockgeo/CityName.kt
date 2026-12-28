package com.thinh.gshockgeo

import android.content.Context
import java.text.Normalizer
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

/** Turns places into the text the watch can show. */
object CityName {
    const val MAX_LENGTH = 18

    /** The user's own name for the city around a location, else its name, else its coordinates. */
    fun lookup(context: Context, lat: Double, lon: Double): String {
        val city = Cities.near(Cities.all(context), lat, lon, ZoneId.systemDefault()) ?: return coordinates(lat, lon)
        return AppSettings.watchName(context, city)
    }

    /** "39.0N 83.0E" */
    private fun coordinates(lat: Double, lon: Double) = String.format(
        Locale.ROOT,
        "%.1f%s %.1f%s",
        Math.abs(lat),
        if (lat >= 0) "N" else "S",
        Math.abs(lon),
        if (lon >= 0) "E" else "W",
    )

    /** "Asia/Shanghai" -> "SHANGHAI", as G-SHOCK MOVE names home time. */
    fun ofZone(zone: TimeZone): String = toWatchText(zone.id.substringAfterLast('/').replace('_', ' '))

    /** The watch font has no diacritics or lower case. "Đà Nẵng" -> "DA NANG". */
    fun toWatchText(name: String): String =
        Normalizer.normalize(name.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
            .replace(MARKS, "")
            .uppercase(Locale.ROOT)
            .replace(UNKNOWN, "")
            .trim()

    private val MARKS = Regex("\\p{Mn}+")
    private val UNKNOWN = Regex("[^A-Z0-9 .'()-]")
}
