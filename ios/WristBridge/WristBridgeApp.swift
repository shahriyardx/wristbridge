import SwiftUI

@main
struct WristBridgeApp: App {
    // Created at launch, including when iOS relaunches the app in the background for a Bluetooth event.
    @State private var settings: AppSettings
    @State private var link: WatchLink
    @State private var watchSettings: WatchSettings
    @State private var health: HealthSync
    @State private var files: FileTransfers
    @State private var extras: Extras
    @Environment(\.scenePhase) private var scenePhase

    init() {
        let settings = AppSettings()
        let link = WatchLink()
        _settings = State(initialValue: settings)
        _link = State(initialValue: link)
        _watchSettings = State(initialValue: WatchSettings(link: link, app: settings))
        _health = State(initialValue: HealthSync(link: link, settings: settings))
        _files = State(initialValue: FileTransfers(link: link, settings: settings))
        _extras = State(initialValue: Extras(link: link))
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(settings)
                .environment(link)
                .environment(watchSettings)
                .environment(health)
                .environment(files)
                .environment(extras)
                .onChange(of: scenePhase) { if scenePhase == .active { link.revalidate() } }
        }
    }
}
