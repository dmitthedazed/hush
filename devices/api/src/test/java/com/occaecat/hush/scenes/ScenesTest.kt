package com.occaecat.hush.scenes

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.DeviceController
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.NoiseControl
import com.occaecat.hush.devices.NoiseKind
import com.occaecat.hush.devices.NoiseMode
import com.occaecat.hush.devices.NoiseUi
import com.occaecat.hush.devices.SceneSwitch
import com.occaecat.hush.devices.SceneSwitches
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The scene engine on a fake headset with noise control and one switch (Sony's Speak-to-Chat). */
class ScenesTest {
    private class Headset : DeviceController {
        override val state: StateFlow<DeviceState> = MutableStateFlow(DeviceState("Fake", Connection.CONNECTED, subtitle = null))
        @Composable override fun Render(modifier: Modifier, connected: Boolean) {}

        val noiseState = MutableStateFlow<NoiseUi?>(NoiseUi("amb"))
        override val noise = object : NoiseControl {
            override val modes = listOf(NoiseMode("nc", "NC", NoiseKind.CANCELLING, 0), NoiseMode("amb", "Ambient", NoiseKind.AMBIENT, 0))
            override val state: StateFlow<NoiseUi?> = noiseState
            override fun setMode(id: String) { noiseState.value = NoiseUi(id) }
        }

        var speakToChat = true
        override val sceneSwitches = object : SceneSwitches {
            override val list = listOf(SceneSwitch("speakToChat", "Speak-to-Chat"))
            override fun get(id: String) = speakToChat.takeIf { id == "speakToChat" }
            override fun set(id: String, on: Boolean) { if (id == "speakToChat") speakToChat = on }
        }
    }

    private val commute = Scene("commute", "Commute", "commute", SceneAction("nc", switches = mapOf("speakToChat" to false)))
    private val office = Scene("office", "Office", "office", SceneAction("amb", switches = mapOf("speakToChat" to true)))

    @Test
    fun toggleAppliesAndRestores() {
        val h = Headset()
        Scenes.toggle("t1", h, commute)
        assertEquals("nc", h.noiseState.value?.active)
        assertEquals(false, h.speakToChat)
        assertEquals("commute", Scenes.active.value["t1"])
        Scenes.toggle("t1", h, commute)
        assertEquals("amb", h.noiseState.value?.active)
        assertEquals(true, h.speakToChat)
        assertNull(Scenes.active.value["t1"])
    }

    /** The open item "Speak-to-Chat shows off again": leaving a scene by the noise button kept its switches. */
    @Test
    fun manualChangeGivesSwitchesBack() {
        val h = Headset()
        Scenes.apply("t2", h, commute)
        h.noise.setMode("amb") // the user, on the headset or in the app
        Scenes.clear("t2", h)
        assertEquals("amb", h.noiseState.value?.active)
        assertEquals(true, h.speakToChat)
        assertNull(Scenes.active.value["t2"])
    }

    @Test
    fun aSwitchTheUserMovedSinceStays() {
        val h = Headset()
        h.speakToChat = false
        Scenes.apply("t3", h, office) // scene turns it on
        h.speakToChat = false // the user turns it off again by hand
        Scenes.clear("t3", h)
        assertEquals(false, h.speakToChat)
    }

    @Test
    fun sceneToSceneReturnsToTheOriginalState() {
        val h = Headset()
        Scenes.apply("t4", h, commute)
        Scenes.apply("t4", h, office)
        assertEquals(true, h.speakToChat)
        Scenes.toggle("t4", h, office)
        assertEquals("amb", h.noiseState.value?.active)
        assertEquals(true, h.speakToChat)
    }

    @Test
    fun clearWithoutAControllerOnlyForgets() {
        val h = Headset()
        Scenes.apply("t5", h, commute)
        Scenes.clear("t5")
        assertEquals(false, h.speakToChat)
        assertNull(Scenes.active.value["t5"])
    }
}
