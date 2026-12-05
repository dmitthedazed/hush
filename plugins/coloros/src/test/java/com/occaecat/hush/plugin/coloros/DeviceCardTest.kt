package com.occaecat.hush.plugin.coloros

import com.occaecat.hush.plugin.PluginSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The My Devices card built from a plugin snapshot: no brand's mode names, only noise kinds. */
class DeviceCardTest {
    private val labels = mapOf("cancelling" to "Noise cancelling", "ambient" to "Ambient sound", "off" to "Off")
    private val headset = PluginSnapshot(
        key = "sony:00:00:5E:00:53:00", name = "My headphones", address = "00:00:5e:00:53:00", connected = true,
        batteries = listOf(PluginSnapshot.Battery("main", 72, true)),
        noiseModes = listOf(
            PluginSnapshot.NoiseMode("NOISE_CANCELLING", "Noise cancelling", "cancelling"),
            PluginSnapshot.NoiseMode("AMBIENT", "Ambient", "ambient"),
            PluginSnapshot.NoiseMode("OFF", "Off", "off"),
        ),
        noiseMode = "AMBIENT",
    )

    @Test
    fun cardIdIsTheBluetoothCardsId() {
        // md5 of the upper-case address, whatever case it arrives in.
        assertEquals(DeviceCard.deviceId("00:00:5E:00:53:00"), DeviceCard.deviceId("00:00:5e:00:53:00"))
        assertEquals(32, DeviceCard.deviceId("00:00:5E:00:53:00").length)
        assertEquals("hush_00005e005300", DeviceCard.legacyDeviceId("00:00:5E:00:53:00"))
    }

    @Test
    fun connectedCardHasBatteryAndTheActiveModeButton() {
        val o = DeviceCard.deviceData(headset, revision = 7, labels = labels, now = 1000)
        assertEquals("CONNECTED", o.getString("mConnectState"))
        assertEquals("My headphones", o.getString("mDeviceName"))
        assertEquals(72, o.getJSONArray("mBatteryList").getInt(0))
        assertEquals(true, o.getJSONArray("mBatteryInfoList").getJSONObject(0).getBoolean("charge"))
        assertEquals(7, o.getLong("revision"))
        val buttons = o.getJSONArray("shortcuts")
        assertEquals(3, buttons.length())
        val states = (0 until 3).associate { buttons.getJSONObject(it).getString("shortcutId") to buttons.getJSONObject(it).getInt("state") }
        assertEquals(mapOf("hush_mode_cancelling" to 0, "hush_mode_ambient" to 1, "hush_mode_off" to 0), states)
    }

    @Test
    fun disconnectedCardHasNoButtons() {
        val o = DeviceCard.deviceData(headset.copy(connected = false), 1, labels, now = 1000)
        assertEquals("DISCONNECTED", o.getString("mConnectState"))
        assertEquals(0, o.getJSONArray("shortcuts").length())
        assertEquals(1000, o.getJSONObject("connection").getLong("lastDisconnectTime"))
    }

    @Test
    fun onlyModesTheDeviceHasGetAButton() {
        val ncOnly = headset.copy(noiseModes = headset.noiseModes.filter { it.kind != "ambient" }, noiseMode = "OFF")
        assertEquals(2, DeviceCard.deviceData(ncOnly, 1, labels).getJSONArray("shortcuts").length())
        assertNull(DeviceCard.modeFor(ncOnly, DeviceCard.KIND_AMBIENT))
        assertEquals("NOISE_CANCELLING", DeviceCard.modeFor(ncOnly, DeviceCard.KIND_CANCELLING))
        assertEquals("off", DeviceCard.kind(ncOnly))
        assertEquals(0, DeviceCard.deviceData(headset.copy(noiseModes = emptyList(), noiseMode = null), 1, labels).getJSONArray("shortcuts").length())
    }
}
