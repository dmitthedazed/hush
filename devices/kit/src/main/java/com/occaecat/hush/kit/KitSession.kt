package com.occaecat.hush.kit

import com.occaecat.hush.headset.Driver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * One connection: a [Driver] on a [KitChannel]. Every call into the driver is made under one lock, so a driver needs
 * no threading of its own; the frames it returns are written in order with the driver's gap between them.
 */
internal class KitSession(val driver: Driver, private val channel: KitChannel, parent: CoroutineScope) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]) + Dispatchers.Default)
    private val outgoing = Channel<ByteArray>(Channel.UNLIMITED)
    private val lock = Any()

    /** Completes when the channel is gone, with what ended it (null = closed on purpose or by the headset). */
    val closed = CompletableDeferred<Throwable?>()

    /** Opens the channel and sends the driver's opening frames; throws when the headset cannot be reached. */
    suspend fun open() {
        channel.open(
            onBytes = { bytes -> send(synchronized(lock) { runCatching { driver.receive(bytes) }.getOrDefault(emptyList()) }) },
            onClosed = { error -> closed.complete(error); scope.cancel() },
        )
        scope.launch {
            for (frame in outgoing) {
                try { channel.write(frame) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    closed.complete(e); channel.close(); break
                }
                delay(driver.gapMillis)
            }
        }
        send(synchronized(lock) { driver.start() })
        if (driver.pollSeconds > 0) scope.launch {
            while (isActive) {
                delay(driver.pollSeconds * 1000L)
                send(synchronized(lock) { driver.refresh() })
            }
        }
    }

    /** A user action: [action] returns the frames to send. */
    fun command(action: (Driver) -> List<ByteArray>) {
        if (closed.isCompleted) return
        send(synchronized(lock) { action(driver) })
    }

    private fun send(frames: List<ByteArray>) = frames.forEach { outgoing.trySend(it) }

    fun close() {
        channel.close()
        closed.complete(null)
        scope.cancel()
    }
}
