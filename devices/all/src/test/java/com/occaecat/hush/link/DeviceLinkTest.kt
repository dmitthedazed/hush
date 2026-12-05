package com.occaecat.hush.link

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.occaecat.hush.Brands
import com.occaecat.hush.Phase
import com.occaecat.hush.devices.BatteryLevel
import com.occaecat.hush.devices.BatteryPart
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.NoiseControl
import com.occaecat.hush.devices.NoiseKind
import com.occaecat.hush.devices.NoiseLevel
import com.occaecat.hush.devices.NoiseUi
import com.occaecat.hush.devices.Preset
import com.occaecat.hush.devices.PresetGroup
import com.occaecat.hush.devices.QuickControls
import com.occaecat.hush.devices.QuickMode
import com.occaecat.hush.devices.QuickToggle
import com.occaecat.hush.devices.Shell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.occaecat.hush.devices.NoiseMode as DeviceNoiseMode

/** Any brand's controller on the watch link: what the watch sees of it and what its commands do to it. */
class DeviceLinkTest {
    /** A brand nobody ships: two buds, an adaptive mode the watch has no button for, one switch. */
    private class Fake(connection: Connection = Connection.CONNECTED, failure: String? = null) : DeviceController {
        val calls = mutableListOf<String>()

        override val state = MutableStateFlow(
            DeviceState(
                "Buds", connection, subtitle = null, failure = failure,
                batteries = listOf(BatteryLevel(70, part = BatteryPart.LEFT), BatteryLevel(55, charging = true, part = BatteryPart.RIGHT), BatteryLevel(90, part = BatteryPart.CASE)),
            )
        )

        @Composable override fun Render(modifier: Modifier, connected: Boolean) {}

        override val noise = object : NoiseControl {
            override val modes = listOf(
                DeviceNoiseMode("anc", "ANC", NoiseKind.CANCELLING, 0),
                DeviceNoiseMode("smart", "Smart", NoiseKind.ADAPTIVE, 0),
                DeviceNoiseMode("hear", "Hear", NoiseKind.AMBIENT, 0, hasOptions = true),
                DeviceNoiseMode("off", "Off", NoiseKind.OFF, 0),
            )
            override val state: StateFlow<NoiseUi?> = MutableStateFlow(NoiseUi("hear", NoiseLevel("Level", 3, 1..5), voiceFocus = true))
            override fun setMode(id: String) { calls += "mode $id" }
            override fun setLevel(level: Int, dragging: Boolean) { calls += "level $level" }
            override fun setVoiceFocus(on: Boolean) { calls += "focus $on" }
        }

        override val quick = object : QuickControls {
            override val modes: StateFlow<List<QuickMode>> = MutableStateFlow(emptyList())
            override fun setMode(id: String) {}
            override fun cycleMode() { calls += "cycle" }
            override val toggles: StateFlow<List<QuickToggle>> =
                MutableStateFlow(listOf(QuickToggle("wind", "Wind", checked = false, enabled = true), QuickToggle("hidden", "Hidden", checked = true, enabled = false)))
            override fun toggle(id: String) { calls += "toggle $id" }
        }

        override fun reconnect() { calls += "reconnect" }
        override fun disconnect() { calls += "disconnect" }
    }

    private fun snapshot(c: Fake, presets: List<PresetGroup> = emptyList()) =
        deviceSnapshot(c, c.state.value, c.noise.state.value, c.quick.toggles.value, presets, "fake")

    @Test fun theWatchSeesAnyBrandTheSameWay() {
        val s = snapshot(Fake(), listOf(PresetGroup("Theirs", listOf(Preset("a", "Flat", false))), PresetGroup("Yours", listOf(Preset("b", "Bass", true)))))
        assertEquals(Phase.CONNECTED, s.phase)
        assertEquals("Buds", s.name)
        // The lower bud, never the case.
        assertEquals(55, s.battery)
        assertTrue(s.charging)
        assertEquals(NoiseMode.AMBIENT, s.mode)
        // The adaptive mode has no button on the watch.
        assertEquals(listOf(NoiseMode.NOISE_CANCELLING, NoiseMode.AMBIENT, NoiseMode.OFF), s.modes)
        assertEquals(3, s.ambientLevel)
        assertEquals(5, s.ambientMax)
        assertEquals(true, s.voiceFocus)
        // A switch that can't be used right now is left out.
        assertEquals(listOf(Snapshot.Toggle("wind", "Wind", false)), s.toggles)
        assertEquals("b", s.eqPreset)
        assertEquals(listOf(Snapshot.Preset("a", "Flat"), Snapshot.Preset("b", "Bass")), s.eqPresets)
        assertEquals("fake", s.brand)
        assertEquals(listOf("LEFT", "RIGHT", "CASE"), s.components.map { it.part })
    }

    @Test fun aDeviceWithoutNoiseControlOrEqShowsNone() {
        val bare = object : DeviceController {
            override val state = MutableStateFlow(DeviceState("Plain", Connection.CONNECTED, subtitle = null))
            @Composable override fun Render(modifier: Modifier, connected: Boolean) {}
        }
        val s = deviceSnapshot(bare, bare.state.value, null, emptyList(), emptyList(), null)
        assertNull(s.mode)
        assertEquals(emptyList<NoiseMode>(), s.modes)
        assertNull(s.ambientMax)
        assertNull(s.battery)
        assertNull(s.eqPreset)
    }

    @Test fun disconnectedIsIdleUnlessTheLastAttemptFailed() {
        assertEquals(Phase.IDLE, linkPhase(Connection.DISCONNECTED, null))
        assertEquals(Phase.FAILED, linkPhase(Connection.DISCONNECTED, "Timed out"))
        assertEquals(Phase.CONNECTING, linkPhase(Connection.CONNECTING, "stale"))
        assertEquals(Phase.RECONNECTING, linkPhase(Connection.RECONNECTING, null))
        assertEquals(Phase.FAILED, snapshot(Fake(Connection.DISCONNECTED, "Timed out")).phase)
    }

    @Test fun commandsReachTheControllerInItsOwnTerms() {
        fun calls(command: Command, c: Fake = Fake()) = c.also { it.run(command) }.calls
        assertEquals(listOf("mode anc"), calls(Command.SetMode(NoiseMode.NOISE_CANCELLING)))
        assertEquals(listOf("mode hear", "level 4"), calls(Command.SetAmbientLevel(4)))
        assertEquals(listOf("focus false"), calls(Command.SetVoiceFocus(false)))
        assertEquals(listOf("cycle"), calls(Command.CycleNoise))
        assertEquals(listOf("disconnect"), calls(Command.Disconnect))
        assertEquals(emptyList<String>(), calls(Command.Refresh))
    }

    @Test fun aToggleOnlyFlipsWhenTheWatchWantsTheOtherState() {
        assertEquals(listOf("toggle wind"), Fake().also { it.run(Command.SetToggle("wind", true)) }.calls)
        assertEquals(emptyList<String>(), Fake().also { it.run(Command.SetToggle("wind", false)) }.calls)
        assertEquals(emptyList<String>(), Fake().also { it.run(Command.SetToggle("nothing", true)) }.calls)
    }

    @Test fun connectOnlyGoesOutWhenThereIsNoSession() {
        var asked = 0
        assertEquals(emptyList<String>(), Fake().also { c -> c.run(Command.Connect) { asked++ } }.calls)
        assertEquals(0, asked)
        assertEquals(listOf("reconnect"), Fake(Connection.DISCONNECTED).also { c -> c.run(Command.Connect) { asked++ } }.calls)
        assertEquals(1, asked)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun everyShellGetsTheBrandsThatRunThere() {
        // The brand modules keep their scopes on the main dispatcher, which a JVM test has to supply.
        kotlinx.coroutines.Dispatchers.setMain(kotlinx.coroutines.test.UnconfinedTestDispatcher())
        assertEquals(Brands.all, Brands.on(Shell.PHONE))
        for (shell in Shell.entries) assertTrue(Brands.on(shell).all { shell in it.shells })
        // A wired phone accessory has nothing to hold on a TV or a watch.
        assertTrue(Brands.on(Shell.TV).none { it.id == "apple" })
        assertEquals(Brands.on(Shell.TV), Brands.on(Shell.WATCH))
        assertEquals(Brands.all.size, Brands.all.map { it.id }.toSet().size)
    }
}
