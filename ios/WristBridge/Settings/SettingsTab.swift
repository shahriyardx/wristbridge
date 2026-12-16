import SwiftUI

struct SettingsTab: View {
    @Environment(AppSettings.self) private var app
    @Environment(WatchSettings.self) private var watch
    @Environment(WatchLink.self) private var link
    @Environment(HealthSync.self) private var health
    @State private var showLog = false
    @State private var confirmResync = false

    private let metricNames = ["steps": "Steps", "heart_rate": "Heart rate", "distance": "Distance", "floors": "Floors"]

    var body: some View {
        @Bindable var app = app
        NavigationStack {
            Form {
                AppHeader(caption: "WristBridge \(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")", title: "Settings")
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets(top: 0, leading: 4, bottom: 0, trailing: 4))
                Section {
                    ForEach(AppSettings.allMetrics, id: \.self) { metric in
                        Toggle(metricNames[metric] ?? metric, isOn: Binding(
                            get: { app.enabledMetrics.contains(metric) },
                            set: { on in if on { app.enabledMetrics.insert(metric) } else { app.enabledMetrics.remove(metric) } }
                        ))
                    }
                    Picker("Sync every", selection: Binding(
                        get: { watch.current?.healthIntervalMin ?? 15 },
                        set: { minutes in Task { await watch.setInterval(minutes) } }
                    )) {
                        Text("15 minutes").tag(15)
                        Text("30 minutes").tag(30)
                        Text("1 hour").tag(60)
                    }
                    .disabled(watch.current == nil)
                    Button("Re-sync everything from the watch") { confirmResync = true }
                } header: {
                    Label("Apple Health", systemImage: "heart.fill")
                } footer: {
                    Text("Turned-off metrics are not written to Apple Health. Re-syncing never creates duplicates.")
                }

                Section {
                    if let current = watch.current {
                        Toggle("Vibrate for iPhone alerts", isOn: Binding(
                            get: { current.vibrate },
                            set: { on in Task { await watch.setVibrate(on) } }
                        ))
                        if current.apps.isEmpty {
                            Text("Apps appear here after they send a notification.").foregroundStyle(.secondary)
                        }
                        ForEach(current.apps.sorted { $0.value.localizedCaseInsensitiveCompare($1.value) == .orderedAscending }, id: \.key) { id, name in
                            Toggle(name, isOn: Binding(
                                get: { !(watch.current?.muted.contains(id) ?? false) },
                                set: { on in Task { await watch.setMuted(id, muted: !on) } }
                            ))
                        }
                    } else {
                        Label(link.state == .ready ? "Loading…" : "Connect your watch to change these.", systemImage: "applewatch.side.right")
                            .foregroundStyle(.secondary)
                    }
                    if let error = watch.error {
                        Label(error, systemImage: "exclamationmark.triangle").font(.footnote).foregroundStyle(.orange)
                    }
                } header: {
                    Label("Notifications on the watch", systemImage: "bell.badge.fill")
                }

                Section {
                    Toggle("Save photos and videos to Photos", isOn: $app.saveMediaToPhotos)
                    Toggle("Warn before sending videos", isOn: $app.warnBeforeVideo)
                } header: {
                    Label("Files", systemImage: "folder.fill")
                } footer: {
                    Text("When off, everything saved from the watch goes to Files › WristBridge.")
                }

                Section {
                    Picker("Accent", selection: Binding(
                        get: { app.accent },
                        set: { accent in
                            app.accent = accent
                            Task { await watch.setAccent(accent) }
                        }
                    )) {
                        ForEach(AppSettings.accents, id: \.self) { accent in
                            Text(accent.capitalized).tag(accent)
                        }
                    }
                    .pickerStyle(.segmented)
                } header: {
                    Label("Look", systemImage: "paintpalette.fill")
                } footer: {
                    Text("Applies to this app and the watch.")
                }

                Section {
                    LabeledContent("Version", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "?")
                    LabeledContent("Expires", value: ProvisioningExpiry.current()?.formatted(date: .abbreviated, time: .shortened) ?? "Unknown")
                    LabeledContent("Watch", value: link.state.rawValue)
                    Button("Link log") { showLog = true }
                } header: {
                    Label("About", systemImage: "info.circle.fill")
                } footer: {
                    Text("WristBridge is open source (GPL-3.0). Free signing: reinstall from your Mac every 7 days.")
                }
            }
            .appHeaderNavigation(title: "Settings")
            .task(id: link.state) { if link.state == .ready { await watch.load() } }
            .confirmationDialog("Re-sync all health data?", isPresented: $confirmResync) {
                Button("Re-sync") { Task { await health.resync() } }
            } message: {
                Text("Everything the watch still has is sent again. Apple Health keeps one copy of each reading.")
            }
            .sheet(isPresented: $showLog) {
                NavigationStack {
                    List(LinkLog.shared.lines.reversed(), id: \.self) { Text($0).font(.caption.monospaced()) }
                        .navigationTitle("Link log")
                }
            }
        }
    }
}
