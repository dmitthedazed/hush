package com.occaecat.hush.freebuds

import com.occaecat.hush.headset.*
import org.junit.Assert.*
import org.junit.Test

/** Fixtures are built from the layout in docs/HUAWEI.md. */
class FreeBudsTest {
    @Test fun aReadListsParameterTypesWithNoValue() {
        val frame = HuaweiPacket.read(HuaweiCommands.BATTERY, 1, 2, 3).encode()
        // 5A, length 9 (the zero byte, the command and three empty parameters), then CRC-16/XMODEM big-endian.
        assertEquals("5a 00 09 00 01 08 01 00 02 00 03 00", frame.copyOfRange(0, 12).toHex())
        assertEquals(Checksums.crc16Ccitt(frame, until = 12), frame.u16be(12))
        assertEquals(14, frame.size)
    }

    @Test fun aWriteCarriesTypeLengthValue() {
        val frame = HuaweiPacket.write(HuaweiCommands.SET_NOISE, 1, 2, 0xff).encode()
        assertEquals("5a 00 07 00 2b 04 01 02 02 ff", frame.copyOfRange(0, 10).toHex())
    }

    @Test fun decodeSplitsParameters() {
        val packet = HuaweiPacket.decode(HuaweiPacket(0x0108, mapOf(1 to bytesOf(60), 2 to bytesOf(60, 70, 80), 3 to bytesOf(0, 1, 0))).encode())!!
        assertEquals(0x0108, packet.command)
        assertEquals("3c 46 50", packet.parameter(2)!!.toHex())
        assertEquals("3c", packet.parameter(9, 1)!!.toHex())
        assertNull(packet.parameter(4))
        assertNull(HuaweiPacket.decode(hex("5a 00 03 01 2b 04 00 00")))
        assertNull(HuaweiPacket.decode(hex("5b 00 03 00 2b 04 00 00")))
    }

    @Test fun aParameterRunningPastTheEndIsDropped() {
        // Length says 5 bytes after the header: command plus "01 09" with no room for nine value bytes.
        val packet = HuaweiPacket.decode(hex("5a 00 05 00 2b 2a 01 09 00 00"))!!
        assertTrue(packet.parameters.isEmpty())
    }

    @Test fun theBufferCutsPacketsFromAStream() {
        val a = HuaweiPacket.read(HuaweiCommands.NOISE, 1, 2).encode()
        val b = HuaweiPacket.write(HuaweiCommands.SET_EQ, 1, 9).encode()
        val buffer = HuaweiPacket.buffer()
        val stream = bytesOf(0x11) + a + b
        val frames = buffer.feed(stream.copyOfRange(0, 6)) + buffer.feed(stream.copyOfRange(6, stream.size))
        assertEquals(listOf(a.toHex(), b.toHex()), frames.map { it.toHex() })
    }

    @Test fun namesMustMatchWhole() {
        assertEquals(HuaweiModel.FREEBUDS_PRO, HuaweiModel.forName("HUAWEI FreeBuds Pro"))
        assertEquals(HuaweiModel.FREEBUDS_PRO_3, HuaweiModel.forName("huawei freebuds pro 3"))
        assertEquals(HuaweiModel.HONOR_EARBUDS_2, HuaweiModel.forName("HONOR Earbuds 2 Lite"))
        assertEquals(HuaweiModel.FREEBUDS_3, HuaweiModel.forName("FreeBuds 3"))
        assertNull(HuaweiModel.forName("HUAWEI FreeBuds 7i"))
        assertNull(HuaweiModel.forName("HUAWEI WATCH GT 4"))
    }

    private fun answer(command: Int, vararg parameters: Pair<Int, ByteArray>) = HuaweiPacket(command, mapOf(*parameters)).encode()

    @Test fun batteryOfEarbudsAndOfHeadphones() {
        val buds = FreeBudsDriver(HuaweiModel.FREEBUDS_5I)
        buds.receive(answer(0x0108, 1 to bytesOf(40), 2 to bytesOf(40, 0, 90), 3 to bytesOf(1, 0, 0)))
        assertEquals(listOf(Battery(Part.LEFT, 40, charging = true), Battery(Part.CASE, 90)), buds.state.value.batteries)
        val studio = FreeBudsDriver(HuaweiModel.FREEBUDS_STUDIO)
        studio.receive(answer(0x0127, 1 to bytesOf(66), 2 to bytesOf(66, 66, 0), 3 to bytesOf(0)))
        assertEquals(listOf(Battery(Part.MAIN, 66)), studio.state.value.batteries)
    }

    @Test fun noiseReportGivesModeAndTheLevelOfThatModeOnly() {
        val driver = FreeBudsDriver(HuaweiModel.FREEBUDS_PRO_3)
        driver.receive(answer(0x2b2a, 1 to bytesOf(2, 1)))
        assertEquals("CANCELLING", driver.state.value.noise!!.active)
        assertEquals(2, driver.state.value.choice(FreeBudsDriver.STRENGTH))
        assertNull(driver.state.value.toggle(FreeBudsDriver.VOICE_BOOST))
        driver.receive(answer(0x2b2a, 1 to bytesOf(1, 2)))
        assertEquals("AWARENESS", driver.state.value.noise!!.active)
        assertNull(driver.state.value.choice(FreeBudsDriver.STRENGTH))
        assertEquals(true, driver.state.value.toggle(FreeBudsDriver.VOICE_BOOST))
        driver.receive(answer(0x2b2a, 1 to bytesOf(0, 0)))
        assertEquals("OFF", driver.state.value.noise!!.active)
    }

    @Test fun infoSettingsAndWearingAreRead() {
        val driver = FreeBudsDriver(HuaweiModel.FREEBUDS_PRO_5)
        driver.receive(answer(0x0107, 3 to "B2".toByteArray(), 7 to "5.0.0.137".toByteArray(), 9 to "SN123".toByteArray()))
        driver.receive(answer(0x2b11, 1 to bytesOf(1)))
        driver.receive(answer(0x2b6c, 2 to bytesOf(0)))
        driver.receive(answer(0x2ba3, 2 to bytesOf(1)))
        driver.receive(answer(0x2b4a, 2 to bytesOf(5), 3 to bytesOf(5, 1, 2, 9)))
        driver.receive(answer(0x2b2f, 1 to bytesOf(1)))
        driver.receive(answer(0x2b03, 9 to bytesOf(1)))
        val s = driver.state.value
        assertEquals("5.0.0.137", s.firmware)
        assertEquals("SN123", s.serial)
        assertEquals(true, s.toggle(FreeBudsDriver.AUTO_PAUSE))
        assertEquals(false, s.toggle(FreeBudsDriver.LOW_LATENCY))
        assertEquals(1, s.choice(FreeBudsDriver.PREFERENCE))
        assertEquals("DEFAULT", s.eq!!.active)
        assertEquals(true, s.toggle(FreeBudsDriver.DUAL))
        assertEquals(listOf("Hardware" to "B2", "Wearing" to "In the ear"), s.facts)
    }

    @Test fun presetNumbersDifferPerModel() {
        fun sent(model: HuaweiModel, id: String) = HuaweiPacket.decode(FreeBudsDriver(model).setEqPreset(id).single())!!.parameter(1)!![0].u()
        assertEquals(2, sent(HuaweiModel.FREEBUDS_5I, "BASS"))
        assertEquals(1, sent(HuaweiModel.FREEBUDS_PRO_3, "BASS"))
        assertEquals(5, sent(HuaweiModel.FREEBUDS_PRO_3, "DEFAULT"))
        assertTrue(FreeBudsDriver(HuaweiModel.FREEBUDS_PRO_2).setEqPreset("VOICES").isEmpty())
        assertTrue(FreeBudsDriver(HuaweiModel.FREEBUDS_PRO).setEqPreset("BASS").isEmpty())
    }

    @Test fun writesCarryTheDocumentedParameters() {
        fun sent(frames: List<ByteArray>) = HuaweiPacket.decode(frames.first())!!.let { "%04x %s".format(it.command, it.parameter(1)!!.toHex()) }
        val driver = FreeBudsDriver(HuaweiModel.FREEBUDS_PRO_5)
        assertEquals("2b04 01 ff", sent(driver.setNoise("CANCELLING")))
        // Strength and voice boost are refused until the headset has said which mode is in effect.
        assertTrue(driver.setChoice(FreeBudsDriver.STRENGTH, 2).isEmpty())
        driver.receive(answer(0x2b2a, 1 to bytesOf(0, 1)))
        assertEquals("2b04 01 03", sent(driver.setChoice(FreeBudsDriver.STRENGTH, 3)))
        assertTrue(driver.setChoice(FreeBudsDriver.STRENGTH, 7).isEmpty())
        assertTrue(driver.setToggle(FreeBudsDriver.VOICE_BOOST, true).isEmpty())
        driver.receive(answer(0x2b2a, 1 to bytesOf(2, 2)))
        assertEquals("2b04 02 01", sent(driver.setToggle(FreeBudsDriver.VOICE_BOOST, true)))
        assertEquals("2b04 02 02", sent(driver.setToggle(FreeBudsDriver.VOICE_BOOST, false)))
        assertEquals("2b10 00", sent(driver.setToggle(FreeBudsDriver.AUTO_PAUSE, false)))
        assertEquals("2b6c 01", sent(driver.setToggle(FreeBudsDriver.LOW_LATENCY, true)))
        assertEquals("2b2e 01", sent(driver.setToggle(FreeBudsDriver.DUAL, true)))
        assertEquals("2ba2 00", sent(driver.setChoice(FreeBudsDriver.PREFERENCE, 0)))
        // A mode switch is followed by a read of what the headset really did.
        assertEquals(0x2b2a, HuaweiPacket.decode(driver.setNoise("OFF")[1])!!.command)
    }

    @Test fun aModelWithoutAFeatureNeverSendsIt() {
        val se = FreeBudsDriver(HuaweiModel.FREEBUDS_SE)
        assertNull(se.state.value.noise)
        assertTrue(se.setNoise("CANCELLING").isEmpty())
        assertTrue(se.setToggle(FreeBudsDriver.DUAL, true).isEmpty())
        assertEquals(listOf(0x0107, 0x0108), se.start().map { HuaweiPacket.decode(it)!!.command })
        // The Studio's active preset cannot be read: it is not asked for.
        assertFalse(FreeBudsDriver(HuaweiModel.FREEBUDS_STUDIO).start().any { HuaweiPacket.decode(it)!!.command == 0x2b4a })
    }

    @Test fun everyModelRunsAgainstItsDemo() {
        for (model in HuaweiModel.entries) {
            val driver = FreeBudsDriver(model)
            val demo = FreeBudsDemo(model)
            converse(driver, demo)
            val s = driver.state.value
            assertEquals(model.label, "1.9.0.208", s.firmware)
            assertEquals(model.label, if (model.single) 1 else 3, s.batteries.size)
            assertEquals(model.label, model.noise != null, s.noise?.active != null)
            if (model.presets.isNotEmpty() && !model.presetsWriteOnly) assertNotNull(model.label, s.eq!!.active)
            if (model.noise != null) {
                converse(driver, demo, driver.setNoise("AWARENESS"))
                assertEquals(model.label, "AWARENESS", driver.state.value.noise!!.active)
                if (model.noise!!.voiceBoost) assertEquals(model.label, false, driver.state.value.toggle(FreeBudsDriver.VOICE_BOOST))
            }
        }
    }
}
