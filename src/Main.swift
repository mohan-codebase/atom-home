import SwiftUI

@main struct AtomControlApp: App {
    @StateObject private var store = FanStore()
    @Environment(\.openWindow) private var openWindow
    var body: some Scene {
        Window("Atom Control", id: "controller") {
            MobileView(store: store)
                .frame(width: 400, height: 820)
                .onAppear { store.start() }
        }
        .windowStyle(.hiddenTitleBar)
        .windowResizability(.contentSize)
        .defaultPosition(.center)
        .commands {
            CommandGroup(replacing: .appInfo) {
                Button("About \(AppInfo.name)") { showAboutPanel() }
            }
            CommandGroup(replacing: .appSettings) {
                Button("Settings…") { openWindow(id: "controller"); openSettingsWindow() }.keyboardShortcut(",")
            }
            CommandGroup(replacing: .help) {
                Link("Contact Support…", destination: AppInfo.supportURL)
            }
        }
        MenuBarExtra("Atom Control", systemImage: "fanblades.fill") {
            MenuBarPanel(store: store)
        }
        .menuBarExtraStyle(.window)
    }
}
