package dev.wristbridge.health

import org.junit.Assert.assertEquals
import org.junit.Test

class HealthSyncMessagesTest {
    @Test
    fun `batch message uses protocol field names`() {
        val json = batchJson(listOf(HealthSample(1201, HealthSample.STEPS, 1797400000000, 1797400060000, 42.0, false)), last = 1250, store = "abc")
        assertEquals(1250L, json.getLong("last"))
        assertEquals("abc", json.getString("store"))
        val s = json.getJSONArray("samples").getJSONObject(0)
        assertEquals(1201L, s.getLong("id"))
        assertEquals("steps", s.getString("type"))
        assertEquals(1797400000000L, s.getLong("start"))
        assertEquals(1797400060000L, s.getLong("end"))
        assertEquals(42.0, s.getDouble("value"), 0.0)
    }
}
