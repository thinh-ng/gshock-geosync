package com.thinh.gshockgeo

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * The watch's world-time slot. G-SHOCK MOVE moves home time to the phone's zone, so abroad the world slot
 * shows Vietnam; at UTC+7 it shows UTC.
 */
data class WorldCity(val id: Int, val offsetQuarters: Int, val dstQuarters: Int, val dstRule: Int, val name: String) {
    /** `1e 01 <id lo> <id hi> <offset> <dst offset> <dst rule>`, offsets in quarter hours. */
    fun zoneFrame(): ByteArray = byteArrayOf(
        WatchProtocol.CLASS_ZONE, WatchProtocol.WORLD_TIME,
        id.toByte(), (id shr 8).toByte(), offsetQuarters.toByte(), dstQuarters.toByte(), dstRule.toByte(),
    )

    /** `1f 01` and 18 bytes of ASCII, zero padded. */
    fun nameFrame(): ByteArray =
        byteArrayOf(WatchProtocol.CLASS_CITY_NAME, WatchProtocol.WORLD_TIME) + name.toByteArray(Charsets.US_ASCII).copyOf(18)

    companion object {
        private val HOME_OFFSET: ZoneOffset = ZoneOffset.ofHours(7)

        // The bytes G-SHOCK MOVE writes for the phone's zone Asia/Saigon.
        val VIETNAM = WorldCity(0x765A, 28, 4, 0, "SAIGON")
        // As the watch holds it out of the box.
        val UTC = WorldCity(0, 0, 0, 0, "(UTC)")

        fun forZone(zone: ZoneId, now: Instant = Instant.now()): WorldCity =
            if (zone.rules.getOffset(now) == HOME_OFFSET) UTC else VIETNAM
    }
}
