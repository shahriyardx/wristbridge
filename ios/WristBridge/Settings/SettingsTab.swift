import SwiftUI
import UIKit

/// Settings laid out like the iOS Settings app: grouped list, coloured icon squares, detail pages.
struct SettingsTab: View {
    @Environment(AppSettings.self) private var app
    @Environment(WatchSettings.self) private var watch
    @Environment(WatchLink.self) private var link

    var body: some View {
        @Bindable var app = app
        NavigationStack {
            List {
                AppHeader(title: "Settings")
                    // List rows clip their content; leave room so the round watch button isn't cut off.
                    .padding(.trailing, 4)
                    .padding(.vertical, 4)
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets(top: 0, leading: 0, bottom: 0, trailing: 0))

                Section {
                    HStack(spacing: 14) {
                        SettingsIcon(symbol: "applewatch.side.right", color: .green)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(link.watchName ?? "Galaxy Watch").font(.body.weight(.semibold))
                            Text(link.state.rawValue).font(.subheadline).foregroundStyle(.secondary)
                        }
                        Spacer()
                        if let battery = link.watchBattery {
                            Label("\(battery)%", systemImage: "battery.75percent").font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }

                Section {
                    NavigationLink { HealthSettingsPage() } label: {
                        SettingsRow(title: "Apple Health", symbol: "heart.fill", color: .red,
                                    value: "\(app.enabledMetrics.count) of \(AppSettings.allMetrics.count)")
                    }
                    NavigationLink { NotificationSettingsPage() } label: {
                        SettingsRow(title: "Watch Notifications", symbol: "bell.badge.fill", color: .orange,
                                    value: watch.current.map { "\($0.apps.count - $0.muted.count) apps" } ?? "")
                    }
                }

                Section {
                    Toggle(isOn: $app.saveMediaToPhotos) {
                        SettingsRow(title: "Save to Photos", symbol: "photo.fill", color: .blue)
                    }
                    Toggle(isOn: $app.warnBeforeVideo) {
                        SettingsRow(title: "Warn Before Videos", symbol: "film.fill", color: .indigo)
                    }
                } header: {
                    Text("Files")
                } footer: {
                    Text("When Save to Photos is off, files from the watch go to Files › WristBridge.")
                }

                Section {
                    Picker(selection: Binding(
                        get: { app.accent },
                        set: { accent in
                            app.accent = accent
                            Task { await watch.setAccent(accent) }
                        }
                    )) {
                        ForEach(AppSettings.accents, id: \.self) { accent in
                            Label {
                                Text(accent.capitalized)
                            } icon: {
                                // Menus tint SF Symbols; a rendered image keeps the real colour.
                                Image(uiImage: ColorDot.image(UIColor(AppSettings.color(for: accent))))
                            }
                            .tag(accent)
                        }
                    } label: {
                        SettingsRow(title: "Accent Colour", symbol: "paintpalette.fill", color: .pink)
                    }
                    .pickerStyle(.menu)
                } header: {
                    Text("Look")
                } footer: {
                    Text("Applies to this app and the watch.")
                }

                Section {
                    SettingsRow(title: "Version", symbol: "info.circle.fill", color: .gray, value: version)
                    SettingsRow(title: "Expires", symbol: "clock.fill", color: .gray,
                                value: ProvisioningExpiry.current()?.formatted(date: .abbreviated, time: .shortened) ?? "Unknown")
                    NavigationLink { LinkLogPage() } label: {
                        SettingsRow(title: "Link Log", symbol: "waveform.path.ecg", color: .gray)
                    }
                } header: {
                    Text("About")
                } footer: {
                    Text("WristBridge is open source (GPL-3.0). With free signing, reinstall from your Mac every 7 days.")
                }
            }
            .listStyle(.insetGrouped)
            .contentMargins(.horizontal, 16, for: .scrollContent)
            .contentMargins(.top, 0, for: .scrollContent)
            .appHeaderNavigation(title: "Settings")
            .task(id: link.state) { if link.state == .ready { await watch.load() } }
        }
    }

    private var version: String { Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "" }
}

/// A filled circle as an original-colour image, so menus don't recolour it.
enum ColorDot {
    static func image(_ color: UIColor, size: CGFloat = 18) -> UIImage {
        UIGraphicsImageRenderer(size: CGSize(width: size, height: size)).image { _ in
            color.setFill()
            UIBezierPath(ovalIn: CGRect(x: 0, y: 0, width: size, height: size)).fill()
        }.withRenderingMode(.alwaysOriginal)
    }
}

/// The white symbol on a coloured rounded square, as in the iOS Settings app.
struct SettingsIcon: View {
    let symbol: String
    let color: Color

    var body: some View {
        Image(systemName: symbol)
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(.white)
            .frame(width: 29, height: 29)
            .background(color, in: .rect(cornerRadius: 7, style: .continuous))
    }
}

struct SettingsRow: View {
    let title: String
    let symbol: String
    let color: Color
    var value: String? = nil

    var body: some View {
        HStack(spacing: 14) {
            SettingsIcon(symbol: symbol, color: color)
            Text(title)
            if let value {
                Spacer()
                Text(value).foregroundStyle(.secondary)
            }
        }
    }
}

private struct HealthSettingsPage: View {
    @Environment(AppSettings.self) private var app
    @Environment(WatchSettings.self) private var watch
    @Environment(HealthSync.self) private var health
    @State private var confirmResync = false

    private let metrics: [(id: String, name: String, symbol: String, color: Color)] = [
        ("steps", "Steps", "figure.walk", .steps),
        ("heart_rate", "Heart Rate", "heart.fill", .heart),
        ("distance", "Distance", "map.fill", .distance),
        ("floors", "Floors", "stairs", .floors),
    ]

    var body: some View {
        @Bindable var app = app
        List {
            Section {
                ForEach(metrics, id: \.id) { m in
                    Toggle(isOn: Binding(
                        get: { app.enabledMetrics.contains(m.id) },
                        set: { on in if on { app.enabledMetrics.insert(m.id) } else { app.enabledMetrics.remove(m.id) } }
                    )) {
                        SettingsRow(title: m.name, symbol: m.symbol, color: m.color)
                    }
                }
            } header: {
                Text("Sync to Apple Health")
            } footer: {
                Text("Turned-off data isn't written to Apple Health.")
            }

            Section {
                Picker("Sync Every", selection: Binding(
                    get: { watch.current?.healthIntervalMin ?? 15 },
                    set: { minutes in Task { await watch.setInterval(minutes) } }
                )) {
                    Text("15 Minutes").tag(15)
                    Text("30 Minutes").tag(30)
                    Text("1 Hour").tag(60)
                }
                .disabled(watch.current == nil)
            } footer: {
                Text("How often the watch offers new readings while your iPhone is nearby.")
            }

            Section {
                Button("Re-sync Everything") { confirmResync = true }
            } footer: {
                Text("Sends everything the watch still has again. Apple Health keeps one copy of each reading.")
            }
        }
        .navigationTitle("Apple Health")
        .navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("Re-sync all health data?", isPresented: $confirmResync) {
            Button("Re-sync") { Task { await health.resync() } }
        }
    }
}

private struct NotificationSettingsPage: View {
    @Environment(WatchSettings.self) private var watch
    @Environment(WatchLink.self) private var link

    var body: some View {
        List {
            if let current = watch.current {
                Section {
                    Toggle(isOn: Binding(get: { current.vibrate }, set: { on in Task { await watch.setVibrate(on) } })) {
                        SettingsRow(title: "Vibrate", symbol: "iphone.radiowaves.left.and.right", color: .orange)
                    }
                }
                Section {
                    if current.apps.isEmpty {
                        Text("Apps appear here after they send a notification.").foregroundStyle(.secondary)
                    }
                    ForEach(current.apps.sorted { $0.value.localizedCaseInsensitiveCompare($1.value) == .orderedAscending }, id: \.key) { id, name in
                        Toggle(name, isOn: Binding(
                            get: { !(watch.current?.muted.contains(id) ?? false) },
                            set: { on in Task { await watch.setMuted(id, muted: !on) } }
                        ))
                    }
                } header: {
                    Text("Show on Watch")
                } footer: {
                    if let error = watch.error { Text(error).foregroundStyle(.orange) }
                }
            } else {
                Text(link.state == .ready ? "Loading…" : "Connect your watch to change these.").foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Watch Notifications")
        .navigationBarTitleDisplayMode(.inline)
        .task { await watch.load() }
    }
}

private struct LinkLogPage: View {
    var body: some View {
        List(LinkLog.shared.lines.reversed(), id: \.self) { Text($0).font(.caption.monospaced()) }
            .navigationTitle("Link Log")
            .navigationBarTitleDisplayMode(.inline)
    }
}
