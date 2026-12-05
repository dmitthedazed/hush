package com.occaecat.hush.devices

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFormatTest {
    @Test fun `a label is matched however it is spelled`() {
        assertEquals(AudioFormat.APTX_HD, AudioFormat.of("aptX HD"))
        assertEquals(AudioFormat.APTX_HD, AudioFormat.of("APTX_HD"))
        assertEquals(AudioFormat.APTX_HD, AudioFormat.of("aptx-hd"))
        assertEquals(AudioFormat.APTX, AudioFormat.of("aptX"))
        assertEquals(AudioFormat.LE_AUDIO, AudioFormat.of("LE Audio"))
        assertEquals(AudioFormat.LDAC, AudioFormat.of("ldac"))
    }

    @Test fun `unknown and empty labels name nothing`() {
        assertNull(AudioFormat.of(null))
        assertNull(AudioFormat.of(""))
        assertNull(AudioFormat.of("—"))
        assertNull(AudioFormat.of("Other"))
    }

    @Test fun `every label finds its own entry`() {
        AudioFormat.entries.forEach { assertEquals(it, AudioFormat.of(it.label)); assertEquals(it, AudioFormat.of(it.name)) }
    }

    @Test fun `the notice credits every owner once and leaves out unowned names`() {
        val notice = AudioFormat.trademarkNotice
        assertTrue("LDAC is a trademark of Sony Group Corporation." in notice)
        assertTrue("aptX, aptX HD, aptX Adaptive and aptX Lossless are trademarks of Qualcomm Technologies International, Ltd." in notice)
        assertTrue("LC3 and LE Audio are trademarks of Bluetooth SIG, Inc." in notice)
        assertEquals(1, Regex("Qualcomm").findAll(notice).count())
        assertTrue("SBC" !in notice && "AAC" !in notice)
    }
}
