import XCTest
@testable import WristBridge

final class ReviewFixTests: XCTestCase {
    func testFirstStoreIdIsAdoptedWithoutResettingCursor() {
        let r = HealthSync.storeCheck(saved: "", incoming: "abc", cursor: 120)
        XCTAssertEqual(r.store, "abc")
        XCTAssertEqual(r.cursor, 120)
        XCTAssertFalse(r.reset)
    }

    func testChangedStoreIdResetsCursor() {
        let r = HealthSync.storeCheck(saved: "abc", incoming: "xyz", cursor: 120)
        XCTAssertEqual(r.store, "xyz")
        XCTAssertEqual(r.cursor, 0)
        XCTAssertTrue(r.reset)
    }

    func testSameOrMissingStoreKeepsCursor() {
        XCTAssertEqual(HealthSync.storeCheck(saved: "abc", incoming: "abc", cursor: 5).cursor, 5)
        XCTAssertEqual(HealthSync.storeCheck(saved: "abc", incoming: nil, cursor: 5).cursor, 5)
    }

    func testMutingTwoAppsKeepsBoth() {
        var dto = WatchSettingsDTO(vibrate: true, muted: [], apps: [:], healthIntervalMin: 15, accent: "lavender")
        dto = WatchSettings.applyingMute(dto, appId: "a", muted: true)
        dto = WatchSettings.applyingMute(dto, appId: "b", muted: true)
        XCTAssertEqual(dto.muted, ["a", "b"])
        XCTAssertEqual(WatchSettings.applyingMute(dto, appId: "a", muted: false).muted, ["b"])
    }

    @MainActor
    func testIdleWatchdogResetsOnActivity() async throws {
        var fired = false
        let dog = IdleWatchdog(timeout: .milliseconds(300)) { fired = true }
        for _ in 0..<4 {
            try await Task.sleep(for: .milliseconds(150))
            dog.touch()
        }
        XCTAssertFalse(fired)
        try await Task.sleep(for: .milliseconds(500))
        XCTAssertTrue(fired)
        dog.cancel()
    }
}
