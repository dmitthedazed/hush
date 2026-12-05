package com.occaecat.hush.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginApiTest {
    private val snapshot = PluginSnapshot(
        key = "sony:00:00:5E:00:53:00", name = "WH-1000XM4", model = "WH-1000XM4", address = null, connected = true,
        batteries = listOf(PluginSnapshot.Battery("left", 60, false), PluginSnapshot.Battery("right", 40, true), PluginSnapshot.Battery("case", 10, false)),
        noiseModes = listOf(PluginSnapshot.NoiseMode("nc", "Noise cancelling", "cancelling"), PluginSnapshot.NoiseMode("off", "Off", "off")),
        noiseMode = "nc", toggles = listOf(PluginSnapshot.Toggle("stc", "Speak-to-Chat", true)),
        scenes = listOf(PluginSnapshot.Scene("commute", "Commute")), scene = null, volume = 12, volumeSteps = 31,
    )

    @Test
    fun snapshotRoundTrips() {
        assertEquals(snapshot, PluginSnapshot.parse(snapshot.toJson().toString()))
        assertEquals("the case never counts", 40, snapshot.battery)
        assertTrue(snapshot.charging)
    }

    @Test
    fun noDeviceAndGarbageAreNull() {
        assertNull(PluginSnapshot.parse(null))
        assertNull(PluginSnapshot.parse("null"))
        assertNull(PluginSnapshot.parse("{}"))
        assertNull(PluginSnapshot.parse("garbage"))
    }

    @Test
    fun aNewerHostsExtraFieldsAreIgnored() {
        val json = snapshot.toJson().put("future", 1).toString()
        assertEquals(snapshot, PluginSnapshot.parse(json))
    }

    @Test
    fun everyActionRoundTripsAndNamesItsPermission() {
        val all = listOf(
            PluginAction.SetNoiseMode("nc"), PluginAction.CycleNoiseMode, PluginAction.SetToggle("stc", false),
            PluginAction.ApplyScene("commute"), PluginAction.ClearScene, PluginAction.Connect, PluginAction.Disconnect, PluginAction.SetVolume(7),
        )
        for (a in all) assertEquals(a, PluginAction.parse(a.toJson().toString()))
        assertEquals(PluginPermission.SET_NOISE, PluginAction.CycleNoiseMode.needs)
        assertEquals(PluginPermission.SCENES, PluginAction.ApplyScene("x").needs)
    }

    /** The safety model: what is closed to plugins cannot even be said. */
    @Test
    fun powerOffFirmwareAndRawFramesCannotBeExpressed() {
        for (name in listOf("power_off", "firmware_update", "update_firmware", "raw", "send_frame", "forget", "factory_reset")) {
            assertNull(name, PluginAction.parse("""{"action":"$name"}"""))
        }
        assertNull(PluginAction.parse("""{"action":"set_noise_mode"}"""))
        assertNull(PluginAction.parse(null))
        assertTrue(PluginPermission.entries.none { it.id.contains("power") || it.id.contains("firmware") || it.id.contains("raw") })
    }

    @Test
    fun manifestPermissions() {
        assertEquals(setOf(PluginPermission.READ_STATE, PluginPermission.SET_NOISE), PluginPermission.parse("read_state, set_noise,power_off"))
        assertEquals(listOf("power_off"), PluginPermission.unknown("read_state, set_noise,power_off"))
        assertTrue(PluginPermission.parse(null).isEmpty())
    }

    @Test
    fun results() {
        assertTrue(PluginResult.parse(PluginResult.OK.toJson()).ok)
        val refused = PluginResult.parse(PluginResult(false, "not allowed").toJson())
        assertFalse(refused.ok)
        assertEquals("not allowed", refused.error)
        assertFalse(PluginResult.parse(null).ok)
        assertFalse(PluginResult.parse("x").ok)
    }
}
