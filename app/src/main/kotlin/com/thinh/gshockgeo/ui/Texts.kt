package com.thinh.gshockgeo.ui

import com.thinh.gshockgeo.City
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAY_MINUTES = 24 * 60

val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
val FULL_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Minutes after midnight on [zone]'s clock. */
fun Instant.minutesIn(zone: ZoneId): Int = atZone(zone).toLocalTime().toSecondOfDay() / 60

/** "06:30", or "6:30 am" when the watch shows 12-hour time. */
fun clockText(minutes: Int, hours24: Boolean): String {
    val ofDay = minutes.mod(DAY_MINUTES)
    val hour = ofDay / 60
    val minute = ofDay % 60
    if (hours24) return "%02d:%02d".format(hour, minute)
    val half = if (hour < 12) "am" else "pm"
    return "%d:%02d %s".format((hour + 11) % 12 + 1, minute, half)
}

fun agoText(millis: Long, now: Instant): String {
    val minutes = (now.toEpochMilli() - millis) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 2 * DAY_MINUTES -> "${minutes / 60} h ago"
        else -> "${minutes / DAY_MINUTES} days ago"
    }
}

fun countText(count: Int): String = "%,d".format(Locale.ENGLISH, count)

/** "Vietnam, UTC+7". */
fun regionText(city: City): String {
    val country = Locale.Builder().setRegion(city.country).build().getDisplayCountry(Locale.ENGLISH)
    val offset = ZoneId.of(city.zone).rules.getOffset(Instant.now())
    if (offset == ZoneOffset.UTC) return "$country, UTC"
    val hours = offset.id.removeSuffix(":00").replace(Regex("([+-])0"), "$1")
    return "$country, UTC$hours"
}
