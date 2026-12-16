import Foundation

/// Live numbers for the transfer bar: bytes done, smoothed speed and time left.
struct TransferProgress: Sendable {
    let name: String
    let upload: Bool
    let total: Int64
    private(set) var done: Int64 = 0
    private(set) var bytesPerSecond: Double = 0
    private var lastAt: Date
    private var lastDone: Int64 = 0

    init(name: String, upload: Bool, total: Int64, start: Date = .now) {
        self.name = name
        self.upload = upload
        self.total = total
        lastAt = start
    }

    var fraction: Double { total > 0 ? Double(done) / Double(total) : 0 }

    var secondsLeft: Double? { bytesPerSecond > 0 ? Double(total - done) / bytesPerSecond : nil }

    /// Speed is an exponential moving average, so one fast or slow packet doesn't make the estimate jump.
    mutating func record(done: Int64, at time: Date = .now) {
        let dt = time.timeIntervalSince(lastAt)
        guard dt > 0 else { self.done = done; return }
        let instant = Double(done - lastDone) / dt
        bytesPerSecond = bytesPerSecond == 0 ? instant : 0.3 * instant + 0.7 * bytesPerSecond
        self.done = done
        lastDone = done
        lastAt = time
    }

    var detail: String {
        var parts = ["\(Self.bytes(done)) of \(Self.bytes(total))"]
        if bytesPerSecond > 0 { parts.append("\(Self.bytes(Int64(bytesPerSecond)))/s") }
        if let left = secondsLeft { parts.append(Self.duration(left) + " left") }
        return parts.joined(separator: " · ")
    }

    private static func bytes(_ n: Int64) -> String {
        let f = ByteCountFormatter()
        f.countStyle = .file
        f.allowsNonnumericFormatting = false
        return f.string(fromByteCount: n)
    }

    private static func duration(_ seconds: Double) -> String {
        let s = Int(seconds.rounded())
        return s < 60 ? "\(s) s" : s < 3600 ? "\(s / 60) min \(s % 60) s" : "\(s / 3600) h \(s % 3600 / 60) min"
    }
}
