package com.occaecat.hush.plugins

import com.occaecat.hush.plugin.PluginAction
import com.occaecat.hush.plugin.PluginEvent
import com.occaecat.hush.plugin.PluginPermission
import com.occaecat.hush.plugin.PluginPermission.CONNECTION
import com.occaecat.hush.plugin.PluginPermission.DEVICE_IDENTITY
import com.occaecat.hush.plugin.PluginPermission.READ_STATE
import com.occaecat.hush.plugin.PluginPermission.SCENES
import com.occaecat.hush.plugin.PluginPermission.SET_NOISE
import com.occaecat.hush.plugin.PluginPermission.SET_TOGGLES
import com.occaecat.hush.plugin.PluginPermission.VOLUME
import com.occaecat.hush.plugin.PluginSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The plugin safety model as checks: what a plugin was not granted, it neither sees nor does. */
class PluginGateTest {
    private val device = PluginSnapshot(
        key = "sony:00:00:5E:00:53:00", name = "Headphones", address = "00:00:5E:00:53:00", connected = true,
        batteries = listOf(PluginSnapshot.Battery("main", 80, false)),
        noiseModes = listOf(PluginSnapshot.NoiseMode("nc", "Noise cancelling", "cancelling"), PluginSnapshot.NoiseMode("off", "Off", "off")),
        noiseMode = "nc",
        toggles = listOf(PluginSnapshot.Toggle("stc", "Speak-to-Chat", true), PluginSnapshot.Toggle("dsee", "DSEE", false, enabled = false)),
        scenes = listOf(PluginSnapshot.Scene("commute", "Commute")), volume = 10, volumeSteps = 31,
    )

    private class Target(var now: PluginSnapshot?) : PluginTarget {
        val ran = mutableListOf<PluginAction>()
        var takes = true
        override fun snapshot() = now
        override fun run(action: PluginAction): Boolean { ran += action; return takes }
    }

    private fun gate(vararg p: PluginPermission, target: Target = Target(device)) = PluginGate(p.toSet(), target) to target

    @Test
    fun withoutReadStateNothingIsVisible() {
        assertNull(gate(SET_NOISE).first.state())
        assertNull(gate().first.visible())
    }

    @Test
    fun theAddressNeedsItsOwnPermission() {
        assertNull(gate(READ_STATE).first.visible()!!.address)
        // Hush's device key carries the address too: without identity the plugin gets a stand-in, stable per device.
        assertFalse(gate(READ_STATE).first.state()!!.contains("00:00:5E"))
        assertEquals(gate(READ_STATE).first.visible()!!.key, gate(READ_STATE).first.visible()!!.key)
        assertEquals(device.key, gate(READ_STATE, DEVICE_IDENTITY).first.visible()!!.key)
        assertEquals("00:00:5E:00:53:00", gate(READ_STATE, DEVICE_IDENTITY).first.visible()!!.address)
    }

    @Test
    fun anActionNeedsItsPermission() {
        val (g, t) = gate(READ_STATE)
        val all = listOf(
            PluginAction.SetNoiseMode("off"), PluginAction.CycleNoiseMode, PluginAction.SetToggle("stc", false),
            PluginAction.ApplyScene("commute"), PluginAction.ClearScene, PluginAction.Connect, PluginAction.Disconnect, PluginAction.SetVolume(3),
        )
        for (a in all) {
            val r = g.perform(a.toJson().toString())
            assertFalse(a.toString(), r.ok)
            assertTrue(r.error!!.contains("not granted"))
        }
        assertTrue("nothing reached the device", t.ran.isEmpty())
    }

    @Test
    fun grantedActionsReachTheDevice() {
        val (g, t) = gate(SET_NOISE, SET_TOGGLES, SCENES, CONNECTION, VOLUME)
        val all = listOf(
            PluginAction.SetNoiseMode("off"), PluginAction.CycleNoiseMode, PluginAction.SetToggle("stc", false),
            PluginAction.ApplyScene("commute"), PluginAction.ClearScene, PluginAction.Connect, PluginAction.Disconnect, PluginAction.SetVolume(3),
        )
        for (a in all) assertTrue(a.toString(), g.perform(a.toJson().toString()).ok)
        assertEquals(all, t.ran)
    }

    @Test
    fun whatTheDeviceDoesNotHaveIsRefused() {
        val (g, t) = gate(SET_NOISE, SET_TOGGLES, SCENES, VOLUME)
        assertEquals("no such noise mode", g.perform(PluginAction.SetNoiseMode("ambient").toJson().toString()).error)
        assertEquals("no such switch", g.perform(PluginAction.SetToggle("power", false).toJson().toString()).error)
        assertEquals("switch is not available now", g.perform(PluginAction.SetToggle("dsee", true).toJson().toString()).error)
        assertEquals("no such scene", g.perform(PluginAction.ApplyScene("x").toJson().toString()).error)
        assertEquals("volume out of range", g.perform(PluginAction.SetVolume(31).toJson().toString()).error)
        assertTrue(t.ran.isEmpty())
    }

    @Test
    fun closedToEveryPlugin() {
        val (g, t) = gate(*PluginPermission.entries.toTypedArray())
        for (name in listOf("power_off", "firmware_update", "send_frame", "raw")) {
            assertEquals("unknown action", g.perform("""{"action":"$name"}""").error)
        }
        assertEquals("unknown action", g.perform("not json").error)
        assertEquals("unknown action", g.perform(null).error)
        assertTrue(t.ran.isEmpty())
    }

    @Test
    fun disconnectedOnlyConnects() {
        val t = Target(device.copy(connected = false))
        val g = PluginGate(PluginPermission.entries.toSet(), t)
        assertEquals("not connected", g.perform(PluginAction.SetNoiseMode("off").toJson().toString()).error)
        assertTrue(g.perform(PluginAction.Connect.toJson().toString()).ok)
        t.now = null
        assertEquals("no device", g.perform(PluginAction.Connect.toJson().toString()).error)
        t.now = device; t.takes = false
        assertEquals("the device did not take it", g.perform(PluginAction.CycleNoiseMode.toJson().toString()).error)
    }

    @Test
    fun eventsFromChanges() {
        val off = device.copy(connected = false)
        assertEquals(emptyList<String>(), PluginEvents.diff(device, device))
        assertEquals(listOf(PluginEvent.DEVICE_CHANGED, PluginEvent.CONNECTED, PluginEvent.STATE), PluginEvents.diff(null, device))
        assertEquals(listOf(PluginEvent.CONNECTED, PluginEvent.STATE), PluginEvents.diff(off, device))
        val other = device.copy(key = "jabra:x")
        assertEquals(listOf(PluginEvent.DEVICE_CHANGED, PluginEvent.DISCONNECTED, PluginEvent.CONNECTED, PluginEvent.STATE), PluginEvents.diff(device, other))
        assertEquals(listOf(PluginEvent.DISCONNECTED, PluginEvent.STATE), PluginEvents.diff(device, off))
        assertEquals(listOf(PluginEvent.DEVICE_CHANGED, PluginEvent.DISCONNECTED, PluginEvent.STATE), PluginEvents.diff(device, null))
        assertEquals(listOf(PluginEvent.NOISE_CHANGED, PluginEvent.STATE), PluginEvents.diff(device, device.copy(noiseMode = "off")))
        assertEquals(listOf(PluginEvent.SCENE_CHANGED, PluginEvent.STATE), PluginEvents.diff(device, device.copy(scene = "commute")))
        assertEquals(listOf(PluginEvent.STATE), PluginEvents.diff(device, device.copy(volume = 11)))
        fun at(level: Int, charging: Boolean = false) = device.copy(batteries = listOf(PluginSnapshot.Battery("main", level, charging)))
        assertEquals(listOf(PluginEvent.BATTERY_LOW, PluginEvent.STATE), PluginEvents.diff(at(11), at(10)))
        assertEquals("once per drop", listOf(PluginEvent.STATE), PluginEvents.diff(at(10), at(9)))
        assertEquals("not while charging", listOf(PluginEvent.STATE), PluginEvents.diff(at(11), at(10, charging = true)))
    }
}

class PluginConsentTest {
    private val asks = setOf(READ_STATE, SET_NOISE)
    private val agreed = PluginConsent("aa", asks)

    @Test
    fun consentIsPinnedToSignerAndPermissions() {
        assertEquals(PluginInfo.Status.OFF, pluginStatus(1, asks, "aa", null))
        assertEquals(PluginInfo.Status.ON, pluginStatus(1, asks, "aa", agreed))
        assertEquals("asking for less keeps it on", PluginInfo.Status.ON, pluginStatus(1, setOf(READ_STATE), "aa", agreed))
        assertEquals(PluginInfo.Status.SIGNATURE_CHANGED, pluginStatus(1, asks, "bb", agreed))
        assertEquals(PluginInfo.Status.ASKS_MORE, pluginStatus(1, asks + CONNECTION, "aa", agreed))
        assertEquals(PluginInfo.Status.TOO_NEW, pluginStatus(99, asks, "aa", agreed))
    }
}
