package com.occaecat.hush.kit

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import com.occaecat.hush.headset.FakeHeadset
import com.occaecat.hush.headset.Link
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * A byte pipe to one headset. [open] returns once it can carry frames; what arrives goes to `onBytes` (from any
 * thread) until `onClosed`, which is called once, with the error that ended it or null.
 */
internal interface KitChannel {
    suspend fun open(onBytes: (ByteArray) -> Unit, onClosed: (Throwable?) -> Unit)

    /** Writes one frame; returns when it is on its way. */
    suspend fun write(frame: ByteArray)

    /** Idempotent, and safe from any thread: it also interrupts a blocking [open] or [write]. */
    fun close()
}

/** Bluetooth classic RFCOMM by service UUID, then by fixed channel number. */
@SuppressLint("MissingPermission")
internal class RfcommChannel(private val device: BluetoothDevice, private val link: Link.Rfcomm) : KitChannel {
    private val guard = Any()
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var stopped = false
    private var closed: ((Throwable?) -> Unit)? = null

    override suspend fun open(onBytes: (ByteArray) -> Unit, onClosed: (Throwable?) -> Unit) {
        closed = onClosed
        val attempts = buildList<() -> BluetoothSocket> {
            // Insecure first: the headset is already bonded, and a secure socket can raise a pairing dialog.
            link.uuids.map(UUID::fromString).forEach { uuid ->
                add { device.createInsecureRfcommSocketToServiceRecord(uuid) }
                add { device.createRfcommSocketToServiceRecord(uuid) }
            }
            link.channels.forEach { channel ->
                add {
                    device.javaClass.getMethod("createInsecureRfcommSocket", Int::class.javaPrimitiveType)
                        .invoke(device, channel) as BluetoothSocket
                }
            }
        }
        var failure: Throwable? = null
        for (attempt in attempts) {
            currentCoroutineContext().ensureActive()
            if (stopped) throw IOException("Closed")
            try {
                val connected = withTimeout(CONNECT_TIMEOUT) { connect(attempt) }
                Thread({ read(connected, onBytes) }, "hush-kit-rfcomm").apply { isDaemon = true }.start()
                return
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                failure = IOException("The headset did not answer", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
            }
        }
        throw IOException("Cannot open the control channel", failure)
    }

    private suspend fun connect(factory: () -> BluetoothSocket): BluetoothSocket = withContext(Dispatchers.IO) {
        val candidate = factory()
        // Published before connect(), so close() can interrupt it.
        synchronized(guard) {
            if (stopped) { runCatching { candidate.close() }; throw IOException("Closed") }
            socket = candidate
        }
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { runCatching { candidate.close() } }
            try {
                candidate.connect()
                if (continuation.isActive) continuation.resume(candidate) else runCatching { candidate.close() }
            } catch (e: Exception) {
                runCatching { candidate.close() }
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        }
    }

    private fun read(active: BluetoothSocket, onBytes: (ByteArray) -> Unit) {
        val buffer = ByteArray(2048)
        var failure: Throwable? = null
        try {
            val input = active.inputStream
            while (!stopped) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) onBytes(buffer.copyOf(count))
            }
        } catch (e: Exception) {
            if (!stopped) failure = e
        } finally {
            finish(failure)
        }
    }

    override suspend fun write(frame: ByteArray) = withContext(Dispatchers.IO) {
        val active = socket ?: throw IOException("Closed")
        active.outputStream.write(frame)
        active.outputStream.flush()
    }

    private fun finish(error: Throwable?) {
        val notify = synchronized(guard) {
            stopped = true
            runCatching { socket?.close() }
            socket = null
            closed.also { closed = null }
        }
        notify?.invoke(error)
    }

    override fun close() = finish(null)

    private companion object { const val CONNECT_TIMEOUT = 6_000L }
}

/** Bluetooth LE GATT: one write characteristic, one notifying characteristic, writes strictly one at a time. */
@SuppressLint("MissingPermission")
internal class GattChannel(private val context: Context, private val device: BluetoothDevice, private val link: Link.Gatt) : KitChannel {
    private val guard = Any()
    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var writer: BluetoothGattCharacteristic? = null
    @Volatile private var stopped = false
    private var closed: ((Throwable?) -> Unit)? = null
    private var ready: CompletableDeferred<Unit>? = null
    @Volatile private var written: CompletableDeferred<Int>? = null
    private var deliver: ((ByteArray) -> Unit)? = null

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            when {
                newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS -> {
                    if (link.mtu > 0) g.requestMtu(link.mtu) else g.discoverServices()
                }
                newState == BluetoothProfile.STATE_DISCONNECTED -> fail(IOException("The headset disconnected (status $status)"))
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { g.discoverServices() }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val service = g.getService(UUID.fromString(link.service))
            val write = service?.getCharacteristic(UUID.fromString(link.write))
            val notify = service?.getCharacteristic(UUID.fromString(link.notify))
            if (status != BluetoothGatt.GATT_SUCCESS || write == null || notify == null) {
                fail(IOException("This headset has no such control service")); return
            }
            writer = write
            g.setCharacteristicNotification(notify, true)
            val descriptor = notify.getDescriptor(CCCD)
            if (descriptor == null) { ready?.complete(Unit); return }
            val enable = if (notify.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(descriptor, enable)
            else @Suppress("DEPRECATION") { descriptor.value = enable; g.writeDescriptor(descriptor) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) ready?.complete(Unit) else fail(IOException("Notifications could not be switched on"))
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            written?.complete(status)
        }

        // Android 13 and newer.
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (c.uuid == UUID.fromString(link.notify)) deliver?.invoke(value)
        }

        @Deprecated("Android 12")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33 && c.uuid == UUID.fromString(link.notify)) c.value?.let { deliver?.invoke(it.copyOf()) }
        }
    }

    override suspend fun open(onBytes: (ByteArray) -> Unit, onClosed: (Throwable?) -> Unit) {
        closed = onClosed
        deliver = onBytes
        val waiting = CompletableDeferred<Unit>()
        ready = waiting
        synchronized(guard) {
            if (stopped) throw IOException("Closed")
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        }
        try {
            withTimeout(CONNECT_TIMEOUT) { waiting.await() }
        } catch (e: TimeoutCancellationException) {
            close()
            throw IOException("The headset did not answer over Bluetooth LE", e)
        }
    }

    override suspend fun write(frame: ByteArray) {
        val g = gatt ?: throw IOException("Closed")
        val c = writer ?: throw IOException("Closed")
        val type = if (link.acknowledged) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val done = CompletableDeferred<Int>()
        written = done
        val started = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, frame, type) == 0 /* BluetoothStatusCodes.SUCCESS */
        else @Suppress("DEPRECATION") { c.writeType = type; c.value = frame; g.writeCharacteristic(c) }
        if (!started) throw IOException("The headset is busy")
        val status = withTimeout(WRITE_TIMEOUT) { done.await() }
        if (status != BluetoothGatt.GATT_SUCCESS) throw IOException("The headset refused the write (status $status)")
    }

    private fun fail(error: Throwable?) {
        val notify = synchronized(guard) {
            stopped = true
            runCatching { gatt?.disconnect(); gatt?.close() }
            gatt = null
            writer = null
            closed.also { closed = null }
        }
        ready?.completeExceptionally(error ?: IOException("Closed"))
        written?.completeExceptionally(error ?: IOException("Closed"))
        notify?.invoke(error)
    }

    override fun close() = fail(null)

    private companion object {
        const val CONNECT_TIMEOUT = 12_000L
        const val WRITE_TIMEOUT = 3_000L
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}

/** A demo's channel: what is written goes to a [FakeHeadset] and its answers come back a moment later. */
internal class DemoChannel(private val fake: FakeHeadset) : KitChannel {
    private var deliver: ((ByteArray) -> Unit)? = null
    private var closed: ((Throwable?) -> Unit)? = null

    override suspend fun open(onBytes: (ByteArray) -> Unit, onClosed: (Throwable?) -> Unit) {
        deliver = onBytes
        closed = onClosed
        delay(LATENCY)
        fake.greeting().forEach(onBytes)
    }

    override suspend fun write(frame: ByteArray) {
        delay(LATENCY)
        val answers = synchronized(fake) { fake.receive(frame) }
        answers.forEach { deliver?.invoke(it) }
    }

    override fun close() {
        val notify = closed
        closed = null
        deliver = null
        notify?.invoke(null)
    }

    private companion object { const val LATENCY = 30L }
}
