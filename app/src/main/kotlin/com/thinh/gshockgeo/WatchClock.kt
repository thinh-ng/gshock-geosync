package com.thinh.gshockgeo

import java.util.Date
import java.util.TimeZone

/** What the watch holds for its two time slots, and how that differs from what it should hold. */
class WatchClock(val dstState: ByteArray, val homeName: ByteArray, val worldName: ByteArray, val location: Pair<Double, Double>?) {
    // City ids sit at bytes 5-6 and 7-8: `1d 00 01 02 02 5a 76 00 00 ff ...`.
    val homeId = cityId(5)
    val worldId = cityId(7)
    val homeNamed = homeName.drop(2).any { it != 0xFF.toByte() && it != 0.toByte() }

    /** Null [home] means Casio's table could not be read; home time is then left to G-SHOCK MOVE. */
    fun differences(home: WatchCity?, world: WatchCity, locationHeld: Boolean): List<String> = listOfNotNull(
        "home time".takeIf {
            !homeNamed || home != null && (homeId != home.id || !homeName.contentEquals(home.nameFrame(WatchProtocol.HOME_TIME)))
        },
        "world time".takeIf { worldId != world.id || !worldName.contentEquals(world.nameFrame(WatchProtocol.WORLD_TIME)) },
        "location".takeIf { !locationHeld },
        // Checked only without a rule: with one, the watch may change the state itself.
        "daylight saving".takeIf {
            home != null && home.zone.dstRule == 0 && dstState[3] != DST_AUTO ||
                world.zone.dstRule == 0 && dstState[4] != DST_AUTO
        },
    )

    /** The `1d` frame that moves the watch to these cities. */
    fun dstStateFor(home: WatchCity?, world: WatchCity, zone: TimeZone, now: Long, worldZone: TimeZone = zone): ByteArray = dstState.copyOf().also {
        fun state(city: WatchCity, at: TimeZone) = if (city.zone.dstRule != 0 && at.inDaylightTime(Date(now))) DST_AUTO_ON else DST_AUTO
        if (home != null) {
            it[3] = state(home, zone)
            it[5] = home.id.toByte()
            it[6] = (home.id shr 8).toByte()
        }
        it[4] = state(world, worldZone)
        it[7] = world.id.toByte()
        it[8] = (world.id shr 8).toByte()
    }

    private fun cityId(at: Int) = (dstState[at].toInt() and 0xFF) or ((dstState[at + 1].toInt() and 0xFF) shl 8)

    override fun toString() =
        "home $homeId ${text(homeName)}, world $worldId ${text(worldName)}, daylight saving ${dstState[3]}/${dstState[4]}, location $location"

    private fun text(name: ByteArray) =
        name.drop(2).takeWhile { it != 0.toByte() }.joinToString("") { if (it in 32..126) it.toInt().toChar().toString() else "?" }

    private companion object {
        const val DST_AUTO: Byte = 2
        const val DST_AUTO_ON: Byte = 3
    }
}
