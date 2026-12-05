package com.occaecat.hush.link

import com.occaecat.hush.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnapshotTest {
    @Test fun optionalDeviceMetadataRoundTrips() {
        val snapshot = Snapshot(
            phase = Phase.CONNECTED, name = "Example earbuds", battery = 72,
            brand = "example", capabilities = mapOf("NOISE" to "DEVICE", "VOLUME" to "PHONE"),
            components = listOf(Snapshot.ComponentBattery("MAIN", 72, false, "DEVICE"),
                Snapshot.ComponentBattery("CASE", 90, true, "DEVICE")),
            eq = Snapshot.EqMetadata("example-5", listOf("60", "250"), listOf(2, -1), -6, 6, true),
        )
        assertEquals(snapshot, Snapshot.fromJson(snapshot.toJson()))
    }

    @Test fun oldSonyMessageStillDecodesWithMissingOptionalFields() {
        val old = """{"phase":"CONNECTED","name":"WH-1000XM4","battery":80,"mode":"NOISE_CANCELLING","dseeAuto":true,"eqPresets":[0,1]}"""
        val decoded = Snapshot.fromJson(old)!!
        assertEquals("WH-1000XM4", decoded.name)
        assertEquals(listOf(Snapshot.Toggle("dsee", "DSEE Extreme", true)), decoded.toggles)
        assertEquals(listOf("0", "1"), decoded.eqPresets.map { it.id })
        assertNull(decoded.brand)
        assertEquals(emptyMap<String, String>(), decoded.capabilities)
        assertEquals(emptyList<Snapshot.ComponentBattery>(), decoded.components)
        assertNull(decoded.eq)
    }

    @Test fun defaultSnapshotRoundTrips() {
        assertEquals(Snapshot(), Snapshot.fromJson(Snapshot().toJson()))
    }

    @Test fun fullSnapshotRoundTrips() {
        val snapshot = Snapshot(
            phase = Phase.RECONNECTING, name = "Buds", battery = 40, charging = true, mode = NoiseMode.AMBIENT,
            modes = listOf(NoiseMode.AMBIENT, NoiseMode.OFF), ambientLevel = 3, ambientMax = 5, voiceFocus = true,
            toggles = listOf(Snapshot.Toggle("x", "Extra", true)), eqPreset = "b",
            eqPresets = listOf(Snapshot.Preset("a", "Flat"), Snapshot.Preset("b", "Bass")),
            hasAddress = true, reconnectReason = "Switching codec",
        )
        assertEquals(snapshot, Snapshot.fromJson(snapshot.toJson()))
    }

    /** An old phone never said how far the ambient level goes: Sony's 20. A new one without a level says so. */
    @Test fun ambientMaxFollowsWhoSent() {
        assertEquals(20, Snapshot.fromJson("""{"phase":"CONNECTED"}""")!!.ambientMax)
        assertEquals(20, Snapshot.fromJson("""{"phase":"CONNECTED"}""")!!.ambientLevel)
        assertNull(Snapshot.fromJson("""{"phase":"CONNECTED","modes":["NOISE_CANCELLING","OFF"]}""")!!.ambientMax)
        assertEquals(7, Snapshot.fromJson("""{"phase":"CONNECTED","modes":["AMBIENT"],"ambientMax":7}""")!!.ambientMax)
    }

    @Test fun oldSonyMessageKeepsBothSwitchesAndAllModes() {
        val decoded = Snapshot.fromJson("""{"phase":"CONNECTED","dseeAuto":false,"speakToChat":true,"eqPresets":[22]}""")!!
        assertEquals(
            listOf(Snapshot.Toggle("dsee", "DSEE Extreme", false), Snapshot.Toggle("stc", "Speak-to-Chat", true)),
            decoded.toggles,
        )
        assertEquals(listOf(Snapshot.Preset("22", "Preset 22")), decoded.eqPresets)
        assertEquals(NoiseMode.entries, decoded.modes)
    }

    @Test fun brokenMessagesAreDropped() {
        assertNull(Snapshot.fromJson("{}"))
        assertNull(Snapshot.fromJson("""{"phase":"ASLEEP"}"""))
        assertNull(Snapshot.fromJson("nonsense"))
    }

    @Test fun phaseHelpers() {
        assertEquals(true, Snapshot(phase = Phase.CONNECTED).connected)
        assertEquals(false, Snapshot(phase = Phase.RECONNECTING).connected)
        assertEquals(true, Snapshot(phase = Phase.RECONNECTING).busy)
        assertEquals(true, Snapshot(phase = Phase.CONNECTING).busy)
        assertEquals(false, Snapshot(phase = Phase.FAILED).busy)
    }
}
