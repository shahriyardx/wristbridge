package dev.wristbridge.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthBatcherTest {
    private val hour = 3_600_000L
    private val day = 24 * hour

    /** In-memory SampleSource with the same contract as the SQLite store. */
    private class FakeSource(var rows: MutableList<HealthSample>) : SampleSource {
        override fun after(id: Long, max: Int) = rows.filter { it.id > id }.sortedBy { it.id }.take(max)
        override fun ack(upTo: Long) { rows = rows.map { if (it.id <= upTo) it.copy(acked = true) else it }.toMutableList() }
        override fun delete(ackedBefore: Long, unackedBefore: Long) {
            rows.removeAll { (it.acked && it.end < ackedBefore) || (!it.acked && it.end < unackedBefore) }
        }
    }

    private fun sample(id: Long, end: Long = 0, acked: Boolean = false) =
        HealthSample(id, HealthSample.STEPS, end - 60_000, end, 10.0, acked)

    @Test
    fun `batch returns samples after id up to max`() {
        val batcher = HealthBatcher(FakeSource((1L..10).map { sample(it) }.toMutableList()))
        val (samples, last) = batcher.batch(after = 3, max = 4)
        assertEquals(listOf(4L, 5, 6, 7), samples.map { it.id })
        assertEquals(7L, last)
    }

    @Test
    fun `batch past the end is empty and keeps the cursor`() {
        val batcher = HealthBatcher(FakeSource(mutableListOf(sample(1))))
        assertEquals(emptyList<HealthSample>() to 1L, batcher.batch(after = 1, max = 50))
    }

    @Test
    fun `ack upTo marks earlier samples`() {
        val source = FakeSource((1L..5).map { sample(it) }.toMutableList())
        HealthBatcher(source).ack(3)
        assertEquals(listOf(true, true, true, false, false), source.rows.map { it.acked })
    }

    @Test
    fun `prune keeps unacked under 30 days and drops acked over 7 days`() {
        val now = 100 * day
        val source = FakeSource(
            mutableListOf(
                sample(1, end = now - 8 * day, acked = true),   // dropped: acked, older than 7 d
                sample(2, end = now - 6 * day, acked = true),   // kept
                sample(3, end = now - 29 * day),                // kept: unacked under 30 d
                sample(4, end = now - 31 * day),                // dropped: unacked over 30 d
            ),
        )
        HealthBatcher(source).prune(now)
        assertEquals(listOf(2L, 3L), source.rows.map { it.id })
    }

    @Test
    fun `syncPaused after 24 hours without ack`() {
        assertTrue(syncPaused(lastAckAt = 0, now = 25 * hour))
        assertFalse(syncPaused(lastAckAt = 0, now = 23 * hour))
    }
}
