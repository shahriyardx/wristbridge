package dev.wristbridge.settings

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsJsonTest {
    @Test
    fun `settings json has every field`() {
        val json = settingsJson(WatchSettings(false, setOf("a"), mapOf("a" to "App"), 30, "mint"))
        assertEquals(false, json.getBoolean("vibrate"))
        assertEquals("a", json.getJSONArray("muted").getString(0))
        assertEquals("App", json.getJSONObject("apps").getString("a"))
        assertEquals(30, json.getInt("healthIntervalMin"))
        assertEquals("mint", json.getString("accent"))
    }

    @Test
    fun `set parses only present valid keys`() {
        val update = parseSettingsSet(JSONObject().put("vibrate", true).put("muted", JSONArray(listOf("x", "y"))))
        assertEquals(true, update.vibrate)
        assertEquals(setOf("x", "y"), update.muted)
        assertNull(update.healthIntervalMin)
        assertNull(update.accent)
    }

    @Test
    fun `invalid interval and unknown accent are ignored`() {
        val update = parseSettingsSet(JSONObject().put("healthIntervalMin", 7).put("accent", "neon"))
        assertNull(update.healthIntervalMin)
        assertNull(update.accent)
    }

    @Test
    fun `valid interval and accent accepted`() {
        val update = parseSettingsSet(JSONObject().put("healthIntervalMin", 60).put("accent", "peach"))
        assertEquals(60, update.healthIntervalMin)
        assertEquals("peach", update.accent)
    }

    @Test
    fun `blurple accent accepted`() {
        assertEquals("blurple", parseSettingsSet(JSONObject().put("accent", "blurple")).accent)
    }
}
