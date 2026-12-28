package com.thinh.gshockgeo

import android.content.Context
import android.location.Location

/**
 * The place the watch should be set to. The watch always gets a station of our own: named after the city, at the
 * phone's location (the watch takes sunrise and sunset from it), with the nearest tide station's tide, or none inland.
 */
object SyncTarget {
    private const val PREFS = "sync"
    private const val LAT = "target_lat"
    private const val LON = "target_lon"
    private const val TIME = "target_time"
    private const val PORT = "target_port"
    private const val NO_PORT = 0

    // The watch shows whole minutes; at 21°N, 30 km east or west moves sunrise about 1 minute.
    private const val MIN_SUN_SHIFT_MINUTES = 2.0

    // G-SHOCK MOVE writes its own fix, metres away from ours. Compared by distance: in polar day or night
    // there is no sunrise to compare.
    private const val SAME_PLACE_METERS = 5_000f

    // Casio's station ids run 864-3364; ours sit above them.
    private const val FIRST_OWN_ID = 4000
    private const val OWN_IDS = 60_000

    /** Null before the phone was ever located. */
    fun location(context: Context): Location? {
        val prefs = context.prefs()
        val lat = prefs.getString(LAT, null) ?: return null
        val lon = prefs.getString(LON, null) ?: return null
        return Location("target").apply {
            latitude = lat.toDouble()
            longitude = lon.toDouble()
            time = prefs.getLong(TIME, 0)
        }
    }

    /** Takes over the phone's location where it matters. Returns true when the watch needs a sync for it. */
    fun update(context: Context, here: Location): Boolean {
        val moved = updateLocation(context, here)
        val portChanged = updatePort(context, here)
        return moved || portChanged
    }

    private fun updateLocation(context: Context, here: Location): Boolean {
        val current = location(context)
        if (current != null) {
            val shift = SunTimes.shiftMinutes(current.latitude, current.longitude, here.latitude, here.longitude)
            if (shift < MIN_SUN_SHIFT_MINUTES || current.distanceTo(here) < SAME_PLACE_METERS) return false
            FileLog.i("new sun location, shift ${"%.1f".format(shift)} min")
        } else {
            FileLog.i("first sun location")
        }
        context.prefs().edit()
            .putString(LAT, here.latitude.toString())
            .putString(LON, here.longitude.toString())
            .putLong(TIME, here.time)
            .apply()
        return true
    }

    private fun updatePort(context: Context, here: Location): Boolean {
        val portId = TidePorts.inReach(context, here.latitude, here.longitude)?.id ?: NO_PORT
        if (portId == portId(context)) return false
        FileLog.i("new tide port $portId")
        context.prefs().edit().putInt(PORT, portId).apply()
        return true
    }

    private fun portId(context: Context): Int = context.prefs().getInt(PORT, NO_PORT)

    /**
     * The station the watch should hold. Its id is derived from the record, so a changed city, position
     * or tide shows up as a different id in the watch's tide settings and triggers a new upload.
     */
    fun station(context: Context): TidePort? {
        val here = location(context) ?: return null
        val name = CityName.lookup(context, here.latitude, here.longitude)
        val port = TidePorts.byId(context, portId(context))

        fun withId(id: Int): TidePort = port?.relocated(id, name, here.latitude, here.longitude)
            ?: TidePort.flat(id, name, here.latitude, here.longitude)

        val contents = withId(0).record(stationZone(context)).contentHashCode()
        return withId(FIRST_OWN_ID + Math.floorMod(contents, OWN_IDS))
    }

    fun stationZone(context: Context): ZoneRule = CasioZones.find(context)?.zone ?: ZoneRule.currentOffset()

    /** Whether the watch's location is near enough to the wanted one to leave it alone. */
    fun isSamePlace(wanted: Location, held: Position): Boolean {
        val meters = FloatArray(1)
        Location.distanceBetween(held.latitude, held.longitude, wanted.latitude, wanted.longitude, meters)
        return meters[0] < SAME_PLACE_METERS
    }

    private fun Context.prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
