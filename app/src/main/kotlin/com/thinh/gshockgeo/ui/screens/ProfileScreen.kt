package com.thinh.gshockgeo.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.ui.FULL_DATE
import com.thinh.gshockgeo.ui.WatchModel
import com.thinh.gshockgeo.ui.components.ItemList
import com.thinh.gshockgeo.ui.components.Note
import com.thinh.gshockgeo.ui.components.PickItem
import com.thinh.gshockgeo.ui.components.pickDate
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Date

private val FALLBACK_BIRTH_DATE: LocalDate = LocalDate.of(1990, 1, 1)

@Composable
fun ProfileScreen(model: WatchModel) {
    Note("The watch uses this to work out distance and calories.")
    ItemList {
        SettingNumber(model, "Height, cm", WatchSettings.heightCm, 100..227)
        SettingNumber(model, "Weight, kg", WatchSettings.weightKg, 20..199)
        BirthDateItem(model)
        SettingChoice(model, "Sex", WatchSettings.female, zero = "Male", one = "Female")
        SettingChoice(model, "Worn on", WatchSettings.rightWrist, zero = "Left", one = "Right")
    }
}

@Composable
private fun BirthDateItem(model: WatchModel) {
    val context = LocalContext.current
    val date = settingValue(model, WatchSettings.birthDate)?.let(::toDate)
    PickItem("Date of birth", date?.let(FULL_DATE::format)) {
        pickDate(context, date ?: FALLBACK_BIRTH_DATE) { model.change(WatchSettings.birthDate, toNumber(it)) }
    }
}

/** The watch may hold no valid date, such as after a reset. */
private fun toDate(yyyymmdd: Int): LocalDate = try {
    LocalDate.of(yyyymmdd / 10_000, yyyymmdd / 100 % 100, yyyymmdd % 100)
} catch (_: DateTimeException) {
    FALLBACK_BIRTH_DATE
}

private fun toNumber(date: LocalDate): Int = date.year * 10_000 + date.monthValue * 100 + date.dayOfMonth
