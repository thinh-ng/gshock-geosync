package com.thinh.gshockgeo

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "GShockGeo"
// Replies take over 5 s while G-SHOCK MOVE is busy on the same link.
private const val REPLY_TIMEOUT_MILLIS = 15_000L
private const val BUSY_RETRIES = 50
private const val BUSY_RETRY_MILLIS = 100L

/**
 * One GATT session to the watch. Android multiplexes GATT clients over one link,
 * so this works while G-SHOCK MOVE keeps its own connection. [WatchSession] hands these out.
 */
@SuppressLint("MissingPermission")
class WatchLink private constructor(private val gatt: BluetoothGatt, val own: Boolean) {
    private val notifications = ConcurrentHashMap<UUID, Channel<ByteArray>>()
    @Volatile private var pendingWrite: CompletableDeferred<Int>? = null
    @Volatile private var pendingDescriptor: CompletableDeferred<Int>? = null
    @Volatile private var pendingServices: CompletableDeferred<Int>? = null
    @Volatile private var pendingMtu: CompletableDeferred<Int>? = null
    @Volatile private var lost: Throwable? = null

    val device: BluetoothDevice get() = gatt.device
    val isAlive get() = lost == null

    private fun characteristic(uuid: UUID) =
        gatt.getService(WatchProtocol.SERVICE)?.getCharacteristic(uuid) ?: error("watch has no characteristic $uuid")

    private fun channel(uuid: UUID) = notifications.getOrPut(uuid) { Channel(Channel.UNLIMITED) }

    /**
     * Reads one feature: the request goes to 0x2C, the answer comes back as a 0x2D notification.
     * Replies to G-SHOCK MOVE's own reads arrive here too, so the reply must start with the whole request.
     */
    suspend fun read(request: ByteArray): ByteArray? {
        drain(WatchProtocol.ALL_FEATURES)
        Log.i(TAG, "-> read ${request.hex()}")
        write(WatchProtocol.READ_REQUEST, request, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
        // An error reply looks like `ff <status> <class>`.
        val reply = awaitNotification(WatchProtocol.ALL_FEATURES, REPLY_TIMEOUT_MILLIS) {
            it.startsWith(request) || (it.size >= 3 && it[0] == 0xFF.toByte() && it[2] == request[0])
        }
        if (reply?.startsWith(request) == true) return reply
        FileLog.i(if (reply == null) "no reply to ${request.hex()}" else "watch refused ${request.hex()}: ${reply.hex()}")
        return null
    }

    suspend fun write(frame: ByteArray) {
        Log.i(TAG, "-> write ${frame.hex()}")
        write(WatchProtocol.ALL_FEATURES, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    }

    suspend fun write(uuid: UUID, value: ByteArray, type: Int) {
        val done = CompletableDeferred<Int>().also { pendingWrite = it }
        checkAlive()
        var result = gatt.writeCharacteristic(characteristic(uuid), value, type)
        var retries = 0
        while (result == BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY && retries++ < BUSY_RETRIES) {
            delay(BUSY_RETRY_MILLIS)
            checkAlive()
            result = gatt.writeCharacteristic(characteristic(uuid), value, type)
        }
        check(result == BluetoothStatusCodes.SUCCESS) { "write rejected, status $result" }
        val status = withTimeout(REPLY_TIMEOUT_MILLIS) { done.await() }
        check(status == BluetoothGatt.GATT_SUCCESS) { "write status $status" }
    }

    suspend fun awaitNotification(uuid: UUID, timeoutMillis: Long, accept: (ByteArray) -> Boolean): ByteArray? {
        checkAlive()
        return withTimeoutOrNull(timeoutMillis) {
            var value: ByteArray
            do value = channel(uuid).receive() while (!accept(value))
            value
        }
    }

    fun drain(uuid: UUID) {
        while (channel(uuid).tryReceive().isSuccess) Unit
    }

    /**
     * Turns notifications on. Never writes "off": the descriptor lives on the watch and is shared with
     * G-SHOCK MOVE, which would stop hearing the watch. [close] drops our local registration.
     */
    suspend fun enableNotify(uuid: UUID) {
        gatt.setCharacteristicNotification(characteristic(uuid), true)
        val descriptor = characteristic(uuid).getDescriptor(WatchProtocol.CCC) ?: error("no CCC on $uuid")
        val done = CompletableDeferred<Int>().also { pendingDescriptor = it }
        checkAlive()
        check(gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS) { "descriptor write rejected" }
        withTimeout(10_000) { done.await() }
    }

    /** Without this a notification is cut at 20 bytes. */
    private suspend fun enlargePackets() {
        val agreed = CompletableDeferred<Int>().also { pendingMtu = it }
        val mtu = if (gatt.requestMtu(MTU)) withTimeoutOrNull(5_000) { agreed.await() } else null
        FileLog.i("connected, mtu ${mtu ?: "unchanged"}")
    }

    private suspend fun discover() {
        val discovered = CompletableDeferred<Int>().also { pendingServices = it }
        gatt.discoverServices()
        withTimeout(15_000) { discovered.await() }
    }

    private fun checkAlive() {
        lost?.let { throw it }
    }

    /** Fails everything in flight at once instead of letting each wait run out its timeout. */
    private fun onLost(status: Int) {
        val cause = IllegalStateException("watch disconnected, status $status")
        lost = cause
        listOfNotNull(pendingWrite, pendingDescriptor, pendingServices, pendingMtu).forEach { it.completeExceptionally(cause) }
        notifications.values.forEach { it.close(cause) }
    }

    fun close() {
        gatt.disconnect()
        gatt.close()
    }

    companion object {
        // The largest a phone may ask for; the watch answers with what it can take.
        private const val MTU = 517

        /** Connects, or shares the live link; the caller closes it. [own] is true when no other app holds a link. */
        suspend fun open(context: Context, device: BluetoothDevice, own: Boolean): WatchLink {
            val connected = CompletableDeferred<Unit>()
            val lock = Any()
            var holder: WatchLink? = null
            var earlyLoss: Int? = null
            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    Log.i(TAG, "connection state=$newState status=$status")
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        connected.complete(Unit)
                    } else {
                        connected.completeExceptionally(IllegalStateException("could not connect, status $status"))
                        // The link can drop before connectGatt has returned and holder is set.
                        synchronized(lock) { holder?.onLost(status) ?: run { earlyLoss = status } }
                    }
                }

                override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
                    holder?.pendingMtu?.complete(mtu)
                }

                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                    holder?.pendingServices?.complete(status)
                }

                override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                    holder?.pendingWrite?.complete(status)
                }

                override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
                    holder?.pendingDescriptor?.complete(status)
                }

                override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                    Log.d(TAG, "<- ${c.uuid.toString().take(8)} ${value.hex()}")
                    holder?.channel(c.uuid)?.trySend(value)
                }
            }
            val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            val link = WatchLink(gatt, own)
            synchronized(lock) {
                holder = link
                earlyLoss?.let(link::onLost)
            }
            try {
                withTimeout(30_000) { connected.await() }
                // On a shared link G-SHOCK MOVE has already agreed the size.
                if (own) link.enlargePackets()
                link.discover()
                link.enableNotify(WatchProtocol.ALL_FEATURES)
                return link
            } catch (e: TimeoutCancellationException) {
                link.close()
                // It is a CancellationException, which would end the caller's coroutine without an error.
                throw IllegalStateException("the watch did not answer in time", e)
            } catch (e: Throwable) {
                link.close()
                throw e
            }
        }
    }
}

private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }
