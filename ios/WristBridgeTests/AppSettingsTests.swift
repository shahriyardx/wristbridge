import XCTest
@testable import WristBridge

final class AppSettingsTests: XCTestCase {
    func testDisabledMetricFiltered() {
        let samples = [
            WatchSample(id: 1, type: "steps", start: 0, end: 1, value: 10),
            WatchSample(id: 2, type: "heart_rate", start: 0, end: 1, value: 70),
        ]
        let kept = AppSettings.filter(samples, enabled: ["steps"])
        XCTAssertEqual(kept.map(\.id), [1])
    }

    func testAllMetricsEnabledByDefault() {
        XCTAssertEqual(AppSettings.allMetrics, ["steps", "heart_rate", "distance", "floors"])
    }

    func testWatchSettingsDecodes() throws {
        let json = #"{"vibrate":true,"muted":["a"],"apps":{"a":"App"},"healthIntervalMin":30,"accent":"mint"}"#
        let s = try JSONDecoder().decode(WatchSettingsDTO.self, from: Data(json.utf8))
        XCTAssertEqual(s.apps["a"], "App")
        XCTAssertEqual(s.healthIntervalMin, 30)
    }
}
