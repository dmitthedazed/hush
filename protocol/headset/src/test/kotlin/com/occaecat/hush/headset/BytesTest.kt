package com.occaecat.hush.headset

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BytesTest {
    private val check = "123456789".toByteArray()

    /** The standard check values of each CRC for the ASCII digits 1 to 9. */
    @Test fun checksumsMatchTheirPublishedCheckValues() {
        assertEquals(0x4b37, Checksums.crc16Reflected(check))              // CRC-16/MODBUS
        assertEquals(0xbb3d, Checksums.crc16Reflected(check, initial = 0)) // CRC-16/ARC
        assertEquals(0x31c3, Checksums.crc16Ccitt(check))                  // CRC-16/XMODEM
        assertEquals(0x29b1, Checksums.crc16Ccitt(check, initial = 0xffff)) // CRC-16/CCITT-FALSE
        assertEquals(0xf4, Checksums.crc8(check))                          // CRC-8/SMBUS
        assertEquals(0xdd, Checksums.sum8(check))
        assertEquals(0x31, Checksums.xor8(check))
    }

    @Test fun hexRoundTrips() {
        assertArrayEquals(bytesOf(0x55, 0x20, 0x01), hex("55 20 01"))
        assertEquals("55 20 01", hex("552001").toHex())
        assertEquals(0x0120, hex("20 01").u16le(0))
        assertEquals(0x2001, hex("20 01").u16be(0))
    }

    @Test fun asciiStopsAtNulAndDropsControlBytes() {
        assertEquals("1.0.2", bytesOf(0x31, 0x2e, 0x30, 0x2e, 0x32, 0, 0x41).ascii())
        assertEquals("AB", bytesOf(1, 0x41, 0x42, 7).ascii())
    }

    /** Frames of `AA len payload`: split across reads, glued together, and preceded by noise. */
    @Test fun frameBufferCutsAStream() {
        val buffer = FrameBuffer { held ->
            if (held[0].u() != 0xaa) -1 else if (held.size < 2) 0 else 2 + held[1].u()
        }
        assertEquals(emptyList<String>(), buffer.feed(hex("00 aa")).map { it.toHex() })
        assertEquals(listOf("aa 02 01 02", "aa 00"), buffer.feed(hex("02 01 02 aa 00 aa 01")).map { it.toHex() })
        assertEquals(listOf("aa 01 09"), buffer.feed(hex("09")).map { it.toHex() })
    }

    @Test fun stateHelpersKeepOrderAndReplace() {
        val s = HeadsetState().withBattery(Battery(Part.CASE, 50)).withBattery(Battery(Part.LEFT, 80))
            .withBattery(Battery(Part.CASE, 40)).withFact("Codec", "AAC").withFact("Codec", "LDAC")
        assertEquals(listOf(Part.LEFT to 80, Part.CASE to 40), s.batteries.map { it.part to it.level })
        assertEquals(listOf("Codec" to "LDAC"), s.facts)
        assertEquals(emptyList<Pair<String, String>>(), s.withFact("Codec", null).facts)
    }
}
