package com.occaecat.hush.nothing

import com.occaecat.hush.headset.*
import org.junit.Assert.*
import org.junit.Test

/** Fixtures are built from the layout in docs/NOTHING.md (no captures were available to quote). */
class NothingTest {
    @Test fun aRequestWithoutCrcIsEightBytesPlusPayload() {
        val frame = NothingFrame(0x0100, 0xc042, 0, ByteArray(0)).encode()
        assertEquals("55 00 01 42 c0 00 00 00", frame.toHex())
    }

    @Test fun theCrcFlagAppendsCrc16OverTheWholeFrame() {
        val frame = NothingFrame(NothingCommands.REQUEST, NothingCommands.SET_NOISE, 0, bytesOf(1, 5, 0)).encode()
        assertEquals("55 20 01 0f f0 03 00 00 01 05 00", frame.copyOfRange(0, 11).toHex())
        assertEquals(Checksums.crc16Reflected(frame, until = 11), frame.u16le(11))
        assertEquals(13, frame.size)
    }

    @Test fun decodeReadsBackWhatEncodeWrote() {
        val frame = NothingFrame(0x0160, 0xf003, 7, bytesOf(1, 2, 1, 3, 9))
        assertEquals(frame, NothingFrame.decode(frame.encode()))
        assertNull(NothingFrame.decode(hex("55 20 01")))
        assertNull(NothingFrame.decode(hex("54 20 01 0f f0 00 00 00")))
    }

    @Test fun theBufferCutsFramesAcrossReadsAndSkipsNoise() {
        val a = NothingFrame(0x0120, 0xc007, 0, bytesOf(1, 2, 80)).encode()
        val b = NothingFrame(0x0100, 0xc042, 0, "1.2".toByteArray()).encode()
        val buffer = NothingFrame.buffer()
        val stream = bytesOf(0, 0x33) + a + b
        val frames = buffer.feed(stream.copyOfRange(0, 9)) + buffer.feed(stream.copyOfRange(9, stream.size))
        assertEquals(listOf(a.toHex(), b.toHex()), frames.map { it.toHex() })
    }

    @Test fun framesWithAnErrorCodeOrAnotherDeviceTypeAreNotAccepted() {
        assertTrue(NothingFrame(0x0120, 0x4007, 0, ByteArray(0)).accepted)
        assertFalse(NothingFrame(0x0123, 0x4007, 0, ByteArray(0)).accepted)
        assertFalse(NothingFrame(0x0220, 0x4007, 0, ByteArray(0)).accepted)
        assertEquals(0xc007, NothingFrame(0x0120, 0x4007, 0, ByteArray(0)).message)
    }

    @Test fun namesPickTheExactModel() {
        assertEquals(NothingModel.EAR_1, NothingModel.forName("Nothing ear (1)"))
        assertEquals(NothingModel.EAR_2, NothingModel.forName("Ear (2)"))
        assertEquals(NothingModel.EAR_A, NothingModel.forName("Nothing Ear (a)"))
        assertEquals(NothingModel.CMF_BUDS_2, NothingModel.forName("CMF Buds 2"))
        assertEquals(NothingModel.CMF_BUDS_2A, NothingModel.forName("CMF Buds 2a"))
        assertEquals(NothingModel.CMF_BUDS_2_PLUS, NothingModel.forName("CMF Buds 2 Plus"))
        assertEquals(NothingModel.CMF_BUDS_PRO_2, NothingModel.forName("CMF Buds Pro 2"))
        assertNull(NothingModel.forName("WH-1000XM4"))
    }

    @Test fun startAsksOnlyForWhatTheModelHas() {
        fun commands(model: NothingModel) = NothingDriver(model).start().map { NothingFrame.decode(it)!!.command }
        assertEquals(listOf(0xc042, 0xc007, 0xc00e), commands(NothingModel.EAR_STICK))
        assertEquals(listOf(0xc042, 0xc007, 0xc00e, 0xc01e, 0xc050, 0xc04e, 0xc041, 0xc018, 0xc04f), commands(NothingModel.CMF_BUDS_2_PLUS))
    }

    @Test fun countingModelsRaiseTheSequenceAndSetTheFlag() {
        val frames = NothingDriver(NothingModel.EAR_A).start().map { NothingFrame.decode(it)!! }
        assertEquals(listOf(0, 1, 2, 3, 4), frames.map { it.sequence })
        assertTrue(frames.all { it.control and NothingFrame.COUNTED != 0 })
        assertEquals(0x5160, frames[1].control)
        val plain = NothingDriver(NothingModel.EAR_2).start().map { NothingFrame.decode(it)!! }
        assertTrue(plain.all { it.sequence == 0 && it.control and NothingFrame.COUNTED == 0 })
    }

    @Test fun batteryPayloadGivesLevelsAndCharging() {
        val driver = NothingDriver(NothingModel.EAR_2)
        driver.receive(NothingFrame(0x0120, 0xe001, 0, bytesOf(3, 2, 0x64, 3, 0x32, 4, 0x80 or 20)).encode())
        assertEquals(listOf(Battery(Part.LEFT, 100), Battery(Part.RIGHT, 50), Battery(Part.CASE, 20, charging = true)),
            driver.state.value.batteries)
        // One earbud in the case: only it and the case are listed; the other keeps its last level.
        driver.receive(NothingFrame(0x0120, 0x4007, 0, bytesOf(1, 3, 0x80 or 55)).encode())
        assertEquals(Battery(Part.RIGHT, 55, charging = true), driver.state.value.batteries[1])
        assertEquals(3, driver.state.value.batteries.size)
    }

    @Test fun parsersReadEveryReport() {
        val driver = NothingDriver(NothingModel.CMF_BUDS_2_PLUS)
        fun push(command: Int, vararg payload: Int) = driver.receive(NothingFrame(0x0100, command, 0, bytesOf(*payload)).encode())
        driver.receive(NothingFrame(0x0100, 0x4042, 0, "1.0.1.52".toByteArray()).encode())
        push(0x401e, 1, 7, 0)
        push(0x400e, 1, 1, 1)
        push(0x4050, 3)
        push(0x404e, 1, 6)
        push(0x404f, 1)
        push(0x4041, 0)
        push(0x4018, 2, 2, 1, 2, 2, 3, 1, 7, 0x0a)
        val s = driver.state.value
        assertEquals("1.0.1.52", s.firmware)
        assertEquals("TRANSPARENCY", s.noise!!.active)
        assertEquals(true, s.toggle(NothingDriver.IN_EAR))
        assertEquals("POP", s.eq!!.active)
        assertEquals(true, s.toggle(NothingDriver.ULTRA_BASS))
        assertEquals(3, s.choice(NothingDriver.ULTRA_BASS_LEVEL))
        assertEquals(true, s.toggle(NothingDriver.SPATIAL))
        assertEquals(false, s.toggle(NothingDriver.LOW_LATENCY))
        assertEquals(2, s.choice("gesture-2-2"))
        assertEquals(0x0a, s.choice("gesture-3-7"))
    }

    @Test fun aNoiseReportOfAnotherShapeOrAModeTheModelLacksIsIgnored() {
        val driver = NothingDriver(NothingModel.EAR_A)
        driver.receive(NothingFrame(0x0100, 0x401e, 0, bytesOf(2, 1, 0)).encode())
        assertNull(driver.state.value.noise!!.active)
        driver.receive(NothingFrame(0x0100, 0x401e, 0, bytesOf(1, 7, 0)).encode())   // no transparency on the Ear (a) list
        assertNull(driver.state.value.noise!!.active)
        driver.receive(NothingFrame(0x0103, 0x401e, 0, bytesOf(1, 1, 0)).encode())   // error code
        assertNull(driver.state.value.noise!!.active)
    }

    @Test fun writesCarryTheDocumentedPayloads() {
        val driver = NothingDriver(NothingModel.CMF_BUDS_2_PLUS)
        fun sent(frames: List<ByteArray>) = NothingFrame.decode(frames.single())!!.let { "%04x %s".format(it.command, it.payload.toHex()) }
        assertEquals("f00f 01 07 00", sent(driver.setNoise("TRANSPARENCY")))
        assertEquals("f01d 05 00", sent(driver.setEqPreset("CLASSICAL")))
        assertEquals("f004 01 01 00", sent(driver.setToggle(NothingDriver.IN_EAR, false)))
        assertEquals("f052 01", sent(driver.setToggle(NothingDriver.SPATIAL, true)))
        assertEquals("f040 01", sent(driver.setToggle(NothingDriver.LOW_LATENCY, true)))
        assertEquals("f040 02", sent(driver.setToggle(NothingDriver.LOW_LATENCY, false)))
        assertEquals("f051 01 04", sent(driver.setToggle(NothingDriver.ULTRA_BASS, true)))
        assertEquals("f051 01 0a", sent(driver.setChoice(NothingDriver.ULTRA_BASS_LEVEL, 5)))
        assertEquals("f003 01 03 01 09 13", sent(driver.setChoice("gesture-3-9", 0x13)))
    }

    @Test fun whatAModelLacksIsNeverSent() {
        val stick = NothingDriver(NothingModel.EAR_STICK)
        assertTrue(stick.setNoise("HIGH").isEmpty())
        assertTrue(stick.setEqPreset("POP").isEmpty())
        assertTrue(stick.setToggle(NothingDriver.SPATIAL, true).isEmpty())
        assertNull(stick.state.value.noise)
        val ear1 = NothingDriver(NothingModel.EAR_1)
        assertTrue(ear1.setChoice("gesture-2-3", NothingAction.NEXT.code).isEmpty())   // left triple tap: none or previous
        assertTrue(ear1.setChoice("gesture-2-3", NothingAction.PREVIOUS.code).isNotEmpty())
        assertTrue(ear1.setChoice(NothingDriver.ULTRA_BASS_LEVEL, 3).isEmpty())
    }

    @Test fun everyModelRunsAgainstItsDemo() {
        for (model in NothingModel.entries) {
            val driver = NothingDriver(model)
            val demo = NothingDemo(model)
            converse(driver, demo)
            val s = driver.state.value
            assertEquals(model.label, "1.0.1.101", s.firmware)
            assertEquals(model.label, 3, s.batteries.size)
            assertEquals(model.label, model.noise.isNotEmpty(), s.noise?.active != null)
            assertEquals(model.label, model.presets.isNotEmpty(), s.eq?.active != null)
            assertTrue(model.label, s.controls.all { c -> (c as? Toggle)?.value != null || (c as? Choice)?.value != null })
            if (model.noise.isNotEmpty()) {
                val last = model.noise.last().name
                converse(driver, demo, driver.setNoise(last))
                // The demo remembers the write: a fresh driver reads the new mode back.
                val again = NothingDriver(model).also { converse(it, demo) }
                assertEquals(last, again.state.value.noise!!.active)
            }
        }
    }
}
