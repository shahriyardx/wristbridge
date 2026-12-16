import Foundation

/// Fires once if `touch()` isn't called within `timeout`; each touch restarts the countdown.
@MainActor
final class IdleWatchdog {
    private let timeout: Duration
    private let onIdle: @MainActor () -> Void
    private var task: Task<Void, Never>?

    init(timeout: Duration, onIdle: @escaping @MainActor () -> Void) {
        self.timeout = timeout
        self.onIdle = onIdle
        touch()
    }

    func touch() {
        task?.cancel()
        task = Task { [timeout, onIdle] in
            try? await Task.sleep(for: timeout)
            if !Task.isCancelled { onIdle() }
        }
    }

    func cancel() {
        task?.cancel()
        task = nil
    }
}
