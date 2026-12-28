package com.thinh.gshockgeo.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thinh.gshockgeo.AppSettings
import com.thinh.gshockgeo.CasioData
import com.thinh.gshockgeo.CheckAlarm
import com.thinh.gshockgeo.Cities
import com.thinh.gshockgeo.City
import com.thinh.gshockgeo.CityName
import com.thinh.gshockgeo.FileLog
import com.thinh.gshockgeo.Moon
import com.thinh.gshockgeo.PhoneState
import com.thinh.gshockgeo.Setting
import com.thinh.gshockgeo.SettingsStore
import com.thinh.gshockgeo.StepLog
import com.thinh.gshockgeo.WatchSettings
import com.thinh.gshockgeo.WatchSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val INTERVALS = AppSettings.INTERVALS.map { it to "$it min" }

/** Loads off the main thread, again whenever a key changes. */
@Composable
private fun <T> loaded(vararg keys: Any?, load: suspend () -> T): State<T?> =
    produceState<T?>(null, *keys) { value = withContext(Dispatchers.Default) { load() } }

@Composable
private fun currentTime(): Instant = produceState(Instant.now()) {
    while (true) {
        delay(1000 - System.currentTimeMillis() % 1000)
        value = Instant.now()
    }
}.value

@Composable
private fun setting(model: WatchModel, setting: Setting): Int? {
    val context = LocalContext.current
    return remember(model.revision, setting) { SettingsStore.value(context, setting) }
}

@Composable
private fun hours24(model: WatchModel) = setting(model, WatchSettings.hours24) != 0

private fun Instant.minutesIn(zone: ZoneId) = atZone(zone).toLocalTime().toSecondOfDay() / 60

private fun ago(millis: Long, now: Instant): String {
    val minutes = (now.toEpochMilli() - millis) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 48 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / 1440} days ago"
    }
}

@Composable
fun HomeScreen(model: WatchModel, open: (Page) -> Unit) {
    val context = LocalContext.current
    val now = currentTime()
    val overview by loaded(model.revision) { Overview.load(context) }
    val hours24 = hours24(model)
    overview?.let { Face(it, now, hours24) }
    StatusRow(model, now, open)
    Section("On the watch")
    Rows {
        val alarms = WatchSettings.alarms.map { setting(model, it.on) to setting(model, it.time) }
        val on = alarms.filter { it.first == 1 }.mapNotNull { it.second }.sorted()
        LinkItem("Alarms", value = when {
            alarms.any { it.first == null } -> UNREAD
            on.isEmpty() -> "All off"
            else -> on.joinToString { clockText(it, hours24) }
        }) { open(Page.ALARMS) }
        LinkItem("World time", value = overview?.world?.watchName.orEmpty()) { open(Page.WORLD) }
    }
}

@Composable
private fun Lcd(content: @Composable () -> Unit) = Box(
    Modifier.fillMaxWidth().padding(top = 4.dp).border(5.dp, Look.lcdFrame, RoundedCornerShape(14.dp)).padding(4.dp)
        .background(Look.lcd, RoundedCornerShape(10.dp)).padding(16.dp),
) { Column { content() } }

@Composable
private fun Face(overview: Overview, now: Instant, hours24: Boolean) = Lcd {
    val home = now.atZone(overview.home.zone)
    val time = clockText(now.minutesIn(overview.home.zone), hours24).split(' ')
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Words(overview.home.watchName, Look.lcdText)
        Words(DAY.format(home), Look.lcdText)
    }
    Row(Modifier.padding(vertical = 2.dp), Arrangement.spacedBy(8.dp)) {
        Words(time[0], Look.clock, Modifier.alignByBaseline())
        Words("%02d".format(home.second), Look.seconds, Modifier.alignByBaseline())
        if (time.size > 1) Words(time[1], Look.lcdText, Modifier.alignByBaseline())
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Words(overview.world.watchName, Look.lcdText)
        Words(clockText(now.minutesIn(overview.world.zone), hours24), Look.lcdText)
    }
    overview.spot?.let { SpotDay(it, home.toLocalDate(), now, hours24, 120.dp) }
}

@Composable
private fun SpotDay(spot: Spot, date: LocalDate, now: Instant, hours24: Boolean, height: Dp) {
    val day by loaded(spot, date) { TideDay.of(spot.curve, date, spot.zone) }
    Box(Modifier.fillMaxWidth().height(height)) { day?.let { TideGraph(it, now, hours24, height) } }
    val sun = remember(spot, date) { spot.sun(date) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Fact("Sunrise", sun?.let { clockText(it.first, hours24) } ?: "None", Modifier.weight(1f))
        Fact("Sunset", sun?.let { clockText(it.second, hours24) } ?: "None", Modifier.weight(1f))
        Fact("Moon age", "%.1f".format(spot.moonAge(date)), Modifier.weight(1f))
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Words(label, Look.lcdLabel)
    Words(value, Look.lcdFact)
}

@Composable
private fun StatusRow(model: WatchModel, now: Instant, open: (Page) -> Unit) {
    val context = LocalContext.current
    val status = remember(now, model.revision) { WatchSync.status(context) }
    val waiting = remember(now, model.revision) { SettingsStore.pendingCount(context) }
    val auto = AppSettings.autoSync(context)
    val last = if (status.syncedAt == 0L) "Never checked" else "Last right ${ago(status.syncedAt, now)}"
    val (title, detail) = when {
        model.reach == Reach.NOT_PAIRED -> "No watch paired" to "Pair your GBX-100 to start"
        model.reach == Reach.AWAY -> "Watch not found" to if (waiting == 0) last else "$waiting ${if (waiting == 1) "change" else "changes"} waiting for the watch"
        model.reach == Reach.CONNECTING -> "Looking for the watch" to last
        !auto -> "Auto sync is off" to "The watch runs on its own"
        status.needsSync -> "Not checked yet" to (status.verdict?.replaceFirstChar { it.uppercase() } ?: last)
        else -> "Watch is right" to "Checked ${ago(status.syncedAt, now)}, every ${AppSettings.intervalMinutes(context)} min"
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(title, Look.strong)
            Words(detail, Look.small)
        }
        when (model.reach) {
            Reach.NOT_PAIRED -> Press("Pair", Tone.MAIN) { open(Page.PAIRING) }
            Reach.AWAY -> Press("Try again") { model.connect() }
            Reach.CONNECTING -> Unit
            Reach.CONNECTED -> Press(if (auto) "Sync now" else "Sync once") { model.syncNow() }
        }
    }
}

@Composable
fun TideScreen(model: WatchModel, place: City?, open: (Page) -> Unit) {
    val context = LocalContext.current
    val now = currentTime()
    val spot by loaded(place, model.revision) { if (place == null) Spot.ofWatch(context) else Spot.of(context, place) }
    val watchPlace by loaded(model.revision) { Spot.ofWatch(context)?.name }
    var days by rememberSaveable { mutableStateOf(0L) }
    val hours24 = hours24(model)
    val here = spot
    Rows {
        LinkItem(here?.name ?: "Choose a place", when {
            here == null -> "The phone has not been located yet"
            place == null -> "Where the watch is now"
            else -> "Shown on the phone only" + (watchPlace?.let { ", the watch stays on $it" } ?: "")
        }) { open(Page.PLACE) }
    }
    if (here == null) return
    val today = now.atZone(here.zone).toLocalDate()
    val date = today.plusDays(days)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Press("Earlier") { days-- }
        Words(when (days) { 0L -> "Today"; 1L -> "Tomorrow"; -1L -> "Yesterday"; else -> DAY.format(date) }, Look.strong)
        Press("Later") { days++ }
    }
    PickItem("Go to date", DATE.format(date)) { pickDate(context, date) { days = it.toEpochDay() - today.toEpochDay() } }
    Box(Modifier.padding(top = 12.dp)) { Lcd { SpotDay(here, date, now, hours24, 170.dp) } }

    val day by loaded(here, date) { TideDay.of(here.curve, date, here.zone) }
    Section("High and low")
    when {
        here.tablesMissing -> Note("Casio's tide stations are not on this phone. Import them in Settings, Casio's tables.")
        here.port == null -> Note("No usable tide station within 100 km, so the tide is flat here.")
        else -> {
            Rows {
                for (extreme in day?.extremes.orEmpty()) Item(if (extreme.high) "High tide" else "Low tide") {
                    Words(clockText(day!!.minutes(extreme.at), hours24), Look.number)
                }
            }
            Note("From station ${here.port.name}. This is the phone's own calculation and has not been checked against the watch. Do not rely on it for safety.")
        }
    }
    Note(Moon.phase(here.moonAge(date)))
    if (days != 0L) Press("Back to today") { days = 0 }
}

@Composable
private fun CitySearch(label: String, onPick: (City) -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val found by loaded(query) { query.takeIf { it.isNotBlank() }?.let { Cities.search(Cities.all(context), it) } }
    SearchBox(query, label) { query = it }
    val cities = found
    when {
        cities == null -> Note("Every place with 15,000 or more people.")
        cities.isEmpty() -> Note("No match. Try a larger place nearby.")
        else -> Box(Modifier.padding(top = 8.dp)) {
            Rows { for (city in cities) Item(city.name, describe(city), Modifier.clickable(role = Role.Button) { onPick(city) }) }
        }
    }
}

@Composable
fun PlaceScreen(onPick: (City?) -> Unit) {
    Rows { LinkItem("Where the watch is") { onPick(null) } }
    Note("This changes the phone's tide view only.")
    CitySearch("City") { onPick(it) }
}

@Composable
fun ActivityScreen(model: WatchModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.readSteps() }
    var span by rememberSaveable { mutableStateOf(7) }
    val month by loaded(model.revision) { StepLog.days(context, 30) }
    val days = month ?: return
    val today = days.last()
    val goal = setting(model, WatchSettings.dailySteps)?.takeIf { it > 0 }
    Column(Modifier.padding(top = 14.dp, bottom = 16.dp)) {
        Words("%,d".format(Locale.ENGLISH, today.steps), Look.bigNumber.copy(lineHeight = Look.clock.fontSize * 0.55f))
        Words("steps today" + (goal?.let { ", goal %,d".format(Locale.ENGLISH, it) } ?: ""), Look.small)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            if (goal != null) Figure("Goal", "${(today.steps * 100.0 / goal).roundToInt()}%", Modifier.weight(1f))
            Figure("Energy", "${today.calories} kcal", Modifier.weight(1f))
        }
    }
    Segments(listOf(7 to "7 days", 30 to "30 days"), span) { span = it }
    val shown = days.takeLast(span)
    val average = shown.map { it.steps }.average().roundToInt()
    val top = maxOf(shown.maxOf { it.steps }, goal ?: 0, 1)
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).height(130.dp).semantics { contentDescription = "Steps per day, average $average" },
        Arrangement.spacedBy(3.dp), Alignment.Bottom,
    ) {
        for (day in shown) Box(
            Modifier.weight(1f).fillMaxHeight((day.steps.toFloat() / top).coerceAtLeast(0.01f))
                .background(if (goal != null && day.steps >= goal) Look.accent else Look.bar),
        )
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Words("${span - 1} days ago", Look.small)
        Words("Average %,d".format(Locale.ENGLISH, average), Look.small)
        Words("Today", Look.small)
    }
    Note("Read from the watch once a day and when you open this page. It stays on the phone.")
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Words(label, Look.small.copy(color = Look.text))
    Words(value, Look.title)
}

@Composable
fun SettingsScreen(model: WatchModel, open: (Page) -> Unit) {
    val context = LocalContext.current
    val overview by loaded(model.revision) { Overview.load(context) }
    val auto = remember(model.revision) { AppSettings.autoSync(context) }
    val interval = remember(model.revision) { AppSettings.intervalMinutes(context) }
    Rows {
        SwitchItem("Auto sync", auto, "Keeps time, world time, sun location and tide right") { model.setAutoSync(it) }
        if (auto) PickItem("Check every", "$interval min", "Connects, corrects, disconnects") {
            pickOne(context, "Check every", INTERVALS, interval) { model.setInterval(it) }
        }
    }
    if (!auto) Note("No background checks and no Bluetooth connection. Changing a setting below still connects once to send it.")
    Section("Time and place")
    Rows {
        LinkItem("Home time", "Follows the phone", overview?.home?.watchName.orEmpty()) { open(Page.HOME_TIME) }
        LinkItem("World time", if (overview?.worldIsAutomatic == true) "Automatic" else "", overview?.world?.watchName.orEmpty()) { open(Page.WORLD) }
    }
    Section("Watch")
    Rows {
        for (page in listOf(Page.ALARMS, Page.SOUND, Page.DISPLAY, Page.PROFILE, Page.GOALS)) LinkItem(page.title) { open(page) }
    }
    Section("App")
    Rows {
        LinkItem(Page.PAIRING.title, value = if (model.reach == Reach.NOT_PAIRED) "Not paired" else "GBX-100") { open(Page.PAIRING) }
        LinkItem(Page.TABLES.title) { open(Page.TABLES) }
        LinkItem(Page.LOG.title) { open(Page.LOG) }
    }
}

@Composable
private fun CityHeader(named: Named, detail: String, hours24: Boolean) = Column(Modifier.padding(top = 14.dp)) {
    Words(clockText(currentTime().minutesIn(named.zone), hours24), Look.bigNumber.copy(lineHeight = Look.clock.fontSize * 0.55f))
    Words(detail, Look.small)
}

@Composable
private fun NameField(model: WatchModel, named: Named) {
    if (named.key.isEmpty()) return
    Section("Name on the watch")
    Entry(named.watchName, "Name on the watch", Modifier.fillMaxWidth()) { model.setWatchName(named.key, it) }
    Note("Up to ${CityName.MAX_LENGTH} characters, without accents. Clear it to go back to ${named.plainName}.")
}

@Composable
fun HomeTimeScreen(model: WatchModel) {
    val context = LocalContext.current
    val overview = loaded(model.revision) { Overview.load(context) }.value ?: return
    CityHeader(overview.home, "${overview.home.city}, the nearest city to the phone", hours24(model))
    NameField(model, overview.home)
    Note("Home time follows the phone's time zone. To set it on the watch by hand, turn off Auto sync.")
}

@Composable
fun WorldScreen(model: WatchModel) {
    val context = LocalContext.current
    val overview = loaded(model.revision) { Overview.load(context) }.value ?: return
    CityHeader(overview.world, overview.world.city + if (overview.worldIsAutomatic) ", chosen automatically" else "", hours24(model))
    NameField(model, overview.world)
    Section("Change city")
    Rows {
        Item("Automatic", "Vietnam when abroad, UTC when in Vietnam's time zone", Modifier.clickable(role = Role.Button) { model.setWorldCity(null) }) {
            if (overview.worldIsAutomatic) Words("✓", Look.strong.copy(color = Look.accent))
        }
    }
    Box(Modifier.height(16.dp))
    if (overview.zonesMissing) return Note("Other cities need Casio's time zones, which are not on this phone. Import them in Settings, Casio's tables.")
    CitySearch("Search any city") { model.setWorldCity(it) }
}

@Composable
private fun SettingSwitch(model: WatchModel, title: String, setting: Setting, detail: String = "") =
    SwitchItem(title, setting(model, setting)?.let { it == 1 }, detail) { model.change(setting, if (it) 1 else 0) }

@Composable
private fun SettingNumber(model: WatchModel, title: String, setting: Setting, range: IntRange) =
    NumberItem(title, setting(model, setting), range, model::say) { model.change(setting, it) }

@Composable
fun AlarmsScreen(model: WatchModel) {
    val context = LocalContext.current
    val hours24 = hours24(model)
    WatchSettings.alarms.forEachIndexed { i, alarm ->
        Section("Alarm ${i + 1}")
        Rows {
            val time = setting(model, alarm.time)
            PickItem("Time", time?.let { clockText(it, hours24) }) { pickTime(context, time ?: 0) { model.change(alarm.time, it) } }
            SettingSwitch(model, "On", alarm.on)
            if (setting(model, alarm.on) == 1) SettingSwitch(model, "Snooze", alarm.snooze, "Every 5 minutes, up to 7 times")
        }
    }
}

@Composable
fun SoundScreen(model: WatchModel) = Rows {
    SettingSwitch(model, "Button sound", WatchSettings.buttonSound)
    SettingSwitch(model, "Button vibration", WatchSettings.buttonVibration)
}

@Composable
fun DisplayScreen(model: WatchModel) = Rows {
    SettingSwitch(model, "Auto light", WatchSettings.autoLight, "Lights up when you turn your wrist")
    SettingSwitch(model, "24-hour time", WatchSettings.hours24)
}

@Composable
fun ProfileScreen(model: WatchModel) {
    val context = LocalContext.current
    Note("The watch uses this to work out distance and calories.")
    Rows {
        SettingNumber(model, "Height, cm", WatchSettings.heightCm, 100..227)
        SettingNumber(model, "Weight, kg", WatchSettings.weightKg, 20..199)
        val stored = setting(model, WatchSettings.birthDate)
        val birth = stored?.let { runCatching { LocalDate.of(it / 10_000, it / 100 % 100, it % 100) }.getOrDefault(LocalDate.of(1990, 1, 1)) }
        PickItem("Date of birth", birth?.let(DATE::format)) {
            pickDate(context, birth!!) { model.change(WatchSettings.birthDate, it.year * 10_000 + it.monthValue * 100 + it.dayOfMonth) }
        }
        SettingChoice(model, "Sex", WatchSettings.female, "Male", "Female")
        SettingChoice(model, "Worn on", WatchSettings.rightWrist, "Left", "Right")
    }
}

@Composable
private fun SettingChoice(model: WatchModel, title: String, setting: Setting, zero: String, one: String) {
    val context = LocalContext.current
    val value = setting(model, setting)
    PickItem(title, value?.let { if (it == 1) one else zero }) {
        pickOne(context, title, listOf(0 to zero, 1 to one), value) { model.change(setting, it ?: 0) }
    }
}

@Composable
fun GoalsScreen(model: WatchModel) = Rows {
    SettingNumber(model, "Steps a day", WatchSettings.dailySteps, 1_000..50_000)
    val distance = setting(model, WatchSettings.monthlyDistance)
    NumberItem("Distance a month, km", distance?.let { it / 10 }, 1..999, model::say) { model.change(WatchSettings.monthlyDistance, it * 10) }
    SettingNumber(model, "Active minutes a month", WatchSettings.monthlyMinutes, 1..10_000)
}

@Composable
fun PairingScreen(model: WatchModel, openBluetooth: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    when {
        model.pairing -> {
            Note("Looking for a watch that shows CONNECT…")
            Actions { Press("Stop looking") { model.stopPairing() } }
        }
        model.reach == Reach.NOT_PAIRED -> {
            for ((i, step) in listOf(
                "Keep the watch within a metre of the phone.", "On the watch, hold (A) for 2 seconds.", "Choose PAIRING, then CONNECT.",
            ).withIndex()) Words("${i + 1}. $step", modifier = Modifier.padding(vertical = 6.dp))
            Actions { Press("Find watch", Tone.MAIN) { model.pair() } }
        }
        else -> {
            Rows { Item("CASIO GBX-100", "Paired with this phone") }
            if (!asking) return Actions { Press("Unpair watch") { asking = true } }
            Note("The app stops syncing until you pair again, and so does G-SHOCK MOVE. The settings on the watch stay.")
            Actions {
                Press("Unpair watch", Tone.DANGER) {
                    asking = false
                    if (model.unpair()) model.say("Watch unpaired") else {
                        model.say("Unpair the watch in the phone's Bluetooth settings")
                        openBluetooth()
                    }
                }
                Press("Keep it") { asking = false }
            }
        }
    }
}

@Composable
fun TablesScreen(model: WatchModel) {
    val context = LocalContext.current
    val (tides, zones) = remember(model.revision) { hasTables(context) }
    fun report(done: String, work: () -> Unit) {
        val failure = runCatching(work).exceptionOrNull()
        if (failure != null) FileLog.i("tables: $failure")
        model.say(failure?.let { "Failed: ${it.message}" } ?: done)
        model.refresh()
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) report("Tables exported") { context.contentResolver.openOutputStream(uri)!!.use { CasioData.export(context, it) } }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) report("Tables imported") { context.contentResolver.openInputStream(uri)!!.use { CasioData.import(context, it) } }
    }
    Rows {
        Item("Tide stations") { Value(if (tides) "Saved" else "Missing") }
        Item("Time zones") { Value(if (zones) "Saved" else "Missing") }
    }
    Note("They come from an installed G-SHOCK MOVE. Export them before you change phone, then import the file there.")
    Actions {
        if (tides && zones) Press("Export file", Tone.MAIN) { export.launch("geosync-tables.zip") }
        Press("Import file") { import.launch(arrayOf("application/zip")) }
    }
}

@Composable
fun LogScreen(shareLog: () -> Unit) {
    val context = LocalContext.current
    val now = currentTime()
    val status = remember(now) { WatchSync.status(context) }
    val size = FileLog.size()
    val lines by loaded(size) { FileLog.tail(200).joinToString("\n") }
    Rows {
        val next = if (AppSettings.autoSync(context)) clockText(Instant.ofEpochMilli(CheckAlarm.nextAfter(now.toEpochMilli())).minutesIn(ZoneId.systemDefault()), true) else "Auto sync is off"
        val rows = listOf(
            "Last check" to (status.verdict?.let { "$it, ${ago(status.verdictAt, now)}" } ?: "None yet"),
            "Next look at the phone" to next,
            "Watch station" to (status.station ?: "None sent yet"),
            "Watch location" to (status.location ?: "None sent yet"),
            "Phone location" to (status.here ?: "Never found"),
        ) + PhoneState.describe(context)
        for ((name, value) in rows) Item(name.replaceFirstChar { it.uppercase() }) { Value(value) }
    }
    Section("Log")
    Actions { Press("Share log", onClick = shareLog) }
    Words(lines.orEmpty(), Look.log, Modifier.padding(top = 12.dp))
}
