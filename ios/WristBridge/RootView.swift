import SwiftUI

struct RootView: View {
    var body: some View {
        TabView {
            Tab("Watch", systemImage: "applewatch.side.right") { WatchTab() }
            Tab("Health", systemImage: "heart.fill") { HealthTab() }
            Tab("Files", systemImage: "folder.fill") { FilesTab() }
        }
        .tabBarMinimizeBehavior(.onScrollDown)
        .tint(.lavender)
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
