package com.occaecat.hush.kit

import com.occaecat.hush.autoeq.AutoEq
import com.occaecat.hush.headset.Battery
import com.occaecat.hush.headset.Driver
import com.occaecat.hush.headset.FakeHeadset
import com.occaecat.hush.headset.Link
import com.occaecat.hush.headset.Part
import com.occaecat.hush.headset.bytesOf
import com.occaecat.hush.headset.u
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A two-command protocol: `01` asks for the battery (answer `81 level`), `02 level` sets it (no answer). */
private class TinyDriver : Driver() {
    override val link = Link.Rfcomm(Link.SPP)
    override val gapMillis get() = 1L
    override fun start() = listOf(bytesOf(1))
    override fun receive(bytes: ByteArray): List<ByteArray> {
        if (bytes.size == 2 && bytes[0].u() == 0x81) update { it.withBattery(Battery(Part.MAIN, bytes[1].u())) }
        return emptyList()
    }
    fun set(level: Int) = listOf(bytesOf(2, level), bytesOf(1))
}

private class TinyHeadset : FakeHeadset {
    var level = 40
    val seen = mutableListOf<Int>()
    override fun receive(bytes: ByteArray): List<ByteArray> {
        seen += bytes[0].u()
        return when (bytes[0].u()) {
            1 -> listOf(bytesOf(0x81, level))
            2 -> { level = bytes[1].u(); emptyList() }
            else -> emptyList()
        }
    }
}

class KitSessionTest {
    @Test fun aSessionRunsTheDriverAgainstTheChannelAndWritesCommandsInOrder() = runBlocking {
        val driver = TinyDriver()
        val headset = TinyHeadset()
        val session = KitSession(driver, DemoChannel(headset), this)
        session.open()
        withTimeout(2_000) { driver.state.first { it.batteries.firstOrNull()?.level == 40 } }
        session.command { (it as TinyDriver).set(75) }
        withTimeout(2_000) { driver.state.first { it.batteries.firstOrNull()?.level == 75 } }
        assertEquals(listOf(1, 2, 1), headset.seen)
        session.close()
        assertNull(session.closed.await())
        session.command { error("a closed session takes no commands") }
    }

    @Test fun aCurveIsFittedOntoBandsWithinTheirRange() {
        // +6 dB below 200 Hz falling to -6 dB above 5 kHz.
        val curve = (0..60).map { i ->
            val hz = 20.0 * Math.pow(800.0, i / 60.0)
            AutoEq.Point(hz, when { hz < 200 -> 6.0; hz > 5000 -> -6.0; else -> 0.0 })
        }
        val fit = fitBands(curve, listOf(100, 1000, 10000), -4..4)!!
        assertEquals(3, fit.levels.size)
        assertTrue(fit.levels[0] > 0 && fit.levels[2] < 0)
        assertTrue(fit.levels.all { it in -4..4 })
        assertNull(fitBands(curve.take(5), listOf(100), -4..4))
        assertEquals(listOf("100", "1k", "2.5k"), listOf(100, 1000, 2500).map(::bandLabel))
    }
}
