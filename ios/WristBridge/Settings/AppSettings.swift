import Foundation
import Observation
import SwiftUI

/// Preferences that live on the iPhone.
@MainActor @Observable
final class AppSettings {
    nonisolated static let allMetrics = ["steps", "heart_rate", "distance", "floors"]
    nonisolated static let accents = ["blurple", "lavender", "peach", "mint"]

    var enabledMetrics: Set<String> { didSet { defaults.set(Array(enabledMetrics), forKey: "enabledMetrics") } }
    var saveMediaToPhotos: Bool { didSet { defaults.set(saveMediaToPhotos, forKey: "saveMediaToPhotos") } }
    var warnBeforeVideo: Bool { didSet { defaults.set(warnBeforeVideo, forKey: "warnBeforeVideo") } }
    var accent: String { didSet { defaults.set(accent, forKey: "accent") } }

    @ObservationIgnored private let defaults = UserDefaults.standard

    init() {
        enabledMetrics = Set(defaults.stringArray(forKey: "enabledMetrics") ?? Self.allMetrics)
        saveMediaToPhotos = defaults.object(forKey: "saveMediaToPhotos") as? Bool ?? true
        warnBeforeVideo = defaults.object(forKey: "warnBeforeVideo") as? Bool ?? true
        accent = defaults.string(forKey: "accent") ?? "blurple"
    }

    var accentColor: Color { Self.color(for: accent) }

    nonisolated static func color(for accent: String) -> Color {
        switch accent {
        // Deeper than the watch's pastels so text and controls stay legible on white.
        case "peach": Color(red: 0.95, green: 0.47, blue: 0.29)
        case "mint": Color(red: 0.12, green: 0.66, blue: 0.44)
        case "lavender": Color(red: 0.49, green: 0.36, blue: 0.99)
        default: .blurple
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
    @ObservationIgnored private var tail: Task<Void, Never>?
    @ObservationIgnored private var generation = 0

    init(link: WatchLink, app: AppSettings) {
        self.link = link
        #if DEBUG
        if DemoData.isOn { current = DemoData.watchSettings; return }
        #endif
        // The iPhone's accent wins: after each (re)connect, push it if the watch shows something else.
        Task { [weak self] in
            for await frame in link.frames() where frame.type == .hello {
                guard let self else { return }
                await self.load()
                if let current = self.current, current.accent != app.accent { await self.setAccent(app.accent) }
            }
        }
    }

    nonisolated static func applyingMute(_ dto: WatchSettingsDTO, appId: String, muted: Bool) -> WatchSettingsDTO {
        var copy = dto
        var set = Set(dto.muted)
        if muted { set.insert(appId) } else { set.remove(appId) }
        copy.muted = set.sorted()
        return copy
    }

    func load() async {
        #if DEBUG
        if DemoData.isOn { return }
        #endif
        do {
            current = try await link.request(Frame.json(.settingsGet, [String: Int]()), expecting: .settings).decode(WatchSettingsDTO.self)
            error = nil
        } catch {
            self.error = error.localizedDescription
        }
    }

    // Each change updates the screen at once, then requests go out one at a time so replies can't cross.
    func setVibrate(_ on: Bool) async {
        current?.vibrate = on
        await set(["vibrate": .bool(on)])
    }
    func setMuted(_ appId: String, muted: Bool) async {
        guard let dto = current else { return }
        current = Self.applyingMute(dto, appId: appId, muted: muted)
        await set(["muted": .list(current?.muted ?? [])])
    }
    func setInterval(_ minutes: Int) async {
        current?.healthIntervalMin = minutes
        await set(["healthIntervalMin": .int(minutes)])
    }
    func setAccent(_ accent: String) async {
        current?.accent = accent
        await set(["accent": .string(accent)])
    }

    private func set(_ values: [String: SettingValue]) async {
        let previous = tail
        generation += 1
        let mine = generation
        let task = Task { @MainActor in
            await previous?.value
            do {
                let reply = try await link.request(Frame.json(.settingsSet, values), expecting: .settings).decode(WatchSettingsDTO.self)
                // Only the newest change's reply describes the final state; older replies would flicker back.
                if mine == generation { current = reply }
                error = nil
            } catch {
                self.error = error.localizedDescription
                await load()
            }
        }
        tail = task
        await task.value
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
