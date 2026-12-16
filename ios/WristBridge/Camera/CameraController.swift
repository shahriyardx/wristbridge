@preconcurrency import AVFoundation
import CoreImage
import Observation
import Photos
import UIKit

/// Runs the iPhone camera for the watch remote: preview frames to the watch, shutter → Photos.
@MainActor @Observable
final class CameraController {
    private(set) var running = false
    private(set) var front = false
    private(set) var timer = false
    private(set) var countdown: Int?
    private(set) var lastPhoto: UIImage?
    private(set) var permissionDenied = false
    /// True while the watch has the remote open.
    private(set) var watchConnected = false

    @ObservationIgnored let session = AVCaptureSession()
    @ObservationIgnored private let photoOutput = AVCapturePhotoOutput()
    @ObservationIgnored private let videoOutput = AVCaptureVideoDataOutput()
    @ObservationIgnored private let sessionQueue = DispatchQueue(label: "camera.session")
    @ObservationIgnored private let previewEncoder: PreviewEncoder
    @ObservationIgnored private var photoDelegate: PhotoDelegate?
    @ObservationIgnored private let link: WatchLink
    /// Only true while the Camera tab is on screen; iOS forbids background camera use.
    @ObservationIgnored var tabVisible = false

    init(link: WatchLink) {
        self.link = link
        previewEncoder = PreviewEncoder { jpeg in
            Task { @MainActor in try? await link.bulk.send(Frame(type: .previewJPEG, payload: jpeg)) }
        }
        Task {
            for await frame in link.frames() where frame.type == .cameraCmd {
                guard let cmd = try? frame.decode(Command.self) else { continue }
                await handle(cmd.cmd)
            }
        }
    }

    func start() async {
        guard !running else { return }
        guard await AVCaptureDevice.requestAccess(for: .video) else { permissionDenied = true; return }
        configure()
        let session = session
        await withCheckedContinuation { c in sessionQueue.async { session.startRunning(); c.resume() } }
        running = true
    }

    func stop() {
        guard running else { return }
        let session = session
        sessionQueue.async { session.stopRunning() }
        running = false
        previewEncoder.streaming = false
    }

    func flip() {
        front.toggle()
        configure()
    }

    func shutter() async {
        guard running else { return }
        if timer {
            for n in stride(from: 3, through: 1, by: -1) {
                countdown = n
                try? await Task.sleep(for: .seconds(1))
            }
            countdown = nil
        }
        let ok = await capture()
        try? await link.send(Frame.json(.cameraShot, Shot(ok: ok)))
    }

    private func handle(_ cmd: String) async {
        switch cmd {
        case "open":
            watchConnected = true
            if tabVisible, UIApplication.shared.applicationState == .active {
                await start()
                previewEncoder.streaming = true
            }
        case "close":
            watchConnected = false
            previewEncoder.streaming = false
        case "flip": flip()
        case "timer": timer.toggle()
        case "shutter": await shutter()
        default: break
        }
        await sendState()
    }

    func sendState() async {
        guard watchConnected else { return }
        try? await link.send(Frame.json(.cameraState, State(ready: running, front: front, timer: timer)))
    }

    private func configure() {
        session.beginConfiguration()
        defer { session.commitConfiguration() }
        session.sessionPreset = .photo
        session.inputs.forEach { session.removeInput($0) }
        if let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: front ? .front : .back),
           let input = try? AVCaptureDeviceInput(device: device), session.canAddInput(input) {
            session.addInput(input)
        }
        if session.outputs.isEmpty {
            if session.canAddOutput(photoOutput) { session.addOutput(photoOutput) }
            videoOutput.alwaysDiscardsLateVideoFrames = true
            videoOutput.setSampleBufferDelegate(previewEncoder, queue: DispatchQueue(label: "camera.preview"))
            if session.canAddOutput(videoOutput) { session.addOutput(videoOutput) }
        }
        videoOutput.connection(with: .video)?.videoRotationAngle = 90
    }

    private func capture() async -> Bool {
        await withCheckedContinuation { (c: CheckedContinuation<Bool, Never>) in
            let delegate = PhotoDelegate { [weak self] data in
                Task { @MainActor in
                    guard let self, let data else { c.resume(returning: false); return }
                    self.lastPhoto = UIImage(data: data)
                    c.resume(returning: await Self.saveToPhotos(data))
                    self.photoDelegate = nil
                }
            }
            photoDelegate = delegate
            photoOutput.capturePhoto(with: AVCapturePhotoSettings(), delegate: delegate)
        }
    }

    private static func saveToPhotos(_ data: Data) async -> Bool {
        guard await PHPhotoLibrary.requestAuthorization(for: .addOnly) == .authorized else { return false }
        do {
            try await PHPhotoLibrary.shared().performChanges {
                PHAssetCreationRequest.forAsset().addResource(with: .photo, data: data, options: nil)
            }
            return true
        } catch {
            return false
        }
    }

    private struct Command: Decodable { let cmd: String }
    private struct State: Encodable { let ready: Bool; let front: Bool; let timer: Bool }
    private struct Shot: Encodable { let ok: Bool }
}

/// Turns camera frames into small JPEGs for the watch, at most 4 per second.
private final class PreviewEncoder: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate, @unchecked Sendable {
    private let send: @Sendable (Data) -> Void
    private let context = CIContext()
    private var lastSent = Date.distantPast
    private let lock = NSLock()
    private var _streaming = false
    var streaming: Bool {
        get { lock.withLock { _streaming } }
        set { lock.withLock { _streaming = newValue } }
    }

    init(send: @escaping @Sendable (Data) -> Void) { self.send = send }

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard streaming, Date().timeIntervalSince(lastSent) >= 0.25, let pixels = sampleBuffer.imageBuffer else { return }
        lastSent = Date()
        let image = CIImage(cvPixelBuffer: pixels)
        let scale = 240 / max(image.extent.width, image.extent.height)
        let small = image.transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let jpeg = context.jpegRepresentation(of: small, colorSpace: space, options: [kCGImageDestinationLossyCompressionQuality as CIImageRepresentationOption: 0.5])
        else { return }
        send(jpeg)
    }
}

private final class PhotoDelegate: NSObject, AVCapturePhotoCaptureDelegate, @unchecked Sendable {
    private let done: @Sendable (Data?) -> Void
    init(done: @escaping @Sendable (Data?) -> Void) { self.done = done }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        done(error == nil ? photo.fileDataRepresentation() : nil)
    }
}
