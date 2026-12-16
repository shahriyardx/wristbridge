import XCTest
@testable import WristBridge

final class HealthStatsTests: XCTestCase {
    func testHeartSummary() throws {
        let s = try XCTUnwrap(HeartSummary.from([60, 72, 90]))
        XCTAssertEqual(s.min, 60)
        XCTAssertEqual(s.max, 90)
        XCTAssertEqual(s.avg, 74, accuracy: 0.01)
    }

    func testEmptyHeartSummaryIsNil() {
        XCTAssertNil(HeartSummary.from([]))
    }

    func testStepRingProgressCapsAtOne() {
        XCTAssertEqual(StepGoal.progress(steps: 5_000, goal: 10_000), 0.5)
        XCTAssertEqual(StepGoal.progress(steps: 15_000, goal: 10_000), 1)
    }
}
