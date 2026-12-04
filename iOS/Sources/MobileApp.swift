import SwiftUI

@main struct MobileApp: App {
    @StateObject private var store = FanStore()
    @Environment(\.scenePhase) private var scenePhase
    var body: some Scene {
        WindowGroup { MobileView(store: store) }
            .onChange(of: scenePhase) { phase in
                if phase == .active { store.start() }
                else if phase == .background { store.stop() }
            }
    }
}
