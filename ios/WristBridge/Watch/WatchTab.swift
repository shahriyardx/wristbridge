import SwiftUI

struct WatchTab: View {
    @Environment(WatchLink.self) private var link
    @Environment(Extras.self) private var extras
    @State private var showLog = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if let expiry = ProvisioningExpiry.current(), ProvisioningExpiry.shouldWarn(expiry: expiry) {
                        Label("WristBridge expires \(expiry.formatted(.relative(presentation: .named))). Reinstall from your Mac.",
                              systemImage: "clock.badge.exclamationmark")
                            .font(.subheadline)
                            .padding(16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .glassEffect(.regular.tint(.peach.opacity(0.4)), in: .rect(cornerRadius: 20))
                    }
                    StatusCard(link: link)
                    Button {
                        Task { await extras.toggleFindWatch() }
                    } label: {
                        Label(extras.watchRinging ? "Stop ringing" : "Find my watch", systemImage: extras.watchRinging ? "speaker.slash.fill" : "dot.radiowaves.left.and.right")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 6)
                    }
                    .buttonStyle(.glassProminent)
                    .tint(extras.watchRinging ? .peach : .lavender)
                    .disabled(link.state != .ready)
                }
                .padding()
            }
            .navigationTitle("Watch")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Diagnostics", systemImage: "waveform.path.ecg") { showLog = true }
                }
            }
            .sheet(isPresented: $showLog) { LogSheet() }
            .task { await ProvisioningExpiry.scheduleReminder() }
        }
    }
}

private struct StatusCard: View {
    let link: WatchLink

    var body: some View {
        HStack(spacing: 16) {
            ZStack {
                Circle().stroke(.quaternary, lineWidth: 8)
                Circle()
                    .trim(from: 0, to: Double(link.watchBattery ?? 0) / 100)
                    .stroke(Color.mint, style: StrokeStyle(lineWidth: 8, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                Image(systemName: "applewatch.side.right").font(.title2)
            }
            .frame(width: 72, height: 72)
            VStack(alignment: .leading, spacing: 4) {
                Text(link.watchName ?? "Galaxy Watch").font(.title3.bold())
                Label(link.state.rawValue, systemImage: link.state == .ready ? "checkmark.circle.fill" : "antenna.radiowaves.left.and.right")
                    .foregroundStyle(link.state == .ready ? Color.mint : .secondary)
                if let battery = link.watchBattery {
                    Text("Battery \(battery)%").font(.subheadline).foregroundStyle(.secondary)
                }
            }
            Spacer()
        }
        .padding(20)
        .glassEffect(.regular, in: .rect(cornerRadius: 28))
    }
}

private struct LogSheet: View {
    var body: some View {
        NavigationStack {
            List(LinkLog.shared.lines.reversed(), id: \.self) { Text($0).font(.caption.monospaced()) }
                .navigationTitle("Link log")
        }
    }
}
