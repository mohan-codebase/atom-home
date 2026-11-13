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

// MARK: - Look

private func rgb(_ r: Double, _ g: Double, _ b: Double) -> Color { Color(red: r / 255, green: g / 255, blue: b / 255) }

/// Obsidian with ivory controls (Dark) or ivory with ink controls (Light); champagne gold marks what is on.
struct Palette {
    let dark: Bool
    var fg: Color { dark ? rgb(246, 241, 233) : rgb(23, 25, 29) }
    /// Drawn on a solid `fg` control.
    var onFg: Color { dark ? rgb(12, 14, 17) : rgb(244, 239, 231) }
    var muted: Color { dark ? rgb(150, 146, 139) : rgb(112, 107, 99) }
    var gold: Color { dark ? rgb(212, 178, 122) : rgb(198, 162, 102) }
    var goldHi: Color { dark ? rgb(240, 220, 176) : rgb(232, 208, 160) }
    var goldLo: Color { dark ? rgb(170, 130, 70) : rgb(172, 134, 76) }
    var goldText: Color { dark ? rgb(212, 178, 122) : rgb(140, 104, 44) }
    var onGold: Color { rgb(23, 25, 29) }
    var card: Color { dark ? Color.white.opacity(0.06) : Color.white.opacity(0.72) }
    var well: Color { fg.opacity(0.07) }
    var hairline: Color { fg.opacity(dark ? 0.14 : 0.12) }
    var hub: Color { dark ? rgb(12, 14, 17) : rgb(241, 236, 228) }
    var green: Color { rgb(48, 209, 88) }
    var red: Color { rgb(235, 87, 87) }
    var goldFill: LinearGradient {
        LinearGradient(colors: [goldHi, gold, goldLo], startPoint: .topLeading, endPoint: .bottomTrailing)
    }
    /// A slow fall from a lit top to a deep foot, so the screen has depth instead of one flat colour.
    var ground: LinearGradient {
        LinearGradient(colors: dark ? [rgb(24, 27, 34), rgb(12, 14, 17), rgb(5, 6, 8)]
                                    : [rgb(250, 247, 241), rgb(241, 236, 228), rgb(232, 224, 212)],
                       startPoint: .top, endPoint: .bottom)
    }
}

/// Resolves the palette from the Theme setting (Automatic follows the iPhone) and applies it to the screen.
struct Themed<Content: View>: View {
    @Environment(\.colorScheme) private var system
    @AppStorage(Appearance.key) private var raw = Appearance.system.rawValue
    @ViewBuilder var content: (Palette) -> Content
    var body: some View {
        let appearance = Appearance(rawValue: raw) ?? .system
        content(Palette(dark: (appearance.scheme ?? system) == .dark))
            .preferredColorScheme(appearance.scheme)
    }
}

private struct Press: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .opacity(configuration.isPressed ? 0.9 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

/// A pill with a ringed icon on the left. Brushed champagne when on (`warm`), ivory when on otherwise, smoked glass when off.
struct PillButton: View {
    let p: Palette
    let icon: String
    let title: String
    var value: String?
    var on = false
    var warm = true
    var enabled = true
    var state: String?
    let action: () -> Void

    private var ink: Color { on ? (warm ? p.onGold : p.onFg) : p.fg }
    private var fill: AnyShapeStyle {
        if on { return warm ? AnyShapeStyle(p.goldFill) : AnyShapeStyle(p.fg) }
        return AnyShapeStyle(p.dark ? Color.white.opacity(0.07) : Color.black.opacity(0.06))
    }

    var body: some View {
        Button { Haptics.tap(); action() } label: {
            HStack(spacing: value == nil ? 12 : 8) {
                Image(systemName: icon).font(.system(size: 18, weight: .regular))
                    .frame(width: 50, height: 50)
                    .overlay(Circle().strokeBorder(ink.opacity(0.28), lineWidth: 1))
                Text(title).font(.system(size: 17)).lineLimit(1).minimumScaleFactor(0.8)
                Spacer(minLength: 0)
                if let value { Text(value).font(.system(size: 15)).lineLimit(1).fixedSize() }
            }
            .foregroundStyle(ink)
            .padding(.leading, 9).padding(.trailing, value == nil ? 22 : 16)
            .frame(height: 68)
            .background(Capsule().fill(fill))
            .overlay(Capsule().strokeBorder(on && warm ? Color.white.opacity(0.35) : p.hairline, lineWidth: 1))
            .shadow(color: on && warm ? p.goldLo.opacity(0.4) : .clear, radius: 14, y: 6)
            .contentShape(Capsule())
        }
        .buttonStyle(Press())
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.45)
        .animation(.easeInOut(duration: 0.2), value: on)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(title)
        .accessibilityValue(state ?? value ?? "")
        .accessibilityAddTraits(.isButton)
    }
}

/// A rounded panel: a soft fill with a hairline edge.
struct Card<Content: View>: View {
    let p: Palette
    @ViewBuilder var content: Content
    var body: some View {
        VStack(alignment: .leading, spacing: 0) { content }
            .padding(.horizontal, 18).padding(.vertical, 8)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(p.card))
            .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(p.hairline, lineWidth: 1))
    }
}

struct KeyValue: View {
    let p: Palette
    let key: String
    let value: String
    var body: some View {
        HStack(spacing: 12) {
            Text(key).font(.system(size: 15)).foregroundStyle(p.fg)
            Spacer(minLength: 8)
            Text(value).font(.system(size: 15)).foregroundStyle(p.muted).lineLimit(1).truncationMode(.middle)
        }
        .frame(minHeight: 44)
        .accessibilityElement(children: .combine)
    }
}

/// One choice among a few, side by side; the chosen one is solid.
struct Segmented: View {
    let p: Palette
    let titles: [String]
    @Binding var selection: Int
    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(titles.enumerated()), id: \.offset) { index, title in
                Text(title).font(.system(size: 14, weight: .medium)).lineLimit(1).minimumScaleFactor(0.8)
                    .foregroundStyle(index == selection ? p.onFg : p.fg)
                    .frame(maxWidth: .infinity, minHeight: 40)
                    .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(index == selection ? p.fg : .clear))
                    .contentShape(Rectangle())
                    .onTapGesture { if selection != index { selection = index } }
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(title)
                    .accessibilityAddTraits(index == selection ? [.isButton, .isSelected] : .isButton)
            }
        }
        .padding(4)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(p.fg.opacity(p.dark ? 0.08 : 0.07)))
    }
}

/// A wide pill you drag to set a level in ten steps: the solid part grows with it, the name sits on it and the value at the far end.
struct BrightnessPill: View {
    let p: Palette
    @Binding var value: Double
    var enabled = true
    var onCommit: () -> Void
    @State private var lastStep = -1

    private var step: Int { min(9, max(0, Int(((value - 10) / 10).rounded()))) }

    var body: some View {
        GeometryReader { geo in
            let width = geo.size.width
            let least: CGFloat = 168, most = width - 74
            let solid = step == 9 ? width : least + (most - least) * CGFloat(step) / 9
            ZStack(alignment: .leading) {
                Capsule().fill(p.fg.opacity(0.09))
                Capsule().strokeBorder(p.hairline, lineWidth: 1)
                Capsule().fill(p.fg).frame(width: solid)
                HStack(spacing: 12) {
                    Image(systemName: "lightbulb").font(.system(size: 18))
                        .frame(width: 50, height: 50)
                        .overlay(Circle().strokeBorder(p.onFg.opacity(0.28), lineWidth: 1))
                    Text("Brightness").font(.system(size: 17))
                    Spacer(minLength: 0)
                    Text("\(Int(value))%").font(.system(size: 20, weight: .light).monospacedDigit())
                        .foregroundStyle(step == 9 ? p.onFg : p.fg)
                }
                .foregroundStyle(p.onFg)
                .padding(.leading, 9).padding(.trailing, 22)
            }
            .contentShape(Capsule())
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { drag in set(from: drag.location.x, width: width) }
                .onEnded { drag in set(from: drag.location.x, width: width); onCommit(); lastStep = -1 })
        }
        .frame(height: 68)
        .disabled(!enabled).opacity(enabled ? 1 : 0.45)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Light brightness")
        .accessibilityValue("\(Int(value)) percent")
        .accessibilityAdjustableAction { direction in
            switch direction {
            case .increment: value = min(100, value + 10); onCommit()
            case .decrement: value = max(10, value - 10); onCommit()
            @unknown default: break
            }
        }
    }

    private func set(from x: CGFloat, width: CGFloat) {
        guard enabled else { return }
        let next = min(9, max(0, Int((9 * x / max(width, 1)).rounded())))
        if next != lastStep { if lastStep >= 0 { Haptics.tap() }; lastStep = next }
        value = Double(next * 10 + 10)
    }
}

// MARK: - Fan and speed dial

/// The fan, turning at the reported speed. While it is off the blades can be spun with a finger (visual only).
struct FanMark: View {
    let p: Palette
    let running: Bool
    var speed = 1
    var light = false
    var size: CGFloat = 84
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @AppStorage("animationPace") private var pace = 1.0
    @State private var motion = FanMotion()
    @State private var lastFrame = ProcessInfo.processInfo.systemUptime
    @State private var lastAngle: Double?
    @State private var lastTime = 0.0
    @State private var flick = 0.0
    private let frames = Timer.publish(every: 1 / 60, on: .main, in: .common).autoconnect()

    var body: some View {
        ZStack {
            Canvas { context, canvas in
                let k = min(canvas.width, canvas.height) / 2 / 123 * 0.92
                context.translateBy(x: canvas.width / 2, y: canvas.height / 2)
                context.scaleBy(x: k, y: k)
                context.rotate(by: .degrees(motion.phase))
                let shades = running ? [p.goldLo, p.goldHi, p.gold] : [p.gold.opacity(0.28), p.gold.opacity(0.5), p.gold.opacity(0.3)]
                for _ in 0..<3 {
                    var blade = Path()
                    blade.move(to: CGPoint(x: -9, y: -10))
                    blade.addCurve(to: CGPoint(x: -23, y: -114), control1: CGPoint(x: -15, y: -40), control2: CGPoint(x: -34, y: -102))
                    blade.addQuadCurve(to: CGPoint(x: 11, y: -116), control: CGPoint(x: -4, y: -123))
                    blade.addCurve(to: CGPoint(x: 13, y: -22), control1: CGPoint(x: 23, y: -84), control2: CGPoint(x: 8, y: -44))
                    blade.addQuadCurve(to: CGPoint(x: -9, y: -10), control: CGPoint(x: 20, y: 0))
                    context.fill(blade, with: .linearGradient(Gradient(colors: shades), startPoint: CGPoint(x: -30, y: -110), endPoint: CGPoint(x: 24, y: -20)))
                    context.rotate(by: .degrees(120))
                }
            }
            .frame(width: size, height: size)
            Circle().fill(p.hub).frame(width: size * 0.2, height: size * 0.2)
            Circle().fill(running ? p.gold : p.gold.opacity(0.5)).frame(width: size * 0.075, height: size * 0.075)
        }
        .frame(width: size, height: size)
        .background {
            // The warm glow while the light is on spills past the fan without taking any room.
            Circle().fill(RadialGradient(colors: [p.gold.opacity(light ? 0.45 : 0), .clear], center: .center, startRadius: 2, endRadius: size * 0.95))
                .frame(width: size * 2, height: size * 2)
                .animation(.easeInOut(duration: 1.0), value: light)
        }
        .contentShape(Circle())
        .gesture(spin, including: running ? .subviews : .all)
        .onChange(of: running) { on in if on && motion.dragging { motion.release(velocity: 0); lastAngle = nil } }
        .onReceive(frames) { _ in
            let now = ProcessInfo.processInfo.systemUptime
            let elapsed = now - lastFrame
            lastFrame = now
            guard !reduceMotion, running || motion.dragging || motion.velocity != 0 else { return }   // nothing to redraw while it is still
            motion.advance(speed: speed, running: running, elapsed: elapsed, pace: pace)
        }
        .accessibilityLabel(running ? "Fan running at speed \(speed)" : "Renesa Elite fan")
    }

    /// Rotational drag around the hub: the blades follow the finger, then glide on release.
    private var spin: some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                let dx = value.location.x - size / 2, dy = value.location.y - size / 2
                guard dx * dx + dy * dy > 8 * 8 else { lastAngle = nil; return }
                let angle = atan2(dy, dx) * 180 / .pi
                let now = ProcessInfo.processInfo.systemUptime
                if let previous = lastAngle {
                    var delta = angle - previous
                    if delta > 180 { delta -= 360 } else if delta < -180 { delta += 360 }
                    motion.turn(by: delta)
                    let dt = now - lastTime
                    if dt > 0.001 { flick = flick * 0.35 + (delta / dt) * 0.65 }
                } else {
                    motion.grab(); flick = 0
                }
                lastAngle = angle; lastTime = now
            }
            .onEnded { value in
                var thrown = flick
                let rx = value.location.x - size / 2, ry = value.location.y - size / 2
                let r2 = rx * rx + ry * ry
                thrown = r2 > 8 * 8 ? Double((rx * value.velocity.height - ry * value.velocity.width) / r2) * 180 / .pi : 0
                motion.release(velocity: thrown)
                lastAngle = nil; flick = 0
            }
    }
}

/// An arc of six stops (1 to 5, then Boost) around the reported speed. Drag the knob or tap a stop; the speed is sent when
/// the finger lifts. The gold arc and the knob show only what the fan reported; a ring marks a speed that was asked for
/// and is still waiting for the fan.
struct SpeedDial: View {
    let p: Palette
    let level: Int
    let pending: Int
    let glyph: String
    let running: Bool
    let enabled: Bool
    let onPick: (Int) -> Void
    @State private var drag: Int?
    @State private var active = false

    private func angle(_ stop: Double) -> Double { 135 + (stop - 1) * 54 }

    var body: some View {
        GeometryReader { geo in
            let size = min(geo.size.width, geo.size.height)
            let r = size / 2 - 22
            let center = CGPoint(x: geo.size.width / 2, y: geo.size.height / 2)
            // The knob follows the finger, then stays on the chosen stop (with a ring) until the fan answers, instead of
            // snapping back to the old speed for the second the fan takes to reply.
            let waiting = pending > 0 && pending != level
            let target = drag ?? (waiting ? pending : level)
            let unconfirmed = drag != nil || waiting
            let follow: Animation = drag != nil ? .interactiveSpring(response: 0.12, dampingFraction: 0.9) : .spring(response: 0.3, dampingFraction: 0.85)
            ZStack {
                Circle().fill(RadialGradient(colors: [p.gold.opacity(running ? 0.22 : 0.07), .clear], center: .center, startRadius: 0, endRadius: r * 1.15))
                    .frame(width: r * 2.3, height: r * 2.3)
                Circle().trim(from: 0, to: 0.75)
                    .stroke(p.fg.opacity(p.dark ? 0.2 : 0.22), style: StrokeStyle(lineWidth: 1.5, lineCap: .round))
                    .rotationEffect(.degrees(135)).frame(width: r * 2, height: r * 2)
                Circle().trim(from: 0, to: target >= 1 ? 0.75 * CGFloat(target - 1) / 5 + 0.002 : 0)
                    .stroke(LinearGradient(colors: [p.goldLo, p.goldHi, p.gold], startPoint: .bottomLeading, endPoint: .topTrailing),
                            style: StrokeStyle(lineWidth: 4, lineCap: .round))
                    .shadow(color: p.gold.opacity(0.5), radius: drag == nil ? 6 : 0)   // the blur is costly while the finger moves
                    .rotationEffect(.degrees(135)).frame(width: r * 2, height: r * 2)
                    .animation(follow, value: target)
                ForEach(1...6, id: \.self) { stop in
                    if stop > target {
                        Circle().fill(p.fg.opacity(0.55)).frame(width: 4, height: 4)
                            .position(point(stop, r, center))
                    }
                }
                Text("1").font(.system(size: 13)).foregroundStyle(p.muted)
                    .position(x: point(1, r, center).x + 22, y: point(1, r, center).y + 2)
                Text("Boost").font(.system(size: 13)).foregroundStyle(p.muted)
                    .position(x: point(6, r, center).x - 30, y: point(6, r, center).y + 2)
                Circle().fill(p.fg).frame(width: drag == nil ? 26 : 32, height: drag == nil ? 26 : 32)
                    .overlay(Circle().fill(p.gold).frame(width: 9, height: 9))
                    .overlay(Circle().strokeBorder(p.gold, lineWidth: 2).frame(width: 38, height: 38).opacity(waiting && drag == nil ? 1 : 0))
                    .shadow(color: .black.opacity(0.35), radius: drag == nil ? 6 : 0, y: 3)
                    .offset(x: r)
                    .rotationEffect(.degrees(angle(Double(max(target, 1)))))
                    .opacity(target >= 1 ? 1 : 0)
                    .animation(follow, value: target)
                VStack(spacing: 4) {
                    Text(numeral(target)).font(.system(size: numeral(target).count > 1 ? min(50, r * 0.36) : min(112, r * 0.8), weight: .ultraLight))
                        .foregroundStyle(unconfirmed ? p.fg.opacity(0.6) : p.fg)   // dimmed until the fan confirms it
                        .lineLimit(1).minimumScaleFactor(0.5)
                        .contentTransition(.numericText())
                        .animation(drag == nil ? .easeInOut(duration: 0.2) : nil, value: numeral(target))
                    if let caption = caption(target) {
                        Text(caption).font(.system(size: 12)).tracking(2.4).foregroundStyle(p.muted)
                    }
                }
                .offset(y: -6)
            }
            .frame(width: geo.size.width, height: geo.size.height)
            .contentShape(Rectangle())
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { value in
                    if !active {
                        guard enabled else { return }
                        let dx = value.startLocation.x - center.x, dy = value.startLocation.y - center.y
                        let distance = (dx * dx + dy * dy).squareRoot()
                        guard distance > r - 38 && distance < r + 30 else { return }
                        active = true
                    }
                    let next = stop(at: value.location, center: center)
                    if next != drag { drag = next; Haptics.tap() }
                }
                .onEnded { value in
                    if active, let chosen = drag, chosen != level { onPick(chosen) }
                    active = false; drag = nil
                })
        }
        .accessibilityElement()
        .accessibilityLabel("Fan speed")
        .accessibilityValue(glyph.isEmpty ? "Unknown" : (glyph == "Off" ? "Off" : (glyph == "Boost" ? "Boost" : "Speed \(glyph) of 5")))
        .accessibilityAdjustableAction { direction in
            guard enabled else { return }
            let current = max(level, 1)
            switch direction {
            case .increment: if current < 6 { onPick(current + 1) }
            case .decrement: if current > 1 { onPick(current - 1) }
            @unknown default: break
            }
        }
    }

    private func point(_ stop: Int, _ r: CGFloat, _ c: CGPoint) -> CGPoint {
        let a = angle(Double(stop)) * .pi / 180
        return CGPoint(x: c.x + cos(a) * r, y: c.y + sin(a) * r)
    }

    private func stop(at point: CGPoint, center: CGPoint) -> Int {
        var a = atan2(point.y - center.y, point.x - center.x) * 180 / .pi
        if a < 90 { a += 360 }
        return min(6, max(1, Int(((a - 135) / 54).rounded()) + 1))
    }

    /// The big figure: the stop under the finger while dragging, otherwise what the fan reported.
    private func numeral(_ target: Int) -> String {
        if drag != nil || (pending > 0 && pending != level) { return target == 6 ? "Boost" : "\(target)" }
        return glyph
    }
    private func caption(_ target: Int) -> String? {
        let text = numeral(target)
        if text.isEmpty || text == "—" { return nil }
        return text == "Off" ? "Fan" : "Speed"
    }
}

// MARK: - Main screen

struct MobileView: View {
    @ObservedObject var store: FanStore
    @State private var settings = false
    @State private var connecting = false
    @State private var showDevices = false
    @State private var timerChoice = 0
    private var fan: NearbyFan? { store.selected }
    private var state: FanState? { fan?.state }
    private var ready: Bool { fan?.online == true && fan?.supported == true && store.pending == nil }

    private var title: String {
        guard let fan else { return "Atom Control" }
        if fan.manual { return "Fan at \(fan.ip)" }
        return fan.series.isEmpty ? "Renesa Elite" : "Renesa Elite \(fan.series)"
    }
    private var level: Int { guard let state, state.power else { return 0 }; return state.speed }
    private var pendingSpeed: Int { if case .speed(let value) = store.pending { return value }; return 0 }
    private var glyph: String {
        guard fan != nil else { return "" }
        guard let state else { return "—" }
        guard state.power else { return "Off" }
        return state.speed == 6 ? "Boost" : "\(state.speed)"
    }
    private var running: Bool { fan?.online == true && state?.power == true }
    private var message: String? {
        store.pending != nil ? nil : [store.discoveryError ?? store.notice].compactMap { $0 }.first { $0 != store.stateDetail }
    }
    private var lastChange: String? {
        guard let date = fan?.stateDate else { return nil }
        let via = fan?.stateVia.map { " · from \($0)" } ?? ""
        return "Changed \(FanStore.age(store.now.timeIntervalSince(date)))\(via)"
    }
    private enum Problem { case none, searching, offline, unsupported }
    private var problem: Problem {
        guard let fan else { return .searching }
        if !fan.online { return .offline }
        if !fan.supported && !fan.series.isEmpty { return .unsupported }
        return .none
    }

    var body: some View {
        Themed { p in
            screen(p)
                .background(p.ground.ignoresSafeArea())
                .fullScreenCover(isPresented: $settings) { SettingsPage(store: store, timerChoice: $timerChoice) { settings = false } }
                .sheet(isPresented: $connecting) { ConnectSheet(store: store) { connecting = false } }
                .sheet(isPresented: $showDevices) {
                    DevicesSheet(store: store, title: title) { action in
                        showDevices = false
                        switch action {
                        case .sync: store.sync()
                        case .connect: DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { connecting = true }
                        case .none: break
                        }
                    }
                }
                .onChange(of: fan?.online == true) { online in
                    if online && fan?.manual == false { connecting = false }
                }
                .onChange(of: state?.power) { power in if power == false { timerChoice = 0 } }
                .onChange(of: fan?.id) { _ in timerChoice = 0 }
                .task(id: store.notice) {
                    guard let note = store.notice else { return }
                    try? await Task.sleep(nanoseconds: 6_000_000_000)
                    if store.notice == note { store.notice = nil }
                }
                .onAppear { store.start() }
        }
    }

    private func screen(_ p: Palette) -> some View {
        GeometryReader { geo in
            let bannerHeight: CGFloat = problem == .none ? 0 : 196
            let dialHeight = min(max(geo.size.height - 96 - 100 - 40 - 150 - bannerHeight - 24, 230), 400)
            VStack(spacing: 0) {
                header(p).padding(.top, 14)
                FanMark(p: p, running: running, speed: state?.speed ?? 1, light: state?.light == true, size: 84)
                    .padding(.top, 8)
                SpeedDial(p: p, level: level, pending: pendingSpeed, glyph: glyph, running: running, enabled: ready) { store.send(.speed($0)) }
                    .frame(height: dialHeight)
                    .opacity(fan == nil ? 0.4 : (ready || store.pending != nil ? 1 : 0.5))
                detail(p)
                Spacer(minLength: 8)
                if problem != .none { banner(p).padding(.bottom, 14) }
                PillButton(p: p, icon: "power", title: "Power", on: state?.power == true, enabled: ready,
                           state: state.map { $0.power ? "On" : "Off" } ?? "Unknown") { store.send(.power(store.nextPower())) }
                    .frame(width: 200)
                Button { Haptics.tap(); settings = true } label: {
                    Text("Settings").font(.system(size: 15)).tracking(1.2).foregroundStyle(p.fg)
                        .padding(.horizontal, 28).frame(minHeight: 48).contentShape(Rectangle())
                }
                .buttonStyle(Press())
                .padding(.top, 6)
            }
            .padding(.horizontal, 20)
            .frame(maxWidth: 480).frame(maxWidth: .infinity)
        }
    }

    private func header(_ p: Palette) -> some View {
        Button {
            Haptics.tap()
            if fan == nil { connecting = true } else { showDevices = true }
        } label: {
            VStack(spacing: 6) {
                Text(title).font(.system(size: 38, weight: .thin)).foregroundStyle(p.fg)
                    .lineLimit(1).minimumScaleFactor(0.6)
                HStack(spacing: 8) {
                    Circle().fill(dotColor(p)).frame(width: 8, height: 8)
                    Text(store.connectionSummary).font(.system(size: 13)).tracking(0.5).foregroundStyle(p.muted).lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity).frame(minHeight: 70)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityHint(fan == nil ? "Connect to your fan" : "Shows the fan and the devices connected to it")
    }

    private func dotColor(_ p: Palette) -> Color {
        guard let fan else { return p.gold }
        if fan.manual { return p.gold }
        return fan.online ? p.green : p.red
    }

    @ViewBuilder private func detail(_ p: Palette) -> some View {
        VStack(spacing: 6) {
            if let line = store.statusLine {
                Text(line)
            } else if let lastChange {
                Text(lastChange)
            }
            if let message {
                Text(message).foregroundStyle(p.goldText).fontWeight(.medium)
            }
        }
        .font(.system(size: 12)).tracking(0.5).foregroundStyle(p.muted)
        .multilineTextAlignment(.center).lineLimit(3)
        .frame(maxWidth: .infinity).padding(.horizontal, 8)
        .animation(.easeInOut(duration: 0.2), value: store.statusLine)
    }

    /// No fan, fan offline, or a fan this app can't control: say what is wrong and offer the one useful action.
    @ViewBuilder private func banner(_ p: Palette) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(bannerTitle).font(.system(size: 17)).foregroundStyle(p.fg)
                Spacer()
                if problem == .searching { ProgressView().tint(p.gold) }
            }
            Text(bannerText).font(.system(size: 14)).foregroundStyle(p.muted).lineSpacing(2)
                .fixedSize(horizontal: false, vertical: true)
            if problem != .unsupported {
                Button {
                    Haptics.tap()
                    if problem == .searching { connecting = true } else { store.reconnect() }
                } label: {
                    Text(bannerButton).font(.system(size: 15, weight: .medium)).foregroundStyle(p.onFg)
                        .frame(maxWidth: .infinity, minHeight: 50)
                        .background(Capsule().fill(p.fg))
                }
                .buttonStyle(Press()).disabled(store.reconnecting).opacity(store.reconnecting ? 0.6 : 1)
                .padding(.top, 12)
            }
        }
        .padding(.horizontal, 22).padding(.vertical, 18)
        .background(RoundedRectangle(cornerRadius: 24, style: .continuous).fill(p.card))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(p.hairline, lineWidth: 1))
        .accessibilityElement(children: .contain)
    }

    private var bannerTitle: String {
        switch problem {
        case .searching: return "Looking for your fan"
        case .offline: return "Fan offline"
        default: return "This fan isn’t supported"
        }
    }
    private var bannerText: String {
        switch problem {
        case .searching: return "Keep the fan switched on at the wall and this iPhone on the same Wi-Fi, with Local Network allowed. It appears here by itself."
        case .offline: return "Last heard \(FanStore.age(store.now.timeIntervalSince(fan?.lastSeen ?? Date()))). Check that it’s switched on at the wall and on this Wi-Fi."
        default: return "Atom Control works with Renesa Elite S1, S2 and S3. This one reports series \(fan?.series ?? "?")."
        }
    }
    private var bannerButton: String {
        problem == .searching ? "Enter IP address" : (store.reconnecting ? "Reconnecting…" : "Reconnect")
    }
}

// MARK: - Sheets

private enum DevicesAction { case sync, connect, none }

/// The fan, its last report, the devices using it, and the other fans found.
private struct DevicesSheet: View {
    @ObservedObject var store: FanStore
    let title: String
    let finish: (DevicesAction) -> Void

    var body: some View {
        Themed { p in
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).font(.system(size: 24, weight: .light)).foregroundStyle(p.fg).padding(.horizontal, 4).padding(.bottom, 12)
                    if let fan = store.selected { fanCards(p, fan) }
                    VStack(spacing: 10) {
                        sheetButton(p, "Sync with other devices") { finish(.sync) }
                        sheetButton(p, "Connect by IP address") { finish(.connect) }
                    }.padding(.top, 22)
                }
                .padding(.horizontal, 20).padding(.top, 28).padding(.bottom, 24)
            }
            .presentationDetents([.medium, .large])
            .presentationBackground(p.ground)
            .presentationDragIndicator(.visible)
            .presentationCornerRadius(36)
        }
    }

    private func sheetButton(_ p: Palette, _ label: String, action: @escaping () -> Void) -> some View {
        Button { Haptics.tap(); action() } label: {
            Text(label).font(.system(size: 15, weight: .medium)).foregroundStyle(p.fg)
                .frame(maxWidth: .infinity, minHeight: 50)
                .background(Capsule().fill(p.well))
                .overlay(Capsule().strokeBorder(p.hairline, lineWidth: 1))
        }.buttonStyle(Press())
    }

    @ViewBuilder private func fanCards(_ p: Palette, _ fan: NearbyFan) -> some View {
        let state = fan.state
        Card(p: p) {
            KeyValue(p: p, key: "Connection", value: connection(fan))
            KeyValue(p: p, key: "Last fan report", value: fan.stateDate.map { FanStore.age(store.now.timeIntervalSince($0)) } ?? "None yet")
            KeyValue(p: p, key: "Power", value: state.map { $0.power ? "On" : "Off" } ?? "Unknown")
            KeyValue(p: p, key: "Speed", value: state.map { $0.power ? ($0.speed == 6 ? "Boost" : "\($0.speed) of 5") : "Off" } ?? "Unknown")
            KeyValue(p: p, key: "Light", value: state.map { $0.light ? "On" : "Off" } ?? "Unknown")
            KeyValue(p: p, key: "Sleep mode", value: state.map { $0.sleep ? "On" : "Off" } ?? "Unknown")
            KeyValue(p: p, key: "IP address", value: fan.ip)
            if !fan.manual { KeyValue(p: p, key: "Device ID", value: "…" + fan.id.suffix(4).uppercased()) }
        }
        if state != nil && !fan.online { note(p, "The fan stopped reporting. These are the values from its last report.") }
        let others = store.peers(for: fan)
        heading(p, others.isEmpty ? "Devices using this fan" : "Devices using this fan (\(others.count + 1))")
        Card(p: p) {
            KeyValue(p: p, key: FanStore.deviceName, value: "This \(FanStore.platform)")
            ForEach(others) { peer in
                KeyValue(p: p, key: peer.announcement.name,
                         value: "\(peer.announcement.platform), \(FanStore.age(store.now.timeIntervalSince(peer.lastSeen)))")
            }
        }
        note(p, store.presenceError ?? "Only Atom Control apps that are open on this Wi-Fi are listed. The Atomberg Home app and the remote can’t be seen.")
        if store.fans.count > 1 {
            heading(p, "Fans on this Wi-Fi")
            Card(p: p) {
                ForEach(store.fans) { item in
                    Button { Haptics.tap(); store.select(item.id); finish(.none) } label: {
                        KeyValue(p: p, key: item.manual ? "Fan at \(item.ip)" : "\(item.series.isEmpty ? "Fan" : "Renesa Elite \(item.series)") …\(item.id.suffix(4).uppercased())",
                                 value: item.id == fan.id ? "Selected" : (item.online ? "Use this fan" : "Offline"))
                            .contentShape(Rectangle())
                    }.buttonStyle(.plain)
                }
            }
        }
    }

    private func connection(_ fan: NearbyFan) -> String {
        if !fan.online { return "Offline, heard \(FanStore.age(store.now.timeIntervalSince(fan.lastSeen)))" }
        if fan.series.isEmpty { return "Identifying fan" }
        if !fan.supported { return "Unsupported series" }
        if fan.manual { return "By IP, fan not heard yet" }
        return fan.relayed ? "Through another device" : "Connected"
    }
    private func heading(_ p: Palette, _ text: String) -> some View {
        Text(text).font(.system(size: 13)).foregroundStyle(p.muted).padding(.top, 24).padding(.bottom, 8).padding(.leading, 4)
    }
    private func note(_ p: Palette, _ text: String) -> some View {
        Text(text).font(.system(size: 13)).foregroundStyle(p.muted).lineSpacing(2).padding(.horizontal, 4).padding(.top, 8)
    }
}

/// Enter the fan's IP address by hand.
private struct ConnectSheet: View {
    @ObservedObject var store: FanStore
    let done: () -> Void
    @AppStorage("manualIP") private var manualIP = ""
    @FocusState private var focused: Bool

    private func connect() {
        focused = false
        store.connectManually(manualIP)
        if store.selected?.ip == manualIP.trimmingCharacters(in: .whitespacesAndNewlines) { done() }
    }

    var body: some View {
        Themed { p in
            VStack(alignment: .leading, spacing: 0) {
                Text("Connect by IP address").font(.system(size: 24, weight: .light)).foregroundStyle(p.fg).padding(.horizontal, 4)
                Text("Fans on this Wi-Fi appear by themselves. If yours hasn’t, enter the IP address your router shows for it.")
                    .font(.system(size: 14)).foregroundStyle(p.muted).lineSpacing(2).padding(.horizontal, 4).padding(.top, 8).padding(.bottom, 16)
                TextField("192.168.1.20", text: $manualIP)
                    .keyboardType(.decimalPad).autocorrectionDisabled().focused($focused)
                    .font(.system(size: 17)).foregroundStyle(p.fg)
                    .padding(.horizontal, 16).frame(height: 54)
                    .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(p.well))
                    .accessibilityLabel("Fan IP address")
                if let note = store.notice {
                    Text(note).font(.system(size: 13)).foregroundStyle(p.goldText).padding(.horizontal, 4).padding(.top, 8)
                }
                HStack(spacing: 10) {
                    Button { Haptics.tap(); focused = false; done() } label: {
                        Text("Cancel").font(.system(size: 15, weight: .medium)).foregroundStyle(p.fg)
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(Capsule().fill(p.well))
                            .overlay(Capsule().strokeBorder(p.hairline, lineWidth: 1))
                    }.buttonStyle(Press())
                    Button { Haptics.tap(); connect() } label: {
                        Text("Connect").font(.system(size: 15, weight: .medium)).foregroundStyle(p.onFg)
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(Capsule().fill(p.fg))
                    }.buttonStyle(Press())
                }.padding(.top, 18)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 20).padding(.top, 28)
            .presentationDetents([.height(340)])
            .presentationBackground(p.ground)
            .presentationDragIndicator(.visible)
            .presentationCornerRadius(36)
        }
    }
}

/// Choose when the fan turns itself off.
private struct TimerSheet: View {
    let selected: Int
    let pick: (Int) -> Void
    private let titles = ["No timer", "Turn off after 1 hour", "Turn off after 2 hours", "Turn off after 3 hours", "Turn off after 6 hours"]

    var body: some View {
        Themed { p in
            VStack(alignment: .leading, spacing: 0) {
                Text("Timer").font(.system(size: 24, weight: .light)).foregroundStyle(p.fg).padding(.horizontal, 4).padding(.bottom, 12)
                VStack(spacing: 0) {
                    ForEach(Array(titles.enumerated()), id: \.offset) { index, title in
                        Button { Haptics.tap(); pick(index) } label: {
                            HStack {
                                Text(title).font(.system(size: 16, weight: index == selected ? .medium : .regular)).foregroundStyle(p.fg)
                                Spacer()
                                if index == selected { Image(systemName: "checkmark").font(.system(size: 15, weight: .medium)).foregroundStyle(p.goldText) }
                            }
                            .padding(.horizontal, 16).frame(height: 52).contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(index == selected ? .isSelected : [])
                    }
                }
                .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(p.well))
                Text("The fan doesn’t report its timer, so the tile shows what this iPhone last asked for.")
                    .font(.system(size: 13)).foregroundStyle(p.muted).lineSpacing(2).padding(.horizontal, 4).padding(.top, 10)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 20).padding(.top, 28)
            .presentationDetents([.height(450)])
            .presentationBackground(p.ground)
            .presentationDragIndicator(.visible)
            .presentationCornerRadius(36)
        }
    }
}

// MARK: - Settings

private struct SettingsPage: View {
    @ObservedObject var store: FanStore
    @Binding var timerChoice: Int
    let close: () -> Void
    @AppStorage("animationPace") private var pace = 1.0
    @AppStorage(Haptics.key) private var hapticLevel = Haptics.level.rawValue
    @AppStorage(Appearance.key) private var appearanceRaw = Appearance.system.rawValue
    @AppStorage("shareDeviceName") private var shareName = true
    @AppStorage("lightBrightness") private var brightness = 100.0
    @State private var timerOpen = false
    @State private var connectOpen = false

    private var fan: NearbyFan? { store.selected }
    private var state: FanState? { fan?.state }
    private var ready: Bool { fan?.online == true && fan?.supported == true && store.pending == nil }
    private var chosenBrightness: Int { min(100, max(10, Int((brightness / 10).rounded()) * 10)) }

    /// Turning the light on also applies the chosen brightness, once the fan confirms the light is on.
    private func toggleLight() {
        let turnOn = store.nextLight()
        store.send(.light(turnOn))
        guard turnOn else { return }
        let level = chosenBrightness
        Task { @MainActor in
            for _ in 0..<20 {
                try? await Task.sleep(nanoseconds: 200_000_000)
                if store.pending == nil { break }
            }
            if store.selected?.state?.light == true { store.send(.brightness(level)) }
        }
    }

    var body: some View {
        Themed { p in
            VStack(spacing: 0) {
                topBar(p)
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        lightSection(p)
                        sleepSection(p)
                        appearanceSection(p)
                        connectionSection(p)
                        aboutSection(p)
                        CreditLine(size: 12).frame(maxWidth: .infinity).padding(.top, 28)
                    }
                    .padding(.horizontal, 20).padding(.bottom, 32)
                    .frame(maxWidth: 520).frame(maxWidth: .infinity)
                }
                .scrollDismissesKeyboard(.interactively)
            }
            .background(p.ground.ignoresSafeArea())
            .sheet(isPresented: $timerOpen) {
                TimerSheet(selected: timerChoice) { choice in
                    timerOpen = false
                    if ready { store.send(.timer(choice)); timerChoice = choice }
                }
            }
            .sheet(isPresented: $connectOpen) { ConnectSheet(store: store) { connectOpen = false } }
        }
    }

    private func topBar(_ p: Palette) -> some View {
        HStack(spacing: 16) {
            Button { Haptics.tap(); close() } label: {
                Image(systemName: "arrow.left").font(.system(size: 18)).foregroundStyle(p.fg)
                    .frame(width: 56, height: 56)
                    .background(Circle().fill(p.well))
                    .overlay(Circle().strokeBorder(p.hairline, lineWidth: 1))
            }
            .buttonStyle(Press()).accessibilityLabel("Back")
            Text("Settings").font(.system(size: 26, weight: .light)).foregroundStyle(p.fg)
            Spacer()
        }
        .padding(.horizontal, 20).padding(.top, 8).padding(.bottom, 4)
    }

    private func heading(_ p: Palette, _ text: String) -> some View {
        Text(text).font(.system(size: 13)).foregroundStyle(p.muted).padding(.top, 26).padding(.bottom, 8).padding(.leading, 4)
    }
    private func note(_ p: Palette, _ text: String) -> some View {
        Text(text).font(.system(size: 13)).foregroundStyle(p.muted).lineSpacing(2).padding(.horizontal, 4).padding(.top, 8)
    }

    @ViewBuilder private func lightSection(_ p: Palette) -> some View {
        heading(p, "Light")
        PillButton(p: p, icon: "lightbulb", title: "Light", on: state?.light == true, enabled: ready,
                   state: state.map { $0.light ? "On" : "Off" } ?? "Unknown") { toggleLight() }
            .padding(.bottom, 8)
        BrightnessPill(p: p, value: $brightness, enabled: ready) { store.send(.brightness(chosenBrightness)) }
        note(p, "Turn the light on or off, and drag to set how bright it is. The level is applied each time you turn the light on.")
    }

    @ViewBuilder private func sleepSection(_ p: Palette) -> some View {
        heading(p, "Sleep and timer")
        HStack(spacing: 8) {
            PillButton(p: p, icon: "moon", title: "Sleep", value: state.map { $0.sleep ? "On" : "Off" } ?? "—",
                       on: state?.sleep == true, warm: false, enabled: ready,
                       state: state.map { $0.sleep ? "On" : "Off" } ?? "Unknown") { store.send(.sleep(!(state?.sleep == true))) }
            PillButton(p: p, icon: "timer", title: "Timer", value: timerChoice > 0 ? ["", "1h", "2h", "3h", "6h"][timerChoice] : "Off",
                       on: timerChoice > 0, warm: false, enabled: ready,
                       state: timerChoice > 0 ? "Set to turn off after \(["", "1 hour", "2 hours", "3 hours", "6 hours"][timerChoice])" : "No timer set from this iPhone") { timerOpen = true }
        }
        note(p, "Sleep turns the fan’s sleep mode on or off. The timer turns the fan off after the time you choose.")
    }

    @ViewBuilder private func appearanceSection(_ p: Palette) -> some View {
        heading(p, "Appearance")
        Card(p: p) {
            Text("Theme").font(.system(size: 15)).foregroundStyle(p.fg).padding(.top, 10).padding(.bottom, 8)
            Segmented(p: p, titles: Appearance.allCases.map(\.title), selection: Binding(
                get: { Appearance.allCases.firstIndex { $0.rawValue == appearanceRaw } ?? 0 },
                set: { appearanceRaw = Appearance.allCases[$0].rawValue }))
            Text("Haptic feedback").font(.system(size: 15)).foregroundStyle(p.fg).padding(.top, 18).padding(.bottom, 8)
            Segmented(p: p, titles: Haptics.Level.allCases.map(\.title), selection: Binding(
                get: { hapticLevel },
                set: { hapticLevel = $0; Haptics.tap(Haptics.Level(rawValue: $0) ?? .light) }))
            Text("Fan animation speed").font(.system(size: 15)).foregroundStyle(p.fg).padding(.top, 18)
            Slider(value: $pace, in: 0.5...1.5, step: 0.1).tint(p.gold).padding(.bottom, 10)
                .accessibilityLabel("Animation pace")
        }
        note(p, "Automatic follows your iPhone. Haptics tap when you press a control and tick when the fan confirms. The animation speed only changes how the picture moves.")
    }

    @ViewBuilder private func connectionSection(_ p: Palette) -> some View {
        heading(p, "Connection")
        Card(p: p) {
            Toggle(isOn: $shareName) { Text("Share this iPhone’s name").font(.system(size: 15)).foregroundStyle(p.fg) }
                .tint(p.gold).frame(minHeight: 52)
            Button { Haptics.tap(); connectOpen = true } label: {
                HStack {
                    Text("Connect by IP address").font(.system(size: 15)).foregroundStyle(p.fg)
                    Spacer()
                    Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(p.muted)
                }.frame(minHeight: 52).contentShape(Rectangle())
            }.buttonStyle(.plain)
        }
        note(p, "Other Atom Control devices see your iPhone’s name only on the Wi-Fi where your fan is. Use the IP address when your fan isn’t found by itself.")
    }

    @ViewBuilder private func aboutSection(_ p: Palette) -> some View {
        heading(p, "About")
        Card(p: p) {
            HStack(spacing: 14) {
                Image(systemName: "fanblades.fill").font(.system(size: 26)).foregroundStyle(p.gold)
                    .frame(width: 52, height: 52)
                    .background(RoundedRectangle(cornerRadius: 13, style: .continuous).fill(p.well))
                VStack(alignment: .leading, spacing: 3) {
                    Text(AppInfo.name).font(.system(size: 17, weight: .medium)).foregroundStyle(p.fg)
                    Text(AppInfo.versionLine).font(.system(size: 14)).foregroundStyle(p.muted)
                }
            }.padding(.vertical, 10)
            KeyValue(p: p, key: "Developer", value: AppInfo.developer)
            Link(destination: AppInfo.supportURL) {
                HStack {
                    Text("Support").font(.system(size: 15)).foregroundStyle(p.fg)
                    Spacer(minLength: 8)
                    Text(AppInfo.supportEmail).font(.system(size: 15)).foregroundStyle(p.goldText).underline().lineLimit(1)
                }.frame(minHeight: 44)
            }
            KeyValue(p: p, key: "Works with", value: "Renesa Elite S1, S2, S3")
        }
        heading(p, "Privacy")
        Card(p: p) { Text(AppInfo.privacy).font(.system(size: 14)).foregroundStyle(p.fg).lineSpacing(2).padding(.vertical, 10) }
        note(p, AppInfo.disclaimer)
        note(p, AppInfo.copyright)
    }
}
