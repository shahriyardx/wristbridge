import XCTest
@testable import WristBridge

final class FileTransfersTests: XCTestCase {
    func testEstimateFor10MB() {
        XCTAssertEqual(FileTransfers.estimate(bytes: 10_000_000), 100, accuracy: 0.1)
    }

    func testChunkOffsetsResumeFromConfirmedOffset() {
        XCTAssertEqual(FileTransfers.chunkOffsets(size: 40_000, from: 16_384, chunk: 16_384), [16_384, 32_768])
        XCTAssertEqual(FileTransfers.chunkOffsets(size: 10, from: 10, chunk: 4), [])
    }

    func testIncomingFileResumesAndVerifies() {
        let data = Data((0..<50_000).map { UInt8($0 % 251) })
        let file = IncomingFile(size: Int64(data.count))
        XCTAssertTrue(file.accept(offset: 0, data.prefix(16_384)))
        XCTAssertFalse(file.accept(offset: 30_000, data.subdata(in: 30_000..<40_000)))
        XCTAssertEqual(file.received, 16_384)
        XCTAssertTrue(file.accept(offset: file.received, data.subdata(in: 16_384..<data.count)))
        XCTAssertTrue(file.finish(sha256: FileTransfers.sha256Hex(data)))
        XCTAssertEqual(file.data, data)
    }

    func testIncomingFileRejectsBadChecksum() {
        let file = IncomingFile(size: 3)
        _ = file.accept(offset: 0, Data([1, 2, 3]))
        XCTAssertFalse(file.finish(sha256: String(repeating: "0", count: 64)))
    }

    func testChunkPayloadRoundTrip() {
        let payload = FileTransfers.chunkPayload(offset: 123_456_789, data: Data([1, 2, 3]))
        let (offset, bytes) = FileTransfers.parseChunk(payload)
        XCTAssertEqual(offset, 123_456_789)
        XCTAssertEqual(bytes, Data([1, 2, 3]))
    }

    func testSafeFileNameStripsPaths() {
        XCTAssertEqual(FileTransfers.safeFileName("../../Library/x.db"), "x.db")
        XCTAssertEqual(FileTransfers.safeFileName(""), "file")
    }

    @MainActor
    func testBulkCloseEndsFrameStreams() async {
        let bulk = BulkChannel()
        let frames = bulk.frames()
        bulk.close()
        var count = 0
        for await _ in frames { count += 1 }
        XCTAssertEqual(count, 0)
    }
}
