import SwiftUI

private let gold = Color(red: 0.85, green: 0.72, blue: 0.49)
private let soft = Color.ink.opacity(0.5)

/// Compact controller shown from the menu-bar fan icon.
struct MenuBarPanel: View {
    @ObservedObject var store: FanStore
    @Environment(\.openWindow) private var openWindow

    private var fan: NearbyFan? { store.selected }
    private var state: FanState? { fan?.state }
    private var ready: Bool { fan?.online == true && fan?.supported == true && store.pending == nil }

    private var headline: String {
        guard let state else { return fan == nil ? "Searching…" : "Unknown" }
        guard state.power else { return "Off" }
        return state.speed == 6 ? "Boost" : "Speed \(state.speed)"
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 6) {
                ConnectionStatusButton(store: store, fontSize: 11)
                Spacer()
                Menu {
                    Button("Open Atom Control") { openWindow(id: "controller"); NSApp.activate(ignoringOtherApps: true) }
                    Button("Settings…") { openSettingsWindow() }
                    Button("About Atom Control") { showAboutPanel() }
                    Divider()
                    Button("Quit Atom Control") { NSApp.terminate(nil) }
                } label: {
                    Image(systemName: "ellipsis.circle").font(.system(size: 14))
                }
                .menuStyle(.borderlessButton).menuIndicator(.hidden).fixedSize()
                .foregroundStyle(soft).accessibilityLabel("More")
            }

            FanArtwork(running: fan?.online == true && state?.power == true, speed: state?.speed ?? 1, light: state?.light ?? false,
                       size: 150)
                .frame(maxWidth: .infinity)
            FanDeck(store: store, height: 272, sliderWidth: 108, headlineSize: 26, infoHeight: 62) { openSettingsWindow() }
            CreditLine(size: 9).frame(maxWidth: .infinity).padding(.top, 2)
        }
        .padding(16)
        .frame(width: 330)
        .background(Color.canvas)
        .followAppearance()
        .animation(.easeInOut(duration: 0.2), value: state)
        .onAppear { store.start() }
    }

    private func toggle(_ symbol: String, _ label: String, _ active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 5) {
                Image(systemName: symbol).font(.system(size: 11, weight: .medium))
                Text(label).font(.system(size: 11, weight: .medium))
            }
            .frame(maxWidth: .infinity).frame(height: 30)
            .foregroundStyle(active ? Color.black.opacity(0.85) : Color.ink)
            .background(RoundedRectangle(cornerRadius: 8).fill(active ? gold : Color.ink.opacity(0.07)))
            .contentShape(RoundedRectangle(cornerRadius: 8))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label).accessibilityValue(active ? "On" : "Off")
    }
}
