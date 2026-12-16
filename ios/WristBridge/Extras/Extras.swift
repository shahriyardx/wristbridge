import Foundation
import Observation
import UIKit
import UserNotifications

struct BatteryPayload: Codable, Equatable, Sendable {
    let level: Int
    let charging: Bool
}

/// Find iPhone (watch asks, iPhone alerts), Find watch (iPhone asks, watch rings) and iPhone battery on the watch.
@MainActor @Observable
final class Extras {
    private(set) var watchRinging = false
    @ObservationIgnored private let link: WatchLink

    nonisolated static func batteryPayload(level: Float, state: UIDevice.BatteryState) -> BatteryPayload? {
        guard level >= 0 else { return nil }
        return BatteryPayload(level: Int((level * 100).rounded(.down)), charging: state == .charging || state == .full)
    }

    init(link: WatchLink) {
        self.link = link
        UIDevice.current.isBatteryMonitoringEnabled = true
        Task {
            for await frame in link.frames() {
                switch frame.type {
                case .hello: await sendBattery()
                case .findPhone: await alertFindPhone()
                case .findWatch:
                    // The watch was dismissed with "Found it".
                    if let state = try? frame.decode([String: Bool].self), state["on"] == false { watchRinging = false }
                default: break
                }
            }
        }
        Task {
            let center = NotificationCenter.default
            for await _ in center.notifications(named: UIDevice.batteryLevelDidChangeNotification) { await sendBattery() }
        }
        Task {
            for await _ in NotificationCenter.default.notifications(named: UIDevice.batteryStateDidChangeNotification) { await sendBattery() }
        }
    }

    func toggleFindWatch() async {
        let on = !watchRinging
        do {
            try await link.send(Frame.json(.findWatch, ["on": on]))
            watchRinging = on
        } catch {
            watchRinging = false
        }
    }

    private func sendBattery() async {
        guard let payload = Self.batteryPayload(level: UIDevice.current.batteryLevel, state: UIDevice.current.batteryState) else { return }
        try? await link.send(Frame.json(.phoneBattery, payload))
    }

    /// A notification with sound; works with the app in the background because iOS wakes it for the watch's frame.
    private func alertFindPhone() async {
        let center = UNUserNotificationCenter.current()
        _ = try? await center.requestAuthorization(options: [.alert, .sound])
        let content = UNMutableNotificationContent()
        content.title = "Here I am!"
        content.body = "Your watch is looking for this iPhone."
        content.sound = .default
        content.interruptionLevel = .active
        try? await center.add(UNNotificationRequest(identifier: "find-phone-\(Date().timeIntervalSince1970)", content: content, trigger: nil))
        LinkLog.shared.append("find phone alert")
    }
}
