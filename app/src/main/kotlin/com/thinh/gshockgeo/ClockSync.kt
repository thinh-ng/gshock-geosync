package com.thinh.gshockgeo

import android.location.Location
import java.time.LocalDateTime
import java.util.TimeZone
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlin.time.toJavaDuration

/** Null [home] means Casio's table could not be read; home time is then left alone. */
class ClockTarget(val home: WatchCity?, val world: WorldTime, val location: Location?)

/** Sets the watch's time, both cities and the location. */
object ClockSync {
    private val MAX_ROUND_TRIP = 1.seconds

    /**
     * Returns what was wrong and is now right, or null when the watch did not answer or did not take it.
     * With [setClock] the time is written even when nothing else differs.
     */
    suspend fun sync(link: WatchLink, target: ClockTarget, setClock: Boolean): List<String>? {
        val before = readClock(link) ?: return null
        val wrong = differences(before, target) + if (setClock) listOf("clock") else emptyList()
        if (wrong.isEmpty()) return wrong
        FileLog.i("watch had $before")
        if (!write(link, target, before)) return null
        val after = readClock(link) ?: return null
        FileLog.i("watch now $after")
        return wrong.takeIf { differences(after, target).isEmpty() }
    }

    private fun differences(clock: WatchClock, target: ClockTarget): List<String> {
        val held = clock.location
        val locationHeld = target.location == null || (held != null && SyncTarget.isSamePlace(target.location, held))
        return clock.differences(target.home, target.world.city, locationHeld)
    }

    /**
     * Location and both time slots, in the official app's order: 1D, 1E, 24, 1F, time. The watch blanks both
     * names (`ff`, shown as ???) on a 1D/1E write and drops a lone 24, so every frame is written every time.
     */
    private suspend fun write(link: WatchLink, target: ClockTarget, before: WatchClock): Boolean {
        val home = target.home
        val world = target.world.city
        val zone = TimeZone.getDefault()
        val homeZone = home?.zoneFrame(WatchProtocol.HOME_TIME) ?: readHomeZone(link) ?: return false
        // The time write below erases a location that is not written again.
        val position = target.location?.let { Position(it.latitude, it.longitude) } ?: before.location

        link.write(before.dstStateFor(home, world, zone, System.currentTimeMillis(), target.world.zone))
        link.write(homeZone)
        link.write(world.zoneFrame(WatchProtocol.WORLD_TIME))
        if (position != null) link.write(WatchProtocol.locationFrame(position))
        link.write(homeName(home, before, zone))
        // The link carries messages on a slow beat, so the time is old by half a round trip when it arrives. A longer
        // one was a stall, which says nothing about the next.
        val roundTrip = measureTime { link.write(world.nameFrame(WatchProtocol.WORLD_TIME)) }
            .coerceAtMost(MAX_ROUND_TRIP)
        link.write(WatchProtocol.timeFrame(LocalDateTime.now().plus((roundTrip / 2).toJavaDuration())))
        return true
    }

    private fun homeName(home: WatchCity?, before: WatchClock, zone: TimeZone): ByteArray = when {
        home != null -> home.nameFrame(WatchProtocol.HOME_TIME)
        before.homeNamed -> before.homeName
        else -> WatchProtocol.nameFrame(WatchProtocol.HOME_TIME, CityName.ofZone(zone))
    }

    /** Read without a time write: a time write on its own erases the location. */
    private suspend fun readClock(link: WatchLink): WatchClock? {
        val dstState = link.read(byteArrayOf(WatchProtocol.CLASS_DST_STATE)) ?: return null
        if (dstState.size < WatchClock.DST_STATE_BYTES) {
            FileLog.i("unexpected DST state ${dstState.hex()}")
            return null
        }
        val homeName = link.read(byteArrayOf(WatchProtocol.CLASS_CITY_NAME, WatchProtocol.HOME_TIME)) ?: return null
        val worldName = link.read(byteArrayOf(WatchProtocol.CLASS_CITY_NAME, WatchProtocol.WORLD_TIME)) ?: return null
        val location = link.read(byteArrayOf(WatchProtocol.CLASS_LOCATION, WatchProtocol.HOME_TIME)) ?: return null
        return WatchClock(dstState, homeName, worldName, WatchProtocol.parseLocation(location))
    }

    /**
     * The home 1E frame. The watch answers 1E reads in slot order whatever index is asked; a time write
     * starts the order over. That write also erases the location, so the caller must write it afterwards.
     */
    private suspend fun readHomeZone(link: WatchLink): ByteArray? {
        link.write(WatchProtocol.timeFrame())
        return link.read(byteArrayOf(WatchProtocol.CLASS_ZONE, WatchProtocol.HOME_TIME))
    }
}
