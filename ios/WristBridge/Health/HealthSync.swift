import Foundation
import HealthKit
import Observation

/// Pulls new readings from the watch and saves them to Apple Health; runs on HEALTH_AVAILABLE and on demand.
@MainActor @Observable
final class HealthSync {
    private(set) var lastSync: Date? = UserDefaults.standard.object(forKey: "healthLastSync") as? Date
    private(set) var syncedCount = UserDefaults.standard.integer(forKey: "healthSyncedCount")
    private(set) var isSyncing = false
    private(set) var authorized = false
    private(set) var lastError: String?
    @ObservationIgnored private var lastFailure: Date?

    @ObservationIgnored private let link: WatchLink
    @ObservationIgnored private let settings: AppSettings
    @ObservationIgnored private let store = HKHealthStore()
    @ObservationIgnored private var watchStore: String {
        get { UserDefaults.standard.string(forKey: "healthStore") ?? "" }
        set { UserDefaults.standard.set(newValue, forKey: "healthStore") }
    }
    @ObservationIgnored private var cursor: Int64 {
        get { Int64(UserDefaults.standard.integer(forKey: "healthCursor")) }
        set { UserDefaults.standard.set(Int(newValue), forKey: "healthCursor") }
    }

    init(link: WatchLink, settings: AppSettings) {
        self.link = link
        self.settings = settings
        #if DEBUG
        if DemoData.isOn {
            authorized = true
            lastSync = .now.addingTimeInterval(-240)
            syncedCount = 1_284
            return
        }
        #endif
        authorized = HealthMapper.types.allSatisfy { store.authorizationStatus(for: $0) == .sharingAuthorized }
        Task {
            for await frame in link.frames() where frame.type == .healthAvailable {
                // After a failure, wait before the watch's next announcement can start another attempt.
                if let failed = lastFailure, Date.now.timeIntervalSince(failed) < 30 { continue }
                await syncNow()
            }
        }
    }

    func requestAccess() async {
        do {
            try await store.requestAuthorization(toShare: HealthMapper.types, read: HealthMapper.types)
            authorized = HealthMapper.types.allSatisfy { store.authorizationStatus(for: $0) == .sharingAuthorized }
        } catch {
            lastError = error.localizedDescription
        }
    }

    /// A new watch store id means the watch app was reinstalled and its ids restarted, so start over.
    /// The first id ever seen (an upgrade from builds without ids) is adopted without resetting,
    /// because re-sending under a new sync identifier would duplicate data already in Apple Health.
    nonisolated static func storeCheck(saved: String, incoming: String?, cursor: Int64) -> (store: String, cursor: Int64, reset: Bool) {
        guard let incoming, incoming != saved else { return (saved, cursor, false) }
        if saved.isEmpty { return (incoming, cursor, false) }
        return (incoming, 0, true)
    }

    /// Sends everything the watch still has again; sync identifiers keep Apple Health free of duplicates.
    func resync() async {
        cursor = 0
        await syncNow()
    }

    func syncNow() async {
        guard authorized, !isSyncing, link.state == .ready else { return }
        isSyncing = true
        defer { isSyncing = false }
        do {
            while true {
                var batch = try await requestBatch(after: cursor)
                let check = Self.storeCheck(saved: watchStore, incoming: batch.store, cursor: cursor)
                watchStore = check.store
                if check.reset {
                    cursor = 0
                    batch = try await requestBatch(after: 0)
                }
                let storeId = watchStore
                let samples = AppSettings.filter(batch.samples, enabled: settings.enabledMetrics)
                    .compactMap { HealthMapper.sample($0, store: storeId) }
                if !samples.isEmpty { try await store.save(samples) }
                if batch.last > cursor { cursor = batch.last }
                syncedCount += samples.count
                UserDefaults.standard.set(syncedCount, forKey: "healthSyncedCount")
                if batch.samples.isEmpty { break }
            }
            // Always acknowledge, even with nothing new, so the watch knows the iPhone is still syncing.
            try await link.send(Frame.json(.healthAck, Ack(upTo: cursor)))
            lastSync = .now
            UserDefaults.standard.set(lastSync, forKey: "healthLastSync")
            lastError = nil
            lastFailure = nil
            LinkLog.shared.append("health synced to \(cursor)")
        } catch {
            lastError = error.localizedDescription
            lastFailure = .now
            LinkLog.shared.append("health sync failed: \(error.localizedDescription)")
        }
    }

    /// Sends HEALTH_REQUEST and waits up to 10 s for the matching HEALTH_BATCH.
    private func requestBatch(after: Int64) async throws -> Batch {
        let frames = link.frames()
        try await link.send(Frame.json(.healthRequest, Request(after: after, max: 50)))
        return try await withThrowingTaskGroup(of: Batch.self) { group in
            group.addTask {
                for await frame in frames where frame.type == .healthBatch { return try frame.decode(Batch.self) }
                throw SyncError.disconnected
            }
            group.addTask {
                try await Task.sleep(for: .seconds(10))
                throw SyncError.timeout
            }
            let batch = try await group.next()!
            group.cancelAll()
            return batch
        }
    }

    private enum SyncError: LocalizedError {
        case timeout, disconnected
        var errorDescription: String? { self == .timeout ? "The watch didn't answer" : "Disconnected" }
    }

    private struct Request: Encodable { let after: Int64; let max: Int }
    private struct Ack: Encodable { let upTo: Int64 }
    private struct Batch: Decodable, Sendable { let samples: [WatchSample]; let last: Int64; let store: String? }
}
