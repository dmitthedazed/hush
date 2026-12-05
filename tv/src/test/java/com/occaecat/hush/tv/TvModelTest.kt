package com.occaecat.hush.tv

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.devices.HeroChip
import com.occaecat.hush.devices.NoiseKind
import com.occaecat.hush.devices.NoiseLevel
import com.occaecat.hush.devices.NoiseMode
import com.occaecat.hush.devices.NoiseUi
import com.occaecat.hush.devices.Setting
import com.occaecat.hush.devices.SettingsGroup
import com.occaecat.hush.devices.Tab
import com.occaecat.hush.tv.ui.BatteryGlyph
import com.occaecat.hush.tv.ui.Line
import com.occaecat.hush.tv.ui.SessionNotice
import com.occaecat.hush.tv.ui.bandFill
import com.occaecat.hush.tv.ui.batteryGlyph
import com.occaecat.hush.tv.ui.on
import com.occaecat.hush.tv.ui.sessionNotice
import com.occaecat.hush.tv.ui.signed
import com.occaecat.hush.tv.ui.statusChips
import com.occaecat.hush.tv.ui.statusLine
import org.junit.Assert.assertEquals
import org.junit.Test

class TvModelTest {
    private fun state(connection: Connection, banner: String? = null, failure: String? = null, statusText: String? = null, chips: List<HeroChip> = emptyList()) =
        DeviceState("Buds", connection, subtitle = null, banner = banner, failure = failure, statusText = statusText, heroChips = chips)

    private val nc = NoiseMode("nc", "ANC", NoiseKind.CANCELLING, 0, title = "Noise cancelling")
    private val ambient = NoiseMode("amb", "Ambient", NoiseKind.AMBIENT, 0, title = "Ambient sound", hasOptions = true)
    private val off = NoiseMode("off", "Off", NoiseKind.OFF, 0)
    private val modes = listOf(nc, ambient, off)

    @Test fun statusLineFollowsTheConnection() {
        assertEquals(Line.Fixed(R.string.connected), statusLine(state(Connection.CONNECTED)))
        assertEquals(Line.Fixed(R.string.applying_change), statusLine(state(Connection.CONNECTED, banner = "Applying sound quality")))
        assertEquals(Line.Fixed(R.string.connecting), statusLine(state(Connection.CONNECTING)))
        assertEquals(Line.Fixed(R.string.reconnecting), statusLine(state(Connection.RECONNECTING)))
        assertEquals(Line.Said("Switching codec"), statusLine(state(Connection.RECONNECTING, banner = "Switching codec")))
        assertEquals(Line.Fixed(R.string.not_connected), statusLine(state(Connection.DISCONNECTED)))
    }

    @Test fun aDisconnectedDeviceSaysWhyBeforeAnythingElse() {
        assertEquals(Line.Said("Timed out"), statusLine(state(Connection.DISCONNECTED, failure = "Timed out", statusText = "Not connected")))
        assertEquals(Line.Said("Controls on laptop"), statusLine(state(Connection.DISCONNECTED, statusText = "Controls on laptop")))
    }

    @Test fun sectionsShowOneNoticeAtATime() {
        assertEquals(SessionNotice.NONE, sessionNotice(state(Connection.CONNECTED)))
        assertEquals(SessionNotice.RECONNECTING, sessionNotice(state(Connection.CONNECTED, banner = "Applying")))
        assertEquals(SessionNotice.RECONNECTING, sessionNotice(state(Connection.RECONNECTING)))
        assertEquals(SessionNotice.CONNECTING, sessionNotice(state(Connection.CONNECTING)))
        assertEquals(SessionNotice.DISCONNECTED, sessionNotice(state(Connection.DISCONNECTED, banner = "stale")))
    }

    @Test fun chipsAreTheDevicesMarksThenTheNoiseMode() {
        val s = state(Connection.CONNECTED, chips = listOf(HeroChip("LDAC"), HeroChip("DSEE", dimmed = true)))
        assertEquals(listOf("LDAC", "Noise cancelling"), statusChips(s, modes, NoiseUi("nc")))
        assertEquals(listOf("LDAC", "Ambient 12"), statusChips(s, modes, NoiseUi("amb", NoiseLevel("Ambient level", 12, 1..20))))
        // A level the active mode doesn't use is not shown with it.
        assertEquals(listOf("LDAC", "Noise cancelling"), statusChips(s, modes, NoiseUi("nc", NoiseLevel("Ambient level", 12, 1..20))))
        assertEquals(listOf("LDAC"), statusChips(s, modes, NoiseUi("off")))
        assertEquals(listOf("LDAC"), statusChips(s, emptyList(), null))
        assertEquals(emptyList<String>(), statusChips(state(Connection.DISCONNECTED, chips = listOf(HeroChip("LDAC"))), modes, NoiseUi("nc")))
    }

    @Test fun batteryGlyphSteps() {
        assertEquals(BatteryGlyph.CHARGING, batteryGlyph(10, charging = true))
        assertEquals(BatteryGlyph.FULL, batteryGlyph(90, false))
        assertEquals(BatteryGlyph.HIGH, batteryGlyph(89, false))
        assertEquals(BatteryGlyph.HALF, batteryGlyph(59, false))
        assertEquals(BatteryGlyph.LOW, batteryGlyph(29, false))
    }

    @Test fun aSectionDrawsItsOwnTabsNonEmptyGroups() {
        val row = Setting.Action(Icons.Outlined.Info, "Row", null) {}
        val groups = listOf(
            SettingsGroup("Listen", listOf(row), Tab.LISTEN), SettingsGroup("Sound", listOf(row), Tab.SOUND),
            SettingsGroup("Device", listOf(row)), SettingsGroup("Empty", emptyList()),
        )
        assertEquals(listOf("Listen"), groups.on(Tab.LISTEN).map { it.title })
        assertEquals(listOf("Sound"), groups.on(Tab.SOUND).map { it.title })
        assertEquals(listOf("Device"), groups.on(Tab.DEVICE).map { it.title })
    }

    @Test fun bandsFillFromTheCentreInAnyRange() {
        assertEquals(0f, bandFill(0, -10..10))
        assertEquals(0.5f, bandFill(5, -10..10))
        assertEquals(0.5f, bandFill(-3, -6..6))
        assertEquals(1f, bandFill(-6, -6..6))
        assertEquals(1f, bandFill(9, -6..6))
        assertEquals(0f, bandFill(0, 0..0))
        assertEquals(listOf("+3", "0", "-2"), listOf(3, 0, -2).map(::signed))
    }

    @Test fun theTvOpensOnTheLastChoice() {
        assertEquals("sony:AA", startingSelection(saved = true, savedKey = "sony:AA", current = "jabra:BB"))
        // "Switch headphones" was the last thing the user did: stay on the list.
        assertEquals(null, startingSelection(saved = true, savedKey = null, current = "jabra:BB"))
        // First start after an update: the headset the older app remembered.
        assertEquals("sony:AA", startingSelection(saved = false, savedKey = null, current = "sony:AA"))
    }
}
