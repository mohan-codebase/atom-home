import SwiftUI

@main struct AtomControlApp: App {
    @StateObject private var store = FanStore()
    var body: some Scene {
        Window("Atom Control", id: "controller") {
            FanView(store: store)
        }
        .windowStyle(.hiddenTitleBar)
        .windowResizability(.contentSize)
        .defaultPosition(.center)
        .commands {
            CommandGroup(replacing: .appInfo) {
                Button("About \(AppInfo.name)") { showAboutPanel() }
            }
            CommandGroup(replacing: .help) {
                Link("Contact Support…", destination: AppInfo.supportURL)
            }
        }
        Settings {
            SettingsView(store: store)
        }
        MenuBarExtra("Atom Control", systemImage: "fanblades.fill") {
            MenuBarPanel(store: store)
        }
        .menuBarExtraStyle(.window)
    }
}
