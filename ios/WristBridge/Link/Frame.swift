import Foundation

/// Message types shared with the watch app; see protocol/README.md.
enum FrameType: UInt8, Sendable {
    case hello = 0x01
    case healthAvailable = 0x02
    case healthRequest = 0x03
    case healthBatch = 0x04
    case healthAck = 0x05
    case cameraCmd = 0x10
    case cameraState = 0x11
    case cameraShot = 0x12
    case previewJPEG = 0x13
    case filesListReq = 0x20
    case filesList = 0x21
    case fileGet = 0x22
    case filePutBegin = 0x23
    case fileDelete = 0x24
    case fileResult = 0x25
    case fileChunk = 0x26
    case fileEnd = 0x27
    case findPhone = 0x30
    case findWatch = 0x31
    case phoneBattery = 0x32
    case settingsGet = 0x40
    case settings = 0x41
    case settingsSet = 0x42
}

/// type u8 | length u32 LE | payload.
struct Frame: Sendable {
    let type: FrameType
    let payload: Data

    init(type: FrameType, payload: some DataProtocol) {
        self.type = type
        self.payload = Data(payload)
    }

    func encode() -> Data {
        var out = Data([type.rawValue])
        withUnsafeBytes(of: UInt32(payload.count).littleEndian) { out.append(contentsOf: $0) }
        return out + payload
    }

    /// Splits the encoded frame for GATT, where each write/notification is at most `max` bytes.
    func chunks(max: Int) -> [Data] {
        let bytes = encode()
        return stride(from: 0, to: bytes.count, by: max).map { bytes.subdata(in: $0..<min($0 + max, bytes.count)) }
    }

    static func json(_ type: FrameType, _ value: some Encodable) throws -> Frame {
        let encoder = JSONEncoder()
        encoder.outputFormatting = .sortedKeys
        return Frame(type: type, payload: try encoder.encode(value))
    }

    func decode<T: Decodable>(_: T.Type) throws -> T {
        try JSONDecoder().decode(T.self, from: payload)
    }
}

/// Rebuilds frames from GATT chunks; one chunk may hold part of a frame or several frames.
final class FrameAssembler {
    private var buffer = Data()

    func feed(_ chunk: some DataProtocol) -> [Frame] {
        buffer.append(contentsOf: chunk)
        var frames: [Frame] = []
        while buffer.count >= 5 {
            let start = buffer.startIndex
            let length = (1...4).reduce(0) { $0 | Int(buffer[start + $1]) << (8 * ($1 - 1)) }
            if length > 1 << 20 {
                // A corrupt header would otherwise buffer forever; drop everything and resync on the next frame.
                buffer = Data()
                break
            }
            guard buffer.count >= 5 + length else { break }
            let body = buffer.subdata(in: (start + 5)..<(start + 5 + length))
            if let type = FrameType(rawValue: buffer[start]) {
                frames.append(Frame(type: type, payload: body))
            }
            buffer = buffer.subdata(in: (start + 5 + length)..<buffer.endIndex)
        }
        return frames
    }

    func reset() { buffer = Data() }
}
