import SwiftUI

struct RootView: View {
    @Environment(AppSettings.self) private var settings
    // Debug builds can open a tab directly (`-tab health`) for screenshots.
    @State private var tab = UserDefaults.standard.string(forKey: "tab") ?? "watch"

    var body: some View {
        TabView(selection: $tab) {
            Tab("Watch", systemImage: "applewatch.side.right", value: "watch") { WatchTab() }
            Tab("Health", systemImage: "heart.fill", value: "health") { HealthTab() }
            Tab("Files", systemImage: "folder.fill", value: "files") { FilesTab() }
            Tab("Settings", systemImage: "gearshape.fill", value: "settings") { SettingsTab() }
        }
        .tabBarMinimizeBehavior(.onScrollDown)
        .tint(settings.accentColor)
    }
}

private struct Placeholder: View {
    let title: String
    var body: some View {
        NavigationStack {
            ContentUnavailableView(title, systemImage: "hammer", description: Text("Coming soon"))
                .navigationTitle(title)
        }
    }
}
