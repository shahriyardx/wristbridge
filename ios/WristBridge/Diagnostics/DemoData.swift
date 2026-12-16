#if DEBUG
import Foundation

/// Debug builds launched with `-demo YES` show realistic sample data, for README screenshots in the
/// simulator (which has no Bluetooth or health data). Never compiled into release builds.
enum DemoData {
    static var isOn: Bool { UserDefaults.standard.bool(forKey: "demo") }

    static let heart: [HeartPoint] = {
        let start = Calendar.current.startOfDay(for: .now).addingTimeInterval(7 * 3600)
        let bpm: [Double] = [62, 64, 71, 88, 96, 84, 76, 72, 79, 118, 124, 101, 86, 78, 74, 70, 73, 81, 77, 72]
        return bpm.enumerated().map { HeartPoint(date: start.addingTimeInterval(Double($0.offset) * 2700), bpm: $0.element) }
    }()

    static let week: [DaySteps] = {
        let today = Calendar.current.startOfDay(for: .now)
        return [8_412, 10_930, 6_210, 12_044, 7_780, 9_105, 5_632].enumerated().map {
            DaySteps(day: Calendar.current.date(byAdding: .day, value: $0.offset - 6, to: today)!, steps: $0.element)
        }
    }()

    static let files: [WatchFile] = {
        let now = Int64(Date.now.timeIntervalSince1970 * 1000)
        return [
            WatchFile(id: "ms:img:1", name: "Beach sunset.jpg", size: 2_412_000, mime: "image/jpeg", date: now - 3_600_000),
            WatchFile(id: "ms:img:2", name: "Weekend hike.heic", size: 1_870_000, mime: "image/heic", date: now - 86_400_000),
            WatchFile(id: "ms:vid:3", name: "Birthday clip.mov", size: 9_640_000, mime: "video/quicktime", date: now - 2 * 86_400_000),
            WatchFile(id: "ms:aud:4", name: "Morning run playlist.mp3", size: 6_100_000, mime: "audio/mpeg", date: now - 5 * 86_400_000),
            WatchFile(id: "app:Boarding pass.pdf", name: "Boarding pass.pdf", size: 312_000, mime: "application/pdf", date: now - 6 * 86_400_000),
        ]
    }()

    static let watchSettings = WatchSettingsDTO(
        vibrate: true,
        muted: ["com.facebook.Facebook"],
        apps: ["com.apple.MobileSMS": "Messages", "net.whatsapp.WhatsApp": "WhatsApp", "com.apple.mobilecal": "Calendar",
               "com.facebook.Facebook": "Facebook", "com.spotify.client": "Spotify"],
        healthIntervalMin: 15,
        accent: "blurple"
    )
}
#endif
