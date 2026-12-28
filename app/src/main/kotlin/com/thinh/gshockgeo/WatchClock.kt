package com.thinh.gshockgeo

import java.util.Date
import java.util.TimeZone

/** What the watch holds for its two time slots, and how that differs from what it should hold. */
class WatchClock(val dstState: ByteArray, val homeName: ByteArray, val worldName: ByteArray, val location: Position?) {
    private val homeId = cityId(HOME_ID)
    private val worldId = cityId(WORLD_ID)

    /** False when the watch has blanked the name. */
    val homeNamed: Boolean = homeName.drop(2).any { it != 0xFF.toByte() && it != 0.toByte() }

    /** Null [home] means Casio's table could not be read; home time is then left to G-SHOCK MOVE. */
    fun differences(home: WatchCity?, world: WatchCity, locationHeld: Boolean): List<String> {
        val homeHeld = homeNamed && (home == null || holds(home, homeId, homeName, WatchProtocol.HOME_TIME))
        val worldHeld = holds(world, worldId, worldName, WatchProtocol.WORLD_TIME)
        return buildList {
            if (!homeHeld) add("home time")
            if (!worldHeld) add("world time")
            if (!locationHeld) add("location")
            if (!daylightSavingHeld(home, HOME_DST) || !daylightSavingHeld(world, WORLD_DST)) add("daylight saving")
        }
    }

    private fun holds(city: WatchCity, id: Int, name: ByteArray, slot: Byte): Boolean =
        id == city.id && name.contentEquals(city.nameFrame(slot))

    /** Checked only without a rule: with one, the watch may change the state itself. */
    private fun daylightSavingHeld(city: WatchCity?, at: Int): Boolean =
        city == null || city.zone.dstRule != 0 || dstState[at] == DST_AUTO

    /** The `1d` frame that moves the watch to these cities. */
    fun dstStateFor(
        home: WatchCity?,
        world: WatchCity,
        zone: TimeZone,
        now: Long,
        worldZone: TimeZone = zone,
    ): ByteArray {
        val state = dstState.copyOf()
        if (home != null) {
            state[HOME_DST] = daylightSaving(home, zone, now)
            state.setCityId(HOME_ID, home.id)
        }
        state[WORLD_DST] = daylightSaving(world, worldZone, now)
        state.setCityId(WORLD_ID, world.id)
        return state
    }

    private fun daylightSaving(city: WatchCity, zone: TimeZone, now: Long): Byte {
        val isOn = city.zone.dstRule != 0 && zone.inDaylightTime(Date(now))
        return if (isOn) DST_AUTO_ON else DST_AUTO
    }

    private fun cityId(at: Int): Int = (dstState[at].toInt() and 0xFF) or ((dstState[at + 1].toInt() and 0xFF) shl 8)

    private fun ByteArray.setCityId(at: Int, id: Int) {
        this[at] = id.toByte()
        this[at + 1] = (id shr 8).toByte()
    }

    override fun toString(): String = "home $homeId ${text(homeName)}, world $worldId ${text(worldName)}, " +
        "daylight saving ${dstState[HOME_DST]}/${dstState[WORLD_DST]}, location $location"

    private fun text(name: ByteArray): String = name.drop(2)
        .takeWhile { it != 0.toByte() }
        .joinToString("") { if (it in 32..126) it.toInt().toChar().toString() else "?" }

    companion object {
        /** Up to the end of the city ids: `1d 00 01 <home dst> <world dst> <home id> <world id> ...`. */
        const val DST_STATE_BYTES = 9
        private const val HOME_DST = 3
        private const val WORLD_DST = 4
        private const val HOME_ID = 5
        private const val WORLD_ID = 7

        private const val DST_AUTO: Byte = 2
        private const val DST_AUTO_ON: Byte = 3
    }
}
