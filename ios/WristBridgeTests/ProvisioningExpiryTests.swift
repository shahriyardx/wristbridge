import XCTest
@testable import WristBridge

final class ProvisioningExpiryTests: XCTestCase {
    func testParsesExpirationDateFromEmbeddedPlist() throws {
        let plist = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        <plist version="1.0"><dict><key>ExpirationDate</key><date>2026-12-23T08:00:00Z</date><key>Name</key><string>x</string></dict></plist>
        """
        // A real profile wraps the plist in CMS signature bytes.
        let data = Data([0x30, 0x82, 0x01, 0xFF]) + Data(plist.utf8) + Data([0x00, 0xA0, 0x82])
        XCTAssertEqual(ProvisioningExpiry.expirationDate(fromProfile: data), ISO8601DateFormatter().date(from: "2026-12-23T08:00:00Z"))
    }

    func testReturnsNilForGarbage() {
        XCTAssertNil(ProvisioningExpiry.expirationDate(fromProfile: Data("not a profile".utf8)))
    }

    func testWarnsInsideTwoDays() {
        let now = Date(timeIntervalSince1970: 0)
        XCTAssertTrue(ProvisioningExpiry.shouldWarn(expiry: now.addingTimeInterval(47 * 3600), now: now))
        XCTAssertFalse(ProvisioningExpiry.shouldWarn(expiry: now.addingTimeInterval(49 * 3600), now: now))
    }
}
