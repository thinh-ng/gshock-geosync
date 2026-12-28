package com.thinh.gshockgeo

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

const val QUARTER_MILLIS = 15 * 60_000

/** Offsets in quarter hours. The watch switches to daylight saving itself, from Casio's rule number; 0 is no rule. */
data class ZoneRule(val offsetQuarters: Int, val dstQuarters: Int, val dstRule: Int) {
    companion object {
        /** The phone's offset right now, for when Casio's table cannot be read. */
        fun currentOffset(zone: TimeZone = TimeZone.getDefault()) =
            ZoneRule(zone.getOffset(System.currentTimeMillis()) / QUARTER_MILLIS, 0, 0)
    }
}

/** A city for one of the watch's two time slots. */
data class WatchCity(val id: Int, val zone: ZoneRule, val name: String) {
    /** `1e <slot> <id lo> <id hi> <offset> <dst offset> <dst rule>` */
    fun zoneFrame(slot: Byte): ByteArray = byteArrayOf(
        WatchProtocol.CLASS_ZONE,
        slot,
        id.toByte(),
        (id shr 8).toByte(),
        zone.offsetQuarters.toByte(),
        zone.dstQuarters.toByte(),
        zone.dstRule.toByte(),
    )

    fun nameFrame(slot: Byte): ByteArray = WatchProtocol.nameFrame(slot, name)

    companion object {
        private val HOME_OFFSET: ZoneOffset = ZoneOffset.ofHours(7)

        // The bytes G-SHOCK MOVE writes for the phone's zone Asia/Saigon.
        val VIETNAM = WatchCity(0x765A, ZoneRule(28, 4, 0), "SAIGON")

        // As the watch holds it out of the box.
        val UTC = WatchCity(0, ZoneRule(0, 0, 0), "(UTC)")

        /** World time is Vietnam abroad and UTC at UTC+7. */
        fun worldFor(zone: ZoneId, now: Instant = Instant.now()): WatchCity =
            if (zone.rules.getOffset(now) == HOME_OFFSET) UTC else VIETNAM
    }
}
