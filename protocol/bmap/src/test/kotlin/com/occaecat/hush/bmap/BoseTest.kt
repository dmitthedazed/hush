package com.occaecat.hush.bmap

import com.occaecat.hush.headset.*
import org.junit.Assert.*
import org.junit.Test

class BoseTest {
    @Test fun aPacketIsBlockFunctionOperatorLengthPayload() {
        assertEquals("02 02 01 00", BmapPacket(2, 2, BmapPacket.GET).encode().toHex())
        assertEquals("1f 03 05 02 01 00", BmapPacket(31, 3, BmapPacket.START, bytesOf(1, 0)).encode().toHex())
        assertEquals(BmapPacket(1, 7, 3, bytesOf(1, 2)), BmapPacket.decode(hex("01 07 33 02 01 02")))   // high flag bits are ignored
        assertNull(BmapPacket.decode(hex("01 07 03 05 01")))
    }

    @Test fun theBufferSplitsBackToBackPackets() {
        val a = BmapPacket(2, 2, 3, bytesOf(70)).encode()
        val b = BmapPacket(31, 3, 3, bytesOf(1)).encode()
        val buffer = BmapPacket.buffer()
        assertEquals(listOf(a.toHex(), b.toHex()), (buffer.feed((a + b).copyOfRange(0, 3)) + buffer.feed((a + b).copyOfRange(3, 10))).map { it.toHex() })
    }

    /** bosectl's QC Ultra Earbuds (2nd Gen) battery fixture (MIT): right, left, both buds, case. */
    @Test fun earbudBatteryRecordsFromThePublishedFixture() {
        val driver = BoseDriver(BoseModel.QC_ULTRA_EARBUDS)
        driver.receive(BmapPacket(2, 2, BmapPacket.STATUS, hex("3cffff013cffff023cffff0450ffff03")).encode())
        assertEquals(listOf(Battery(Part.LEFT, 60), Battery(Part.RIGHT, 60), Battery(Part.CASE, 80)), driver.state.value.batteries)
    }

    @Test fun namesMustSayBose() {
        assertEquals(BoseModel.QC35, BoseModel.forName("Bose QC35 II"))
        assertEquals(BoseModel.QC45, BoseModel.forName("Bose QC45"))
        assertEquals(BoseModel.QC_ULTRA_HEADPHONES, BoseModel.forName("Bose QC Ultra Headphones"))
        assertEquals(BoseModel.QC_ULTRA_EARBUDS, BoseModel.forName("Bose QC Ultra Earbuds"))
        assertEquals(BoseModel.QC_EARBUDS, BoseModel.forName("Bose QC Earbuds"))
        assertNull(BoseModel.forName("Bose QC Earbuds II"))
        assertEquals(BoseModel.QC_HEADPHONES, BoseModel.forName("Bose QC Headphones"))
        assertEquals(BoseModel.ULTRA_OPEN, BoseModel.forName("Bose Ultra Open Earbuds"))
        assertNull(BoseModel.forName("QC35"))
        assertNull(BoseModel.forName("Bose SoundLink Flex"))
    }

    @Test fun startOpensWithTheInitGetAndReadsOnlyWhatTheModelHas() {
        fun reads(m: BoseModel) = BoseDriver(m).start().map { BmapPacket.decode(it)!!.let { p -> "${p.block}.${p.function}" } }
        assertEquals(listOf("0.1", "0.5", "2.2", "1.6", "1.11"), reads(BoseModel.QC35))
        assertEquals(listOf("0.1", "0.5", "2.2", "1.7", "1.10"), reads(BoseModel.ULTRA_OPEN))
        assertEquals(listOf("0.1", "0.5", "2.2", "31.3", "1.5", "1.7", "1.11", "1.10"), reads(BoseModel.QC_EARBUDS))
        assertTrue(BoseDriver(BoseModel.QC35).start().all { BmapPacket.decode(it)!!.operator == BmapPacket.GET })
    }

    @Test fun anrAndModesAndLevel() {
        val qc35 = BoseDriver(BoseModel.QC35)
        qc35.receive(BmapPacket(1, 6, BmapPacket.STATUS, bytesOf(2, 0x0f)).encode())
        assertEquals("WIND", qc35.state.value.noise!!.active)
        assertEquals("01 06 02 01 03", qc35.setNoise("LOW").single().toHex())

        val ultra = BoseDriver(BoseModel.QC_ULTRA_HEADPHONES)
        ultra.receive(BmapPacket(31, 3, BmapPacket.STATUS, bytesOf(2)).encode())
        assertEquals("2", ultra.state.value.noise!!.active)
        ultra.receive(BmapPacket(31, 3, BmapPacket.STATUS, bytesOf(5)).encode())
        assertNull(ultra.state.value.noise!!.active)
        assertEquals("Custom mode 2", ultra.state.value.facts.toMap()["Listening mode"])
        val switch = ultra.setNoise("1")
        assertEquals("1f 03 05 02 01 00", switch[0].toHex())
        assertTrue(ultra.setNoise("7").isEmpty())

        val buds = BoseDriver(BoseModel.QC_EARBUDS)
        buds.receive(BmapPacket(1, 5, BmapPacket.STATUS, bytesOf(11, 3, 1)).encode())
        assertEquals(7, buds.state.value.choice(BoseDriver.LEVEL))
        assertEquals("01 05 02 02 00 01", buds.setChoice(BoseDriver.LEVEL, 10).single().toHex())
        assertTrue(BoseDriver(BoseModel.ULTRA_OPEN).setNoise("0").isEmpty())
    }

    @Test fun equalizerSidetoneMultipoint() {
        val driver = BoseDriver(BoseModel.QC45)
        driver.receive(BmapPacket(1, 7, BmapPacket.STATUS, hex("f6 0a 03 00 f6 0a fe 01 f6 0a 00 02")).encode())
        assertEquals(listOf(3, -2, 0), driver.state.value.eq!!.levels)
        assertEquals(listOf("01 07 02 02 fb 02"), driver.setEqLevels(listOf(3, -2, -5)).map { it.toHex() })
        assertTrue(driver.setEqLevels(listOf(11, 0, 0)).isEmpty())
        driver.receive(BmapPacket(1, 11, BmapPacket.STATUS, bytesOf(1, 2)).encode())
        assertEquals(2, driver.state.value.choice(BoseDriver.SIDETONE))
        assertEquals("01 0b 02 02 01 00", driver.setChoice(BoseDriver.SIDETONE, 0).single().toHex())
        driver.receive(BmapPacket(1, 10, BmapPacket.STATUS, bytesOf(0x05)).encode())
        assertEquals(false, driver.state.value.toggle(BoseDriver.MULTIPOINT))
        assertEquals("01 0a 02 01 01", driver.setToggle(BoseDriver.MULTIPOINT, true).single().toHex())
        driver.receive(BmapPacket(1, 10, BmapPacket.ERROR, bytesOf(5)).encode())
        assertEquals(true, driver.state.value.toggle(BoseDriver.MULTIPOINT))
    }

    @Test fun everyModelRunsAgainstItsDemo() {
        for (model in BoseModel.entries) {
            val driver = BoseDriver(model)
            val demo = BoseDemo(model)
            converse(driver, demo)
            val s = driver.state.value
            assertEquals(model.label, "1.2.13", s.firmware)
            assertEquals(model.label, if (model.budBatteries) 3 else 1, s.batteries.size)
            if (model.noise != BoseNoise.NONE) assertNotNull(model.label, s.noise!!.active) else assertNull(s.noise)
            if (model.eq) assertEquals(model.label, listOf(2, 0, -1), s.eq!!.levels)
            assertTrue(model.label, s.controls.all { (it as? Toggle)?.value != null || (it as? Choice)?.value != null })
            s.noise?.let { n ->
                val target = n.options.last().id
                converse(driver, demo, driver.setNoise(target))
                assertEquals(model.label, target, driver.state.value.noise!!.active)
            }
        }
    }
}
