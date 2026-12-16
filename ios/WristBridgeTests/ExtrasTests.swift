import UIKit
import XCTest
@testable import WristBridge

final class ExtrasTests: XCTestCase {
    func testBatteryPayloadRoundsToPercent() {
        XCTAssertEqual(Extras.batteryPayload(level: 0.574, state: .unplugged), BatteryPayload(level: 57, charging: false))
        XCTAssertEqual(Extras.batteryPayload(level: 1, state: .full), BatteryPayload(level: 100, charging: true))
        XCTAssertEqual(Extras.batteryPayload(level: 0.2, state: .charging)?.charging, true)
    }

    func testUnknownBatteryIsSkipped() {
        XCTAssertNil(Extras.batteryPayload(level: -1, state: .unknown))
    }
}
