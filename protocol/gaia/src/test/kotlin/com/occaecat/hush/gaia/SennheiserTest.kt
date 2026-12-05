package com.occaecat.hush.gaia

import com.occaecat.hush.headset.*
import org.junit.Assert.*
import org.junit.Test

class SennheiserTest {
    /** The battery exchange earshot quotes from momentum4-control's Momentum 4 capture (both MIT). */
    @Test fun aPublishedBatteryExchangeRoundTrips() {
        assertEquals("ff 03 00 00 04 95 06 03", GaiaFrame(0x0495, 0x0603).encode().toHex())
        val answer = GaiaFrame.decode(hex("FF 03 00 01 04 95 07 03 2A"))!!
        assertEquals(0x0703, answer.command)
        assertTrue(answer.isResponse)
        assertEquals(0x0603, answer.request)
        val driver = SennheiserDriver(SennheiserModel.MOMENTUM_4)
        driver.receive(hex("FF 03 00 01 04 95 07 03 2A"))
        assertEquals(listOf(Battery(Part.MAIN, 42)), driver.state.value.batteries)
    }

    @Test fun checksumAndLongLengthFlags() {
        val sum = GaiaFrame(0x0495, 0x1a04, bytesOf(1), checksum = true).encode()
        assertEquals(Checksums.xor8(sum, until = sum.size - 1), sum.last().u())
        assertNotNull(GaiaFrame.decode(sum))
        assertNull(GaiaFrame.decode(sum.copyOf().also { it[it.size - 1] = (it.last() + 1).toByte() }))
        val long = GaiaFrame(0x0495, 0x1206, ByteArray(300)).encode()
        assertEquals("ff 04 02 01 2c", long.copyOfRange(0, 5).toHex())
        assertEquals(300, GaiaFrame.decode(long)!!.payload.size)
    }

    @Test fun commandTypesAreBitsSevenAndEight() {
        assertEquals(0x1b05, GaiaFrame.response(0x1a05))
        assertEquals(0x1a85, GaiaFrame.notification(0x1a05))
        assertEquals(0x1b85, GaiaFrame.error(0x1a05))
        assertTrue(GaiaFrame(0x0495, 0x1a85).isNotification)
        assertTrue(GaiaFrame(0x0495, 0x1b85).isError)
        assertEquals(0x1a05, GaiaFrame(0x0495, 0x1b85).request)
    }

    @Test fun theBufferCutsFramesAcrossReads() {
        val a = GaiaFrame(0x0495, 0x0703, bytesOf(40)).encode()
        val b = GaiaFrame(0x0495, 0x1b05, bytesOf(1), checksum = true).encode()
        val buffer = GaiaFrame.buffer()
        val stream = bytesOf(1, 2) + a + b
        assertEquals(listOf(a.toHex(), b.toHex()), (buffer.feed(stream.copyOfRange(0, 6)) + buffer.feed(stream.copyOfRange(6, stream.size))).map { it.toHex() })
    }

    @Test fun namesAndModelStringsPickTheModel() {
        assertEquals(SennheiserModel.MOMENTUM_4, SennheiserModel.forName("MOMENTUM 4"))
        assertEquals(SennheiserModel.ACCENTUM_PLUS, SennheiserModel.forName("ACCENTUM Plus"))
        assertEquals(SennheiserModel.ACCENTUM, SennheiserModel.forName("ACCENTUM"))
        assertEquals(SennheiserModel.ACCENTUM_TW, SennheiserModel.forName("ACCENTUM True Wireless"))
        assertEquals(SennheiserModel.MOMENTUM_TW4, SennheiserModel.forName("MOMENTUM TW 4"))
        assertNull(SennheiserModel.forName("MOMENTUM 3"))
        assertEquals(SennheiserModel.ACCENTUM_PLUS, SennheiserModel.forModelId("ACPAEBT Black"))
        assertEquals(SennheiserModel.ACCENTUM, SennheiserModel.forModelId("ACAEBT White"))
    }

    @Test fun onlyTheFeatureListIsAskedBeforeItArrives() {
        val driver = SennheiserDriver(SennheiserModel.MOMENTUM_4)
        assertEquals(listOf(0x0001), driver.start().map { GaiaFrame.decode(it)!!.command })
        // Not a write, not a read: nothing at all until the list has arrived.
        for (mode in listOf("ANC", "TRANSPARENCY", "OFF")) assertTrue(mode, driver.setNoise(mode).isEmpty())
        assertTrue(driver.setNoiseLevel(5).isEmpty())
        assertTrue(driver.setToggle(SennheiserDriver.ANTI_WIND, true).isEmpty())
        assertTrue(driver.setChoice(SennheiserDriver.SIDETONE, 1).isEmpty())
        assertTrue(driver.refresh().isEmpty())
    }

    @Test fun featureListDecidesReadsAndRows() {
        val driver = SennheiserDriver(SennheiserModel.ACCENTUM)
        // Battery and ANC only: no transparency, no versions, no audio settings.
        val reads = driver.receive(GaiaFrame(0x0495, 0x0101, bytesOf(0, 3, 1, 13, 1)).encode()).map { GaiaFrame.decode(it)!! }
        assertEquals(listOf(0x0007, 0x0007, 0x0603, 0x0602, 0x1a05, 0x0601), reads.map { it.command })
        assertEquals(listOf("ANC", "OFF"), driver.state.value.noise!!.options.map { it.id })
        assertEquals(listOf(SennheiserDriver.AUTO_OFF), driver.state.value.controls.map { it.id })
    }

    @Test fun noiseFollowsTheTwoSwitchesAndTheBlend() {
        val driver = SennheiserDriver(SennheiserModel.MOMENTUM_4)
        driver.receive(GaiaFrame(0x0495, 0x0101, bytesOf(0, 13, 1, 12, 1)).encode())
        driver.receive(GaiaFrame(0x0495, 0x1b05, bytesOf(1)).encode())
        driver.receive(GaiaFrame(0x0495, 0x1905, bytesOf(0)).encode())
        driver.receive(GaiaFrame(0x0495, 0x1b03, bytesOf(30)).encode())
        assertEquals("ANC", driver.state.value.noise!!.active)
        assertEquals(7, driver.state.value.noise!!.level)
        driver.receive(GaiaFrame(0x0495, 0x1885, bytesOf(1)).encode())   // transparency switched on at the headset
        assertEquals("TRANSPARENCY", driver.state.value.noise!!.active)
        driver.receive(GaiaFrame(0x0495, 0x1885, bytesOf(0)).encode())
        driver.receive(GaiaFrame(0x0495, 0x1a85, bytesOf(0)).encode())
        assertEquals("OFF", driver.state.value.noise!!.active)
        // An error reply changes nothing.
        driver.receive(GaiaFrame(0x0495, 0x1b85, bytesOf(1)).encode())
        assertEquals("OFF", driver.state.value.noise!!.active)
    }

    @Test fun modeSwitchesFollowTheDocumentedOrder() {
        val driver = SennheiserDriver(SennheiserModel.MOMENTUM_4)
        driver.receive(GaiaFrame(0x0495, 0x0101, bytesOf(0, 13, 1, 12, 1)).encode())
        driver.receive(GaiaFrame(0x0495, 0x1b05, bytesOf(0)).encode())
        driver.receive(GaiaFrame(0x0495, 0x1905, bytesOf(0)).encode())
        fun writes(frames: List<ByteArray>) = frames.map { GaiaFrame.decode(it)!! }.filter { it.command and 1 == 0 }.map { "%04x %s".format(it.command, it.payload.toHex()) }
        // Headband transparency needs noise cancelling on first.
        assertEquals(listOf("1a04 01", "1804 01"), writes(driver.setNoise("TRANSPARENCY")))
        driver.receive(GaiaFrame(0x0495, 0x1905, bytesOf(1)).encode())
        driver.receive(GaiaFrame(0x0495, 0x1b05, bytesOf(1)).encode())
        assertEquals(listOf("1804 00", "1a04 01"), writes(driver.setNoise("ANC")))
        driver.receive(GaiaFrame(0x0495, 0x1905, bytesOf(0)).encode())
        assertEquals(listOf("1a02 00"), writes(driver.setNoiseLevel(10)))
        assertEquals(listOf("1a04 00"), writes(driver.setNoise("OFF")))
    }

    @Test fun settingsWritesCarryTheDocumentedPayloads() {
        val driver = SennheiserDriver(SennheiserModel.MOMENTUM_TW4)
        driver.receive(GaiaFrame(0x0495, 0x0101, bytesOf(0, 3, 1, 4, 1, 12, 1, 13, 1, 8, 6)).encode())
        fun first(frames: List<ByteArray>) = GaiaFrame.decode(frames.first())!!.let { "%04x %s".format(it.command, it.payload.toHex()) }
        assertEquals("1a00 01 02", first(driver.setChoice(SennheiserDriver.ANTI_WIND, 2)))
        assertEquals("0805 02", first(driver.setChoice(SennheiserDriver.SIDETONE, 2)))
        assertEquals("0600 00 03 84", first(driver.setChoice(SennheiserDriver.AUTO_OFF, 1)))
        assertEquals("1008 01", first(driver.setToggle(SennheiserDriver.BASS_BOOST, true)))
        assertEquals("080c 00", first(driver.setToggle(SennheiserDriver.SMART_PAUSE, false)))
        // Earbuds have no on-head switch or comfort call, and anti-wind is a choice, not a switch.
        assertTrue(driver.setToggle(SennheiserDriver.ON_HEAD, true).isEmpty())
        assertTrue(driver.setToggle(SennheiserDriver.ANTI_WIND, true).isEmpty())
        assertTrue(driver.setChoice(SennheiserDriver.AUTO_OFF, 9).isEmpty())
    }

    @Test fun earbudBatteryAndCharging() {
        val driver = SennheiserDriver(SennheiserModel.ACCENTUM_TW)
        driver.receive(GaiaFrame(0x0495, 0x0703, bytesOf(80, 0xff, 55)).encode())
        driver.receive(GaiaFrame(0x0495, 0x0702, bytesOf(1, 0)).encode())
        assertEquals(listOf(Battery(Part.LEFT, 80, charging = true), Battery(Part.CASE, 55)), driver.state.value.batteries)
    }

    @Test fun everyModelRunsAgainstItsDemo() {
        for (model in SennheiserModel.entries) {
            val driver = SennheiserDriver(model)
            val demo = SennheiserDemo(model)
            converse(driver, demo)
            val s = driver.state.value
            assertEquals(model.label, "3.37.3", s.firmware)
            assertEquals(model.label, "ANC", s.noise!!.active)
            assertTrue(model.label, s.controls.isNotEmpty())
            assertTrue(model.label, s.controls.all { (it as? Toggle)?.value != null || (it as? Choice)?.value != null })
            converse(driver, demo, driver.setNoise("TRANSPARENCY"))
            assertEquals(model.label, "TRANSPARENCY", driver.state.value.noise!!.active)
            converse(driver, demo, driver.setNoise("OFF"))
            assertEquals(model.label, "OFF", driver.state.value.noise!!.active)
        }
    }
}
