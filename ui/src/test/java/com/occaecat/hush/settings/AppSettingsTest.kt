package com.occaecat.hush.settings

import com.occaecat.hush.net.OfflineException
import com.occaecat.hush.net.Online
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @After fun reset() = AppSettings.update { AppSettings.Values() }

    @Test
    fun roundTrip() {
        val v = AppSettings.Values(ThemeMode.DARK, false, 1.3f, MotionMode.REDUCED, false, Units.IMPERIAL, true, false)
        assertEquals(v, AppSettings.decode(JSONObject(AppSettings.encode(v).toString())))
    }

    @Test
    fun unknownAndMissingFieldsKeepDefaults() {
        val v = AppSettings.decode(JSONObject("""{"theme":"SEPIA","textScale":9,"future":1}"""))
        assertEquals(ThemeMode.SYSTEM, v.theme)
        assertEquals(1.3f, v.textScale)
        assertTrue(v.online)
        assertFalse("activity is opt-in", v.activity)
    }

    @Test
    fun unitsFollowTheRegionUnlessChosen() {
        assertTrue(AppSettings.imperial(AppSettings.Values(), "US"))
        assertFalse(AppSettings.imperial(AppSettings.Values(), "DE"))
        assertFalse(AppSettings.imperial(AppSettings.Values(units = Units.METRIC), "US"))
        assertTrue(AppSettings.imperial(AppSettings.Values(units = Units.IMPERIAL), "DE"))
    }

    @Test
    fun distancesInMetresOrFeet() {
        assertEquals("150 m", AppSettings.distance(150f, imperial = false))
        assertEquals("492 ft", AppSettings.distance(150f, imperial = true))
    }

    @Test
    fun offlineOpensNothing() {
        AppSettings.update { it.copy(online = false) }
        assertThrows(OfflineException::class.java) { Online.open("https://example.invalid/") }
        AppSettings.update { it.copy(online = true) }
        Online.check()
    }
}
