import SwiftUI

struct RootView: View {
    @Environment(AppSettings.self) private var settings

    var body: some View {
        TabView {
            Tab("Watch", systemImage: "applewatch.side.right") { WatchTab() }
            Tab("Health", systemImage: "heart.fill") { HealthTab() }
            Tab("Files", systemImage: "folder.fill") { FilesTab() }
            Tab("Settings", systemImage: "gearshape.fill") { SettingsTab() }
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
