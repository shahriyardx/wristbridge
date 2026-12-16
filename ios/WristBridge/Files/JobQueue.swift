import Foundation
import Observation

/// Runs file jobs one at a time over the single Bluetooth channel. New jobs wait instead of cancelling the running one.
@MainActor @Observable
final class JobQueue {
    private(set) var current: String?
    /// Jobs not finished yet, including the running one.
    private var pending = 0
    /// Jobs queued behind the running one.
    var waiting: Int { max(pending - 1, 0) }
    /// Set by a job once it knows what it's moving; nil while preparing.
    var transfer: TransferProgress?
    @ObservationIgnored var onError: ((Error) -> Void)?

    @ObservationIgnored private var tail: Task<Void, Never>?
    @ObservationIgnored private var running: Task<Void, Never>?

    func enqueue(_ title: String, _ work: @escaping @MainActor () async throws -> Void) {
        pending += 1
        let previous = tail
        tail = Task {
            await previous?.value
            let job = Task {
                current = title
                transfer = nil
                do { try await work() } catch is CancellationError {} catch { onError?(error) }
                current = nil
                transfer = nil
            }
            running = job
            await job.value
            pending -= 1
        }
    }

    func cancelCurrent() { running?.cancel() }

    /// Waits until every queued job has finished.
    func idle() async { await tail?.value }
}
