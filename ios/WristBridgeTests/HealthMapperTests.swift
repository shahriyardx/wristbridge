import HealthKit
import XCTest
@testable import WristBridge

final class HealthMapperTests: XCTestCase {
    private func watch(_ type: String, _ value: Double, id: Int64 = 1201) -> WatchSample {
        WatchSample(id: id, type: type, start: 1_797_400_000_000, end: 1_797_400_060_000, value: value)
    }

    func testStepsMapsToStepCount() throws {
        let s = try XCTUnwrap(HealthMapper.sample(watch("steps", 42), store: "abc"))
        XCTAssertEqual(s.quantityType, HKQuantityType(.stepCount))
        XCTAssertEqual(s.quantity.doubleValue(for: .count()), 42)
        XCTAssertEqual(s.startDate, Date(timeIntervalSince1970: 1_797_400_000))
        XCTAssertEqual(s.endDate, Date(timeIntervalSince1970: 1_797_400_060))
    }

    func testHeartRateUsesCountPerMinute() throws {
        let s = try XCTUnwrap(HealthMapper.sample(watch("heart_rate", 72), store: "abc"))
        XCTAssertEqual(s.quantityType, HKQuantityType(.heartRate))
        XCTAssertEqual(s.quantity.doubleValue(for: HKUnit.count().unitDivided(by: .minute())), 72)
    }

    func testDistanceAndFloors() throws {
        XCTAssertEqual(try XCTUnwrap(HealthMapper.sample(watch("distance", 120.5), store: "abc")).quantity.doubleValue(for: .meter()), 120.5)
        XCTAssertEqual(try XCTUnwrap(HealthMapper.sample(watch("floors", 2), store: "abc")).quantityType, HKQuantityType(.flightsClimbed))
    }

    func testSyncIdentifierIsStablePerWatchId() throws {
        let a = try XCTUnwrap(HealthMapper.sample(watch("steps", 42), store: "abc"))
        let b = try XCTUnwrap(HealthMapper.sample(watch("steps", 42), store: "abc"))
        XCTAssertEqual(a.metadata?[HKMetadataKeySyncIdentifier] as? String, "wb-abc-1201")
        XCTAssertEqual(a.metadata?[HKMetadataKeySyncIdentifier] as? String, b.metadata?[HKMetadataKeySyncIdentifier] as? String)
        XCTAssertEqual(a.metadata?[HKMetadataKeySyncVersion] as? Int, 1)
    }

    func testImplausibleValuesDropped() {
        XCTAssertNil(HealthMapper.sample(watch("heart_rate", 0), store: "abc"))
        XCTAssertNil(HealthMapper.sample(watch("heart_rate", 300), store: "abc"))
        XCTAssertNil(HealthMapper.sample(watch("steps", -5), store: "abc"))
        XCTAssertNil(HealthMapper.sample(watch("distance", -1), store: "abc"))
    }

    func testUnknownTypeDropped() {
        XCTAssertNil(HealthMapper.sample(watch("calories", 100), store: "abc"))
    }
}
