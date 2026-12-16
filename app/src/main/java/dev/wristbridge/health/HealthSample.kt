package dev.wristbridge.health

/** One passive health reading, numbered by a monotonic id so the iPhone can sync from a cursor. */
data class HealthSample(
    val id: Long,
    val type: String,
    val start: Long,
    val end: Long,
    val value: Double,
    val acked: Boolean,
) {
    companion object {
        const val STEPS = "steps"
        const val HEART_RATE = "heart_rate"
        const val DISTANCE = "distance"
        const val FLOORS = "floors"
    }
}

interface SampleSource {
    fun after(id: Long, max: Int): List<HealthSample>
    fun ack(upTo: Long)
    fun delete(ackedBefore: Long, unackedBefore: Long)
}

private const val DAY = 24 * 3_600_000L

class HealthBatcher(private val source: SampleSource) {
    /** Samples after [after], at most [max], plus the cursor to request next. */
    fun batch(after: Long, max: Int): Pair<List<HealthSample>, Long> {
        val samples = source.after(after, max)
        return samples to (samples.lastOrNull()?.id ?: after)
    }

    fun ack(upTo: Long) = source.ack(upTo)

    /** Synced rows go after 7 days; unsynced rows are kept up to 30 days for backfill. */
    fun prune(now: Long) = source.delete(ackedBefore = now - 7 * DAY, unackedBefore = now - 30 * DAY)
}

/** True when the iPhone hasn't confirmed a sync for 24 h (since [lastAckAt], or since install if never). */
fun syncPaused(lastAckAt: Long, now: Long): Boolean = now - lastAckAt > DAY
