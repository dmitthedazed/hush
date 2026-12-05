package com.occaecat.hush.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandTest {
    private val all = listOf(
        Command.Connect, Command.Disconnect, Command.CycleNoise, Command.Refresh,
        Command.SetMode(NoiseMode.AMBIENT), Command.SetAmbientLevel(7), Command.SetVoiceFocus(true),
        Command.SetToggle("stc", false), Command.SetEqPreset("22"),
    )

    @Test fun everyCommandRoundTrips() {
        for (c in all) assertEquals(c, Command.decode(c.encode()))
    }

    /** The wire format: a phone and a watch of different versions must keep reading each other. */
    @Test fun wireFormatIsPinned() {
        fun wire(c: Command) = String(c.encode())
        assertEquals("""{"op":"connect"}""", wire(Command.Connect))
        assertEquals("""{"op":"disconnect"}""", wire(Command.Disconnect))
        assertEquals("""{"op":"cycle"}""", wire(Command.CycleNoise))
        assertEquals("""{"op":"refresh"}""", wire(Command.Refresh))
        assertEquals(Command.SetMode(NoiseMode.NOISE_CANCELLING), Command.decode("""{"op":"mode","v":"NOISE_CANCELLING"}""".toByteArray()))
        assertEquals(Command.SetAmbientLevel(12), Command.decode("""{"op":"ambient","v":12}""".toByteArray()))
        assertEquals(Command.SetVoiceFocus(false), Command.decode("""{"op":"focus","v":false}""".toByteArray()))
        assertEquals(Command.SetToggle("dsee", true), Command.decode("""{"op":"toggle","id":"dsee","v":true}""".toByteArray()))
        assertEquals(Command.SetEqPreset("160"), Command.decode("""{"op":"eq","v":"160"}""".toByteArray()))
    }

    @Test fun anOlderWatchStillSwitchesSonyToggles() {
        assertEquals(Command.SetToggle("stc", true), Command.decode("""{"op":"stc","v":true}""".toByteArray()))
        assertEquals(Command.SetToggle("dsee", false), Command.decode("""{"op":"dsee","v":false}""".toByteArray()))
    }

    @Test fun garbageIsDropped() {
        assertNull(Command.decode("""{"op":"selfdestruct"}""".toByteArray()))
        assertNull(Command.decode("""{"op":"mode","v":"LOUD"}""".toByteArray()))
        assertNull(Command.decode("""{"op":"ambient"}""".toByteArray()))
        assertNull(Command.decode("not json".toByteArray()))
        assertNull(Command.decode(ByteArray(0)))
    }
}
