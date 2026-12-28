package com.thinh.gshockgeo

import android.bluetooth.BluetoothGattCharacteristic
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Uploads a tide port and selects it, the way G-SHOCK MOVE does (WatchDataWriter.writeTideData):
 * the record goes through the Convoy characteristic inside a data-request transaction, then the
 * tide settings (0x2E unit 2) point at it. The watch computes the tide curve itself.
 */
object TideTransfer {
    private const val CMD_START: Byte = 0x00
    private const val CMD_ABORT: Byte = 0x03
    private const val CMD_END: Byte = 0x04
    private const val CONVOY_START: Byte = 0x00
    private const val CONVOY_DATA: Byte = 0x05
    private val CONVOY_PARAMS = listOf<Byte>(0x02, 0x06)
    private const val ACCEPTED: Byte = 0x00
    private const val CHUNK_OVERHEAD = 4
    private const val ACCEPT_MILLIS = 5_000L
    private const val STORE_MILLIS = 70_000L

    // The official app waits 400 ms between chunks; faster writes were not tried.
    private const val CHUNK_GAP_MILLIS = 400L
    private val SETTINGS_REQUEST = byteArrayOf(WatchProtocol.CLASS_TIDE, WatchProtocol.TIDE_SETTINGS_UNIT)

    suspend fun isSelected(link: WatchLink, portId: Int): Boolean {
        val settings = link.read(SETTINGS_REQUEST) ?: return false
        return isSelected(settings, portId)
    }

    suspend fun upload(link: WatchLink, port: TidePort, zone: ZoneRule): Boolean {
        val settings = link.read(SETTINGS_REQUEST)
        if (settings == null || settings.size < 7) {
            FileLog.i("could not read tide settings: ${settings?.hex()}")
            return false
        }
        link.enableNotify(WatchProtocol.DATA_REQUEST)
        link.enableNotify(WatchProtocol.CONVOY)
        val sent = try {
            sendRecord(link, port.record(zone))
        } catch (e: Throwable) {
            abort(link)
            throw e
        }
        if (!sent) {
            abort(link)
            return false
        }
        link.write(selectPort(settings, port.id))
        val after = link.read(SETTINGS_REQUEST)
        FileLog.i("tide settings now ${after?.hex()}")
        return after != null && isSelected(after, port.id)
    }

    private fun isSelected(settings: ByteArray, portId: Int) =
        settings.size >= 7 && settings[2] == WatchProtocol.TIDE_SOURCE_APP_PORT && portId(settings) == portId

    private suspend fun sendRecord(link: WatchLink, record: ByteArray): Boolean {
        link.drain(WatchProtocol.CONVOY)
        link.drain(WatchProtocol.DATA_REQUEST)
        link.send(CMD_START, record.size)
        val chunkSize = awaitChunkSize(link) ?: return false
        FileLog.i("uploading ${record.size} bytes, chunk $chunkSize")
        for (offset in record.indices step chunkSize) {
            val chunk = record.copyOfRange(offset, minOf(offset + chunkSize, record.size))
            val frame = byteArrayOf(CONVOY_DATA) + chunk
            link.write(WatchProtocol.CONVOY, frame, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
            delay(CHUNK_GAP_MILLIS)
        }
        return awaitEnd(link)
    }

    /** Waits until the watch accepts the transfer; null when it does not. */
    private suspend fun awaitChunkSize(link: WatchLink): Int? {
        val start = link.awaitNotification(WatchProtocol.CONVOY, ACCEPT_MILLIS) { it[0] == CONVOY_START }
        if (start == null || start.size < 2 || start[1] != ACCEPTED) {
            FileLog.i("watch refused the transfer: ${start?.hex()}")
            return null
        }
        val params = link.awaitNotification(WatchProtocol.CONVOY, ACCEPT_MILLIS) { it[0] in CONVOY_PARAMS }
        if (params == null || params.size < 3) {
            FileLog.i("no transfer parameters: ${params?.hex()}")
            return null
        }
        val mtu = ByteBuffer.wrap(params, 1, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
        if (mtu <= CHUNK_OVERHEAD) {
            FileLog.i("unusable mtu $mtu")
            return null
        }
        return mtu - CHUNK_OVERHEAD
    }

    private suspend fun awaitEnd(link: WatchLink): Boolean {
        val end = link.awaitNotification(WatchProtocol.DATA_REQUEST, STORE_MILLIS) {
            it.size >= 2 && it[0] == CMD_END && it[1] == WatchProtocol.CATEGORY_TIDE
        }
        if (end == null) {
            FileLog.i("watch never confirmed the upload")
            return false
        }
        FileLog.i("watch confirmed upload: ${end.hex()}")
        link.send(CMD_END)
        return true
    }

    /** Closes an open transaction so the next attempt is not refused; runs even when the job was cancelled. */
    private suspend fun abort(link: WatchLink) = withContext(NonCancellable) {
        runCatching { link.send(CMD_ABORT) }.onFailure { FileLog.i("abort failed: $it") }
    }

    /** `<command> <category 0x23> <length, 24-bit little-endian>` */
    private suspend fun WatchLink.send(command: Byte, length: Int = 0) {
        val frame = byteArrayOf(
            command,
            WatchProtocol.CATEGORY_TIDE,
            length.toByte(),
            (length shr 8).toByte(),
            (length shr 16).toByte(),
        )
        write(WatchProtocol.DATA_REQUEST, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    }

    /** Keeps the watch's own bytes and switches the source to "app port" with the new id (`2e 02 04 06 07 c7 09 00`). */
    private fun selectPort(current: ByteArray, id: Int): ByteArray {
        val settings = current.copyOf()
        settings[2] = WatchProtocol.TIDE_SOURCE_APP_PORT
        settings[5] = id.toByte()
        settings[6] = (id shr 8).toByte()
        return settings
    }

    private fun portId(settings: ByteArray): Int =
        (settings[5].toInt() and 0xFF) or ((settings[6].toInt() and 0xFF) shl 8)
}
