import XCTest
@testable import WristBridge

final class FrameTests: XCTestCase {
    private func fixture(_ name: String) throws -> Data {
        let url = try XCTUnwrap(Bundle(for: FrameTests.self).url(forResource: name, withExtension: "hex"))
        let text = try String(contentsOf: url, encoding: .utf8).trimmingCharacters(in: .whitespacesAndNewlines)
        return Data(text.split(separator: " ").map { UInt8($0, radix: 16)! })
    }

    func testEncodeHelloMatchesFixture() throws {
        let bytes = try fixture("hello")
        XCTAssertEqual(Frame(type: .hello, payload: bytes.dropFirst(5)).encode(), bytes)
    }

    func testDecodesHelloPayload() throws {
        struct Hello: Decodable { let v: Int; let battery: Int }
        let frame = try XCTUnwrap(FrameAssembler().feed(try fixture("hello")).first)
        let hello = try frame.decode(Hello.self)
        XCTAssertEqual(frame.type, .hello)
        XCTAssertEqual(hello.battery, 83)
    }

    func testAssemblerJoinsSplitFrame() throws {
        let bytes = try fixture("health_batch")
        let assembler = FrameAssembler()
        XCTAssertTrue(assembler.feed(bytes.prefix(3)).isEmpty)
        XCTAssertTrue(assembler.feed(bytes.subdata(in: 3..<40)).isEmpty)
        let frames = assembler.feed(bytes.subdata(in: 40..<bytes.count))
        XCTAssertEqual(frames.map(\.type), [.healthBatch])
    }

    func testAssemblerReturnsTwoFramesFromOneChunk() throws {
        let a = try Frame.json(.healthAck, ["upTo": 5])
        let b = try Frame.json(.findPhone, [String: Int]())
        XCTAssertEqual(FrameAssembler().feed(a.encode() + b.encode()).map(\.type), [.healthAck, .findPhone])
    }

    func testChunksRespectMax() {
        let frame = Frame(type: .fileChunk, payload: Data((0..<1000).map { UInt8($0 % 256) }))
        let chunks = frame.chunks(max: 182)
        XCTAssertTrue(chunks.allSatisfy { $0.count <= 182 })
        let assembler = FrameAssembler()
        let out = chunks.flatMap { assembler.feed($0) }
        XCTAssertEqual(out.first?.payload, frame.payload)
    }

    func testAssemblerDropsAbsurdLength() throws {
        let assembler = FrameAssembler()
        XCTAssertTrue(assembler.feed(Data([0x01, 0xFF, 0xFF, 0xFF, 0x7F])).isEmpty)
        let next = try Frame.json(.findPhone, [String: Int]())
        XCTAssertEqual(assembler.feed(next.encode()).map(\.type), [.findPhone])
    }
}
