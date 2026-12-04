import SwiftUI

/// Compact controller shown from the menu-bar fan icon: the main window's speed dial, small, with Power in its foot.
struct MenuBarPanel: View {
    @ObservedObject var store: FanStore
    @Environment(\.openWindow) private var openWindow

    private var fan: NearbyFan? { store.selected }
    private var live: Bool { store.isLive(fan) }
    private var known: FanState? { live || fan?.online == true ? fan?.state : nil }
    private var ready: Bool { fan?.online == true && fan?.supported == true }
    private var running: Bool { fan?.online == true && known?.power == true }
    private var level: Int { guard let known, known.power else { return 0 }; return known.speed }
    private var pendingSpeed: Int { if case .speed(let value) = store.pending { return value }; return 0 }
    private var powerShown: Bool { if case .power(let on) = store.pending { return on }; return known?.power == true }
    private var lightOn: Bool { if case .light(let on) = store.pending { return on }; return live && known?.light == true }
    private var boostMode: Bool { running && known?.speed == 6 }
    private var glyph: String {
        guard fan != nil else { return "" }
        guard let known else { return "—" }
        guard known.power else { return "Off" }
        return known.speed == 6 ? "Boost" : "\(known.speed)"
    }

    private var status: String {
        guard let fan else { return "Looking for your fan" }
        if !fan.online { return "Offline" }
        if !fan.supported { return "Not supported" }
        return live ? store.connectionSummary : "Connected · last known"
    }
    private func dot(_ p: Palette) -> Color {
        guard let fan else { return p.gold }
        return fan.online && fan.supported ? p.green : p.red
    }

    var body: some View {
        Themed { p in
            VStack(spacing: 4) {
                HStack(spacing: 6) {
                    Circle().fill(dot(p)).frame(width: 6, height: 6)
                    Text(status).font(.system(size: 11, weight: .medium)).foregroundStyle(p.muted).lineLimit(1)
                    Spacer(minLength: 8)
                    Button { store.send(.light(store.nextLight())) } label: {
                        Image(systemName: lightOn ? "lightbulb.fill" : "lightbulb")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(lightOn ? p.onGold : p.fg)
                            .frame(width: 28, height: 28)
                            .background(Circle().fill(lightOn ? AnyShapeStyle(p.gold) : AnyShapeStyle(p.well)))
                            .overlay(Circle().strokeBorder(p.hairline, lineWidth: 1))
                            .contentShape(Circle())
                    }
                    .buttonStyle(.plain)
                    .disabled(!ready).opacity(ready ? 1 : 0.45)
                    .help("Light")
                    .accessibilityLabel("Light").accessibilityValue(lightOn ? "On" : "Off")
                }

                SpeedDial(p: p, level: level, pending: pendingSpeed, glyph: glyph, running: running, enabled: ready,
                          boostMode: boostMode, showsSliderButton: false) { store.send(.speed($0)) }
                    .frame(width: 216, height: 216)
                    .opacity(fan == nil ? 0.4 : (ready || store.pending != nil ? 1 : 0.5))
                    .overlay(alignment: .bottom) {
                        // Sits in the gap at the foot of the arc, where the main window has its slider arrow.
                        PowerButton(p: p, on: powerShown, boost: boostMode, enabled: ready,
                                    state: known.map { $0.power ? "On" : "Off" } ?? "Unknown") { store.send(.power(store.nextPower())) }
                            .scaleEffect(0.55).frame(width: 42, height: 42)
                            .padding(.bottom, 6)
                    }

                HStack(spacing: 14) {
                    link(p, "Open") { openWindow(id: "controller"); NSApp.activate(ignoringOtherApps: true) }
                    link(p, "Settings") { openWindow(id: "controller"); openSettingsWindow() }
                    Spacer()
                    link(p, "Quit") { NSApp.terminate(nil) }
                }
                .padding(.top, 2)
            }
            .padding(.horizontal, 14).padding(.top, 10).padding(.bottom, 12)
            .frame(width: 244)
            .background(p.ground)
            .animation(.easeInOut(duration: 0.2), value: known)
        }
        .onAppear { store.start() }
    }

    private func link(_ p: Palette, _ label: String, action: @escaping () -> Void) -> some View {
        Button(label, action: action)
            .buttonStyle(.plain).font(.system(size: 11, weight: .medium)).foregroundStyle(p.muted)
    }
}
