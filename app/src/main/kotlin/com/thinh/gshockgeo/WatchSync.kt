package com.thinh.gshockgeo

import android.content.Context
import android.content.SharedPreferences
import android.location.Location
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import java.util.Locale
import java.util.TimeZone

/**
 * Decides what the watch should hold and makes the watch match. The watch always gets a station of our
 * own: named after the city, at the phone's location (the watch takes sunrise/sunset from it), with the
 * nearest tide station's tide, or no tide inland.
 */
object WatchSync {
    private const val PREFS = "sync"
    // The watch shows whole minutes; at 21°N, 30 km east or west moves sunrise about 1 minute.
    private const val MIN_SUN_SHIFT_MINUTES = 2.0
    // G-SHOCK MOVE writes its own fix, metres away from ours. Compared by distance: in polar day or night
    // there is no sunrise to compare.
    private const val SAME_PLACE_METERS = 5_000f
    // Stations are sparse: some beach towns' nearest station is 80 km up the coast.
    const val PORT_RADIUS_METERS = 100_000f
    private const val NO_PORT = 0
    // Casio's station ids run 864-3364; ours sit above them.
    private const val FIRST_OWN_ID = 4000
    private const val OWN_IDS = 60_000
    private const val MAX_AGE_MILLIS = 10 * 60_000L
    // A cold GPS start can take over a minute; soon after one, a fix takes seconds.
    private const val FULL_GPS_MILLIS = 120_000L
    private const val QUARTER_GPS_MILLIS = 30_000L
    private const val MAX_GAP_MINUTES = 20
    private const val RETRY = "retry"
    /** The check the user asks for; it runs with auto sync off too. */
    const val BY_HAND = "button"
    private const val CLOCK_MILLIS = 24 * 60 * 60_000L
    private const val STEPS_MILLIS = 24 * 60 * 60_000L
    private const val RETRY_DELAY_MILLIS = 60_000L

    class Status(
        val verdict: String?, val verdictAt: Long, val here: String?, val hereAt: Long,
        val station: String?, val location: String?, val syncedAt: Long, val needsSync: Boolean,
    )

    fun target(context: Context): Location? = context.prefs().readLocation("target")
    fun targetPortId(context: Context): Int = context.prefs().getInt("target_port", 0)

    /** Returns true when the watch needs a sync for this location. */
    private fun onLocation(context: Context, here: Location): Boolean {
        var changed = false
        val current = target(context)
        val shift = current?.let { SunTimes.shiftMinutes(it.latitude, it.longitude, here.latitude, here.longitude) }
        val samePlace = current != null && current.distanceTo(here) < SAME_PLACE_METERS
        if (shift == null || shift >= MIN_SUN_SHIFT_MINUTES && !samePlace) {
            FileLog.i("new sun location, shift ${shift?.let { "%.1f".format(it) } ?: "n/a"} min")
            context.prefs().writeLocation("target", here)
            changed = true
        }
        val portId = choosePort(context, here)
        if (portId != targetPortId(context)) {
            FileLog.i("new tide port $portId")
            context.prefs().edit().putInt("target_port", portId).apply()
            changed = true
        }
        return changed
    }

    private fun choosePort(context: Context, here: Location): Int {
        val (nearest, distance) = TidePorts.nearest(context, here.latitude, here.longitude) ?: return NO_PORT
        return if (distance <= PORT_RADIUS_METERS) nearest.id else NO_PORT
    }

    /**
     * The station the watch should hold. Its id is derived from the record, so a changed city, position
     * or tide shows up as a different id in the watch's tide settings and triggers a new upload.
     */
    fun station(context: Context): TidePort? {
        val location = target(context) ?: return null
        val name = CityName.lookup(context, location.latitude, location.longitude)
        val port = TidePorts.byId(context, targetPortId(context))
        val draft = port?.relocated(0, name, location.latitude, location.longitude)
            ?: TidePort.flat(0, name, location.latitude, location.longitude)
        val id = FIRST_OWN_ID + Math.floorMod(draft.record(stationZone(context)).contentHashCode(), OWN_IDS)
        return port?.relocated(id, name, location.latitude, location.longitude)
            ?: TidePort.flat(id, name, location.latitude, location.longitude)
    }

    /**
     * One check: finds the phone, then reads the watch and writes what differs. A quarter check opens the
     * watch only when the place or time zone changed or the last sync failed. A full check always opens it,
     * which finds what G-SHOCK MOVE changed in between.
     */
    suspend fun check(context: Context, full: Boolean, reason: String) {
        if (reason != BY_HAND && !AppSettings.autoSync(context)) return
        val prefs = context.prefs()
        val now = System.currentTimeMillis()
        val lastCheck = prefs.getLong("checked_at", now)
        val gapMinutes = (now - lastCheck) / 60_000
        if (gapMinutes > MAX_GAP_MINUTES) FileLog.i("no check ran for $gapMinutes min")
        prefs.edit().putLong("checked_at", now).apply()
        if (full) FileLog.i("phone: ${PhoneState.summary(context)}")

        val here = CurrentLocation.find(
            context,
            maxAgeMillis = MAX_AGE_MILLIS,
            gpsTimeoutMillis = if (full) FULL_GPS_MILLIS else QUARTER_GPS_MILLIS,
        )
        val place = here?.let(CurrentLocation::describe) ?: "location not found"
        if (here != null) {
            prefs.edit().putString("here", place).putLong("here_at", here.time).apply()
            if (onLocation(context, here)) prefs.edit().putBoolean("needs_sync", true).apply()
        }
        val home = CasioZones.find(context)?.let { city -> target(context)?.let { city.copy(name = CityName.lookup(context, it.latitude, it.longitude)) } ?: city }
        val (world, worldZone) = AppSettings.world(context)
        val zone = "${zoneKey()}, $home, $world"
        val needsSync = prefs.getBoolean("needs_sync", true) || zone != prefs.getString("synced_zone", null)
        if (!full && !needsSync) return finish(context, reason, "nothing changed, watch not read", place)

        prefs.edit().putBoolean("needs_sync", true).apply()
        val location = target(context)
        val station = station(context)
        if (home == null) FileLog.i("no Casio city for ${TimeZone.getDefault().id}, home time is left alone")
        val changes = mutableListOf<String>()
        val ok = try {
            WatchSession.use(context) { link ->
                val clockDue = now - prefs.getLong("clock_at", 0) !in 0..CLOCK_MILLIS
                val clockOk = syncClock(link, home, world, worldZone, location, clockDue, changes)
                if (clockOk && changes.isNotEmpty()) prefs.edit().putLong("clock_at", now).apply()
                val stationOk = station == null || syncStation(link, station, stationZone(context), changes)
                val settingsOk = SettingsStore.sendPending(context, link)
                if (now - StepLog.triedAt(context) !in 0..STEPS_MILLIS) readSteps(context, link)
                clockOk && stationOk && settingsOk
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: WatchNotFound) {
            if (WatchSession.pairedWatch(context) == null) return finish(context, reason, e.message!!, place)
            return finishFailed(context, reason, e.message!!, place)
        } catch (e: Exception) {
            return finishFailed(context, reason, "error: $e", place)
        }
        if (!ok) return finishFailed(context, reason, "the watch did not answer or did not take the change", place)
        prefs.edit().putBoolean("needs_sync", false)
            .putString("synced_zone", zone)
            .putString("synced_station", station?.name)
            .putString("synced_location", location?.let { "%.4f, %.4f".format(Locale.ROOT, it.latitude, it.longitude) })
            .putLong("synced_at", System.currentTimeMillis())
            .apply()
        finish(context, reason, if (changes.isEmpty()) "watch is right" else "watch corrected: ${changes.joinToString()}", place)
    }

    /** Extra data: a failure here must not mark the sync as failed. */
    private suspend fun readSteps(context: Context, link: WatchLink) {
        try {
            StepLog.fetch(context, link)
        } catch (e: TimeoutCancellationException) {
            FileLog.i("steps: $e")
        } catch (e: IllegalStateException) {
            if (e is CancellationException) throw e
            FileLog.i("steps: $e")
        }
    }

    /** A write cut off midway leaves the city names blank, so one more try follows before the next quarter. */
    private fun finishFailed(context: Context, reason: String, verdict: String, place: String) {
        finish(context, reason, verdict, place)
        if (reason != RETRY) SyncJob.request(context, full = true, reason = RETRY, delayMillis = RETRY_DELAY_MILLIS)
    }

    /** Makes the next check read the watch, whichever check that is. */
    fun requireSync(context: Context) = context.prefs().edit().putBoolean("needs_sync", true).apply()

    fun onFailure(context: Context, reason: String, cause: Exception) = finish(context, reason, "error: $cause", "before the watch was read")

    private fun finish(context: Context, reason: String, verdict: String, place: String) {
        FileLog.i("check ($reason): $verdict; $place")
        context.prefs().edit().putString("verdict", verdict).putLong("verdict_at", System.currentTimeMillis()).apply()
    }

    fun status(context: Context): Status = context.prefs().run {
        Status(
            verdict = getString("verdict", null), verdictAt = getLong("verdict_at", 0),
            here = getString("here", null), hereAt = getLong("here_at", 0),
            station = getString("synced_station", null), location = getString("synced_location", null), syncedAt = getLong("synced_at", 0),
            needsSync = getBoolean("needs_sync", true),
        )
    }

    /** Changes with the time zone and when daylight saving starts or ends. */
    private fun zoneKey() = TimeZone.getDefault().let { "${it.id} ${it.getOffset(System.currentTimeMillis())}" }

    private fun stationZone(context: Context) = CasioZones.find(context)?.zone ?: ZoneRule.currentOffset()

    /**
     * Location and both time slots, in the official app's order: 1D, 1E, 24, 1F, time. The watch blanks both
     * names (`ff`, shown as ???) on a 1D/1E write and drops a lone 24, so every frame is written every time.
     */
    private suspend fun syncClock(
        link: WatchLink, home: WatchCity?, world: WatchCity, worldZone: TimeZone, location: Location?, clockDue: Boolean, changes: MutableList<String>,
    ): Boolean {
        fun differences(clock: WatchClock) = clock.differences(home, world, isHeld(location, clock.location))
        val before = link.readClock() ?: return false
        val wrong = differences(before) + listOfNotNull("clock".takeIf { clockDue })
        if (wrong.isEmpty()) return true
        FileLog.i("watch had $before")
        val homeZone = home?.zoneFrame(WatchProtocol.HOME_TIME) ?: link.readHomeZone() ?: return false
        val homeName = when {
            home != null -> home.nameFrame(WatchProtocol.HOME_TIME)
            before.homeNamed -> before.homeName
            else -> WatchProtocol.nameFrame(WatchProtocol.HOME_TIME, CityName.ofZone(TimeZone.getDefault()))
        }
        link.write(before.dstStateFor(home, world, TimeZone.getDefault(), System.currentTimeMillis(), worldZone))
        link.write(homeZone)
        link.write(world.zoneFrame(WatchProtocol.WORLD_TIME))
        // The time write below erases a location that is not written again.
        val position = location?.let { it.latitude to it.longitude } ?: before.location
        position?.let { (lat, lon) -> link.write(WatchProtocol.locationFrame(lat, lon)) }
        link.write(homeName)
        link.write(world.nameFrame(WatchProtocol.WORLD_TIME))
        link.write(WatchProtocol.timeFrame())
        val after = link.readClock() ?: return false
        FileLog.i("watch now $after")
        changes += wrong
        return differences(after).isEmpty()
    }

    /** Read without a time write: a time write on its own erases the location. */
    private suspend fun WatchLink.readClock(): WatchClock? {
        val dstState = read(byteArrayOf(WatchProtocol.CLASS_DST_STATE)) ?: return null
        if (dstState.size < 9) return null.also { FileLog.i("unexpected DST state ${dstState.hex()}") }
        val homeName = read(byteArrayOf(WatchProtocol.CLASS_CITY_NAME, WatchProtocol.HOME_TIME)) ?: return null
        val worldName = read(byteArrayOf(WatchProtocol.CLASS_CITY_NAME, WatchProtocol.WORLD_TIME)) ?: return null
        val location = read(byteArrayOf(WatchProtocol.CLASS_LOCATION, WatchProtocol.HOME_TIME)) ?: return null
        return WatchClock(dstState, homeName, worldName, WatchProtocol.parseLocation(location))
    }

    /**
     * The home 1E frame. The watch answers 1E reads in slot order whatever index is asked; a time write
     * starts the order over. That write also erases the location, so the caller must write it afterwards.
     */
    private suspend fun WatchLink.readHomeZone(): ByteArray? {
        write(WatchProtocol.timeFrame())
        return read(byteArrayOf(WatchProtocol.CLASS_ZONE, WatchProtocol.HOME_TIME))
    }

    private suspend fun syncStation(link: WatchLink, station: TidePort, zone: ZoneRule, changes: MutableList<String>): Boolean {
        val settings = link.read(byteArrayOf(WatchProtocol.CLASS_TIDE, WatchProtocol.TIDE_SETTINGS_UNIT))
        if (settings != null && TideTransfer.isSelected(settings, station.id)) return true
        FileLog.i("uploading station ${station.name} (${station.id})")
        changes += "station ${station.name}"
        return TideTransfer.upload(link, station, zone)
    }

    private fun isHeld(wanted: Location?, stored: Pair<Double, Double>?) = wanted == null ||
        stored != null && distanceMeters(stored.first, stored.second, wanted) < SAME_PLACE_METERS

    private fun distanceMeters(lat: Double, lon: Double, to: Location): Float =
        FloatArray(1).also { Location.distanceBetween(lat, lon, to.latitude, to.longitude, it) }[0]

    private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun SharedPreferences.readLocation(key: String): Location? {
        if (!contains("${key}_lat")) return null
        return Location(key).apply {
            latitude = getString("${key}_lat", null)!!.toDouble()
            longitude = getString("${key}_lon", null)!!.toDouble()
            time = getLong("${key}_time", 0)
        }
    }

    private fun SharedPreferences.writeLocation(key: String, location: Location) =
        edit().putString("${key}_lat", location.latitude.toString())
            .putString("${key}_lon", location.longitude.toString())
            .putLong("${key}_time", location.time)
            .apply()
}
