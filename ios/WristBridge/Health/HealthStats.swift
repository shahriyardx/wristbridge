import Foundation
import HealthKit
import Observation

struct HeartSummary: Equatable, Sendable {
    let min: Double
    let avg: Double
    let max: Double

    static func from(_ bpm: [Double]) -> HeartSummary? {
        guard let lo = bpm.min(), let hi = bpm.max() else { return nil }
        return HeartSummary(min: lo, avg: bpm.reduce(0, +) / Double(bpm.count), max: hi)
    }
}

enum StepGoal {
    static let daily = 10_000.0
    static func progress(steps: Double, goal: Double = daily) -> Double { Swift.min(steps / goal, 1) }
}

struct HeartPoint: Identifiable, Sendable { let id = UUID(); let date: Date; let bpm: Double }
struct DaySteps: Identifiable, Sendable { var id: Date { day }; let day: Date; let steps: Double }

/// Today's numbers and the last 7 days, read back from Apple Health (all sources, like the Health app).
@MainActor @Observable
final class HealthStats {
    private(set) var steps = 0.0
    private(set) var distanceKm = 0.0
    private(set) var floors = 0.0
    private(set) var heart: [HeartPoint] = []
    private(set) var week: [DaySteps] = []
    var heartSummary: HeartSummary? { HeartSummary.from(heart.map(\.bpm)) }

    @ObservationIgnored private let store = HKHealthStore()

    /// Failed reads (e.g. Health data is locked while the iPhone is) keep the values already shown.
    func refresh() async {
        #if DEBUG
        if DemoData.isOn {
            steps = 5_632; distanceKm = 4.21; floors = 6
            heart = DemoData.heart; week = DemoData.week
            return
        }
        #endif
        let start = Calendar.current.startOfDay(for: .now)
        if let v = await sum(.stepCount, unit: .count(), from: start) { steps = v }
        if let v = await sum(.distanceWalkingRunning, unit: .meterUnit(with: .kilo), from: start) { distanceKm = v }
        if let v = await sum(.flightsClimbed, unit: .count(), from: start) { floors = v }
        if let v = await heartPoints(from: start) { heart = v }
        if let v = await weekSteps() { week = v }
    }

    private func sum(_ id: HKQuantityTypeIdentifier, unit: HKUnit, from start: Date) async -> Double? {
        let predicate = HKQuery.predicateForSamples(withStart: start, end: .now)
        let descriptor = HKStatisticsQueryDescriptor(predicate: .quantitySample(type: HKQuantityType(id), predicate: predicate), options: .cumulativeSum)
        do {
            return try await descriptor.result(for: store)?.sumQuantity()?.doubleValue(for: unit) ?? 0
        } catch {
            return nil
        }
    }

    private func heartPoints(from start: Date) async -> [HeartPoint]? {
        let predicate = HKQuery.predicateForSamples(withStart: start, end: .now)
        let descriptor = HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: HKQuantityType(.heartRate), predicate: predicate)],
            sortDescriptors: [SortDescriptor(\.startDate)]
        )
        let bpm = HKUnit.count().unitDivided(by: .minute())
        guard let samples = try? await descriptor.result(for: store) else { return nil }
        return samples.map { HeartPoint(date: $0.startDate, bpm: $0.quantity.doubleValue(for: bpm)) }
    }

    private func weekSteps() async -> [DaySteps]? {
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: .now)
        guard let start = calendar.date(byAdding: .day, value: -6, to: today) else { return nil }
        let descriptor = HKStatisticsCollectionQueryDescriptor(
            predicate: .quantitySample(type: HKQuantityType(.stepCount), predicate: HKQuery.predicateForSamples(withStart: start, end: .now)),
            options: .cumulativeSum, anchorDate: today, intervalComponents: DateComponents(day: 1)
        )
        guard let collection = try? await descriptor.result(for: store) else { return nil }
        var days: [DaySteps] = []
        collection.enumerateStatistics(from: start, to: .now) { stats, _ in
            days.append(DaySteps(day: stats.startDate, steps: stats.sumQuantity()?.doubleValue(for: .count()) ?? 0))
        }
        return days
    }
}
