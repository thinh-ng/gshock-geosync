package com.thinh.gshockgeo

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import java.util.UUID

/** A place on earth, in degrees. */
data class Position(val latitude: Double, val longitude: Double) {
    override fun toString() = "($latitude, $longitude)"
}

/** Casio GBX-100 BLE frames, from the decompiled G-SHOCK MOVE app and tests against the watch. */
object WatchProtocol {
    private fun casioUuid(prefix: String): UUID = UUID.fromString("$prefix-b012-49a8-b1f8-394fb2032b0f")

    val SERVICE: UUID = casioUuid("26eb000d")
    val DATA_REQUEST: UUID = casioUuid("26eb0023")
    val CONVOY: UUID = casioUuid("26eb0024")
    val READ_REQUEST: UUID = casioUuid("26eb002c")
    val ALL_FEATURES: UUID = casioUuid("26eb002d")
    val CCC: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val CLASS_TIME: Byte = 0x09
    const val CLASS_DST_STATE: Byte = 0x1D
    const val CLASS_ZONE: Byte = 0x1E
    const val CLASS_CITY_NAME: Byte = 0x1F
    const val CLASS_LOCATION: Byte = 0x24
    const val CLASS_TIDE: Byte = 0x2E
    const val TIDE_SETTINGS_UNIT: Byte = 0x02
    const val TIDE_SOURCE_APP_PORT: Byte = 0x04
    const val CATEGORY_TIDE: Byte = 0x23
    const val HOME_TIME: Byte = 0x00
    const val WORLD_TIME: Byte = 0x01

    // Written big-endian but read back little-endian; a little-endian write is silently dropped.
    fun locationFrame(position: Position): ByteArray = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN)
        .put(CLASS_LOCATION).put(HOME_TIME).put(1)
        .putDouble(position.latitude).putDouble(position.longitude)
        .put(0)
        .array()

    fun parseLocation(frame: ByteArray): Position? {
        if (frame.size < 19 || frame[0] != CLASS_LOCATION || frame[2] != 1.toByte()) return null
        val buf = ByteBuffer.wrap(frame, 3, 16).order(ByteOrder.LITTLE_ENDIAN)
        return Position(latitude = buf.double, longitude = buf.double)
    }

    /** `1f <slot>` and 18 bytes of ASCII, zero padded. */
    fun nameFrame(slot: Byte, name: String): ByteArray =
        byteArrayOf(CLASS_CITY_NAME, slot) + name.toByteArray(Charsets.US_ASCII).copyOf(18)

    fun timeFrame(now: LocalDateTime = LocalDateTime.now()): ByteArray =
        ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN)
            .put(CLASS_TIME)
            .putShort(now.year.toShort())
            .put(now.monthValue.toByte()).put(now.dayOfMonth.toByte())
            .put(now.hour.toByte()).put(now.minute.toByte()).put(now.second.toByte())
            .put(now.dayOfWeek.value.toByte())
            .put((now.nano / 1_000_000 * 256 / 1000).toByte())
            .put(1)
            .array()
}

fun ByteArray.hex(): String = joinToString(" ") { "%02x".format(it) }

/** Reads what [hex] writes. */
fun bytesOf(hex: String): ByteArray = hex.trim().split(' ').map { it.toInt(16).toByte() }.toByteArray()
