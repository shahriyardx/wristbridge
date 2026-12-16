import Foundation
import Observation
import UIKit

/// The last 200 link events, kept on disk so background wakes can be checked later.
@MainActor @Observable
final class LinkLog {
    static let shared = LinkLog()

    private(set) var lines: [String] = []
    @ObservationIgnored private let url = URL.applicationSupportDirectory.appending(path: "link-log.txt")
    @ObservationIgnored private let formatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "MM-dd HH:mm:ss"
        return f
    }()

    private init() {
        lines = (try? String(contentsOf: url, encoding: .utf8))?.split(separator: "\n").map(String.init) ?? []
    }

    func append(_ message: String) {
        let mode = UIApplication.shared.applicationState == .background ? "bg" : "fg"
        lines.append("\(formatter.string(from: .now)) [\(mode)] \(message)")
        if lines.count > 200 { lines.removeFirst(lines.count - 200) }
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? lines.joined(separator: "\n").write(to: url, atomically: true, encoding: .utf8)
    }
}
