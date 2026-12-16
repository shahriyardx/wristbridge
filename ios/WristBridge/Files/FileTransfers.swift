import CryptoKit
import Foundation
import Observation
import Photos
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

struct WatchFile: Decodable, Identifiable, Hashable, Sendable {
    let id: String
    let name: String
    let size: Int64
    let mime: String
    let date: Int64

    var isMedia: Bool { mime.hasPrefix("image/") || mime.hasPrefix("video/") }
    var symbol: String {
        if mime.hasPrefix("image/") { return "photo" }
        if mime.hasPrefix("video/") { return "film" }
        if mime.hasPrefix("audio/") { return "waveform" }
        return "doc"
    }
}

/// Receives a file in order; after a drop the download resumes from `received`.
final class IncomingFile {
    let size: Int64
    private(set) var received: Int64 = 0
    private(set) var data = Data()

    init(size: Int64) { self.size = size }

    func accept(offset: Int64, _ chunk: Data) -> Bool {
        guard offset == received, received + Int64(chunk.count) <= size else { return false }
        data.append(chunk)
        received += Int64(chunk.count)
        return true
    }

    func finish(sha256: String) -> Bool {
        received == size && FileTransfers.sha256Hex(data).caseInsensitiveCompare(sha256) == .orderedSame
    }
}

/// The Files tab's model: list, send, save and delete watch files over the link and bulk channel.
@MainActor @Observable
final class FileTransfers {
    private(set) var items: [WatchFile] = []
    private(set) var loading = false
    /// Transfers share one Bluetooth channel, so they run one after another.
    let jobs = JobQueue()
    var activity: String? { jobs.current }
    var message: String?

    @ObservationIgnored private let link: WatchLink
    @ObservationIgnored private let settings: AppSettings
    nonisolated static let chunkSize = 16 * 1024

    init(link: WatchLink, settings: AppSettings) {
        self.link = link
        self.settings = settings
        jobs.onError = { [weak self] in self?.message = $0.localizedDescription }
        #if DEBUG
        if DemoData.isOn { items = DemoData.files }
        #endif
        #if DEBUG
        // `-demoTransfer YES` fakes a running upload so the transfer bar can be screenshotted without a watch.
        if UserDefaults.standard.bool(forKey: "demoTransfer") {
            jobs.enqueue("demo") { [jobs] in
                jobs.transfer = TransferProgress(name: "IMG_2048.HEIC", upload: true, total: 4_500_000)
                for i in 1...600 {
                    try await Task.sleep(for: .milliseconds(100))
                    jobs.transfer?.record(done: Int64(i) * 12_000)
                }
            }
            jobs.enqueue("next") { try await Task.sleep(for: .seconds(60)) }
        }
        #endif
    }

    // MARK: Pure helpers (tested)

    /// The last path component only, so a name from the watch can't escape the target folder.
    nonisolated static func safeFileName(_ name: String) -> String {
        let last = (name as NSString).lastPathComponent
        return last.isEmpty || last == "." || last == ".." || last == "/" ? "file" : last
    }

    nonisolated static func estimate(bytes: Int64, rate: Double = 100_000) -> TimeInterval { Double(bytes) / rate }

    nonisolated static func chunkOffsets(size: Int, from: Int, chunk: Int) -> [Int] { Array(stride(from: from, to: size, by: chunk)) }

    nonisolated static func sha256Hex(_ data: Data) -> String { SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined() }

    nonisolated static func chunkPayload(offset: Int64, data: Data) -> Data {
        withUnsafeBytes(of: UInt64(offset).littleEndian) { Data($0) } + data
    }

    nonisolated static func parseChunk(_ payload: Data) -> (Int64, Data) {
        let offset = payload.prefix(8).enumerated().reduce(UInt64(0)) { $0 | UInt64($1.element) << (8 * UInt64($1.offset)) }
        return (Int64(offset), payload.dropFirst(8))
    }

    // MARK: Actions

    func refresh() async {
        #if DEBUG
        if DemoData.isOn { return }
        #endif
        loading = true
        defer { loading = false }
        do {
            var all: [WatchFile] = []
            var page: Int? = 0
            while let p = page {
                let reply = try await link.request(Frame.json(.filesListReq, ["page": p]), expecting: .filesList)
                let list = try reply.decode(FileList.self)
                all += list.items
                page = list.next
            }
            items = all
        } catch {
            message = error.localizedDescription
        }
    }

    func send(_ item: PhotosPickerItem) {
        run("Sending") { [self] in
            guard let data = try await item.loadTransferable(type: Data.self) else { throw TransferError.unreadable }
            let type = item.supportedContentTypes.first ?? .data
            let name = "WristBridge-\(Int(Date().timeIntervalSince1970)).\(type.preferredFilenameExtension ?? "bin")"
            try await upload(data, name: name, mime: type.preferredMIMEType ?? "application/octet-stream")
            await refresh()
        }
    }

    func save(_ file: WatchFile) {
        run("Saving \(file.name)") { [self] in
            let data = try await download(file)
            if file.isMedia && settings.saveMediaToPhotos {
                let url = FileManager.default.temporaryDirectory.appending(path: Self.safeFileName(file.name))
                try data.write(to: url)
                defer { try? FileManager.default.removeItem(at: url) }
                guard await PHPhotoLibrary.requestAuthorization(for: .addOnly) == .authorized else { throw TransferError.photosDenied }
                try await PHPhotoLibrary.shared().performChanges {
                    PHAssetCreationRequest.forAsset().addResource(with: file.mime.hasPrefix("video/") ? .video : .photo, fileURL: url, options: nil)
                }
                message = "Saved to Photos"
            } else {
                try data.write(to: Self.uniqueURL(in: .documentsDirectory, name: Self.safeFileName(file.name)))
                message = "Saved to Files › WristBridge"
            }
        }
    }

    func delete(_ file: WatchFile) {
        run("Deleting") { [self] in
            let reply = try await link.request(Frame.json(.fileDelete, ["id": file.id]), expecting: .fileResult) {
                (try? $0.decode(FileResult.self).id) == file.id
            }
            let result = try reply.decode(FileResult.self)
            guard result.ok else { throw TransferError.watch(result.error ?? "Delete failed") }
            items.removeAll { $0.id == file.id }
        }
    }

    func cancel() {
        jobs.cancelCurrent()
    }

    // MARK: Transfers

    private func run(_ title: String, _ work: @escaping @MainActor () async throws -> Void) {
        jobs.enqueue(title, work)
    }

    /// Sends in 16 KiB chunks; after a drop, asks the watch how much it has and resumes from there (up to 3 tries).
    private func upload(_ data: Data, name: String, mime: String) async throws {
        var offset: Int64 = 0
        for attempt in 0..<3 {
            do {
                let begin = PutBegin(name: name, size: Int64(data.count), mime: mime, offset: offset)
                let ack = try await link.request(Frame.json(.filePutBegin, begin), expecting: .fileResult) {
                    (try? $0.decode(FileResult.self).id) == "put"
                }
                let accepted = try ack.decode(FileResult.self)
                guard accepted.ok else { throw TransferError.watch(accepted.error ?? "The watch refused the file") }
                offset = accepted.received ?? 0
                if jobs.transfer == nil { jobs.transfer = TransferProgress(name: name, upload: true, total: Int64(data.count)) }
                for start in Self.chunkOffsets(size: data.count, from: Int(offset), chunk: Self.chunkSize) {
                    try Task.checkCancellation()
                    let chunk = data.subdata(in: start..<min(start + Self.chunkSize, data.count))
                    try await link.bulk.send(Frame(type: .fileChunk, payload: Self.chunkPayload(offset: Int64(start), data: chunk)))
                    offset = Int64(start + chunk.count)
                    jobs.transfer?.record(done: offset)
                }
                // FILE_END travels on the bulk channel (after the chunks); the verdict comes back over GATT.
                let replies = link.frames()
                try await link.bulk.send(Frame.json(.fileEnd, ["id": "put", "sha256": Self.sha256Hex(data)]))
                let done = try await WatchLink.waitFor(replies, type: .fileResult, timeout: .seconds(30)) {
                    (try? $0.decode(FileResult.self).id) != "put"
                }
                let result = try done.decode(FileResult.self)
                guard result.ok else { throw TransferError.watch(result.error ?? "Transfer failed") }
                message = "Sent to watch"
                return
            } catch let error as WatchLink.LinkError where attempt < 2 {
                LinkLog.shared.append("upload retry after \(error)")
                try await waitForBulk()
            }
        }
    }

    /// FILE_GET goes over GATT; chunks and FILE_END come back on the bulk channel.
    private func download(_ file: WatchFile) async throws -> Data {
        let incoming = IncomingFile(size: file.size)
        jobs.transfer = TransferProgress(name: file.name, upload: false, total: file.size)
        for attempt in 0..<3 {
            let frames = link.bulk.frames()
            do {
                try await link.send(Frame.json(.fileGet, FileGet(id: file.id, offset: incoming.received)))
                // No chunk for 15 s: treat the channel as dead, so the retry path runs and the link reopens it.
                let idle = IdleWatchdog(timeout: .seconds(15)) { [weak link] in link?.bulk.closeAndReopen() }
                defer { idle.cancel() }
                for await frame in frames {
                    try Task.checkCancellation()
                    idle.touch()
                    if frame.type == .fileChunk {
                        let (offset, chunk) = Self.parseChunk(frame.payload)
                        _ = incoming.accept(offset: offset, chunk)
                        jobs.transfer?.record(done: incoming.received)
                    } else if frame.type == .fileEnd, let end = try? frame.decode(FileEnd.self), end.id == file.id {
                        guard incoming.finish(sha256: end.sha256) else { throw TransferError.corrupted }
                        return incoming.data
                    }
                }
                throw WatchLink.LinkError.notConnected
            } catch let error as WatchLink.LinkError where attempt < 2 {
                LinkLog.shared.append("download retry after \(error)")
                try await waitForBulk()
            }
        }
        throw TransferError.corrupted
    }

    /// Waits up to 20 s for the bulk channel to come back after a drop.
    private func waitForBulk() async throws {
        for _ in 0..<40 where !link.bulk.isOpen {
            try await Task.sleep(for: .milliseconds(500))
        }
        if !link.bulk.isOpen { throw WatchLink.LinkError.notConnected }
    }

    private static func uniqueURL(in folder: URL, name: String) -> URL {
        var url = folder.appending(path: name)
        let base = (name as NSString).deletingPathExtension
        let ext = (name as NSString).pathExtension
        var n = 2
        while FileManager.default.fileExists(atPath: url.path()) {
            url = folder.appending(path: ext.isEmpty ? "\(base) \(n)" : "\(base) \(n).\(ext)")
            n += 1
        }
        return url
    }

    enum TransferError: LocalizedError {
        case unreadable, photosDenied, corrupted, watch(String)
        var errorDescription: String? {
            switch self {
            case .unreadable: "Couldn't read that item"
            case .photosDenied: "Allow WristBridge to add to Photos in Settings"
            case .corrupted: "The transfer was incomplete. Try again."
            case .watch(let message): message
            }
        }
    }

    private struct FileList: Decodable { let items: [WatchFile]; let next: Int? }
    private struct FileResult: Decodable { let id: String; let ok: Bool; let error: String?; let received: Int64? }
    private struct PutBegin: Encodable { let name: String; let size: Int64; let mime: String; let offset: Int64 }
    private struct FileGet: Encodable { let id: String; let offset: Int64 }
    private struct FileEnd: Decodable { let id: String; let sha256: String }
}
