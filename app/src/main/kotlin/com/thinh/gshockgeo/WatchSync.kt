package com.thinh.gshockgeo

import android.content.Context
import android.content.SharedPreferences
import android.location.Location
import java.time.ZoneId

/**
 * Decides what the watch should hold and makes the watch match. The watch always gets a station of our
 * own: named after the city, at the phone's location (the watch takes sunrise/sunset from it), with the
 * nearest tide station's tide, or no tide inland.
 * The sync reads the watch first and writes only what differs, so it also repairs the watch after
 * G-SHOCK MOVE rewrites it on reconnect.
 */
object WatchSync {
    private const val PREFS = "sync"
    // The watch shows whole minutes; at 21°N, 30 km east or west moves sunrise about 1 minute.
    private const val MIN_SUN_SHIFT_MINUTES = 2.0
    // Stations are sparse: some beach towns' nearest station is 80 km up the coast.
    private const val PORT_RADIUS_METERS = 100_000f
    private const val NO_PORT = 0
    // Casio's station ids run 864-3364; ours sit above them.
    private const val FIRST_OWN_ID = 4000
    private const val OWN_IDS = 60_000

    fun target(context: Context): Location? = context.prefs().readLocation("target")
    fun targetPortId(context: Context): Int = context.prefs().getInt("target_port", 0)
    fun lastSynced(context: Context): Long = context.prefs().getLong("synced_at", 0)

    /** Returns true when the watch needs a sync for this location. */
    fun onLocation(context: Context, here: Location): Boolean {
        var changed = false
        val current = target(context)
        val shift = current?.let { SunTimes.shiftMinutes(it.latitude, it.longitude, here.latitude, here.longitude) }
        if (shift == null || shift >= MIN_SUN_SHIFT_MINUTES) {
            FileLog.i(context, "new sun location, shift ${shift?.let { "%.1f".format(it) } ?: "n/a"} min")
            context.prefs().writeLocation("target", here)
            changed = true
        }
        val portId = choosePort(context, here)
        if (portId != targetPortId(context)) {
            FileLog.i(context, "new tide port $portId")
            context.prefs().edit().putInt("target_port", portId).apply()
            changed = true
        }
        return changed
    }

    /** Debug builds: forces a port so an upload can be tested without travelling. */
    fun setTargetPort(context: Context, id: Int) = context.prefs().edit().putInt("target_port", id).apply()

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
        val id = FIRST_OWN_ID + Math.floorMod(draft.record().contentHashCode(), OWN_IDS)
        return port?.relocated(id, name, location.latitude, location.longitude)
            ?: TidePort.flat(id, name, location.latitude, location.longitude)
    }

    /** NO_LOCATION: the watch matches the last known place, but where the phone is now is unknown. */
    enum class Outcome { DONE, NO_LOCATION, FAILED }

    /** Brings the watch in line with the targets. */
    suspend fun sync(context: Context): Outcome {
        // Location updates have gone silent before, so every sync renews them and looks for itself.
        SyncReceiver.register(context)
        val here = CurrentLocation.find(context)
        here?.let { onLocation(context, it) }
        val location = target(context)
        val station = station(context)
        val device = WatchLink.findWatch(context)
            ?: return Outcome.FAILED.also { FileLog.i(context, "watch not connected to G-SHOCK MOVE, retrying later") }
        val ok = WatchLink.use(context, device) { link ->
            val clockOk = syncClock(context, link, WorldCity.forZone(ZoneId.systemDefault()), location)
            val tideOk = station == null || syncTide(context, link, station)
            clockOk && tideOk
        }
        if (!ok) return Outcome.FAILED
        context.prefs().edit().putLong("synced_at", System.currentTimeMillis()).apply()
        return if (here == null) Outcome.NO_LOCATION else Outcome.DONE
    }

    /**
     * Location and both time slots, in the official app's order: 1D, 1E, 24, 1F, time. The watch blanks both
     * names (`ff`, shown as ???) on a 1D/1E write and drops a lone 24, so every frame is written every time.
     */
    private suspend fun syncClock(context: Context, link: WatchLink, city: WorldCity, location: Location?): Boolean {
        val (homeZone, worldZone) = link.readZones() ?: return false
        val homeName = link.readName(WatchProtocol.HOME_TIME) ?: return false
        val worldName = link.readName(WatchProtocol.WORLD_TIME) ?: return false
        val homeNamed = !isBlankName(homeName)
        if (homeNamed && city.isHeld(worldZone, worldName) && isHeld(location, link.readLocation())) return true
        FileLog.i(context, "setting world time ${city.name}, location ${location?.latitude},${location?.longitude}; " +
            "was ${homeName.hex()} | ${worldZone.hex()} | ${worldName.hex()}")
        val dstState = link.read(byteArrayOf(WatchProtocol.CLASS_DST_STATE)) ?: return false
        // Slot 1's city id sits at bytes 7-8: `1d 00 01 02 02 5a 76 00 00 ff ...`.
        if (dstState.size < 9) return false.also { FileLog.i(context, "unexpected DST state ${dstState.hex()}") }
        link.write(dstState.copyOf().also {
            it[7] = city.id.toByte()
            it[8] = (city.id shr 8).toByte()
        })
        link.write(homeZone)
        link.write(city.zoneFrame())
        location?.let { link.write(WatchProtocol.locationFrame(it.latitude, it.longitude)) }
        link.write(if (homeNamed) homeName else WatchProtocol.nameFrame(WatchProtocol.HOME_TIME, zoneCityName(ZoneId.systemDefault())))
        link.write(city.nameFrame())
        val (_, storedZone) = link.readZones() ?: return false
        val storedHomeName = link.readName(WatchProtocol.HOME_TIME) ?: return false
        val storedWorldName = link.readName(WatchProtocol.WORLD_TIME) ?: return false
        val storedLocation = link.readLocation()
        FileLog.i(context, "watch now ${storedHomeName.hex()} | ${storedZone.hex()} | ${storedWorldName.hex()} | $storedLocation")
        return !isBlankName(storedHomeName) && city.isHeld(storedZone, storedWorldName) && isHeld(location, storedLocation)
    }

    private fun isBlankName(frame: ByteArray) = frame.drop(2).all { it == 0xFF.toByte() || it == 0.toByte() }

    /** "Asia/Shanghai" -> "SHANGHAI", as G-SHOCK MOVE names home time. */
    private fun zoneCityName(zone: ZoneId) = CityName.toWatchText(zone.id.substringAfterLast('/').replace('_', ' '))

    private suspend fun WatchLink.readName(slot: Byte) = read(byteArrayOf(WatchProtocol.CLASS_CITY_NAME, slot))

    /**
     * Home and world 1E frames. The watch answers 1E reads in slot order whatever index is asked, then
     * `ff 81 1e`; a time write starts the order over.
     */
    private suspend fun WatchLink.readZones(): Pair<ByteArray, ByteArray>? {
        write(WatchProtocol.timeFrame())
        val home = read(byteArrayOf(WatchProtocol.CLASS_ZONE, WatchProtocol.HOME_TIME)) ?: return null
        val world = read(byteArrayOf(WatchProtocol.CLASS_ZONE, WatchProtocol.WORLD_TIME)) ?: return null
        return home to world
    }

    private suspend fun syncTide(context: Context, link: WatchLink, port: TidePort): Boolean {
        val settings = link.read(byteArrayOf(WatchProtocol.CLASS_TIDE, WatchProtocol.TIDE_SETTINGS_UNIT))
        if (settings != null && TideTransfer.isSelected(settings, port.id)) return true
        FileLog.i(context, "uploading station ${port.name} (${port.id})")
        return TideTransfer.upload(link, port)
    }

    private suspend fun WatchLink.readLocation() =
        read(byteArrayOf(WatchProtocol.CLASS_LOCATION, WatchProtocol.HOME_TIME))?.let(WatchProtocol::parseLocation)

    private fun isHeld(wanted: Location?, stored: Pair<Double, Double>?) = wanted == null ||
        stored != null && Math.abs(stored.first - wanted.latitude) < 1e-6 && Math.abs(stored.second - wanted.longitude) < 1e-6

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
