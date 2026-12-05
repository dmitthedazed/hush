package com.occaecat.hush.galaxybuds

import com.occaecat.hush.headset.*
import org.junit.Assert.*
import org.junit.Test

/** Fixtures are built from the layout in docs/GALAXY_BUDS.md. */
class GalaxyBudsTest {
    @Test fun aStandardFrameIsStartSizeIdPayloadCrcEnd() {
        val frame = BudsMessage(BudsIds.NOISE_CONTROL, bytesOf(1)).encode(legacy = false)
        // Size 4 = id + one payload byte + two CRC bytes; CRC-16/XMODEM of "78 01", low byte first.
        val crc = Checksums.crc16Ccitt(bytesOf(0x78, 1))
        assertEquals("fd 04 00 78 01 %02x %02x dd".format(crc and 0xff, crc shr 8), frame.toHex())
    }

    @Test fun aLegacyFrameHasTypeThenSize() {
        val frame = BudsMessage(BudsIds.AMBIENT, bytesOf(1)).encode(legacy = true)
        assertEquals("fe 00 04 80 01", frame.copyOfRange(0, 5).toHex())
        assertEquals(0xee, frame.last().u())
        assertEquals(1, BudsMessage(BudsIds.STATUS, response = true).encode(legacy = true)[1].u())
    }

    @Test fun theResponseBitSitsInTheHeader() {
        val frame = BudsMessage(BudsIds.STATUS, bytesOf(1, 2, 3), response = true).encode(legacy = false)
        assertEquals(0x1006, frame.u16le(1))
        assertEquals(BudsMessage(BudsIds.STATUS, bytesOf(1, 2, 3), response = true), BudsMessage.decode(frame))
    }

    @Test fun decodeRejectsABadChecksumOrEnd() {
        val frame = BudsMessage(BudsIds.EQUALIZER, bytesOf(3)).encode(legacy = false)
        assertNotNull(BudsMessage.decode(frame))
        assertNull(BudsMessage.decode(frame.copyOf().also { it[4] = 9 }))
        assertNull(BudsMessage.decode(frame.copyOf().also { it[it.size - 1] = 0 }))
        // Newer firmware answers with FC ... CC in the same layout.
        val alt = frame.copyOf().also { it[0] = 0xfc.toByte(); it[it.size - 1] = 0xcc.toByte() }
        assertEquals(BudsIds.EQUALIZER, BudsMessage.decode(alt)!!.id)
    }

    @Test fun theBufferCutsBothGenerationsFromOneStream() {
        val a = BudsMessage(BudsIds.STATUS, bytesOf(1, 50, 60)).encode(legacy = false)
        val b = BudsMessage(BudsIds.EXTENDED_STATUS, ByteArray(14)).encode(legacy = true)
        val stream = bytesOf(0x00) + a + b
        val buffer = BudsMessage.buffer()
        val frames = buffer.feed(stream.copyOfRange(0, 5)) + buffer.feed(stream.copyOfRange(5, stream.size))
        assertEquals(listOf(a.toHex(), b.toHex()), frames.map { it.toHex() })
    }

    @Test fun namesPickTheMostSpecificModel() {
        assertEquals(BudsModel.BUDS2_PRO, BudsModel.forName("Galaxy Buds2 Pro (1A2B)"))
        assertEquals(BudsModel.BUDS2, BudsModel.forName("Galaxy Buds2 (77AA)"))
        assertEquals(BudsModel.BUDS_PLUS, BudsModel.forName("Galaxy Buds+ (12AB)"))
        assertEquals(BudsModel.BUDS_PLUS, BudsModel.forName("Galaxy Buds Plus (12AB)"))
        assertEquals(BudsModel.BUDS, BudsModel.forName("Galaxy Buds (0001)"))
        assertEquals(BudsModel.BUDS3_FE, BudsModel.forName("Galaxy Buds3 FE"))
        assertEquals(BudsModel.BUDS4_PRO, BudsModel.forName("Galaxy Buds4 Pro"))
        assertNull(BudsModel.forName("Redmi Buds 5 Pro"))
        assertNull(BudsModel.forName("Pixel Buds Pro"))
    }

    @Test fun theExpectedServiceRecordIsTriedFirst() {
        assertEquals(BudsIds.LEGACY_UUID, BudsModel.BUDS.uuids.first())
        assertEquals(Link.SPP, BudsModel.BUDS_PRO.uuids.first())
        assertEquals(BudsIds.MODERN_UUID, BudsModel.BUDS3_PRO.uuids.first())
        assertEquals(4, BudsModel.BUDS3_PRO.uuids.size)
    }

    private fun extended(model: BudsModel, vararg bytes: Pair<Int, Int>): ByteArray {
        val p = ByteArray(24)
        bytes.forEach { (at, value) -> p[at] = value.toByte() }
        return BudsMessage(BudsIds.EXTENDED_STATUS, p, response = true).encode(model.legacy)
    }

    @Test fun extendedStatusOfAModernModel() {
        val driver = GalaxyBudsDriver(BudsModel.BUDS3_PRO)
        driver.receive(extended(BudsModel.BUDS3_PRO, 2 to 70, 3 to 95, 6 to 0x13, 7 to 40, 9 to 3, 12 to 3, 19 to 0))
        val s = driver.state.value
        assertEquals(listOf(Battery(Part.LEFT, 70), Battery(Part.RIGHT, 95, charging = true), Battery(Part.CASE, 40)), s.batteries)
        assertEquals("DYNAMIC", s.eq!!.active)
        assertEquals("ADAPTIVE", s.noise!!.active)
        assertEquals(true, s.toggle(GalaxyBudsDriver.SEAMLESS))
        assertEquals(listOf("Left earbud" to "Worn", "Right earbud" to "In the case"), s.facts)
    }

    @Test fun adaptiveIsIgnoredOnAModelWithoutIt() {
        val driver = GalaxyBudsDriver(BudsModel.BUDS2)
        driver.receive(extended(BudsModel.BUDS2, 12 to 3))
        assertNull(driver.state.value.noise!!.active)
        driver.receive(BudsMessage(BudsIds.NOISE_CHANGED, bytesOf(2)).encode(false))
        assertEquals("AMBIENT", driver.state.value.noise!!.active)
    }

    @Test fun budsLiveReadsNoiseCancellingAsAFlagAndTouchLock() {
        val driver = GalaxyBudsDriver(BudsModel.BUDS_LIVE)
        driver.receive(extended(BudsModel.BUDS_LIVE, 10 to 1, 12 to 1, 19 to 1))
        val s = driver.state.value
        assertEquals("ANC", s.noise!!.active)
        assertEquals(true, s.toggle(GalaxyBudsDriver.TOUCH_LOCK))
        assertEquals(false, s.toggle(GalaxyBudsDriver.SEAMLESS))
        assertEquals(listOf("ANC", "OFF"), s.noise!!.options.map { it.id })
    }

    @Test fun budsPlusAndTheFirstBudsUseTheirOwnOffsets() {
        val plus = GalaxyBudsDriver(BudsModel.BUDS_PLUS)
        plus.receive(extended(BudsModel.BUDS_PLUS, 2 to 55, 3 to 0, 6 to 0x12, 7 to 80, 8 to 1, 11 to 5, 12 to 1))
        assertEquals("AMBIENT", plus.state.value.noise!!.active)
        assertEquals("TREBLE_BOOST", plus.state.value.eq!!.active)
        assertEquals(true, plus.state.value.toggle(GalaxyBudsDriver.TOUCH_LOCK))
        // A battery of 0 is "not known": only left and case are listed.
        assertEquals(listOf(Part.LEFT, Part.CASE), plus.state.value.batteries.map { it.part })

        val first = GalaxyBudsDriver(BudsModel.BUDS)
        first.receive(extended(BudsModel.BUDS, 2 to 90, 3 to 91, 7 to 0, 10 to 1, 11 to 7))
        assertEquals("OFF", first.state.value.noise!!.active)
        assertEquals("DYNAMIC", first.state.value.eq!!.active)
        assertEquals(2, first.state.value.batteries.size)
        first.receive(extended(BudsModel.BUDS, 10 to 0, 11 to 7))
        assertEquals("NORMAL", first.state.value.eq!!.active)
    }

    @Test fun theShortStatusPushUpdatesBatteriesAndPlacement() {
        val driver = GalaxyBudsDriver(BudsModel.BUDS_PRO)
        driver.receive(BudsMessage(BudsIds.STATUS, bytesOf(1, 33, 44, 1, 0, 0x31, 77)).encode(false))
        assertEquals(listOf(Battery(Part.LEFT, 33, charging = true), Battery(Part.RIGHT, 44), Battery(Part.CASE, 77)), driver.state.value.batteries)
    }

    @Test fun firmwareAndSerialsAreReadFromTheDebugReplies() {
        val driver = GalaxyBudsDriver(BudsModel.BUDS2_PRO)
        driver.receive(BudsMessage(BudsIds.DEBUG_DATA, bytesOf(1, 0xff) + "xxR510XXU0AWA5yy".toByteArray()).encode(false))
        driver.receive(BudsMessage(BudsIds.SERIAL, "RFAT1234567".toByteArray() + "RFAT7654321".toByteArray()).encode(false))
        assertEquals("R510XXU0AWA5", driver.state.value.firmware)
        assertEquals("RFAT1234567 / RFAT7654321", driver.state.value.serial)
    }

    @Test fun writesCarryTheDocumentedBytes() {
        fun sent(model: BudsModel, frames: List<ByteArray>) = BudsMessage.decode(frames.single())!!.let { "%02x %s".format(it.id, it.payload.toHex()) }
        val pro = GalaxyBudsDriver(BudsModel.BUDS3_PRO)
        assertEquals("78 01", sent(BudsModel.BUDS3_PRO, pro.setNoise("ANC")))
        assertEquals("78 03", sent(BudsModel.BUDS3_PRO, pro.setNoise("ADAPTIVE")))
        assertEquals("78 00", sent(BudsModel.BUDS3_PRO, pro.setNoise("OFF")))
        assertEquals("86 04", sent(BudsModel.BUDS3_PRO, pro.setEqPreset("CLEAR")))
        // Seamless connection is inverted on the wire.
        assertEquals("af 00", sent(BudsModel.BUDS3_PRO, pro.setToggle(GalaxyBudsDriver.SEAMLESS, true)))
        assertEquals("af 01", sent(BudsModel.BUDS3_PRO, pro.setToggle(GalaxyBudsDriver.SEAMLESS, false)))
        assertTrue(pro.setToggle(GalaxyBudsDriver.TOUCH_LOCK, true).isEmpty())
        val live = GalaxyBudsDriver(BudsModel.BUDS_LIVE)
        assertEquals("98 01", sent(BudsModel.BUDS_LIVE, live.setNoise("ANC")))
        assertTrue(live.setNoise("AMBIENT").isEmpty())
        assertEquals("90 01", sent(BudsModel.BUDS_LIVE, live.setToggle(GalaxyBudsDriver.TOUCH_LOCK, true)))
        val first = GalaxyBudsDriver(BudsModel.BUDS)
        assertEquals("80 01", sent(BudsModel.BUDS, first.setNoise("AMBIENT")))
        assertEquals("86 01 07", sent(BudsModel.BUDS, first.setEqPreset("DYNAMIC")))
        assertEquals("86 00 05", sent(BudsModel.BUDS, first.setEqPreset("NORMAL")))
        assertTrue(first.setToggle(GalaxyBudsDriver.SEAMLESS, true).isEmpty())
    }

    @Test fun startAsksForStatusAndNeverResets() {
        val ids = GalaxyBudsDriver(BudsModel.BUDS2).start().map { BudsMessage.decode(it)!!.id }
        assertEquals(listOf(0x88, 0x61, 0x26, 0x29), ids)
    }

    @Test fun everyModelRunsAgainstItsDemo() {
        for (model in BudsModel.entries) {
            val driver = GalaxyBudsDriver(model)
            val demo = GalaxyBudsDemo(model)
            converse(driver, demo)
            val s = driver.state.value
            assertNotNull(model.label, s.noise!!.active)
            assertEquals(model.label, "NORMAL", s.eq!!.active)
            assertEquals(model.label, "R510XXU0AWA5", s.firmware)
            assertTrue(model.label, s.batteries.size >= 2)
            assertTrue(model.label, s.controls.all { (it as Toggle).value != null })
            val target = s.noise!!.options.first().id
            converse(driver, demo, driver.setNoise(target) + driver.setEqPreset("SOFT"))
            val again = GalaxyBudsDriver(model).also { converse(it, demo) }
            assertEquals(model.label, target, again.state.value.noise!!.active)
            assertEquals(model.label, "SOFT", again.state.value.eq!!.active)
        }
    }
}
