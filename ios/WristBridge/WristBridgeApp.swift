import SwiftUI

@main
struct WristBridgeApp: App {
    // Created at launch, including when iOS relaunches the app in the background for a Bluetooth event.
    @State private var link = WatchLink()

    var body: some Scene {
        WindowGroup {
            RootView().environment(link)
        }
    }
}
