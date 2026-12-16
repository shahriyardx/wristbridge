@preconcurrency import CoreBluetooth
import Foundation

/// The L2CAP stream to the watch for bulk data (files, camera preview), framed like the GATT link.
@MainActor
final class BulkChannel: NSObject {
    private(set) var isOpen = false
    private var channel: CBL2CAPChannel?
    private let assembler = FrameAssembler()
    private var outgoing = Data()
    private var drainWaiters: [CheckedContinuation<Void, Error>] = []
    private var subscribers: [UUID: AsyncStream<Frame>.Continuation] = [:]
    /// Called after the channel closes (not after an explicit reattach), so the link can reopen it.
    var onClose: (() -> Void)?

    func frames() -> AsyncStream<Frame> {
        let id = UUID()
        return AsyncStream { continuation in
            subscribers[id] = continuation
            continuation.onTermination = { _ in Task { @MainActor in self.subscribers[id] = nil } }
        }
    }

    func attach(_ channel: CBL2CAPChannel) {
        if self.channel != nil { close() }
        self.channel = channel
        for case let stream? in [channel.inputStream as Stream?, channel.outputStream] {
            stream.delegate = self
            stream.schedule(in: .main, forMode: .default)
            stream.open()
        }
        isOpen = true
        LinkLog.shared.append("bulk channel open (psm \(channel.psm))")
    }

    func close() {
        // End every reader so a transfer waiting on frames fails fast instead of hanging.
        subscribers.values.forEach { $0.finish() }
        subscribers = [:]
        guard let channel else { return }
        for case let stream? in [channel.inputStream as Stream?, channel.outputStream] {
            stream.close()
            stream.remove(from: .main, forMode: .default)
        }
        self.channel = nil
        isOpen = false
        outgoing = Data()
        assembler.reset()
        drainWaiters.forEach { $0.resume(throwing: WatchLink.LinkError.notConnected) }
        drainWaiters = []
    }

    /// Closes and asks the link to reopen, as if the channel had dropped.
    func closeAndReopen() {
        close()
        onClose?()
    }

    /// Queues a frame and returns once it has been handed to the stream (back-pressure for big transfers).
    func send(_ frame: Frame) async throws {
        guard isOpen else { throw WatchLink.LinkError.notConnected }
        outgoing.append(frame.encode())
        flush()
        if outgoing.isEmpty { return }
        try await withCheckedThrowingContinuation { drainWaiters.append($0) }
    }

    private func flush() {
        guard let out = channel?.outputStream, out.hasSpaceAvailable, !outgoing.isEmpty else { return }
        let written = outgoing.withUnsafeBytes { out.write($0.bindMemory(to: UInt8.self).baseAddress!, maxLength: outgoing.count) }
        if written > 0 { outgoing.removeFirst(written) }
        if outgoing.isEmpty {
            drainWaiters.forEach { $0.resume() }
            drainWaiters = []
        }
    }

    private func readAvailable(_ input: InputStream) {
        var buffer = [UInt8](repeating: 0, count: 65_536)
        while input.hasBytesAvailable {
            let n = input.read(&buffer, maxLength: buffer.count)
            guard n > 0 else { break }
            for frame in assembler.feed(buffer[0..<n]) { subscribers.values.forEach { $0.yield(frame) } }
        }
    }
}

extension BulkChannel: StreamDelegate {
    nonisolated func stream(_ aStream: Stream, handle eventCode: Stream.Event) {
        // Streams are scheduled on the main run loop, so this runs on the main actor.
        MainActor.assumeIsolated {
            switch eventCode {
            case .hasBytesAvailable: if let input = channel?.inputStream { readAvailable(input) }
            case .hasSpaceAvailable: flush()
            case .endEncountered, .errorOccurred:
                LinkLog.shared.append("bulk channel closed")
                close()
                onClose?()
            default: break
            }
        }
    }
}
