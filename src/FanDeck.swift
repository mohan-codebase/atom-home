import SwiftUI

private let accent = Color(red: 0.85, green: 0.72, blue: 0.49)

/// Everything under the fan, shared by iPhone and Mac: the speed headline with what the fan is doing and its
/// last change, then a tall speed slider with Connect/Connected, Sync, Light and Power pills beside it.
struct FanDeck: View {
    @ObservedObject var store: FanStore
    /// Height of the speed slider; the pills sit centred beside it.
    var height: CGFloat
    var sliderWidth: CGFloat = 150
    var headlineSize: CGFloat = 34
    var infoHeight: CGFloat = 84
    /// Opens the connect screen when no fan has been found at all.
    var onConnect: () -> Void
    @State private var dragLevel: Int?
    @AppStorage("lightBrightness") private var brightness = 100.0

    private var fan: NearbyFan? { store.selected }
    private var state: FanState? { fan?.state }
    private var ready: Bool { fan?.online == true && fan?.supported == true && store.pending == nil }
    private var message: String? {
        store.pending != nil ? nil : [store.discoveryError ?? store.notice].compactMap { $0 }.first { $0 != store.stateDetail }
    }
    private enum Layout { static let sliderWidth: CGFloat = 150 }

    var body: some View {
        VStack(spacing: 0) {
            info.frame(height: infoHeight, alignment: .top)
            controlPanel(height: height).padding(.top, 8)
        }
    }

    /// Speed being shown: the level under your finger while dragging, the level just sent while the fan
    /// confirms, otherwise the fan's report (0 when it's off or unknown).
    private var shownLevel: Int {
        if let dragLevel { return dragLevel }
        if case .speed(let level) = store.pending { return level }
        guard let state, state.power else { return 0 }
        return state.speed
    }
    private var headline: String {
        guard state != nil || dragLevel != nil else { return "" }
        switch shownLevel {
        case 0: return "Off"
        case 6: return "Boost"
        default: return "Speed \(shownLevel)"
        }
    }
    /// What else the fan is doing, from its last report: "Sleep mode" or "Fan off". Empty when there's nothing to add.
    private var doing: String? {
        guard let state else { return nil }
        guard state.power else { return "Fan off" }
        return state.sleep ? "Sleep mode" : ""   // Light shows on its own pill
    }

    /// When the fan last changed (it only reports after a change), and which device saw it if not this one.
    private var lastChange: String? {
        guard let date = fan?.stateDate else { return nil }
        let age = FanStore.age(store.now.timeIntervalSince(date))
        let via = fan?.stateVia.map { " · from \($0)" } ?? ""
        return "Changed \(age)\(via)"
    }


    /// Under the fan, in a fixed-height area: the speed, then at most one short note, Connect or Sync.
    private var info: some View {
        VStack(spacing: 8) {
            if !headline.isEmpty {
                Text(headline)
                    .font(.system(size: headlineSize, weight: .heavy))   // iOS large-title style (SF Pro Bold)
                    .foregroundStyle(Color.ink)
                    .contentTransition(.numericText())
                    .animation(.default, value: headline)
                    .lineLimit(1).minimumScaleFactor(0.7)
                if let line = store.statusLine {   // e.g. "Setting speed 3… waiting for the fan"
                    Text(line).font(.footnote.weight(.medium)).foregroundStyle(.secondary).lineLimit(1)
                } else if let doing {
                    VStack(spacing: 2) {
                        if !doing.isEmpty { Text(doing).foregroundStyle(Color.ink.opacity(0.6)) }
                        if let lastChange { Text(lastChange).foregroundStyle(Color.ink.opacity(0.4)) }
                    }
                    .font(.subheadline.weight(.bold)).lineLimit(1).minimumScaleFactor(0.85)
                }
            } else if let line = store.statusLine {
                Text(line).font(.subheadline.weight(.medium)).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center).lineLimit(2)
            }
            if store.fans.count > 1 {
                Picker("Fan", selection: Binding(get: { fan?.id ?? "" }, set: { store.select($0) })) {
                    ForEach(store.fans) { Text("\($0.series) · \($0.id.suffix(4))").tag($0.id) }
                }
            }
            if let message {
                Text(message).font(.footnote.weight(.medium)).foregroundStyle(Color.goldText)
                    .multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.85)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .frame(maxWidth: .infinity)
        .animation(.easeInOut(duration: 0.2), value: store.statusLine)
    }

    /// Home-style controls: a tall speed slider and labelled Light, Sleep and Power toggles beside it,
    /// their top and bottom rows lined up with the slider's top and bottom edges.
    private func controlPanel(height: CGFloat) -> some View {
        HStack(alignment: .top, spacing: 16) {
            speedSlider(height: height)
                .disabled(!ready).opacity(ready ? 1 : 0.5)
            // Light and Power (Sleep lives in Settings), with Connect or Sync above them only when needed,
            // centred beside the slider at one even spacing.
            VStack(alignment: .leading, spacing: 12) {
                if linkMode != .none {
                    linkRow.transition(.opacity.combined(with: .move(edge: .top)))
                }
                syncRow
                toggleRow("lightbulb", label: "Light", active: state?.light == true,
                          onDetail: "On · \(chosenBrightness)%") { toggleLight() }
                    .disabled(!ready).opacity(ready ? 1 : 0.5)
                toggleRow("power", label: "Power", active: state?.power == true) { store.send(.power(store.nextPower())) }
                    .disabled(!ready).opacity(ready ? 1 : 0.5)
            }
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .animation(.spring(response: 0.45, dampingFraction: 0.85), value: linkMode)
        }
        .frame(maxWidth: .infinity)
    }

    /// Drag up or down (or tap) to set speed 1–5 or Boost. Fills with gold like the Home app's fan control;
    /// empty when the fan is off. The command is sent when you let go.
    private func speedSlider(height: CGFloat) -> some View {
        let shape = RoundedRectangle(cornerRadius: 30, style: .continuous)
        let level = shownLevel
        return ZStack(alignment: .bottom) {
            Color.clear   // track colour and shadow are drawn behind, below
            Rectangle().fill(accent)
                .frame(height: height * CGFloat(level) / 6)
                .animation(dragLevel == nil ? .spring(response: 0.4, dampingFraction: 0.85) : .interactiveSpring(), value: level)
            // One band per step, numbered 1 at the bottom to B (Boost) at the top, with faint lines between.
            // The current speed is bold; numbers on gold are dark, the rest faint white.
            VStack(spacing: 0) {
                ForEach(Array((1...6).reversed()), id: \.self) { step in
                    Text(step == 6 ? "B" : "\(step)")
                        .font(.system(size: 17, weight: step == level ? .heavy : .semibold, design: .rounded))
                        .foregroundStyle(step <= level ? Color.black.opacity(step == level ? 0.85 : 0.45)
                                                       : Color.ink.opacity(0.38))
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    if step > 1 {
                        Rectangle()
                            .fill(step - 1 < level ? Color.black.opacity(0.10) : Color.ink.opacity(0.07))
                            .frame(height: 1).padding(.horizontal, 18)
                    }
                }
            }
            .animation(.easeInOut(duration: 0.15), value: level)
        }
        .frame(width: sliderWidth, height: height)
        .clipShape(shape)
        .background(shape.fill(Color.surface).shadow(color: Color.cardShadow, radius: 10, y: 3))
        .contentShape(shape)
        .gesture(DragGesture(minimumDistance: 0)
            .onChanged { value in
                let next = sliderLevel(at: value.location.y, height: height)
                if next != dragLevel { dragLevel = next; Haptics.tap() }
            }
            .onEnded { value in
                let chosen = sliderLevel(at: value.location.y, height: height)
                if !(state?.power == true && state?.speed == chosen) { store.send(.speed(chosen)) }
                dragLevel = nil
            })
        .accessibilityElement()
        .accessibilityLabel("Speed")
        .accessibilityValue(headline.isEmpty ? "Unknown" : headline)
        .accessibilityAdjustableAction { direction in
            let current = max(shownLevel, 1)
            switch direction {
            case .increment: if current < 6 { store.send(.speed(current + 1)) }
            case .decrement: if current > 1 { store.send(.speed(current - 1)) }
            @unknown default: break
            }
        }
    }

    private func sliderLevel(at y: CGFloat, height: CGFloat) -> Int {
        let fraction = 1 - min(max(y / height, 0), 1)
        return min(6, max(1, Int((fraction * 6).rounded(.up))))
    }

    /// What the connection row shows: Connect while the fan can't be reached, Sync while another device shows
    /// a different state, otherwise Connected (it stays; tapping it syncs with the other devices).
    private enum LinkMode: Equatable { case connect, connected, sync, none }
    private var linkMode: LinkMode {
        if fan?.online != true || store.reconnecting { return .connect }
        return .connected
    }

    /// Always-available Sync: asks the other devices for their latest report. Outlined in gold while they disagree.
    private var syncRow: some View {
        let differ = store.needsSync
        return actionRow(icon: "arrow.triangle.2.circlepath", label: store.syncing ? "Syncing" : "Sync",
                         detail: store.syncing ? "Asking devices" : differ ? "Devices differ" : "Up to date",
                         style: differ ? .secondary : .plain, busy: store.syncing) { store.sync() }
    }

    @ViewBuilder private var linkRow: some View {
        switch linkMode {
        case .connect:
            actionRow(icon: "wifi", label: store.reconnecting ? "Connecting" : "Connect",
                      detail: fan == nil ? "Find your fan" : "Fan offline", style: .primary, busy: store.reconnecting) {
                if fan == nil { onConnect() } else { store.reconnect() }
            }
        case .sync:
            actionRow(icon: "arrow.triangle.2.circlepath", label: store.syncing ? "Syncing" : "Sync",
                      detail: "Devices differ", style: .secondary, busy: store.syncing) { store.sync() }
        case .connected:
            actionRow(icon: "checkmark", label: "Connected", detail: "Ready", style: .success, busy: false) { store.sync() }
        case .none:
            EmptyView()
        }
    }

    /// One pill-shaped button: icon in a circle on the left, name and detail inside, the whole pill tappable.
    private struct PillStyle {
        var fill: Color, iconFill: Color, icon: Color, title: Color, detail: Color, stroke: Color = .clear
    }

    private func pill(icon: String, label: String, detail: String, style: PillStyle, busy: Bool = false,
                      action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                ZStack {
                    Circle().fill(style.iconFill)
                    if busy { ProgressView().tint(style.icon) }
                    else { Image(systemName: icon).font(.system(size: 17, weight: .bold)).foregroundStyle(style.icon) }
                }
                .frame(width: 42, height: 42)
                VStack(alignment: .leading, spacing: 1) {
                    Text(label).font(.system(size: 17, weight: .bold, design: .rounded)).foregroundStyle(style.title)
                        .lineLimit(1).minimumScaleFactor(0.8)
                    Text(detail).font(.system(size: 13, weight: .medium)).foregroundStyle(style.detail)
                        .lineLimit(1).minimumScaleFactor(0.8)
                }
                Spacer(minLength: 0)
            }
            .padding(.leading, 8).padding(.trailing, 14)
            .frame(height: 58)
            .background(Capsule().fill(style.fill).shadow(color: Color.cardShadow, radius: 8, y: 2))
            .overlay(Capsule().strokeBorder(style.stroke, lineWidth: 1))
            .contentShape(Capsule())
        }
        .buttonStyle(PillPress())
        .disabled(busy)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityValue(detail)
        .accessibilityAddTraits(.isButton)
    }

    private enum RowStyle { case primary, secondary, success, plain }

    /// Connect (gold), Connected (green) and Sync (gold outline) in the same pill shape as Light and Power.
    private func actionRow(icon: String, label: String, detail: String, style: RowStyle, busy: Bool, action: @escaping () -> Void) -> some View {
        let green = Color(red: 0.2, green: 0.78, blue: 0.35)
        let look: PillStyle
        switch style {
        case .primary:
            look = PillStyle(fill: accent, iconFill: Color.onIconFill, icon: Color.black.opacity(0.85),
                             title: Color.black.opacity(0.85), detail: Color.black.opacity(0.55))
        case .success:
            look = PillStyle(fill: Color.successFill, iconFill: green.opacity(0.16), icon: green,
                             title: .ink, detail: Color.ink.opacity(0.55))
        case .plain:
            look = PillStyle(fill: Color.surface, iconFill: Color.ink.opacity(0.07), icon: .ink,
                             title: .ink, detail: Color.ink.opacity(0.55))
        case .secondary:
            look = PillStyle(fill: Color.surface, iconFill: Color.ink.opacity(0.07), icon: Color.goldText,
                             title: .ink, detail: Color.ink.opacity(0.55), stroke: accent.opacity(0.35))
        }
        return pill(icon: icon, label: label, detail: detail, style: look, busy: busy) { Haptics.tap(); action() }
    }

    /// Light and Power: gold pill when on, dark pill when off.
    /// The brightness chosen in Settings (100% until changed), as a value the fan accepts.
    private var chosenBrightness: Int { min(100, max(10, Int((brightness / 10).rounded()) * 10)) }

    /// Turning the light on also applies the brightness chosen in Settings, once the fan confirms the light
    /// is on, so the percentage on the pill is what the fan was last asked for.
    private func toggleLight() {
        let turnOn = store.nextLight()
        store.send(.light(turnOn))
        guard turnOn else { return }
        let level = chosenBrightness
        Task { @MainActor in
            for _ in 0..<20 {   // wait up to 4 s for the light-on confirmation, then send brightness
                try? await Task.sleep(nanoseconds: 200_000_000)
                if store.pending == nil { break }
            }
            if store.selected?.state?.light == true { store.send(.brightness(level)) }
        }
    }

    private func toggleRow(_ symbol: String, label: String, active: Bool, onDetail: String = "On", action: @escaping () -> Void) -> some View {
        let look = active
            ? PillStyle(fill: accent, iconFill: Color.onIconFill, icon: Color.black.opacity(0.85),
                        title: Color.black.opacity(0.85), detail: Color.black.opacity(0.55))
            : PillStyle(fill: Color.surface, iconFill: Color.ink.opacity(0.07), icon: .ink,
                        title: .ink, detail: Color.ink.opacity(0.55))
        return pill(icon: active && symbol != "power" ? symbol + ".fill" : symbol, label: label,
                    detail: active ? onDetail : "Off", style: look, action: action)
            .animation(.easeInOut(duration: 0.2), value: active)
    }

}

/// Pills press in slightly, like a physical button.
struct PillPress: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

