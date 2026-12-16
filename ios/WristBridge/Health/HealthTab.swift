import SwiftUI

struct HealthTab: View {
    @Environment(HealthSync.self) private var sync
    @Environment(WatchLink.self) private var link

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if !sync.authorized {
                        card {
                            Label("Allow Apple Health", systemImage: "heart.text.square.fill").font(.headline)
                            Text("WristBridge saves steps, heart rate, distance and floors from your watch.")
                                .font(.subheadline).foregroundStyle(.secondary)
                            Button("Allow") { Task { await sync.requestAccess() } }
                                .buttonStyle(.glassProminent).tint(.peach)
                        }
                    }
                    card {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Last sync").font(.subheadline).foregroundStyle(.secondary)
                                Text(sync.lastSync.map { $0.formatted(.relative(presentation: .named)) } ?? "Never").font(.title2.bold())
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 4) {
                                Text("Readings saved").font(.subheadline).foregroundStyle(.secondary)
                                Text(sync.syncedCount.formatted()).font(.title2.bold()).foregroundStyle(Color.mint)
                            }
                        }
                        if let error = sync.lastError {
                            Label(error, systemImage: "exclamationmark.triangle").font(.footnote).foregroundStyle(.orange)
                        }
                        Button {
                            Task { await sync.syncNow() }
                        } label: {
                            Label(sync.isSyncing ? "Syncing…" : "Sync now", systemImage: "arrow.triangle.2.circlepath")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.glass)
                        .disabled(sync.isSyncing || !sync.authorized || link.state != .ready)
                    }
                    Text("Sync starts from when WristBridge was installed on the watch. It runs in the background while the watch is nearby.")
                        .font(.footnote).foregroundStyle(.secondary).padding(.horizontal)
                }
                .padding()
            }
            .navigationTitle("Health")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func card(@ViewBuilder _ content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 12, content: content)
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassEffect(.regular, in: .rect(cornerRadius: 28))
    }
}
