import SwiftUI

/// Compact controller shown from the menu-bar fan icon, in the same style as the main window.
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

    private var headline: String {
        guard fan != nil else { return "Searching" }
        guard let known else { return "Unknown" }
        guard known.power else { return "Off" }
        return known.speed == 6 ? "Boost" : "Speed \(known.speed)"
    }
    private var status: String {
        guard let fan else { return "Looking for your fan" }
        if !fan.online { return "Offline" }
        if !fan.supported { return "Not supported" }
        return live ? "Connected" : "Connected · last known"
    }

    var body: some View {
        Themed { p in
            let accent = boostMode ? p.boost : p.gold
            VStack(spacing: 18) {
                HStack(spacing: 14) {
                    FanMark(p: p, running: running, speed: known?.speed ?? 1, light: known?.light == true, size: 52, boost: boostMode)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(headline).font(.system(size: 26, weight: .light)).foregroundStyle(p.fg).opacity(live || fan == nil ? 1 : 0.55)
                        HStack(spacing: 6) {
                            Circle().fill(ready ? p.green : p.muted).frame(width: 6, height: 6)
                            Text(status).font(.system(size: 12)).foregroundStyle(p.muted)
                        }
                    }
                    Spacer(minLength: 0)
                    PowerButton(p: p, on: powerShown, boost: boostMode, enabled: ready,
                                state: known.map { $0.power ? "On" : "Off" } ?? "Unknown") { store.send(.power(store.nextPower())) }
                        .scaleEffect(0.74).frame(width: 56, height: 56)
                }

                HStack(spacing: 0) {
                    ForEach(1...6, id: \.self) { n in
                        let chosen = level == n
                        let waiting = pendingSpeed == n && !chosen
                        Button { store.send(.speed(n)) } label: {
                            Group {
                                if n == 6 { Image(systemName: "bolt.fill").font(.system(size: 13)) }
                                else { Text("\(n)").font(.system(size: 15, weight: chosen ? .medium : .regular)) }
                            }
                            .foregroundStyle(chosen ? (boostMode && !p.dark ? Color.white : p.onGold) : p.fg)
                            .frame(width: 38, height: 38)
                            .background(Circle().fill(chosen ? AnyShapeStyle(accent) : AnyShapeStyle(p.well)))
                            .overlay(Circle().strokeBorder(waiting ? accent : p.hairline, lineWidth: waiting ? 1.5 : 1))
                            .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(n == 6 ? "Boost" : "Speed \(n)")
                        .accessibilityAddTraits(chosen ? .isSelected : [])
                        if n < 6 { Spacer(minLength: 0) }
                    }
                }
                .disabled(!ready).opacity(ready ? 1 : 0.45)

                HStack(spacing: 8) {
                    chip(p, "lightbulb", "Light", on: lightOn, enabled: ready) { store.send(.light(store.nextLight())) }
                    chip(p, "macwindow", "Open") { openWindow(id: "controller"); NSApp.activate(ignoringOtherApps: true) }
                    chip(p, "gearshape", "Settings") { openWindow(id: "controller"); openSettingsWindow() }
                }

                HStack {
                    Button("About") { showAboutPanel() }
                    Spacer()
                    Button("Quit Atom Control") { NSApp.terminate(nil) }
                }
                .buttonStyle(.plain).font(.system(size: 11)).foregroundStyle(p.muted)
            }
            .padding(18)
            .frame(width: 320)
            .background(p.ground)
            .animation(.easeInOut(duration: 0.2), value: known)
        }
        .onAppear { store.start() }
    }

    private func chip(_ p: Palette, _ symbol: String, _ label: String, on: Bool = false, enabled: Bool = true,
                      action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: symbol).font(.system(size: 12))
                Text(label).font(.system(size: 12))
            }
            .foregroundStyle(on ? p.onGold : p.fg)
            .frame(maxWidth: .infinity).frame(height: 34)
            .background(Capsule().fill(on ? AnyShapeStyle(p.gold) : AnyShapeStyle(p.well)))
            .overlay(Capsule().strokeBorder(p.hairline, lineWidth: 1))
            .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .disabled(!enabled).opacity(enabled ? 1 : 0.45)
        .accessibilityLabel(label).accessibilityValue(on ? "On" : "")
    }
}
