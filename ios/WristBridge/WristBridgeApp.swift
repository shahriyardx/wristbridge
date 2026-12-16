import SwiftUI

@main
struct WristBridgeApp: App {
    // Created at launch, including when iOS relaunches the app in the background for a Bluetooth event.
    @State private var link: WatchLink
    @State private var health: HealthSync

    init() {
        let link = WatchLink()
        _link = State(initialValue: link)
        _health = State(initialValue: HealthSync(link: link))
    }

    var body: some Scene {
        WindowGroup {
            RootView().environment(link).environment(health)
        }
    }
}
