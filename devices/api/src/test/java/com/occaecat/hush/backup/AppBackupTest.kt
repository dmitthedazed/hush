package com.occaecat.hush.backup

import com.occaecat.hush.devices.Candidate
import com.occaecat.hush.devices.DeviceRegistry
import com.occaecat.hush.devices.Transport
import com.occaecat.hush.settings.AppSettings
import com.occaecat.hush.settings.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBackupTest {
    private val unit = Candidate("sony", "wh-1000xm4", "WH-1000XM4", Transport.BLUETOOTH, "00:00:5E:00:53:01")

    @After
    fun reset() {
        AppSettings.update { AppSettings.Values() }
        DeviceRegistry.items.value.forEach { DeviceRegistry.remove(it.key) }
    }

    @Test
    fun exportThenRestoreBringsSettingsAndDevicesBack() {
        AppSettings.update { it.copy(theme = ThemeMode.DARK, online = false, activity = true) }
        DeviceRegistry.add(unit)
        val text = AppBackup.export(includeInsights = false, now = 42).toString()

        AppSettings.update { AppSettings.Values() }
        DeviceRegistry.remove(unit.key)

        val o = AppBackup.parse(text)
        val s = AppBackup.summary(o)
        assertEquals(42, s.created)
        assertEquals(1, s.devices)
        assertTrue(s.hasSettings)
        assertFalse(s.hasInsights)
        AppBackup.restore(o)
        assertEquals(ThemeMode.DARK, AppSettings.values.value.theme)
        assertFalse(AppSettings.values.value.online)
        assertEquals(listOf(unit.key), DeviceRegistry.items.value.map { it.key })
    }

    @Test
    fun aModulesSectionIsWrittenAndHandedBack() {
        var restored: String? = null
        AppBackup.register(object : AppBackup.Section {
            override val key = "headset"
            override fun export() = org.json.JSONObject().put("dsee", true)
            override fun restore(o: org.json.JSONObject) { restored = o.toString() }
        })
        // A section with nothing to say is left out of the file.
        AppBackup.register(object : AppBackup.Section {
            override val key = "empty"
            override fun export() = org.json.JSONObject()
            override fun restore(o: org.json.JSONObject) = error("never written, so never restored")
        })
        val o = AppBackup.parse(AppBackup.export(false).toString())
        assertTrue(AppBackup.summary(o).hasHeadset)
        assertFalse(o.has("empty"))
        AppBackup.restore(o, AppBackup.Parts(extras = false))
        assertEquals(null, restored)
        AppBackup.restore(o)
        assertEquals("{\"dsee\":true}", restored)
    }

    @Test
    fun restoringTwiceAddsNothingTwiceAndKeepsWhatIsThere() {
        DeviceRegistry.add(unit)
        val o = AppBackup.parse(AppBackup.export(false).toString())
        val other = Candidate("jabra", "elite-10", "Elite 10", Transport.BLUETOOTH, "00:00:5E:00:53:02")
        DeviceRegistry.add(other)
        AppBackup.restore(o)
        AppBackup.restore(o)
        assertEquals(setOf(unit.key, other.key), DeviceRegistry.items.value.map { it.key }.toSet())
        assertEquals(2, DeviceRegistry.items.value.size)
    }

    @Test
    fun partsAreRespected() {
        AppSettings.update { it.copy(theme = ThemeMode.LIGHT) }
        val o = AppBackup.parse(AppBackup.export(false).toString())
        AppSettings.update { AppSettings.Values() }
        AppBackup.restore(o, AppBackup.Parts(settings = false))
        assertEquals(ThemeMode.SYSTEM, AppSettings.values.value.theme)
    }

    @Test
    fun foreignAndNewerFilesAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { AppBackup.parse("not json") }
        assertThrows(IllegalArgumentException::class.java) { AppBackup.parse("""{"format":"other"}""") }
        assertThrows(IllegalArgumentException::class.java) { AppBackup.parse("""{"format":"hush-backup","version":99}""") }
        // A Sony-made backup (version 1, no settings) is accepted; missing parts are skipped.
        AppBackup.restore(AppBackup.parse("""{"format":"hush-backup","version":1,"headset":{}}"""))
    }
}
