package dev.wristbridge.health

data class TodaySummary(
    val steps: Long,
    val distanceM: Double,
    val floors: Double,
    val latestBpm: Double?,
    val minBpm: Double?,
    val maxBpm: Double?,
)

/** Totals for samples that ended at or after [since] (usually local midnight). */
fun summarize(samples: List<HealthSample>, since: Long): TodaySummary {
    val today = samples.filter { it.end >= since }
    fun total(type: String) = today.filter { it.type == type }.sumOf { it.value }
    // Health Services reports 0 bpm while the watch is off the wrist.
    val heart = today.filter { it.type == HealthSample.HEART_RATE && it.value > 0 }.sortedBy { it.end }.map { it.value }
    return TodaySummary(
        steps = total(HealthSample.STEPS).toLong(),
        distanceM = total(HealthSample.DISTANCE),
        floors = total(HealthSample.FLOORS),
        latestBpm = heart.lastOrNull(),
        minBpm = heart.minOrNull(),
        maxBpm = heart.maxOrNull(),
    )
}
