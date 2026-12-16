import XCTest
@testable import WristBridge

final class TransferProgressTests: XCTestCase {
    private let t0 = Date(timeIntervalSince1970: 1_000)

    func testSpeedAndTimeLeft() {
        var p = TransferProgress(name: "a.jpg", upload: true, total: 1_000_000, start: t0)
        p.record(done: 100_000, at: t0.addingTimeInterval(1))
        p.record(done: 200_000, at: t0.addingTimeInterval(2))
        XCTAssertEqual(p.bytesPerSecond, 100_000, accuracy: 1)
        XCTAssertEqual(p.secondsLeft ?? 0, 8, accuracy: 0.1)
        XCTAssertEqual(p.fraction, 0.2, accuracy: 0.0001)
    }

    func testSpeedIsSmoothed() {
        var p = TransferProgress(name: "a", upload: false, total: 10_000_000, start: t0)
        p.record(done: 100_000, at: t0.addingTimeInterval(1))   // 100 KB/s
        p.record(done: 500_000, at: t0.addingTimeInterval(2))   // a 400 KB/s burst
        XCTAssertLessThan(p.bytesPerSecond, 400_000)
        XCTAssertGreaterThan(p.bytesPerSecond, 100_000)
    }

    func testNoEstimateBeforeAnyData() {
        let p = TransferProgress(name: "a", upload: true, total: 1_000, start: t0)
        XCTAssertNil(p.secondsLeft)
        XCTAssertEqual(p.detail, "0 bytes of 1 KB")
    }

    func testDetailText() {
        var p = TransferProgress(name: "a", upload: true, total: 4_500_000, start: t0)
        p.record(done: 1_200_000, at: t0.addingTimeInterval(10))
        XCTAssertTrue(p.detail.hasPrefix("1.2 MB of 4.5 MB · 120 KB/s · "), p.detail)
        XCTAssertTrue(p.detail.hasSuffix("left"), p.detail)
    }
}
