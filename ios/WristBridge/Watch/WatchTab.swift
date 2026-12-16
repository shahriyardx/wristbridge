import PhotosUI
import SwiftUI

/// The app's home: watch status, quick actions, today's health and what's on the watch.
struct WatchTab: View {
    @Environment(WatchLink.self) private var link
    @Environment(Extras.self) private var extras
    @Environment(HealthSync.self) private var health
    @Environment(FileTransfers.self) private var files
    @Environment(AppSettings.self) private var settings
    @State private var stats = HealthStats()
    @State private var picked: PhotosPickerItem?
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        NavigationStack {
            TabPage(title: "Watch") {
                    if let expiry = ProvisioningExpiry.current(), ProvisioningExpiry.shouldWarn(expiry: expiry) {
                        Label("WristBridge expires \(expiry.formatted(.relative(presentation: .named))). Reinstall from your Mac.",
                              systemImage: "clock.badge.exclamationmark")
                            .font(.subheadline)
                            .padding(16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.orange.opacity(0.15), in: .rect(cornerRadius: 20, style: .continuous))
                    }
                    StatusCard(link: link)
                    quickActions
                    todayCard
                    onWatchCard
            }
            .refreshable { await health.syncNow(); await stats.refresh(); await files.refresh() }
            .task { await ProvisioningExpiry.scheduleReminder() }
            .task { await stats.refresh() }
            .onChange(of: health.lastSync) { Task { await stats.refresh() } }
            .onChange(of: scenePhase) { if scenePhase == .active { Task { await stats.refresh() } } }
            .onChange(of: picked) { _, item in
                guard let item else { return }
                picked = nil
                files.send(item)
            }
        }
    }

    // MARK: Quick actions

    private var quickActions: some View {
        HStack(spacing: 12) {
            QuickAction(
                title: extras.watchRinging ? "Stop" : "Find",
                symbol: extras.watchRinging ? "speaker.slash.fill" : "dot.radiowaves.left.and.right",
                tint: extras.watchRinging ? .orange : settings.accentColor
            ) { Task { await extras.toggleFindWatch() } }
            QuickAction(title: health.isSyncing ? "Syncing" : "Sync", symbol: "arrow.triangle.2.circlepath", tint: .heart) {
                Task { await health.syncNow(); await stats.refresh() }
            }
            PhotosPicker(selection: $picked, matching: .any(of: [.images, .videos])) {
                QuickActionLabel(title: "Send", symbol: "photo.on.rectangle.angled", tint: .distance)
            }
            .buttonStyle(.plain)
        }
        .disabled(link.state != .ready)
        .opacity(link.state == .ready ? 1 : 0.5)
    }

    // MARK: Today

    private var todayCard: some View {
        VStack(alignment: .leading, spacing: 14) {
            Label("Today", systemImage: "figure.walk").font(.subheadline.weight(.semibold)).foregroundStyle(Color.steps)
            HStack(spacing: 18) {
                ZStack {
                    Circle().stroke(Color.steps.opacity(0.18), lineWidth: 10)
                    Circle()
                        .trim(from: 0, to: StepGoal.progress(steps: stats.steps))
                        .stroke(Color.steps, style: StrokeStyle(lineWidth: 10, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                    VStack(spacing: 0) {
                        Text(Int(stats.steps).formatted()).font(.system(.title3, design: .rounded).weight(.bold))
                        Text("steps").font(.caption2).foregroundStyle(.secondary)
                    }
                }
                .frame(width: 86, height: 86)
                VStack(alignment: .leading, spacing: 10) {
                    miniStat(symbol: "heart.fill", color: .heart,
                             value: stats.heartSummary.map { "\(Int($0.avg)) bpm avg" } ?? "No heart rate yet")
                    miniStat(symbol: "point.topleft.down.to.point.bottomright.curvepath.fill", color: .distance,
                             value: stats.distanceKm.formatted(.number.precision(.fractionLength(2))) + " km")
                    miniStat(symbol: "stairs", color: .floors, value: "\(Int(stats.floors)) floors")
                }
            }
            Text(health.lastSync.map { "Synced " + $0.formatted(.relative(presentation: .named)) } ?? "Not synced yet")
                .font(.caption).foregroundStyle(.secondary)
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .card()
    }

    private func miniStat(symbol: String, color: Color, value: String) -> some View {
        Label { Text(value).font(.subheadline.weight(.medium)) } icon: { Image(systemName: symbol).foregroundStyle(color) }
    }

    // MARK: On the watch

    private var onWatchCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Label("On your watch", systemImage: "folder.fill").font(.subheadline.weight(.semibold)).foregroundStyle(settings.accentColor)
                Spacer()
                Text(files.items.isEmpty ? "" : "\(files.items.count) files").font(.subheadline).foregroundStyle(.secondary)
            }
            if files.items.isEmpty {
                Text(link.state == .ready ? "Nothing sent yet. Tap Send to add a photo." : "Connect your watch to see its files.")
                    .font(.subheadline).foregroundStyle(.secondary)
            } else {
                ForEach(files.items.prefix(3)) { file in
                    HStack(spacing: 12) {
                        Image(systemName: file.symbol)
                            .frame(width: 34, height: 34)
                            .foregroundStyle(settings.accentColor)
                            .background(settings.accentColor.opacity(0.12), in: .rect(cornerRadius: 10, style: .continuous))
                        Text(file.name).font(.subheadline).lineLimit(1)
                        Spacer()
                        Text(ByteCountFormatter.string(fromByteCount: file.size, countStyle: .file))
                            .font(.caption).foregroundStyle(.secondary)
                    }
                }
            }
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .card()
    }
}

private struct QuickAction: View {
    let title: String
    let symbol: String
    let tint: Color
    let action: () -> Void

    var body: some View {
        Button(action: action) { QuickActionLabel(title: title, symbol: symbol, tint: tint) }
            .buttonStyle(.plain)
    }
}

private struct QuickActionLabel: View {
    let title: String
    let symbol: String
    let tint: Color

    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: symbol)
                .font(.system(size: 18, weight: .semibold))
                .foregroundStyle(.white)
                .frame(width: 40, height: 40)
                .background(tint, in: .circle)
            Text(title).font(.footnote.weight(.semibold)).foregroundStyle(.primary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 14)
        .card()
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
                    .stroke(Color.green, style: StrokeStyle(lineWidth: 8, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                Image(systemName: "applewatch.side.right").font(.title2)
            }
            .frame(width: 72, height: 72)
            VStack(alignment: .leading, spacing: 4) {
                Text(link.watchName ?? "Galaxy Watch").font(.title3.bold())
                Label(link.state.rawValue, systemImage: link.state == .ready ? "checkmark.circle.fill" : "antenna.radiowaves.left.and.right")
                    .foregroundStyle(link.state == .ready ? Color.green : .secondary)
                if let battery = link.watchBattery {
                    Text("Battery \(battery)%").font(.subheadline).foregroundStyle(.secondary)
                }
            }
            Spacer()
        }
        .padding(18)
        .card()
    }
}
