package dev.wristbridge.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodaySummaryTest {
    private fun s(id: Long, type: String, end: Long, value: Double) = HealthSample(id, type, end - 60_000, end, value, false)

    @Test
    fun `sums today and keeps latest and range of heart rate`() {
        val since = 1_000_000L
        val samples = listOf(
            s(1, HealthSample.STEPS, since - 1, 999.0), // yesterday: ignored
            s(2, HealthSample.STEPS, since + 10, 120.0),
            s(3, HealthSample.STEPS, since + 20, 80.0),
            s(4, HealthSample.DISTANCE, since + 20, 150.5),
            s(5, HealthSample.FLOORS, since + 30, 2.0),
            s(6, HealthSample.HEART_RATE, since + 40, 64.0),
            s(7, HealthSample.HEART_RATE, since + 50, 92.0),
            s(8, HealthSample.HEART_RATE, since + 60, 71.0),
        )
        val t = summarize(samples, since)
        assertEquals(200L, t.steps)
        assertEquals(150.5, t.distanceM, 0.0)
        assertEquals(2.0, t.floors, 0.0)
        assertEquals(71.0, t.latestBpm!!, 0.0)
        assertEquals(64.0, t.minBpm!!, 0.0)
        assertEquals(92.0, t.maxBpm!!, 0.0)
    }

    @Test
    fun `no heart rate gives nulls`() {
        val t = summarize(emptyList(), 0)
        assertEquals(0L, t.steps)
        assertNull(t.latestBpm)
    }

    @Test
    fun `zero heart rate readings (watch off wrist) are ignored`() {
        val t = summarize(listOf(s(1, HealthSample.HEART_RATE, 10, 0.0), s(2, HealthSample.HEART_RATE, 20, 70.0), s(3, HealthSample.HEART_RATE, 30, 0.0)), 0)
        assertEquals(70.0, t.latestBpm!!, 0.0)
        assertEquals(70.0, t.minBpm!!, 0.0)
    }
}
