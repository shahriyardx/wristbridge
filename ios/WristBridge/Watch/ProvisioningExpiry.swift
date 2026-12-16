import Foundation
import UserNotifications

/// Free signing expires 7 days after install; this reads the date from the embedded profile and warns ahead.
enum ProvisioningExpiry {
    /// The profile is a CMS blob with the plist inside; find and parse just the plist.
    static func expirationDate(fromProfile data: Data) -> Date? {
        guard let start = data.range(of: Data("<?xml".utf8)),
              let end = data.range(of: Data("</plist>".utf8), in: start.lowerBound..<data.endIndex),
              let plist = try? PropertyListSerialization.propertyList(from: data.subdata(in: start.lowerBound..<end.upperBound), format: nil) as? [String: Any]
        else { return nil }
        return plist["ExpirationDate"] as? Date
    }

    static func current() -> Date? {
        guard let url = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision"),
              let data = try? Data(contentsOf: url) else { return nil }
        return expirationDate(fromProfile: data)
    }

    static func shouldWarn(expiry: Date, now: Date = .now) -> Bool {
        expiry.timeIntervalSince(now) < 48 * 3600
    }

    /// One local notification a day before expiry; rescheduled on every launch.
    static func scheduleReminder() async {
        guard let expiry = current() else { return }
        let center = UNUserNotificationCenter.current()
        guard (try? await center.requestAuthorization(options: [.alert, .sound])) == true else { return }
        let fireAt = expiry.addingTimeInterval(-24 * 3600)
        guard fireAt > .now else { return }
        let content = UNMutableNotificationContent()
        content.title = "WristBridge expires tomorrow"
        content.body = "Reinstall it from your Mac to keep health sync and the camera remote working."
        let trigger = UNCalendarNotificationTrigger(
            dateMatching: Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: fireAt), repeats: false
        )
        try? await center.add(UNNotificationRequest(identifier: "expiry", content: content, trigger: trigger))
    }
}
