import AVFoundation
import SwiftUI

struct CameraTab: View {
    @Environment(CameraController.self) private var camera

    var body: some View {
        NavigationStack {
            ZStack {
                Color.black.ignoresSafeArea()
                if camera.running {
                    CameraPreview(session: camera.session).ignoresSafeArea()
                } else if camera.permissionDenied {
                    ContentUnavailableView("Camera access needed", systemImage: "camera.fill",
                                           description: Text("Allow camera access in Settings to use the watch remote."))
                } else {
                    ProgressView().tint(.white)
                }
                if let n = camera.countdown {
                    Text("\(n)").font(.system(size: 120, weight: .heavy, design: .rounded)).foregroundStyle(.white)
                }
                VStack {
                    Spacer()
                    HStack(spacing: 28) {
                        Button { camera.flip(); Task { await camera.sendState() } } label: {
                            Image(systemName: "arrow.triangle.2.circlepath.camera").font(.title2).frame(width: 56, height: 56)
                        }
                        .buttonStyle(.glass)
                        Button { Task { await camera.shutter() } } label: {
                            Circle().fill(Color.peach).frame(width: 64, height: 64)
                        }
                        .buttonStyle(.glass)
                        Label(camera.watchConnected ? "Watch connected" : "Watch idle", systemImage: "applewatch.side.right")
                            .labelStyle(.iconOnly).font(.title2)
                            .foregroundStyle(camera.watchConnected ? Color.mint : .secondary)
                            .frame(width: 56, height: 56)
                            .glassEffect(.regular, in: .circle)
                    }
                    .padding(.bottom, 32)
                }
            }
            .navigationTitle("Camera")
            .toolbarBackground(.hidden, for: .navigationBar)
        }
        .onAppear {
            camera.tabVisible = true
            Task { await camera.start(); await camera.sendState() }
        }
        .onDisappear {
            camera.tabVisible = false
            camera.stop()
            Task { await camera.sendState() }
        }
    }
}

private struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession

    func makeUIView(context: Context) -> PreviewView {
        let view = PreviewView()
        view.previewLayer.session = session
        view.previewLayer.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ uiView: PreviewView, context: Context) {}

    final class PreviewView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }
}
