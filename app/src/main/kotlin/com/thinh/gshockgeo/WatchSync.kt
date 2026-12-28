package com.thinh.gshockgeo

import android.content.Context
import android.location.Location
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One check: finds the phone, compares the watch with what it should hold, and corrects what differs. */
object WatchSync {
    /** The check the user asks for; it runs with auto sync off too. */
    const val BY_HAND = "button"
    private const val RETRY = "retry"
    private const val RETRY_BY_HAND = "retry by hand"

    private const val PREFS = "sync"
    private const val MAX_LOCATION_AGE_MILLIS = 10 * 60_000L

    // A cold GPS start can take over a minute; soon after one, a fix takes seconds.
    private const val FULL_GPS_MILLIS = 120_000L
    private const val QUARTER_GPS_MILLIS = 30_000L
    private const val MAX_GAP_MINUTES = 20
    private const val RETRY_DELAY_MILLIS = 60_000L
    private const val DAY_MILLIS = 24 * 60 * 60_000L

    private val finished = MutableStateFlow(0)

    /** Changes each time a check ends. */
    val checks: StateFlow<Int> = finished.asStateFlow()

    class Status(
        val verdict: String?,
        val verdictAt: Long,
        val here: String?,
        val station: String?,
        val location: String?,
        val syncedAt: Long,
        val needsSync: Boolean,
    )

    fun status(context: Context): Status {
        val prefs = context.prefs()
        return Status(
            verdict = prefs.getString("verdict", null),
            verdictAt = prefs.getLong("verdict_at", 0),
            here = prefs.getString("here", null),
            station = prefs.getString("synced_station", null),
            location = prefs.getString("synced_location", null),
            syncedAt = prefs.getLong("synced_at", 0),
            needsSync = prefs.getBoolean("needs_sync", true),
        )
    }

    /** Makes the next check read the watch, whichever check that is. */
    fun requireSync(context: Context) =
        context.prefs().edit().putBoolean("needs_sync", true).remove("missed_zone").apply()

    /** Lets the next quarter check look for a watch that was out of range: the user has the app open. */
    fun lookAgain(context: Context) = context.prefs().edit().remove("missed_zone").apply()

    /**
     * A quarter check opens the watch only when the place or time zone changed or the last sync failed, but does not
     * look again for a watch that was out of range. A full check always opens it, which finds what G-SHOCK MOVE
     * changed in between.
     */
    suspend fun check(context: Context, full: Boolean, reason: String) {
        if (reason != BY_HAND && reason != RETRY_BY_HAND && !AppSettings.autoSync(context)) return
        val now = System.currentTimeMillis()
        logGap(context, now)
        if (full) FileLog.i("phone: ${PhoneState.summary(context)}")
        val place = locate(context, gpsTimeoutMillis = if (full) FULL_GPS_MILLIS else QUARTER_GPS_MILLIS)

        val clock = ClockTarget(homeCity(context), AppSettings.world(context), SyncTarget.location(context))
        val zones = "${zoneKey()}, ${clock.home}, ${clock.world.city}"
        if (!full && !needsSync(context, zones)) {
            return finish(context, reason, "nothing changed, watch not read", place)
        }

        requireSync(context)
        if (clock.home == null) FileLog.i("no Casio city for ${TimeZone.getDefault().id}, home time is left alone")
        val station = SyncTarget.station(context)
        val changes = try {
            WatchSession.use(context) { link -> correct(context, link, clock, station, now) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: WatchNotFound) {
            context.prefs().edit().putString("missed_zone", zones).apply()
            return finish(context, reason, e.message!!, place)
        } catch (e: Exception) {
            return finish(context, reason, "error: $e", place, retry = true)
        }
        if (changes == null) {
            return finish(context, reason, "the watch did not answer or did not take the change", place, retry = true)
        }
        saveSynced(context, zones, station, clock.location)
        val verdict = if (changes.isEmpty()) "watch is right" else "watch corrected: ${changes.joinToString()}"
        finish(context, reason, verdict, place)
    }

    private fun logGap(context: Context, now: Long) {
        val gapMinutes = (now - context.prefs().getLong("checked_at", now)) / 60_000
        if (gapMinutes > MAX_GAP_MINUTES) FileLog.i("no check ran for $gapMinutes min")
        context.prefs().edit().putLong("checked_at", now).apply()
    }

    /** Finds the phone, updates the target, and returns a description for the log. */
    private suspend fun locate(context: Context, gpsTimeoutMillis: Long): String {
        val here = CurrentLocation.find(context, MAX_LOCATION_AGE_MILLIS, gpsTimeoutMillis)
            ?: return "location not found"
        val place = CurrentLocation.describe(here)
        context.prefs().edit().putString("here", place).apply()
        if (SyncTarget.update(context, here)) requireSync(context)
        return place
    }

    /** Casio's city for the phone's time zone, under the name of the city nearby. */
    private fun homeCity(context: Context): WatchCity? {
        val city = CasioZones.find(context) ?: return null
        val here = SyncTarget.location(context) ?: return city
        return city.copy(name = CityName.lookup(context, here.latitude, here.longitude))
    }

    private fun needsSync(context: Context, zones: String): Boolean {
        val prefs = context.prefs()
        if (zones == prefs.getString("missed_zone", null)) return false
        return prefs.getBoolean("needs_sync", true) || zones != prefs.getString("synced_zone", null)
    }

    /**
     * Returns what was corrected, or null when something failed. Every part runs even when an earlier one failed.
     */
    private suspend fun correct(
        context: Context,
        link: WatchLink,
        clock: ClockTarget,
        station: TidePort?,
        now: Long,
    ): List<String>? {
        val clockChanges = correctClock(context, link, clock, now)
        val stationChanges = if (station == null) emptyList() else correctStation(context, link, station)
        val settingsSent = SettingsStore.sendPending(context, link)
        if (isDayOld(StepLog.triedAt(context), now)) readSteps(context, link)
        if (clockChanges == null || stationChanges == null || !settingsSent) return null
        return clockChanges + stationChanges
    }

    /** The clock drifts, so it is set once a day even when all else is right. */
    private suspend fun correctClock(context: Context, link: WatchLink, target: ClockTarget, now: Long): List<String>? {
        val setClock = isDayOld(context.prefs().getLong("clock_at", 0), now)
        val changes = ClockSync.sync(link, target, setClock) ?: return null
        if (changes.isNotEmpty()) context.prefs().edit().putLong("clock_at", now).apply()
        return changes
    }

    private suspend fun correctStation(context: Context, link: WatchLink, station: TidePort): List<String>? {
        if (TideTransfer.isSelected(link, station.id)) return emptyList()
        FileLog.i("uploading station ${station.name} (${station.id})")
        val taken = TideTransfer.upload(link, station, SyncTarget.stationZone(context))
        return if (taken) listOf("station ${station.name}") else null
    }

    /** Extra data: a failure here must not mark the sync as failed. */
    private suspend fun readSteps(context: Context, link: WatchLink) {
        try {
            StepLog.fetch(context, link)
        } catch (e: TimeoutCancellationException) {
            FileLog.i("steps: $e")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            FileLog.i("steps: $e")
        }
    }

    /** Also true for a time in the future, left by a clock that was set back. */
    private fun isDayOld(millis: Long, now: Long) = now - millis !in 0..DAY_MILLIS

    private fun saveSynced(context: Context, zones: String, station: TidePort?, location: Location?) {
        val place = location?.let { "%.4f, %.4f".format(Locale.ROOT, it.latitude, it.longitude) }
        context.prefs().edit()
            .putBoolean("needs_sync", false)
            .putString("synced_zone", zones)
            .putString("synced_station", station?.name)
            .putString("synced_location", place)
            .putLong("synced_at", System.currentTimeMillis())
            .apply()
    }

    fun onFailure(context: Context, reason: String, cause: Exception) =
        finish(context, reason, "error: $cause", "before the watch was read")

    /** A write cut off midway leaves the city names blank, so [retry] tries once more before the next quarter. */
    private fun finish(context: Context, reason: String, verdict: String, place: String, retry: Boolean = false) {
        FileLog.i("check ($reason): $verdict; $place")
        context.prefs().edit()
            .putString("verdict", verdict)
            .putLong("verdict_at", System.currentTimeMillis())
            .apply()
        finished.update { it + 1 }
        if (retry && reason != RETRY && reason != RETRY_BY_HAND) {
            val next = if (reason == BY_HAND) RETRY_BY_HAND else RETRY
            SyncJob.request(context, full = true, reason = next, delayMillis = RETRY_DELAY_MILLIS)
        }
    }

    /** Changes with the time zone and when daylight saving starts or ends. */
    private fun zoneKey(): String {
        val zone = TimeZone.getDefault()
        return "${zone.id} ${zone.getOffset(System.currentTimeMillis())}"
    }

    private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
