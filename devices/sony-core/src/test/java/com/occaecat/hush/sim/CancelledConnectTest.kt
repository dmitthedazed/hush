package com.occaecat.hush.sim

import com.occaecat.hush.mdr.MdrStreams
import com.occaecat.hush.mdr.orCloseIfCancelled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * A control channel that finished connecting for a caller who was cancelled meanwhile must be closed, not dropped:
 * an open RFCOMM socket nobody owns keeps the headset's only control channel busy.
 */
class CancelledConnectTest {
    private fun streams(onClose: () -> Unit) = MdrStreams(ByteArrayInputStream(ByteArray(0)), ByteArrayOutputStream(), close = onClose)

    @Test
    fun aLiveCallerGetsTheChannel() = runBlocking {
        var closed = 0
        val s = streams { closed++ }
        assertSame(s, s.orCloseIfCancelled())
        assertEquals(0, closed)
    }

    @Test
    fun aCancelledCallerClosesIt() = runBlocking {
        var closed = 0
        var threw = false
        coroutineScope {
            launch {
                // The blocking connect runs to its end although the session was cancelled while it ran.
                val s = withContext(NonCancellable) { this@launch.cancel(); streams { closed++ } }
                try { s.orCloseIfCancelled() } catch (e: CancellationException) { threw = true; throw e }
            }
        }
        assertTrue(threw)
        assertEquals(1, closed)
    }
}
