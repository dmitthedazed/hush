package com.occaecat.hush.heymelody

import com.occaecat.hush.headset.*
import org.junit.Assert.*
import org.junit.Test

/** Fixtures follow the frame layout in docs/HEYMELODY.md (published by BudsControl, MIT). */
class HeyMelodyTest {
    @Test fun aFrameIsStartLengthZeroesCommandSequenceSizePayload() {
        assertEquals("aa 07 00 00 06 01 05 00 00", HeyMelodyFrame(0x0106, 5).encode().toHex())
        assertEquals("aa 0a 00 00 04 04 00 03 00 01 01 04", HeyMelodyFrame(0x0404, 0, bytesOf(1, 1, 4)).encode().toHex())
    }

    @Test fun longFramesUseLeb128Lengths() {
        assertEquals("7f", HeyMelodyFrame.varint(127).toHex())
        assertEquals("80 01", HeyMelodyFrame.varint(128).toHex())
        assertEquals("ac 02", HeyMelodyFrame.varint(300).toHex())
        val big = HeyMelodyFrame(0x8112, 1, ByteArray(200) { it.toByte() })
        assertEquals(big, HeyMelodyFrame.decode(big.encode()))
    }

    @Test fun theBufferCutsShortAndLongFramesFromAStream() {
        val a = HeyMelodyFrame(0x8106, 1, bytesOf(0, 1, 1, 50)).encode()
        val b = HeyMelodyFrame(0x8112, 2, ByteArray(150)).encode()
        val buffer = HeyMelodyFrame.buffer()
        val stream = bytesOf(0x00, 0x55) + a + b
        val frames = buffer.feed(stream.copyOfRange(0, 4)) + buffer.feed(stream.copyOfRange(4, 40)) + buffer.feed(stream.copyOfRange(40, stream.size))
        assertEquals(listOf(a.toHex(), b.toHex()), frames.map { it.toHex() })
    }

    @Test fun theCatalogIsComplete() {
        assertTrue(HeyMelodyEntry.catalog.size >= 100)
        assertEquals("OnePlus Buds Pro 2", HeyMelodyEntry.byProductId("062014")!!.name)
        // Every bit a model sets is one it may also report.
        HeyMelodyEntry.catalog.forEach { e -> e.setBits.values.forEach { t -> assertTrue(e.productId, t in e.reportedBits.values) } }
    }

    @Test fun modelsAreListedPerBrandWithACatchAll() {
        for (brand in HeyMelodyBrand.entries) HeyMelodyModels.of(brand).let { all -> assertEquals(all.size, all.map { it.id }.toSet().size) }
        assertTrue(HeyMelodyModels.of(HeyMelodyBrand.OPPO).any { it.id == "oppo-enco-buds3-pro-plus" })
        val oneplus = HeyMelodyModels.of(HeyMelodyBrand.ONEPLUS)
        assertTrue(oneplus.any { it.name == "OnePlus Buds Pro 2" })
        val other = oneplus.last()
        assertEquals("other", other.id)
        assertTrue(other.matches("OnePlus Buds Pro 9"))
        assertFalse(other.matches("OnePlus Buds Pro 2"))
        assertFalse(other.matches("OnePlus 12"))
        val realme = HeyMelodyModels.of(HeyMelodyBrand.REALME)
        assertTrue(realme.first { it.name == "realme Buds T300" }.matches("realme Buds T300"))
        assertTrue(realme.last().matches("realme Buds Air 7 Pro"))
        assertFalse(HeyMelodyModels.of(HeyMelodyBrand.OPPO).last().matches("realme Buds Air 7 Pro"))
    }

    private fun reply(command: Int, vararg payload: Int) = HeyMelodyFrame(command or 0x8000, 0, bytesOf(*payload)).encode()

    @Test fun theProductIdPicksTheLayout() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.ONEPLUS, null)
        assertEquals(listOf("ANC", "TRANSPARENCY", "OFF"), driver.state.value.noise!!.options.map { it.id })
        // 062014 is sent low byte first.
        val more = driver.receive(reply(0x0103, 0, 0x14, 0x20, 0x06))
        assertEquals("OnePlus Buds Pro 2", driver.entry.name)
        assertEquals(listOf(0x010c, 0x010f, 0x010d).filter { c -> more.any { HeyMelodyFrame.decode(it)!!.command == c } },
            more.map { HeyMelodyFrame.decode(it)!!.command }.filter { it in setOf(0x010c, 0x010f, 0x010d) })
        assertEquals(listOf("Product id" to "062014"), driver.state.value.facts)
    }

    @Test fun anUnknownRealmeIdGetsRealmeLinksLayout() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.REALME, null)
        driver.receive(reply(0x0103, 0, 0x52, 0x99, 0x07))
        assertEquals(HeyMelodyEntry.GENERIC_REALME, driver.entry)
        val levels = driver.state.value.controls.filterIsInstance<Choice>().single { it.id == HeyMelodyDriver.ANC_LEVEL }
        assertEquals(listOf("Max", "Moderate", "Mild", "Smart"), levels.options.map { it.second })
    }

    @Test fun batteryRepliesAndPushes() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.OPPO, null)
        driver.receive(reply(0x0106, 0, 3, 1, 90, 2, 0x80 or 45, 3, 0))
        assertEquals(listOf(Battery(Part.LEFT, 90), Battery(Part.RIGHT, 45, charging = true)), driver.state.value.batteries)
        driver.receive(HeyMelodyFrame(0x0204, 0, bytesOf(1, 1, 3, 0x80 or 70)).encode())
        assertEquals(Battery(Part.CASE, 70, charging = true), driver.state.value.batteries.last())
    }

    @Test fun noiseIsReadThroughTheReportedLayout() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.REALME, HeyMelodyEntry.GENERIC_REALME)
        driver.receive(reply(0x010c, 0, 1, 1, 0x10, 0))   // bit 4 = moderate
        assertEquals("ANC", driver.state.value.noise!!.active)
        assertEquals(8, driver.state.value.choice(HeyMelodyDriver.ANC_LEVEL))
        driver.receive(HeyMelodyFrame(0x0204, 0, bytesOf(3, 1, 1, 0x02, 0)).encode())   // bit 1 = transparency
        assertEquals("TRANSPARENCY", driver.state.value.noise!!.active)
        driver.receive(reply(0x010c, 0, 1, 1, 0x00, 0x40))   // bit 14: not in this layout, ignored
        assertEquals("TRANSPARENCY", driver.state.value.noise!!.active)
    }

    @Test fun modeWritesUseTheSetLayoutAndReadBack() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.REALME, HeyMelodyEntry.GENERIC_REALME)
        fun sent(frames: List<ByteArray>) = HeyMelodyFrame.decode(frames.single())!!.let { "%04x %s".format(it.command, it.payload.toHex()) }
        assertEquals("0404 01 01 02", sent(driver.setNoise("TRANSPARENCY")))
        assertEquals("0404 01 01 01", sent(driver.setNoise("OFF")))
        // ANC without a chosen level takes the strongest.
        assertEquals("0404 01 01 08", sent(driver.setNoise("ANC")))
        assertEquals("0404 01 01 20", sent(driver.setChoice(HeyMelodyDriver.ANC_LEVEL, 7)))
        assertEquals("0404 01 01 20", sent(driver.setNoise("ANC")))
        assertTrue(driver.setChoice(HeyMelodyDriver.ANC_LEVEL, 10).isEmpty())
        assertEquals(0x010c, HeyMelodyFrame.decode(driver.receive(reply(0x0404, 0)).single())!!.command)
    }

    @Test fun aBitAboveSevenTakesTwoMaskBytes() {
        val entry = HeyMelodyEntry("X", "X", HeyMelodyBrand.ONEPLUS, listOf(1, 10), mapOf(0 to 1, 11 to 10), mapOf(0 to 1, 11 to 10), emptyList(), null)
        val driver = HeyMelodyDriver(HeyMelodyBrand.ONEPLUS, entry)
        assertEquals("01 01 00 08", HeyMelodyFrame.decode(driver.setNoise("ANC").single())!!.payload.toHex())
    }

    @Test fun capabilitiesTheEarbudsDenyAreDropped() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.ONEPLUS, HeyMelodyEntry.byProductId("062014"))
        assertNotNull(driver.state.value.noise)
        driver.receive(reply(0x0100, 0, 0, 0, 0))
        assertNull(driver.state.value.noise)
        assertNull(driver.state.value.eq)
    }

    /** On a real connection the product id arrives after the bitmap: re-reading the model must not bring a denied feature back. */
    @Test fun aDenialSurvivesTheProductIdThatFollows() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.ONEPLUS, null)
        driver.receive(reply(0x0100, 0, 0xff, 0x00, 0))     // bits 0-7 only: no noise (8), no EQ (10)
        driver.receive(reply(0x0103, 0, 0x14, 0x20, 0x06))
        assertEquals("OnePlus Buds Pro 2", driver.entry.name)
        assertNull(driver.state.value.noise)
        assertNull(driver.state.value.eq)
        assertTrue(driver.setNoise("ANC").isEmpty())
        // Bits 8 and 10 set: both stay.
        val allowed = HeyMelodyDriver(HeyMelodyBrand.ONEPLUS, null)
        allowed.receive(reply(0x0100, 0, 0, 0x05, 0))
        allowed.receive(reply(0x0103, 0, 0x14, 0x20, 0x06))
        assertNotNull(allowed.state.value.noise)
        assertNotNull(allowed.state.value.eq)
    }

    @Test fun aShortBitmapDecidesNothing() {
        val driver = HeyMelodyDriver(HeyMelodyBrand.ONEPLUS, HeyMelodyEntry.byProductId("062014"))
        driver.receive(reply(0x0100, 0, 0))
        assertNotNull(driver.state.value.noise)
    }

    @Test fun equalizerAndLowLatency() {
        val entry = HeyMelodyEntry.catalog.first { it.has("lowLatency") && it.has("equalizer") && it.eqPresets.size > 1 }
        val driver = HeyMelodyDriver(entry.brand, entry)
        val second = entry.eqPresets[1].first
        assertEquals("0406 %02x".format(second), HeyMelodyFrame.decode(driver.setEqPreset(second.toString()).single())!!.let { "%04x %s".format(it.command, it.payload.toHex()) })
        assertTrue(driver.setEqPreset("250").isEmpty())
        driver.receive(reply(0x010f, 0, entry.eqPresets[0].first))
        assertEquals(entry.eqPresets[0].first.toString(), driver.state.value.eq!!.active)
        assertEquals("0403 06 01", HeyMelodyFrame.decode(driver.setToggle(HeyMelodyDriver.LOW_LATENCY, true).single())!!.let { "%04x %s".format(it.command, it.payload.toHex()) })
        driver.receive(reply(0x010d, 0, 1, 6, 0))
        assertEquals(false, driver.state.value.toggle(HeyMelodyDriver.LOW_LATENCY))
        driver.receive(HeyMelodyFrame(0x0204, 0, bytesOf(5, 1)).encode())
        assertEquals(true, driver.state.value.toggle(HeyMelodyDriver.LOW_LATENCY))
    }

    @Test fun everyListedModelRunsAgainstItsDemo() {
        for (brand in HeyMelodyBrand.entries) for (model in HeyMelodyModels.of(brand)) {
            val entry = HeyMelodyModels.demoEntry(model)
            val driver = HeyMelodyDriver(brand, model.entry)
            converse(driver, HeyMelodyDemo(entry))
            val s = driver.state.value
            assertEquals(model.name, 3, s.batteries.size)
            s.noise?.let { n ->
                assertNotNull(model.name, n.active)
                val target = n.options.last().id
                val demo = HeyMelodyDemo(entry)
                val fresh = HeyMelodyDriver(brand, model.entry).also { converse(it, demo) }
                converse(fresh, demo, fresh.setNoise(target))
                assertEquals(model.name, target, fresh.state.value.noise!!.active)
            }
        }
    }
}
