import Foundation
import Observation
import SwiftUI

/// Preferences that live on the iPhone.
@MainActor @Observable
final class AppSettings {
    nonisolated static let allMetrics = ["steps", "heart_rate", "distance", "floors"]
    nonisolated static let accents = ["lavender", "peach", "mint"]

    var enabledMetrics: Set<String> { didSet { defaults.set(Array(enabledMetrics), forKey: "enabledMetrics") } }
    var saveMediaToPhotos: Bool { didSet { defaults.set(saveMediaToPhotos, forKey: "saveMediaToPhotos") } }
    var warnBeforeVideo: Bool { didSet { defaults.set(warnBeforeVideo, forKey: "warnBeforeVideo") } }
    var accent: String { didSet { defaults.set(accent, forKey: "accent") } }

    @ObservationIgnored private let defaults = UserDefaults.standard

    init() {
        enabledMetrics = Set(defaults.stringArray(forKey: "enabledMetrics") ?? Self.allMetrics)
        saveMediaToPhotos = defaults.object(forKey: "saveMediaToPhotos") as? Bool ?? true
        warnBeforeVideo = defaults.object(forKey: "warnBeforeVideo") as? Bool ?? true
        accent = defaults.string(forKey: "accent") ?? "lavender"
    }

    var accentColor: Color {
        switch accent {
        case "peach": .peach
        case "mint": .mint
        default: .lavender
        }
    }

    nonisolated static func filter(_ samples: [WatchSample], enabled: Set<String>) -> [WatchSample] {
        samples.filter { enabled.contains($0.type) }
    }
}

struct WatchSettingsDTO: Codable, Equatable, Sendable {
    var vibrate: Bool
    var muted: [String]
    var apps: [String: String]
    var healthIntervalMin: Int
    var accent: String
}

/// The watch's own settings (mutes, vibration, sync interval, accent), read and changed over the link.
@MainActor @Observable
final class WatchSettings {
    private(set) var current: WatchSettingsDTO?
    private(set) var error: String?
    @ObservationIgnored private let link: WatchLink

    init(link: WatchLink) { self.link = link }

    func load() async {
        do {
            current = try await link.request(Frame.json(.settingsGet, [String: Int]()), expecting: .settings).decode(WatchSettingsDTO.self)
            error = nil
        } catch {
            self.error = error.localizedDescription
        }
    }

    func setVibrate(_ on: Bool) async { await set(["vibrate": .bool(on)]) }
    func setMuted(_ appId: String, muted: Bool) async {
        var list = Set(current?.muted ?? [])
        if muted { list.insert(appId) } else { list.remove(appId) }
        await set(["muted": .list(list.sorted())])
    }
    func setInterval(_ minutes: Int) async { await set(["healthIntervalMin": .int(minutes)]) }
    func setAccent(_ accent: String) async { await set(["accent": .string(accent)]) }

    private func set(_ values: [String: SettingValue]) async {
        do {
            current = try await link.request(Frame.json(.settingsSet, values), expecting: .settings).decode(WatchSettingsDTO.self)
            error = nil
        } catch {
            self.error = error.localizedDescription
        }
    }

    enum SettingValue: Encodable {
        case bool(Bool), int(Int), string(String), list([String])
        func encode(to encoder: Encoder) throws {
            var c = encoder.singleValueContainer()
            switch self {
            case .bool(let v): try c.encode(v)
            case .int(let v): try c.encode(v)
            case .string(let v): try c.encode(v)
            case .list(let v): try c.encode(v)
            }
        }
    }
}
