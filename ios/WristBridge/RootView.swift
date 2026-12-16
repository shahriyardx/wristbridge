import SwiftUI

struct RootView: View {
    var body: some View {
        TabView {
            Tab("Watch", systemImage: "applewatch.side.right") { Placeholder(title: "Watch") }
            Tab("Health", systemImage: "heart.fill") { Placeholder(title: "Health") }
            Tab("Camera", systemImage: "camera.fill") { Placeholder(title: "Camera") }
            Tab("Files", systemImage: "folder.fill") { Placeholder(title: "Files") }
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
