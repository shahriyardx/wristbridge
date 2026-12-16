import HealthKit

/// One reading from the watch, as sent in HEALTH_BATCH (times in epoch milliseconds).
struct WatchSample: Codable, Sendable {
    let id: Int64
    let type: String
    let start: Int64
    let end: Int64
    let value: Double
}

enum HealthMapper {
    static let types: Set<HKQuantityType> = [
        HKQuantityType(.stepCount), HKQuantityType(.heartRate),
        HKQuantityType(.distanceWalkingRunning), HKQuantityType(.flightsClimbed),
    ]

    /// The HealthKit sample for a watch reading, or nil for unknown types and implausible values.
    /// The sync identifier is the watch id, so a re-sent batch replaces instead of duplicating.
    /// `store` is the watch database id; a reinstalled watch app starts numbering again under a new store.
    static func sample(_ s: WatchSample, store: String) -> HKQuantitySample? {
        let mapped: (HKQuantityTypeIdentifier, HKUnit, ClosedRange<Double>)
        switch s.type {
        case "steps": mapped = (.stepCount, .count(), 0...100_000)
        case "heart_rate": mapped = (.heartRate, HKUnit.count().unitDivided(by: .minute()), 25...250)
        case "distance": mapped = (.distanceWalkingRunning, .meter(), 0...200_000)
        case "floors": mapped = (.flightsClimbed, .count(), 0...1_000)
        default: return nil
        }
        guard mapped.2.contains(s.value), s.end >= s.start else { return nil }
        return HKQuantitySample(
            type: HKQuantityType(mapped.0),
            quantity: HKQuantity(unit: mapped.1, doubleValue: s.value),
            start: Date(timeIntervalSince1970: Double(s.start) / 1000),
            end: Date(timeIntervalSince1970: Double(s.end) / 1000),
            metadata: [HKMetadataKeySyncIdentifier: "wb-\(store)-\(s.id)", HKMetadataKeySyncVersion: 1]
        )
    }
}
