package com.occaecat.hush.soundcore

import com.occaecat.hush.headset.*
import org.junit.Assert.*
import org.junit.Test

class SoundcoreTest {
    /** The state request earshot quotes from a capture of the official app (MIT). */
    @Test fun thePublishedStateRequest() {
        assertEquals("08 ee 00 00 00 01 01 0a 00 02", SoundcorePacket(0x0101).encode().toHex())
        assertEquals(0x0101, SoundcorePacket.decode(hex("08 ee 00 00 00 01 01 0a 00 02"))!!.command)
        assertNull(SoundcorePacket.decode(hex("08 ee 00 00 00 01 01 0a 00 03")))
    }

    @Test fun inboundFramesAndTheBuffer() {
        val a = SoundcorePacket(0x0601, bytesOf(1, 0x31, 0, 0, 0, 0, 0), inbound = true).encode()
        assertEquals("09 ff 00 00 01 06 01 11 00", a.copyOfRange(0, 9).toHex())
        val b = SoundcorePacket(0x0101, ByteArray(40), inbound = true).encode()
        val buffer = SoundcorePacket.buffer()
        val stream = bytesOf(0x55, 0x09) + a + b
        assertEquals(listOf(a.toHex(), b.toHex()), (buffer.feed(stream.copyOfRange(0, 12)) + buffer.feed(stream.copyOfRange(12, stream.size))).map { it.toHex() })
    }

    @Test fun serviceUuidsAndNames() {
        assertEquals(listOf("0cf12d31-fac3-4553-bd80-d6832e7b3947"), SoundcoreModel.LIBERTY_4_NC.uuids)
        assertEquals("0cf12d31-fac3-4553-bd80-d6832e71202c", SoundcoreModel.R60I_NC.uuids.last())
        assertEquals(SoundcoreModel.LIBERTY_4_NC, SoundcoreModel.forName("soundcore Liberty 4 NC"))
        assertEquals(SoundcoreModel.SPACE_ONE, SoundcoreModel.forName("Soundcore Space One"))
        assertEquals(SoundcoreModel.SPACE_ONE_PRO, SoundcoreModel.forName("soundcore Space One Pro"))
        assertEquals(SoundcoreModel.LIBERTY_5, SoundcoreModel.forName("soundcore Liberty 5"))
        assertNull(SoundcoreModel.forName("soundcore Liberty 5 Pro"))
        assertNull(SoundcoreModel.forName("JBL soundcore Liberty 4 NC"))
    }

    private fun stateOf(model: SoundcoreModel, edit: (ByteArray) -> Unit = {}): ByteArray {
        val demo = SoundcoreDemo(model)
        val reply = demo.receive(SoundcorePacket(0x0101).encode()).single()
        val body = SoundcorePacket.decode(reply)!!.body
        edit(body)
        return SoundcorePacket(0x0101, body, inbound = true).encode()
    }

    @Test fun aMatchingStateIsReadAndWritable() {
        val driver = SoundcoreDriver(SoundcoreModel.LIBERTY_4_NC)
        driver.receive(stateOf(SoundcoreModel.LIBERTY_4_NC))
        val s = driver.state.value
        assertTrue(driver.writable)
        // Five-step scale: 4 = 80 %, 3 = 60 %; the right bud charges.
        assertEquals(listOf(Battery(Part.LEFT, 80), Battery(Part.RIGHT, 60, charging = true), Battery(Part.CASE, 60)), s.batteries)
        assertEquals("03.11", s.firmware)
        assertEquals("ANC", s.noise!!.active)
        assertEquals(3, s.choice(SoundcoreDriver.LEVEL))
        assertEquals(true, s.toggle(SoundcoreDriver.WIND))
        assertEquals(1, s.choice("auto-off"))
        assertEquals(true, s.toggle("multipoint"))
    }

    @Test fun anotherSerialOrSizeMakesItReadOnly() {
        val wrongSerial = SoundcoreDriver(SoundcoreModel.LIBERTY_4_NC)
        wrongSerial.receive(stateOf(SoundcoreModel.LIBERTY_4_NC) { it[16] = '9'.code.toByte() })
        assertFalse(wrongSerial.writable)
        assertEquals("ANC", wrongSerial.state.value.noise!!.active)
        assertTrue(wrongSerial.setNoise("NORMAL").isEmpty())
        assertTrue(wrongSerial.setToggle("multipoint", false).isEmpty())

        val shorter = SoundcoreDriver(SoundcoreModel.LIBERTY_4_NC)
        val body = SoundcorePacket.decode(stateOf(SoundcoreModel.LIBERTY_4_NC))!!.body
        shorter.receive(SoundcorePacket(0x0101, body.copyOf(150), inbound = true).encode())
        assertFalse(shorter.writable)
        assertNull(shorter.state.value.noise!!.active)
    }

    @Test fun modeWritesSendTheWholeBlockBack() {
        val driver = SoundcoreDriver(SoundcoreModel.R50I_NC)
        driver.receive(stateOf(SoundcoreModel.R50I_NC) { it[64 + 5] = 0x42 })
        val write = SoundcorePacket.decode(driver.setNoise("TRANSPARENCY").first())!!
        assertEquals(0x0681, write.command)
        // Byte 2 mirrors the mode on this codec; byte 5 (not understood) goes back as read.
        assertEquals("01 31 01 00 01 42 00", write.body.toHex())
        val level = SoundcorePacket.decode(driver.setChoice(SoundcoreDriver.LEVEL, 5).first())!!
        assertEquals(0x51, level.body[1].u())
        val wind = SoundcorePacket.decode(driver.setToggle(SoundcoreDriver.WIND, false).first())!!
        assertEquals(0, wind.body[4].u())
        assertTrue(driver.setChoice(SoundcoreDriver.LEVEL, 6).isEmpty())
    }

    @Test fun settingWrites() {
        val driver = SoundcoreDriver(SoundcoreModel.SPACE_A40)
        driver.receive(stateOf(SoundcoreModel.SPACE_A40))
        fun sent(f: List<ByteArray>) = SoundcorePacket.decode(f.first())!!.let { "%04x %s".format(it.command, it.body.toHex()) }
        assertEquals("0183 00", sent(driver.setToggle("touch-tone", false)))
        assertEquals("0187 01", sent(driver.setToggle("gaming", true)))
        assertEquals("0186 01 03", sent(driver.setChoice("auto-off", 3)))
        assertEquals("0186 00 00", sent(driver.setChoice("auto-off", -1)))
        assertTrue(driver.setChoice("auto-off", 4).isEmpty())
        assertTrue(driver.setToggle("surround", true).isEmpty())
    }

    @Test fun sessionInitIsSentOnceOnModelsThatNeedIt() {
        val driver = SoundcoreDriver(SoundcoreModel.LIBERTY_5)
        val first = driver.receive(stateOf(SoundcoreModel.LIBERTY_5)).map { SoundcorePacket.decode(it)!!.command }
        assertEquals(listOf(0x0501, 0x0581), first)
        assertTrue(driver.receive(stateOf(SoundcoreModel.LIBERTY_5)).isEmpty())
        assertTrue(SoundcoreDriver(SoundcoreModel.SPACE_ONE).receive(stateOf(SoundcoreModel.SPACE_ONE)).isEmpty())
    }

    @Test fun headphonesHaveOneBattery() {
        val driver = SoundcoreDriver(SoundcoreModel.SPACE_ONE_PRO)
        driver.receive(stateOf(SoundcoreModel.SPACE_ONE_PRO))
        // Nine-step scale: 4 = 50 %.
        assertEquals(listOf(Battery(Part.MAIN, 50)), driver.state.value.batteries)
    }

    @Test fun everyModelRunsAgainstItsDemo() {
        for (model in SoundcoreModel.entries) {
            val driver = SoundcoreDriver(model)
            val demo = SoundcoreDemo(model)
            converse(driver, demo)
            assertTrue(model.label, driver.writable)
            assertTrue(model.label, driver.state.value.controls.all { (it as? Toggle)?.value != null || (it as? Choice)?.value != null })
            converse(driver, demo, driver.setNoise("NORMAL"))
            assertEquals(model.label, "NORMAL", driver.state.value.noise!!.active)
            converse(driver, demo, driver.setToggle(model.switches.first { !it.autoOff }.id, false))
            assertEquals(model.label, false, driver.state.value.toggle(model.switches.first { !it.autoOff }.id))
        }
    }
}
