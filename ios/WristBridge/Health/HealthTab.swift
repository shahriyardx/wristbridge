import Charts
import SwiftUI

struct HealthTab: View {
    @Environment(HealthSync.self) private var sync
    @Environment(WatchLink.self) private var link
    @State private var stats = HealthStats()
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        NavigationStack {
            TabPage(title: "Health") {
                if !sync.authorized { permissionCard }
                today
                heartCard
                weekCard
                syncCard
            }
            .refreshable { await sync.syncNow(); await stats.refresh() }
            .task { await stats.refresh() }
            .onChange(of: sync.lastSync) { Task { await stats.refresh() } }
            .onChange(of: scenePhase) { if scenePhase == .active { Task { await stats.refresh() } } }
        }
    }

    private var permissionCard: some View {
        card {
            Label("Allow Apple Health", systemImage: "heart.text.square.fill").font(.headline).foregroundStyle(Color.heart)
            Text("WristBridge saves steps, heart rate, distance and floors from your watch.")
                .font(.subheadline).foregroundStyle(.secondary)
            Button("Allow") { Task { await sync.requestAccess(); await stats.refresh() } }
                .buttonStyle(.borderedProminent)
        }
    }

    private var today: some View {
        card {
            HStack(spacing: 20) {
                ZStack {
                    Circle().stroke(Color.steps.opacity(0.18), lineWidth: 14)
                    Circle()
                        .trim(from: 0, to: StepGoal.progress(steps: stats.steps))
                        .stroke(Color.steps, style: StrokeStyle(lineWidth: 14, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                        .animation(.spring, value: stats.steps)
                    VStack(spacing: 0) {
                        Text(Int(stats.steps).formatted()).font(.system(.title, design: .rounded).weight(.bold)).contentTransition(.numericText())
                        Text("steps").font(.caption).foregroundStyle(.secondary)
                    }
                }
                .frame(width: 120, height: 120)
                VStack(alignment: .leading, spacing: 14) {
                    metric("Distance", stats.distanceKm.formatted(.number.precision(.fractionLength(2))) + " km", "figure.walk", .distance)
                    metric("Floors", Int(stats.floors).formatted(), "stairs", .floors)
                    metric("Goal", "\(Int(StepGoal.daily).formatted())", "flag.checkered", .steps)
                }
            }
        }
    }

    private var heartCard: some View {
        card {
            HStack {
                Label("Heart rate today", systemImage: "heart.fill").font(.subheadline.weight(.semibold)).foregroundStyle(Color.heart)
                Spacer()
                if let s = stats.heartSummary {
                    Text("\(Int(s.min))–\(Int(s.max)) bpm").font(.subheadline).foregroundStyle(.secondary)
                }
            }
            if stats.heart.isEmpty {
                Text("No heart-rate readings yet today.").font(.subheadline).foregroundStyle(.secondary)
            } else {
                Chart(stats.heart) {
                    LineMark(x: .value("Time", $0.date), y: .value("BPM", $0.bpm))
                        .interpolationMethod(.catmullRom)
                        .foregroundStyle(Color.heart)
                }
                .chartYScale(domain: .automatic(includesZero: false))
                .frame(height: 140)
                if let s = stats.heartSummary {
                    HStack {
                        stat("Min", s.min); Spacer(); stat("Avg", s.avg); Spacer(); stat("Max", s.max)
                    }
                }
            }
        }
    }

    private var weekCard: some View {
        card {
            Label("Last 7 days", systemImage: "chart.bar.fill").font(.subheadline.weight(.semibold)).foregroundStyle(Color.steps)
            Chart(stats.week) {
                BarMark(x: .value("Day", $0.day, unit: .day), y: .value("Steps", $0.steps))
                    .foregroundStyle(Calendar.current.isDateInToday($0.day) ? Color.steps : Color.steps.opacity(0.35))
                    .cornerRadius(6)
            }
            .chartXAxis { AxisMarks(values: .stride(by: .day)) { AxisValueLabel(format: .dateTime.weekday(.narrow)) } }
            .frame(height: 140)
        }
    }

    private var syncCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 14) {
                SettingsIcon(symbol: "arrow.triangle.2.circlepath", color: .green)
                VStack(alignment: .leading, spacing: 2) {
                    Text(sync.lastSync.map { "Synced " + $0.formatted(.relative(presentation: .named)) } ?? "Not synced yet")
                        .font(.body.weight(.semibold))
                    Text("\(sync.syncedCount.formatted()) readings saved")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
                Spacer()
                if sync.isSyncing {
                    ProgressView()
                } else {
                    Button("Sync Now") { Task { await sync.syncNow(); await stats.refresh() } }
                        .buttonStyle(.bordered)
                        .buttonBorderShape(.capsule)
                        .controlSize(.small)
                        .disabled(!sync.authorized || link.state != .ready)
                }
            }
            .padding(16)
            .card()
            if let error = sync.lastError {
                Label(error, systemImage: "exclamationmark.triangle.fill")
                    .font(.footnote).foregroundStyle(.red).padding(.horizontal, 16)
            } else {
                Text("Syncs in the background while your watch is nearby. Data starts from when WristBridge was installed on the watch.")
                    .font(.footnote).foregroundStyle(.secondary).padding(.horizontal, 16)
            }
        }
    }

    private func metric(_ title: String, _ value: String, _ icon: String, _ color: Color) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon).foregroundStyle(color).frame(width: 22)
            VStack(alignment: .leading, spacing: 0) {
                Text(value).font(.system(.headline, design: .rounded))
                Text(title).font(.caption).foregroundStyle(.secondary)
            }
        }
    }

    private func stat(_ title: String, _ value: Double) -> some View {
        VStack {
            Text("\(Int(value))").font(.system(.title3, design: .rounded).weight(.bold))
            Text(title).font(.caption).foregroundStyle(.secondary)
        }
    }

    private func card(@ViewBuilder _ content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 12, content: content)
            .padding(18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .card()
    }
}
