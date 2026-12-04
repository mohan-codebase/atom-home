import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

/// The control screen shared by iPhone and Mac: main screen, speed and timer cards, problem pages, sheets and Settings.

// MARK: - Look

private func rgb(_ r: Double, _ g: Double, _ b: Double) -> Color { Color(red: r / 255, green: g / 255, blue: b / 255) }

/// Obsidian with ivory controls (Dark) or ivory with ink controls (Light); champagne gold marks what is on.
/// Base, highlight, shade and text tones of each accent, for dark and light mode.
private let accentTones: [Accent: (dark: [Color], light: [Color])] = [
    .gold:     ([rgb(212, 178, 122), rgb(240, 220, 176), rgb(170, 130, 70), rgb(212, 178, 122)],
                [rgb(198, 162, 102), rgb(232, 208, 160), rgb(172, 134, 76), rgb(140, 104, 44)]),
    .rose:     ([rgb(226, 150, 142), rgb(246, 200, 192), rgb(184, 104, 98), rgb(226, 150, 142)],
                [rgb(214, 132, 124), rgb(240, 186, 178), rgb(176, 96, 90), rgb(160, 72, 66)]),
    .sage:     ([rgb(150, 190, 150), rgb(200, 226, 196), rgb(98, 142, 100), rgb(150, 190, 150)],
                [rgb(128, 170, 128), rgb(186, 214, 182), rgb(88, 130, 90), rgb(66, 112, 70)]),
    .lavender: ([rgb(176, 160, 232), rgb(214, 204, 250), rgb(126, 108, 196), rgb(176, 160, 232)],
                [rgb(156, 138, 220), rgb(204, 192, 244), rgb(112, 94, 186), rgb(98, 78, 176)]),
    .silver:   ([rgb(196, 200, 208), rgb(236, 238, 242), rgb(140, 146, 156), rgb(196, 200, 208)],
                [rgb(168, 174, 184), rgb(220, 224, 230), rgb(122, 128, 140), rgb(86, 92, 104)]),
]

struct Palette {
    let dark: Bool
    var accent: Accent = .gold
    /// The picked colour when `accent` is `.custom`.
    var custom = ""
    private var tones: [Color] {
        if accent == .custom { return CustomAccent.tones(custom, dark: dark).map { rgb($0.r, $0.g, $0.b) } }
        let t = accentTones[accent] ?? accentTones[.gold]!; return dark ? t.dark : t.light
    }
    var fg: Color { dark ? rgb(246, 241, 233) : rgb(23, 25, 29) }
    /// Drawn on a solid `fg` control.
    var onFg: Color { dark ? rgb(12, 14, 17) : rgb(244, 239, 231) }
    var muted: Color { dark ? rgb(150, 146, 139) : rgb(112, 107, 99) }
    /// The accent (gold unless changed in Settings). The names stay "gold" from when it was the only one.
    var gold: Color { tones[0] }
    var goldHi: Color { tones[1] }
    var goldLo: Color { tones[2] }
    var goldText: Color { tones[3] }
    var onGold: Color { rgb(23, 25, 29) }
    var card: Color { dark ? Color.white.opacity(0.06) : Color.white.opacity(0.72) }
    var well: Color { fg.opacity(0.07) }
    var hairline: Color { fg.opacity(dark ? 0.14 : 0.12) }
    var hub: Color { dark ? rgb(12, 14, 17) : rgb(241, 236, 228) }
    var green: Color { rgb(48, 209, 88) }
    /// Boost: one solid ice blue instead of champagne gold, so full power looks different at a glance.
    var boost: Color { dark ? rgb(120, 190, 255) : rgb(36, 120, 210) }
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
    @AppStorage(Accent.key) private var accentRaw = Accent.gold.rawValue
    @AppStorage(Accent.customKey) private var customHex = ""
    @ViewBuilder var content: (Palette) -> Content
    var body: some View {
        let appearance = Appearance(rawValue: raw) ?? .system
        content(Palette(dark: (appearance.scheme ?? system) == .dark, accent: Accent(rawValue: accentRaw) ?? .gold, custom: customHex))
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
                Image(systemName: icon).font(.system(size: 18, weight: .medium))
                    .frame(width: 50, height: 50)
                    .overlay(Circle().strokeBorder(ink.opacity(0.28), lineWidth: 1))
                Text(title).font(.system(size: 17, weight: .medium)).lineLimit(1).minimumScaleFactor(0.8)
                Spacer(minLength: 0)
                if let value { Text(value).font(.system(size: 15, weight: .medium)).lineLimit(1).fixedSize() }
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

/// The round Power button: brushed champagne with a soft glow when the fan is on, smoked glass when it is off.
struct PowerButton: View {
    let p: Palette
    var on = false
    var boost = false
    var enabled = true
    var state: String
    let action: () -> Void
    var body: some View {
        Button { Haptics.tap(); action() } label: {
            Image(systemName: "power").font(.system(size: 28, weight: .medium))
                .foregroundStyle(on ? (boost && !p.dark ? Color.white : p.onGold) : p.fg)
                .frame(width: 76, height: 76)
                .background(Circle().fill(on ? (boost ? AnyShapeStyle(p.boost) : AnyShapeStyle(p.gold)) : AnyShapeStyle(p.dark ? Color.white.opacity(0.07) : Color.black.opacity(0.06))))
                .overlay(Circle().strokeBorder(on ? Color.white.opacity(0.35) : p.hairline, lineWidth: 1))
                .shadow(color: on ? (boost ? p.boost : p.goldLo).opacity(0.45) : .clear, radius: 16, y: 6)
                .contentShape(Circle())
        }
        .buttonStyle(Press())
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.45)
        .animation(.easeInOut(duration: 0.2), value: on)
        .accessibilityLabel("Power")
        .accessibilityValue(state)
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
            Text(key).font(.system(size: 15, weight: .medium)).foregroundStyle(p.fg)
            Spacer(minLength: 8)
            Text(value).font(.system(size: 15, weight: .medium)).foregroundStyle(p.muted).lineLimit(1).truncationMode(.middle)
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
                Text(title).font(.system(size: 14, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.8)
                    .foregroundStyle(index == selection ? p.onFg : p.fg)
                    .frame(maxWidth: .infinity, minHeight: 38)
                    .background(RoundedRectangle(cornerRadius: 15, style: .continuous).fill(index == selection ? p.fg : .clear))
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

// MARK: - Fan and speed dial

/// The fan, turning at the reported speed. While it is off the blades can be spun with a finger (visual only).
struct FanMark: View {
    let p: Palette
    let running: Bool
    var speed = 1
    var light = false
    var size: CGFloat = 84
    /// Full power: copper blades and a warm glow.
    var boost = false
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
                let shades = boost ? [p.boost, p.boost] : running ? [p.gold, p.gold] : [p.gold.opacity(0.4), p.gold.opacity(0.4)]   // one flat colour, like the arc and Power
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
            Circle().fill(boost ? p.boost : running ? p.gold : p.gold.opacity(0.5)).frame(width: size * 0.075, height: size * 0.075)
        }
        .frame(width: size, height: size)
        .background {
            // The warm glow while the light is on spills past the fan without taking any room.
            Circle().fill(RadialGradient(colors: [(boost ? p.boost : p.gold).opacity(light ? 0.45 : boost ? 0.22 : 0), .clear], center: .center, startRadius: 2, endRadius: size * 0.95))
                .frame(width: size * 2, height: size * 2)
                .animation(.easeInOut(duration: 1.0), value: light || boost)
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

/// What Boost adds to the dial: a faint copper halo that breathes slowly, and a soft light that glides round the arc.
/// With Reduce Motion on, only the still halo is shown.
struct BoostEffects: View {
    let p: Palette
    let r: CGFloat
    var still = false
    var body: some View {
        if still {
            Circle().stroke(p.boost.opacity(0.14), lineWidth: 6).blur(radius: 8).frame(width: r * 2 + 12, height: r * 2 + 12)
        } else {
            TimelineView(.animation(minimumInterval: 1 / 30)) { timeline in
                let t = timeline.date.timeIntervalSinceReferenceDate
                let breath = 0.5 + 0.5 * sin(t * 1.5)
                let sweep = (t.truncatingRemainder(dividingBy: 2.6)) / 2.6
                ZStack {
                    Circle().stroke(p.boost.opacity(0.08 + 0.1 * breath), lineWidth: 6)
                        .blur(radius: 8).frame(width: r * 2 + 12, height: r * 2 + 12)
                    Circle().trim(from: 0.7 * sweep, to: 0.7 * sweep + 0.05)
                        .stroke(Color.white.opacity(0.55), style: StrokeStyle(lineWidth: 2, lineCap: .round))
                        .rotationEffect(.degrees(135)).frame(width: r * 2, height: r * 2)
                }
            }
            .allowsHitTesting(false)
        }
    }
}

/// A capsule with six dots (1 to 5, then Boost), filled up to a white knob at the current speed.
struct SpeedTrack: View {
    let p: Palette
    let target: Int
    let accent: Color
    let width: CGFloat
    var animation: Animation = .default
    /// How many stops: six for speed (1 to 5, Boost), five for the timer.
    var count = 6
    static let height: CGFloat = 44
    static let inset: CGFloat = 22

    static func x(of stop: Int, width: CGFloat, count: Int = 6) -> CGFloat { inset + CGFloat(stop - 1) * (width - 2 * inset) / CGFloat(count - 1) }
    static func stop(at x: CGFloat, width: CGFloat, count: Int = 6) -> Int {
        min(count, max(1, Int(((x - inset) / ((width - 2 * inset) / CGFloat(count - 1))).rounded()) + 1))
    }

    var body: some View {
        let knob = Self.x(of: max(target, 1), width: width, count: count)
        ZStack(alignment: .leading) {
            Capsule().fill(p.fg.opacity(p.dark ? 0.08 : 0.07))
                .overlay(Capsule().strokeBorder(p.hairline, lineWidth: 1))
            Capsule().fill(accent)
                .frame(width: target >= 1 ? knob + Self.inset : 0)
                .opacity(target >= 1 ? 1 : 0)
                .animation(animation, value: target)
            ForEach(1...count, id: \.self) { stop in
                Circle().fill(stop <= target ? Color.white.opacity(0.6) : p.fg.opacity(0.32))
                    .frame(width: 5, height: 5)
                    .position(x: Self.x(of: stop, width: width, count: count), y: Self.height / 2)
            }
            Circle().fill(Color.white).frame(width: 34, height: 34)
                .shadow(color: .black.opacity(0.3), radius: 4, y: 2)
                .position(x: knob, y: Self.height / 2)
                .opacity(target >= 1 ? 1 : 0)
                .animation(animation, value: target)
        }
        .frame(width: width, height: Self.height)
        .accessibilityHidden(true)   // the dial above already offers the speed to VoiceOver
    }
}

/// The straight speed slider, raised from the arrow under the dial: a card at the foot of the screen with the fan turning
/// at the chosen speed, the speed's name, a dotted track labelled 1 to Boost, and Done. Slide or tap a dot; the speed is
/// sent when the finger lifts. Tap outside, swipe the card down or press Done to close it.
struct SpeedPanel: View {
    let p: Palette
    let level: Int
    let pending: Int
    let accent: Color
    let enabled: Bool
    var running = false
    let onPick: (Int) -> Void
    let close: () -> Void
    @State private var drag: Int?
    @State private var pull: CGFloat = 0

    private func name(_ stop: Int) -> String { stop == 0 ? "Off" : stop == 6 ? "Boost" : "Speed \(stop)" }
    private func hint(_ stop: Int) -> String {
        switch stop {
        case 0: return "The fan is off. Choose a speed to turn it on."
        case 1, 2: return "Gentle breeze, quiet for sleeping"
        case 3, 4: return "Steady airflow for everyday comfort"
        case 5: return "Strong airflow"
        default: return "Full power, for the quickest cool-down"
        }
    }

    var body: some View {
        let waiting = pending > 0 && pending != level
        let target = drag ?? (waiting ? pending : level)
        GeometryReader { geo in
            let width = min(geo.size.width - 40 - 48, 360)
            ZStack(alignment: .bottom) {
                // The backdrop is drawn past the safe area without changing the layout, so the card keeps its place.
                Color.clear
                    .background(Rectangle().fill(.ultraThinMaterial).ignoresSafeArea())
                    .overlay(Color.black.opacity(p.dark ? 0.3 : 0.1).ignoresSafeArea())
                    .contentShape(Rectangle())
                    .onTapGesture { close() }
                    .accessibilityLabel("Close speed slider").accessibilityAddTraits(.isButton)
                VStack(spacing: 0) {
                    Capsule().fill(p.fg.opacity(0.25)).frame(width: 36, height: 5).padding(.top, 10)
                    HStack(spacing: 16) {
                        FanMark(p: p, running: running || drag != nil, speed: max(target, 1), size: 76, boost: accent == p.boost)
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Fan speed").font(.system(size: 13, weight: .medium)).tracking(0.5).foregroundStyle(p.muted)
                            Text(name(target)).font(.system(size: 30, weight: .regular)).foregroundStyle(p.fg)
                                .contentTransition(.numericText()).animation(.easeInOut(duration: 0.15), value: target)
                            Text(hint(target)).font(.system(size: 13, weight: .medium)).foregroundStyle(p.muted).lineLimit(2)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.top, 30)
                    .contentShape(Rectangle())
                    // Swipe the top of the card down to close it (the track below keeps its own drag).
                    .gesture(DragGesture()
                        .onChanged { pull = $0.translation.height }
                        .onEnded { value in
                            if value.translation.height > 80 { close() }
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) { pull = 0 }
                        })
                    SpeedTrack(p: p, target: target, accent: accent, width: width,
                               animation: drag != nil ? .interactiveSpring(response: 0.12, dampingFraction: 0.9) : .spring(response: 0.3, dampingFraction: 0.85))
                        .contentShape(Capsule())
                        .gesture(DragGesture(minimumDistance: 0)
                            .onChanged { value in
                                guard enabled else { return }
                                let next = SpeedTrack.stop(at: value.location.x, width: width)
                                if next != drag { drag = next; Haptics.tap() }
                            }
                            .onEnded { _ in
                                guard enabled, let chosen = drag else { drag = nil; return }
                                if chosen != level { onPick(chosen) }
                                drag = nil
                            })
                        .opacity(enabled ? 1 : 0.5)
                        .padding(.top, 40)
                        .accessibilityElement()
                        .accessibilityLabel("Fan speed")
                        .accessibilityValue(name(level))
                        .accessibilityAdjustableAction { direction in
                            guard enabled else { return }
                            let current = max(level, 1)
                            if direction == .increment, current < 6 { onPick(current + 1) }
                            if direction == .decrement, current > 1 { onPick(current - 1) }
                        }
                    // Each stop named under its dot.
                    ZStack {
                        ForEach(1...6, id: \.self) { stop in
                            Text(stop == 6 ? "Boost" : "\(stop)")
                                .font(.system(size: 12, weight: stop == target ? .bold : .medium))
                                .foregroundStyle(stop == target ? p.fg : p.muted)
                                .fixedSize()
                                .position(x: SpeedTrack.x(of: stop, width: width), y: 9)
                                .onTapGesture {
                                    guard enabled, stop != level else { return }
                                    Haptics.tap(); onPick(stop)
                                }
                        }
                    }
                    .frame(width: width, height: 18)
                    .padding(.top, 14)
                    .accessibilityHidden(true)
                    Button { Haptics.tap(); close() } label: {
                        Text("Done").font(.system(size: 16, weight: .semibold)).foregroundStyle(p.onFg)
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(Capsule().fill(p.fg))
                    }
                    .buttonStyle(Press())
                    .padding(.top, 40)
                }
                .padding(.horizontal, 24).padding(.bottom, 28)
                .frame(width: width + 48)
                .background(RoundedRectangle(cornerRadius: 32, style: .continuous).fill(p.dark ? Color(white: 0.11) : Color.white))
                .overlay(RoundedRectangle(cornerRadius: 32, style: .continuous).strokeBorder(p.hairline, lineWidth: 1))
                .shadow(color: .black.opacity(0.35), radius: 24, y: 8)
                .offset(y: max(0, pull))
                .padding(.bottom, 12)
            }
            .frame(width: geo.size.width, height: geo.size.height)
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
    /// The fan is at Boost: the same decision the fan picture and the Power button use, so all three turn blue together.
    var boostMode = false
    var onOpenSlider: () -> Void = {}
    /// The arrow in the gap at the foot of the arc. The menu-bar panel hides it and puts Power there instead.
    var showsSliderButton = true
    let onPick: (Int) -> Void
    @State private var drag: Int?
    @State private var active = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private func angle(_ stop: Double) -> Double { 135 + (stop - 1) * 54 }

    var body: some View {
        GeometryReader { geo in
            let size = min(geo.size.width, geo.size.height)
            let band: CGFloat = 8   // a slim version of the straight slider
            let r = size / 2 - band / 2 - 4
            let center = CGPoint(x: geo.size.width / 2, y: geo.size.height / 2)
            let trackY = center.y + r * 0.72
            // The knob follows the finger, then stays on the chosen stop (with a ring) until the fan answers, instead of
            // snapping back to the old speed for the second the fan takes to reply.
            let waiting = pending > 0 && pending != level
            let target = drag ?? (waiting ? pending : level)
            let unconfirmed = drag != nil || waiting
            let follow: Animation = drag != nil ? .interactiveSpring(response: 0.12, dampingFraction: 0.9) : .spring(response: 0.3, dampingFraction: 0.85)
            // Boost (confirmed by the fan, not just dragged to) turns the dial molten copper and brings it to life.
            let boost = boostMode && target == 6 && !unconfirmed
            let accent = boost ? p.boost : p.gold
            ZStack {
                Circle().fill(RadialGradient(colors: [accent.opacity(running ? 0.22 : 0.07), .clear], center: .center, startRadius: 0, endRadius: r * 1.15))
                    .frame(width: r * 2.3, height: r * 2.3)
                    .frame(width: geo.size.width, height: geo.size.height)   // the glow spills out without making the stack bigger,
                    .animation(.easeInOut(duration: 0.6), value: boost)    // which would shift the dots and the arrow off the ring
                if boost {
                    BoostEffects(p: p, r: r, still: reduceMotion)
                        .frame(width: geo.size.width, height: geo.size.height)
                        .transition(.opacity)
                }
                // The ring is the straight slider bent round: a thick track with a hairline edge, filled up to the knob,
                // with a dot at each of the six stops.
                Circle().trim(from: 0, to: 0.75)
                    .stroke(p.hairline, style: StrokeStyle(lineWidth: band + 2, lineCap: .round))
                    .rotationEffect(.degrees(135)).frame(width: r * 2, height: r * 2)
                Circle().trim(from: 0, to: 0.75)
                    .stroke(p.dark ? Color(white: 0.16) : Color(white: 0.9), style: StrokeStyle(lineWidth: band, lineCap: .round))
                    .rotationEffect(.degrees(135)).frame(width: r * 2, height: r * 2)
                Circle().trim(from: 0, to: target >= 1 ? 0.75 * CGFloat(target - 1) / 5 + 0.0001 : 0)
                    .stroke(AngularGradient(colors: [accent.opacity(0.35), accent.opacity(0.75), accent],
                                            center: .center, startAngle: .degrees(0),
                                            endAngle: .degrees(max(2, 270 * Double(max(target, 1) - 1) / 5))),
                            style: StrokeStyle(lineWidth: band, lineCap: .round))
                    .shadow(color: accent.opacity(0.85), radius: drag == nil ? 7 : 3)   // a lighter glow while the finger moves
                    .rotationEffect(.degrees(135)).frame(width: r * 2, height: r * 2)
                    .opacity(target >= 1 ? 1 : 0)
                    .animation(follow, value: target)
                ForEach(1...6, id: \.self) { stop in
                    Circle().fill(stop <= target ? Color.white.opacity(0.65) : p.fg.opacity(0.32))
                        .frame(width: 3, height: 3)
                        .position(point(stop, r, center))
                        .animation(follow, value: target)
                }
                // In the gap at the foot of the arc: opens the straight speed slider.
                if showsSliderButton {
                Button { Haptics.tap(); onOpenSlider() } label: {
                    Image(systemName: "chevron.up").font(.system(size: 22, weight: .bold)).foregroundStyle(p.fg)
                        .frame(width: 56, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(Press())
                .disabled(!enabled).opacity(enabled ? 1 : 0.4)
                .position(x: center.x, y: trackY)
                .accessibilityLabel("Show speed slider")
                }
                Circle().fill(RadialGradient(colors: [Color.white, Color.white, accent.opacity(0.55)], center: UnitPoint(x: 0.4, y: 0.35),
                                             startRadius: 0, endRadius: drag == nil ? 14 : 16))
                    .frame(width: drag == nil ? 24 : 28, height: drag == nil ? 24 : 28)
                    .overlay(Circle().strokeBorder(Color.white.opacity(0.9), lineWidth: 1))
                    .shadow(color: accent.opacity(0.9), radius: drag == nil ? 10 : 6)
                    .shadow(color: .black.opacity(0.3), radius: 3, y: 2)
                    .offset(x: r)
                    .rotationEffect(.degrees(angle(Double(max(target, 1)))))
                    .opacity(target >= 1 ? 1 : 0)
                    .animation(follow, value: target)
                VStack(spacing: 4) {
                    Text(numeral(target)).font(.system(size: numeral(target).count > 1 ? min(50, r * 0.36) : min(112, r * 0.8), weight: .thin))
                        .foregroundStyle(unconfirmed ? p.fg.opacity(0.6) : p.fg)   // dimmed until the fan confirms it
                        .lineLimit(1).minimumScaleFactor(0.5)
                        .contentTransition(.numericText())
                        .animation(drag == nil ? .easeInOut(duration: 0.2) : nil, value: numeral(target))
                    if let caption = caption(target) {
                        Text(boost ? "Full power" : caption).font(.system(size: 12, weight: .medium)).tracking(2.4).foregroundStyle(boost ? p.boost.opacity(0.9) : p.muted)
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
                        if showsSliderButton && abs(dx) < 34 && abs(value.startLocation.y - trackY) < 26 { return }   // the arrow is a button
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

// MARK: - Connecting

/// Shown from the moment the app opens until the fan answers (a few seconds at most): the launch screen's fan, now
/// turning, with what is happening under it. Its fan sits where the launch screen's does, so the two follow on seamlessly.
struct ConnectingView: View {
    let p: Palette
    let name: String?
    var body: some View {
        ZStack {
            p.ground
            FanMark(p: p, running: true, speed: 2, light: false, size: 96)
            VStack(spacing: 8) {
                Text("Connecting…").font(.system(size: 22, weight: .regular)).foregroundStyle(p.fg)
                Text(name.map { "to \($0)" } ?? "Looking for your fan on this Wi-Fi").font(.system(size: 13, weight: .medium)).tracking(0.5).foregroundStyle(p.muted)
            }
            .offset(y: 110)
        }
        .ignoresSafeArea()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(name.map { "Connecting to \($0)" } ?? "Looking for your fan")
    }
}

// MARK: - Problem page

/// Shown full screen when there is no fan to control: none found yet, the fan stopped answering, or a fan this app can't
/// control. Says what is wrong, what to check, and offers the one useful action.
struct ProblemPage: View {
    enum Kind { case searching, offline, unsupported }
    let p: Palette
    let kind: Kind
    let name: String?
    let title: String
    let message: String
    let busy: Bool
    let primary: (String, () -> Void)?
    let secondary: (String, () -> Void)?
    let openSettings: () -> Void

    private var tips: [(String, String)] {
        switch kind {
        case .searching: return [("power", "Fan switched on at the wall"), ("wifi", "\(deviceName) on the same Wi-Fi as the fan"), ("checkmark.shield", "Local Network allowed for Atom Control")]
        case .offline: return [("power", "Fan switched on at the wall"), ("wifi", "\(deviceName) on the same Wi-Fi as the fan"), ("arrow.clockwise", "Router not restarting")]
        case .unsupported: return []
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            Text(name ?? "Atom Control").font(.system(size: 17, weight: .medium)).foregroundStyle(p.muted).padding(.top, 24)
            Spacer(minLength: 16)
            ZStack {
                Circle().fill(p.fg.opacity(0.05)).frame(width: 132, height: 132)
                Circle().strokeBorder(p.hairline, lineWidth: 1).frame(width: 132, height: 132)
                switch kind {
                case .searching: FanMark(p: p, running: true, speed: 1, size: 72)
                case .offline: Image(systemName: "wifi.slash").font(.system(size: 44, weight: .regular)).foregroundStyle(p.muted)
                case .unsupported: Image(systemName: "exclamationmark.triangle").font(.system(size: 44, weight: .regular)).foregroundStyle(p.gold)
                }
            }
            Text(title).font(.system(size: 30, weight: .regular)).foregroundStyle(p.fg).multilineTextAlignment(.center).padding(.top, 28)
            Text(message).font(.system(size: 15, weight: .medium)).foregroundStyle(p.muted).multilineTextAlignment(.center).lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true).padding(.top, 10).padding(.horizontal, 12)
            if !tips.isEmpty {
                VStack(alignment: .leading, spacing: 14) {
                    ForEach(tips, id: \.1) { icon, tip in
                        HStack(spacing: 14) {
                            Image(systemName: icon).font(.system(size: 15, weight: .medium)).foregroundStyle(p.gold).frame(width: 22)
                            Text(tip).font(.system(size: 15, weight: .medium)).foregroundStyle(p.fg)
                        }
                    }
                }
                .padding(20)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(p.card))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(p.hairline, lineWidth: 1))
                .padding(.top, 28)
            }
            Spacer(minLength: 16)
            if let primary {
                Button { Haptics.tap(); primary.1() } label: {
                    HStack(spacing: 10) {
                        if busy { ProgressView().tint(p.onFg) }
                        Text(primary.0).font(.system(size: 16, weight: .semibold))
                    }
                    .foregroundStyle(p.onFg).frame(maxWidth: .infinity, minHeight: 54)
                    .background(Capsule().fill(p.fg))
                }
                .buttonStyle(Press()).disabled(busy)
            }
            if let secondary {
                Button { Haptics.tap(); secondary.1() } label: {
                    Text(secondary.0).font(.system(size: 16, weight: .semibold)).foregroundStyle(p.fg)
                        .frame(maxWidth: .infinity, minHeight: 54)
                        .background(Capsule().fill(p.well))
                        .overlay(Capsule().strokeBorder(p.hairline, lineWidth: 1))
                }
                .buttonStyle(Press()).padding(.top, 10)
            }
            Button { Haptics.tap(); openSettings() } label: {
                Text("Settings").font(.system(size: 15, weight: .medium)).tracking(1.2).foregroundStyle(p.fg)
                    .padding(.horizontal, 28).frame(minHeight: 48).contentShape(Rectangle())
            }
            .buttonStyle(Press()).padding(.top, 12)
        }
        .padding(.horizontal, 24).padding(.bottom, 8)
        .frame(maxWidth: 480).frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(p.ground.ignoresSafeArea())
    }
}

// MARK: - Main screen

struct MobileView: View {
    @ObservedObject var store: FanStore
    @State private var settings = false
    @State private var connecting = false
    @State private var showDevices = false
    @State private var sliderOpen = false
    private var fan: NearbyFan? { store.selected }
    private var state: FanState? { fan?.state }
    /// Controls stay usable while a command waits for the fan: a new press replaces it.
    private var ready: Bool { fan?.online == true && fan?.supported == true }

    private var title: String {
        guard let fan else { return "Atom Control" }
        if fan.manual { return "Fan at \(fan.ip)" }
        return "Renesa Elite"   // the model (S1, S2, S3) is in the fan details sheet
    }
    /// The fan's state as it may be shown now: only a report heard while listening. An older one is "last known".
    private var live: Bool { store.isLive(fan) }
    /// While connecting (the first seconds, the fan usually answers within one) its last state is shown as is, so the
    /// screen is ready the moment the app opens; after that an unconfirmed state is only "last known".
    /// The fan's state as shown: its live report, or (while it is reachable) its last known one, dimmed until it reports.
    private var known: FanState? { live || fan?.online == true ? state : nil }
    /// Shown at full strength: a live report, or the first seconds while the fan is answering.
    private var confirmed: Bool { live || starting }
    private var level: Int { guard let known, known.power else { return 0 }; return known.speed }
    private var pendingSpeed: Int { if case .speed(let value) = store.pending { return value }; return 0 }
    private var glyph: String {
        guard fan != nil else { return "" }
        guard let known else { return "—" }
        guard known.power else { return "Off" }
        return known.speed == 6 ? "Boost" : "\(known.speed)"
    }
    private var running: Bool { fan?.online == true && known?.power == true }
    /// Power shows what was just asked at once, like the switches, and settles on the fan's report.
    private var powerShown: Bool { if case .power(let on) = store.pending { return on }; return known?.power == true }
    /// Boost colours for the dial, the fan and Power alike.
    private var boostMode: Bool { running && known?.speed == 6 }
    /// A report from before this app started listening: say what it was and how to get the fan's real state.
    private var staleNote: String? {
        guard !starting, let fan, fan.online, let state, !live, let date = fan.stateDate else { return nil }
        let what = !state.power ? "off" : state.speed == 6 ? "on Boost" : "on speed \(state.speed)"
        return "Last known: \(what), \(FanStore.age(store.now.timeIntervalSince(date))). It updates as soon as the fan reports."
    }
    private var message: String? {
        store.pending != nil ? nil : [store.discoveryError ?? store.notice].compactMap { $0 }.first { $0 != store.stateDetail }
    }
    private var lastChange: String? {
        guard let date = fan?.stateDate else { return nil }
        let via = fan?.stateVia.map { " · from \($0)" } ?? ""
        return "Changed \(FanStore.age(store.now.timeIntervalSince(date)))\(via)"
    }
    /// The first seconds after opening: the fan usually answers within one, so say "Connecting" rather than show a problem.
    private var starting: Bool { store.now.timeIntervalSince(store.listeningSince) < 3 }
    /// The first seconds after the app was opened from scratch (not back from the background): the Connecting page
    /// continues the launch screen until the fan answers.
    private var freshOpen: Bool { starting && store.listeningSince.timeIntervalSince(store.launchedAt) < 1 }
    private enum Problem { case none, searching, offline, unsupported }
    private var problem: Problem {
        guard let fan else { return starting ? .none : .searching }
        if !fan.online { return .offline }
        if !fan.supported && !fan.series.isEmpty { return .unsupported }
        return .none
    }

    var body: some View {
        Themed { p in
            ZStack {
                screen(p)
                if problem != .none && !(freshOpen && !live) {
                    problemPage(p).transition(.opacity)
                }
                if sliderOpen {
                    SpeedPanel(p: p, level: level, pending: pendingSpeed, accent: boostMode ? p.boost : p.gold, enabled: ready, running: running,
                               onPick: { store.send(.speed($0)) }, close: { sliderOpen = false })
                        .transition(.opacity.combined(with: .move(edge: .bottom)))
                }
                if freshOpen && !live {
                    ConnectingView(p: p, name: fan == nil ? nil : title).transition(.opacity)
                }
            }
            .animation(.easeOut(duration: 0.25), value: freshOpen && !live)
            .animation(.easeInOut(duration: 0.3), value: problem)
            .animation(.spring(response: 0.35, dampingFraction: 0.86), value: sliderOpen)
                .background(p.ground.ignoresSafeArea())
                .modifier(SettingsPresenter(isPresented: $settings) { SettingsPage(store: store) { settings = false } })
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
                .task(id: store.notice) {
                    guard let note = store.notice else { return }
                    try? await Task.sleep(nanoseconds: 6_000_000_000)
                    if store.notice == note { store.notice = nil }
                }
                .onAppear { store.start() }
                #if os(macOS)
                .background(MacKeys(enabled: !settings && !connecting && !showDevices, ready: ready, level: level,
                                    escape: { if sliderOpen { sliderOpen = false } else if settings { settings = false } },
                                    power: { store.send(.power(store.nextPower())) },
                                    light: { store.send(.light(store.nextLight())) },
                                    speed: { store.send(.speed($0)) }))
                .onReceive(NotificationCenter.default.publisher(for: .openAtomSettings)) { _ in sliderOpen = false; settings = true }
                #endif
        }
    }

    private func screen(_ p: Palette) -> some View {
        GeometryReader { geo in
            let dialHeight = min(max(geo.size.height - 96 - 100 - 40 - 150 - 24, 230), 400)
            VStack(spacing: 0) {
                header(p).padding(.top, 14)
                FanMark(p: p, running: running, speed: known?.speed ?? 1, light: known?.light == true, size: 84, boost: boostMode)
                    .padding(.top, 8)
                SpeedDial(p: p, level: level, pending: pendingSpeed, glyph: glyph, running: running, enabled: ready, boostMode: boostMode, onOpenSlider: { sliderOpen = true }) { store.send(.speed($0)) }
                    .frame(height: dialHeight)
                    .opacity((fan == nil ? 0.4 : (ready || store.pending != nil ? 1 : 0.5)) * (confirmed ? 1 : 0.55))
                    .padding(.top, 28)   // a little lower, so the dial sits in the middle of the screen
                detail(p).padding(.top, 6)
                Spacer(minLength: 8)
                PowerButton(p: p, on: powerShown, boost: boostMode, enabled: ready,
                            state: known.map { $0.power ? "On" : "Off" } ?? "Unknown") { store.send(.power(store.nextPower())) }
                    .opacity(confirmed ? 1 : 0.6)
                Button { Haptics.tap(); settings = true } label: {
                    Text("Settings").font(.system(size: 15, weight: .medium)).tracking(1.2).foregroundStyle(p.fg)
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
                Text(title).font(.system(size: 38, weight: .light)).foregroundStyle(p.fg)
                    .lineLimit(1).minimumScaleFactor(0.6)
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

    /// Under the dial: whether this iPhone hears the fan and how many devices use it. Tapping it opens those devices.
    private func connectionLine(_ p: Palette) -> some View {
        Button {
            Haptics.tap()
            if fan == nil { connecting = true } else { showDevices = true }
        } label: {
            HStack(spacing: 8) {
                Circle().fill(dotColor(p)).frame(width: 8, height: 8)
                Text(starting && !live ? "Connecting…" : store.connectionSummary).font(.system(size: 13, weight: .medium)).tracking(0.5).foregroundStyle(p.muted).lineLimit(1)
            }
            .frame(minHeight: 32).padding(.horizontal, 12).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityHint(fan == nil ? "Connect to your fan" : "Shows the fan and the devices connected to it")
    }

    @ViewBuilder private func detail(_ p: Palette) -> some View {
        VStack(spacing: 6) {
            connectionLine(p)
            if starting && !live {
                EmptyView()
            } else if store.pending != nil, let line = store.statusLine {
                Text(line)
            } else if let staleNote {
                Text(staleNote)
            } else if let line = store.statusLine {
                Text(line)
            }
            if let message {
                Text(message).foregroundStyle(p.goldText).fontWeight(.semibold)
            }
        }
        .font(.system(size: 12, weight: .medium)).tracking(0.5).foregroundStyle(p.muted)
        .multilineTextAlignment(.center).lineLimit(4)
        .frame(maxWidth: .infinity).padding(.horizontal, 8)
        .animation(.easeInOut(duration: 0.2), value: store.statusLine)
    }

    /// No fan, fan offline, or a fan this app can't control: a full page that says what is wrong and offers the one useful action.
    private func problemPage(_ p: Palette) -> some View {
        let kind: ProblemPage.Kind = problem == .searching ? .searching : problem == .offline ? .offline : .unsupported
        let primary: (String, () -> Void)?
        let secondary: (String, () -> Void)?
        switch kind {
        case .searching:
            primary = ("Enter IP address", { connecting = true }); secondary = nil
        case .offline:
            primary = (store.reconnecting ? "Reconnecting…" : "Reconnect", { store.reconnect() })
            secondary = ("Enter IP address", { connecting = true })
        case .unsupported:
            primary = store.fans.count > 1 ? ("Choose another fan", { showDevices = true }) : nil
            secondary = nil
        }
        return ProblemPage(p: p, kind: kind, name: fan == nil ? nil : title, title: bannerTitle, message: bannerText,
                           busy: store.reconnecting, primary: primary, secondary: secondary) { settings = true }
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
        case .searching: return "Searching this Wi-Fi. Your fan appears here by itself as soon as it answers."
        case .offline: return "Your fan stopped answering. Last heard \(FanStore.age(store.now.timeIntervalSince(fan?.lastSeen ?? Date())))."
        default: return "Atom Control works with Renesa Elite S1, S2 and S3. This one reports series \(fan?.series ?? "?")."
        }
    }
}

// MARK: - Platform differences

#if os(macOS)
let deviceName = "Mac"
let deviceIcon = "laptopcomputer"
#else
let deviceName = "iPhone"
let deviceIcon = "iphone"
#endif

/// Settings covers the whole screen: a full-screen cover on iPhone, a sheet the size of the window on the Mac.
struct SettingsPresenter<Page: View>: ViewModifier {
    @Binding var isPresented: Bool
    @ViewBuilder var page: () -> Page
    func body(content: Content) -> some View {
        #if os(iOS)
        content.fullScreenCover(isPresented: $isPresented, content: page)
        #else
        content.overlay {
            if isPresented { page().transition(.move(edge: .trailing).combined(with: .opacity)) }
        }
        .animation(.easeInOut(duration: 0.25), value: isPresented)
        #endif
    }
}

extension View {
    /// Mac sheets size to their content, so give them a phone-like size there.
    func macSheetFrame() -> some View {
        #if os(macOS)
        return frame(width: 400, height: 520)
        #else
        return self
        #endif
    }

    /// The number pad for an IP address on iPhone; the Mac has a keyboard.
    func decimalPad() -> some View {
        #if os(iOS)
        return keyboardType(.decimalPad)
        #else
        return self
        #endif
    }
}

#if os(macOS)
extension Notification.Name {
    /// Asks the main window to show its Settings page (the app menu's Settings…, ⌘, and the menu bar panel).
    static let openAtomSettings = Notification.Name("openAtomSettings")
}

/// Mac keyboard control: Space is Power, 1 to 6 set the speed, the arrows step it, L is the light, Escape closes a card.
struct MacKeys: View {
    let enabled: Bool
    let ready: Bool
    let level: Int
    let escape: () -> Void
    let power: () -> Void
    let light: () -> Void
    let speed: (Int) -> Void
    var body: some View {
        ZStack {
            Button("Close", action: escape).keyboardShortcut(.cancelAction)
            if enabled && ready {
                Button("Power", action: power).keyboardShortcut(.space, modifiers: [])
                Button("Light", action: light).keyboardShortcut("l", modifiers: [])
                ForEach(1...6, id: \.self) { n in
                    Button("Speed \(n)") { speed(n) }.keyboardShortcut(KeyEquivalent(Character("\(n)")), modifiers: [])
                }
                Button("Faster") { if level < 6 { speed(level + 1) } }.keyboardShortcut(.upArrow, modifiers: [])
                Button("Slower") { if level > 1 { speed(level - 1) } }.keyboardShortcut(.downArrow, modifiers: [])
            }
        }
        .buttonStyle(.plain).opacity(0).frame(width: 0, height: 0).accessibilityHidden(true)
    }
}
#endif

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
                    Text(title).font(.system(size: 24, weight: .regular)).foregroundStyle(p.fg).padding(.horizontal, 4).padding(.bottom, 12)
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
            .presentationCornerRadius(36).macSheetFrame()
        }
    }

    private func sheetButton(_ p: Palette, _ label: String, action: @escaping () -> Void) -> some View {
        Button { Haptics.tap(); action() } label: {
            Text(label).font(.system(size: 15, weight: .semibold)).foregroundStyle(p.fg)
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
            KeyValue(p: p, key: "Model", value: fan.series.isEmpty ? "Unknown" : "Renesa Elite \(fan.series)")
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
        Text(text).font(.system(size: 13, weight: .medium)).foregroundStyle(p.muted).padding(.top, 24).padding(.bottom, 8).padding(.leading, 4)
    }
    private func note(_ p: Palette, _ text: String) -> some View {
        Text(text).font(.system(size: 13, weight: .medium)).foregroundStyle(p.muted).lineSpacing(2).padding(.horizontal, 4).padding(.top, 8)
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
                Text("Connect by IP address").font(.system(size: 24, weight: .regular)).foregroundStyle(p.fg).padding(.horizontal, 4)
                Text("Fans on this Wi-Fi appear by themselves. If yours hasn’t, enter the IP address your router shows for it.")
                    .font(.system(size: 14, weight: .medium)).foregroundStyle(p.muted).lineSpacing(2).padding(.horizontal, 4).padding(.top, 8).padding(.bottom, 16)
                TextField("192.168.1.20", text: $manualIP)
                    .decimalPad().autocorrectionDisabled().focused($focused)
                    .font(.system(size: 17, weight: .medium)).foregroundStyle(p.fg)
                    .padding(.horizontal, 16).frame(height: 54)
                    .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(p.well))
                    .accessibilityLabel("Fan IP address")
                if let note = store.notice {
                    Text(note).font(.system(size: 13, weight: .medium)).foregroundStyle(p.goldText).padding(.horizontal, 4).padding(.top, 8)
                }
                HStack(spacing: 10) {
                    Button { Haptics.tap(); focused = false; done() } label: {
                        Text("Cancel").font(.system(size: 15, weight: .semibold)).foregroundStyle(p.fg)
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(Capsule().fill(p.well))
                            .overlay(Capsule().strokeBorder(p.hairline, lineWidth: 1))
                    }.buttonStyle(Press())
                    Button { Haptics.tap(); connect() } label: {
                        Text("Connect").font(.system(size: 15, weight: .semibold)).foregroundStyle(p.onFg)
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
            .presentationCornerRadius(36).macSheetFrame()
        }
    }
}

/// The timer, set the same way as the speed: a card at the foot of the screen with a dotted track from Off to 6 hours.
/// The choice is sent when the finger lifts. Tap outside, swipe the card down or press Done to close it.
struct TimerPanel: View {
    let p: Palette
    let selected: Int
    /// Minutes left on the fan's timer, when one is running.
    var left: Int? = nil
    let enabled: Bool
    let onPick: (Int) -> Void
    let close: () -> Void
    @State private var drag: Int?
    @State private var pull: CGFloat = 0
    static let names = ["Off", "1 hour", "2 hours", "3 hours", "6 hours"]
    private var names: [String] { Self.names }
    private let short = ["Off", "1h", "2h", "3h", "6h"]
    /// "1 h 35 min left", from the fan's own count.
    static func left(_ minutes: Int) -> String {
        minutes >= 60 ? "\(minutes / 60) h \(minutes % 60) min left" : "\(max(minutes, 1)) min left"
    }

    var body: some View {
        let target = drag ?? selected
        GeometryReader { geo in
            let width = min(geo.size.width - 40 - 48, 360)
            ZStack(alignment: .bottom) {
                // The backdrop is drawn past the safe area without changing the layout, so the card keeps its place.
                Color.clear
                    .background(Rectangle().fill(.ultraThinMaterial).ignoresSafeArea())
                    .overlay(Color.black.opacity(p.dark ? 0.3 : 0.1).ignoresSafeArea())
                    .contentShape(Rectangle())
                    .onTapGesture { close() }
                    .accessibilityLabel("Close timer").accessibilityAddTraits(.isButton)
                VStack(spacing: 0) {
                    Capsule().fill(p.fg.opacity(0.25)).frame(width: 36, height: 5).padding(.top, 10)
                    HStack(spacing: 16) {
                        Image(systemName: target == 0 ? "timer" : "moon.zzz").font(.system(size: 30, weight: .regular))
                            .foregroundStyle(target == 0 ? p.muted : p.gold)
                            .frame(width: 76, height: 76)
                            .background(Circle().fill(p.fg.opacity(0.06)))
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Timer").font(.system(size: 13, weight: .medium)).tracking(0.5).foregroundStyle(p.muted)
                            Text(target == 0 ? "No timer" : names[target]).font(.system(size: 30, weight: .regular)).foregroundStyle(p.fg)
                                .contentTransition(.numericText()).animation(.easeInOut(duration: 0.15), value: target)
                            Text(target == 0 ? "The fan stays on until you turn it off." : "The fan turns itself off after \(names[target]).")
                                .font(.system(size: 13, weight: .medium)).foregroundStyle(p.muted).lineLimit(2).fixedSize(horizontal: false, vertical: true)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.top, 30)
                    .contentShape(Rectangle())
                    .gesture(DragGesture()
                        .onChanged { pull = $0.translation.height }
                        .onEnded { value in
                            if value.translation.height > 80 { close() }
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) { pull = 0 }
                        })
                    SpeedTrack(p: p, target: target + 1, accent: p.gold, width: width,
                               animation: drag != nil ? .interactiveSpring(response: 0.12, dampingFraction: 0.9) : .spring(response: 0.3, dampingFraction: 0.85),
                               count: 5)
                        .contentShape(Capsule())
                        .gesture(DragGesture(minimumDistance: 0)
                            .onChanged { value in
                                guard enabled else { return }
                                let next = SpeedTrack.stop(at: value.location.x, width: width, count: 5) - 1
                                if next != drag { drag = next; Haptics.tap() }
                            }
                            .onEnded { _ in
                                guard enabled, let chosen = drag else { drag = nil; return }
                                if chosen != selected { onPick(chosen) }
                                drag = nil
                            })
                        .opacity(enabled ? 1 : 0.5)
                        .padding(.top, 40)
                        .accessibilityElement()
                        .accessibilityLabel("Timer")
                        .accessibilityValue(selected == 0 ? "No timer" : names[selected])
                        .accessibilityAdjustableAction { direction in
                            guard enabled else { return }
                            if direction == .increment, selected < 4 { onPick(selected + 1) }
                            if direction == .decrement, selected > 0 { onPick(selected - 1) }
                        }
                    ZStack {
                        ForEach(0..<5, id: \.self) { index in
                            Text(short[index])
                                .font(.system(size: 12, weight: index == target ? .bold : .medium))
                                .foregroundStyle(index == target ? p.fg : p.muted)
                                .fixedSize()
                                .position(x: SpeedTrack.x(of: index + 1, width: width, count: 5), y: 9)
                                .onTapGesture {
                                    guard enabled, index != selected else { return }
                                    Haptics.tap(); onPick(index)
                                }
                        }
                    }
                    .frame(width: width, height: 18)
                    .padding(.top, 14)
                    .accessibilityHidden(true)
                    Text(target == selected && left != nil ? "\(Self.left(left ?? 0)). This is the fan’s own timer, wherever it was set."
                         : "This shows the fan’s own timer, wherever it was set.")
                        .font(.system(size: 12, weight: .medium)).foregroundStyle(p.muted).multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 24)
                    Button { Haptics.tap(); close() } label: {
                        Text("Done").font(.system(size: 16, weight: .semibold)).foregroundStyle(p.onFg)
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(Capsule().fill(p.fg))
                    }
                    .buttonStyle(Press())
                    .padding(.top, 24)
                }
                .padding(.horizontal, 24).padding(.bottom, 28)
                .frame(width: width + 48)
                .background(RoundedRectangle(cornerRadius: 32, style: .continuous).fill(p.dark ? Color(white: 0.11) : Color.white))
                .overlay(RoundedRectangle(cornerRadius: 32, style: .continuous).strokeBorder(p.hairline, lineWidth: 1))
                .shadow(color: .black.opacity(0.35), radius: 24, y: 8)
                .offset(y: max(0, pull))
                .padding(.bottom, 12)
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
    }
}


// MARK: - Settings

/// A titled group of rows in one rounded panel, with an optional footnote under it.
struct SettingsGroup<Content: View>: View {
    let p: Palette
    let title: String
    var footer: String?
    @ViewBuilder var content: Content
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).font(.system(size: 13, weight: .medium)).foregroundStyle(p.muted).padding(.horizontal, 20)
            VStack(spacing: 0) { content }
                .frame(maxWidth: .infinity)
                .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(p.card))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(p.hairline, lineWidth: 1))
            if let footer {
                Text(footer).font(.system(size: 12, weight: .medium)).foregroundStyle(p.muted).lineSpacing(2).padding(.horizontal, 20)
            }
        }
    }
}

/// The hairline between two rows; `inset` lines it up with the row's text.
struct RowDivider: View {
    let p: Palette
    var inset: CGFloat = 56
    var body: some View { Rectangle().fill(p.hairline).frame(height: 1).padding(.leading, inset) }
}

/// A row with a switch on the right.
struct ToggleRow: View {
    let p: Palette
    var icon: String?
    let title: String
    @Binding var isOn: Bool
    var enabled = true
    /// A short line under the title, e.g. why the state isn't known.
    var detail: String?
    var body: some View {
        HStack(spacing: 14) {
            if let icon {
                Image(systemName: icon).font(.system(size: 18, weight: .medium)).foregroundStyle(isOn ? p.goldText : p.muted).frame(width: 26)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 16, weight: .medium)).foregroundStyle(p.fg).lineLimit(1).minimumScaleFactor(0.85)
                if let detail { Text(detail).font(.system(size: 12, weight: .medium)).foregroundStyle(p.muted).lineLimit(2) }
            }
            Spacer(minLength: 8)
            Toggle("", isOn: $isOn).labelsHidden().toggleStyle(.switch).tint(p.gold).disabled(!enabled)
        }
        .padding(.horizontal, 16).frame(minHeight: 56)
        .opacity(enabled ? 1 : 0.5)
        .accessibilityElement(children: .combine)
    }
}

/// A row that opens something: a value on the right and a chevron.
struct NavRow: View {
    let p: Palette
    var icon: String?
    let title: String
    var value: String?
    var enabled = true
    let action: () -> Void
    var body: some View {
        Button { Haptics.tap(); action() } label: {
            HStack(spacing: 14) {
                if let icon { Image(systemName: icon).font(.system(size: 18, weight: .medium)).foregroundStyle(p.muted).frame(width: 26) }
                Text(title).font(.system(size: 16, weight: .medium)).foregroundStyle(p.fg)
                Spacer(minLength: 8)
                if let value { Text(value).font(.system(size: 15, weight: .medium)).foregroundStyle(p.muted) }
                Image(systemName: "chevron.right").font(.system(size: 12, weight: .bold)).foregroundStyle(p.muted)
            }
            .padding(.horizontal, 16).frame(minHeight: 56).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(!enabled).opacity(enabled ? 1 : 0.5)
    }
}

private struct SettingsPage: View {
    @ObservedObject var store: FanStore
    let close: () -> Void
    @AppStorage("animationPace") private var pace = 1.0
    @AppStorage(Haptics.key) private var hapticLevel = Haptics.level.rawValue
    @AppStorage(Appearance.key) private var appearanceRaw = Appearance.system.rawValue
    @AppStorage(Accent.key) private var accentRaw = Accent.gold.rawValue
    @AppStorage(Accent.customKey) private var customHex = ""
    @AppStorage("shareDeviceName") private var shareName = true
    @AppStorage("lightBrightness") private var brightness = 100.0
    @State private var timerOpen = false
    @State private var connectOpen = false

    private var fan: NearbyFan? { store.selected }
    private var state: FanState? { fan?.state }
    private var ready: Bool { fan?.online == true && fan?.supported == true }   // usable while a command waits: a new press replaces it
    private var chosenBrightness: Int { min(100, max(10, Int((brightness / 10).rounded()) * 10)) }
    /// What the switches show: the fan's report, or what was just asked while the fan is answering.
    /// Only a report heard while listening counts; an older one may be out of date (the fan reports only on a change).
    private var live: Bool { store.isLive(fan) }
    private var unknownNote: String? { fan?.online == true && !live ? "Unknown until the fan reports" : nil }
    private var lightOn: Bool { if case .light(let on) = store.pending { return on }; return live && state?.light == true }
    private var sleepOn: Bool { if case .sleep(let on) = store.pending { return on }; return live && state?.sleep == true }
    /// Minutes left on the fan's own timer, wherever it was set (here, the remote, another device); nil when none runs.
    private var timerLeft: Int? {
        guard fan?.online == true, let state, let heard = fan?.stateDate else { return nil }
        return state.timerMinutesLeft(heard: heard, now: store.now)
    }
    /// The timer shown: the one just asked for while the fan is answering, otherwise the one the fan reports.
    private var timerShown: Int {
        if case .timer(let value) = store.pending { return value }
        return timerLeft == nil ? 0 : (state?.timerPreset ?? 0)
    }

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
            ZStack {
            VStack(spacing: 0) {
                topBar(p)
                ScrollView {
                    VStack(spacing: 28) {
                        fanGroup(p)
                        appearanceGroup(p)
                        connectionGroup(p)
                        aboutGroup(p)
                        CreditLine(size: 12).frame(maxWidth: .infinity)
                    }
                    .padding(.horizontal, 20).padding(.top, 16).padding(.bottom, 32)
                    .frame(maxWidth: 520).frame(maxWidth: .infinity)
                }
                .scrollDismissesKeyboard(.interactively)
            }
            .background(p.ground.ignoresSafeArea())
                if timerOpen {
                    TimerPanel(p: p, selected: timerShown, left: store.pending == nil ? timerLeft : nil, enabled: ready,
                               onPick: { choice in if ready { store.send(.timer(choice)) } },
                               close: { timerOpen = false })
                        .transition(.opacity.combined(with: .move(edge: .bottom)))
                }
            }
            .animation(.spring(response: 0.35, dampingFraction: 0.86), value: timerOpen)
            .sheet(isPresented: $connectOpen) { ConnectSheet(store: store) { connectOpen = false } }
        }
    }

    private func topBar(_ p: Palette) -> some View {
        HStack(spacing: 16) {
            Button { Haptics.tap(); close() } label: {
                Image(systemName: "arrow.left").font(.system(size: 18, weight: .medium)).foregroundStyle(p.fg)
                    .frame(width: 52, height: 52)
                    .background(Circle().fill(p.well))
                    .overlay(Circle().strokeBorder(p.hairline, lineWidth: 1))
            }
            .buttonStyle(Press()).accessibilityLabel("Back")
            Text("Settings").font(.system(size: 26, weight: .regular)).foregroundStyle(p.fg)
            Spacer()
        }
        .padding(.horizontal, 20).padding(.top, 8).padding(.bottom, 4)
    }

    private func fanGroup(_ p: Palette) -> some View {
        SettingsGroup(p: p, title: "Fan", footer: "The fan reports its state only when something changes. Light, sleep and the timer show its report; brightness is sent but not confirmed.") {
            ToggleRow(p: p, icon: "lightbulb", title: "Light", isOn: Binding(get: { lightOn }, set: { _ in toggleLight() }), enabled: ready, detail: unknownNote)
            RowDivider(p: p)
            VStack(spacing: 6) {
                HStack(spacing: 14) {
                    Image(systemName: "sun.max").font(.system(size: 18, weight: .medium)).foregroundStyle(p.muted).frame(width: 26)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Brightness").font(.system(size: 16, weight: .medium)).foregroundStyle(p.fg)
                        if !lightOn { Text("Used when the light is on").font(.system(size: 12, weight: .medium)).foregroundStyle(p.muted) }
                    }
                    Spacer()
                    Text("\(Int(brightness))%").font(.system(size: 15, weight: .medium).monospacedDigit()).foregroundStyle(p.muted)
                }
                Slider(value: $brightness, in: 10...100, step: 10) { editing in
                    if !editing { store.send(.brightness(chosenBrightness)) }
                }
                .tint(p.gold).accessibilityLabel("Light brightness")
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .disabled(!(ready && lightOn)).opacity(ready && lightOn ? 1 : 0.5)   // the light must be on to change its brightness
            RowDivider(p: p)
            ToggleRow(p: p, icon: "moon", title: "Sleep mode", isOn: Binding(get: { sleepOn }, set: { store.send(.sleep($0)) }), enabled: ready, detail: unknownNote)
            RowDivider(p: p)
            NavRow(p: p, icon: "timer", title: "Timer", value: timerShown == 0 ? "Off" : timerLeft.map(TimerPanel.left) ?? TimerPanel.names[timerShown], enabled: ready) { timerOpen = true }
        }
    }

    /// The sixth dot: your own colour. With none picked yet, or once it is chosen, a tap opens the colour picker;
    /// otherwise a tap chooses the colour picked before.
    @ViewBuilder private func customSwatch(_ p: Palette) -> some View {
        let picked = CustomAccent.parse(customHex) != nil
        let chosen = accentRaw == Accent.custom.rawValue
        let dot = Circle()
            .fill(picked ? AnyShapeStyle(Palette(dark: p.dark, accent: .custom, custom: customHex).goldFill)
                         : AnyShapeStyle(AngularGradient(colors: [.red, .yellow, .green, .cyan, .blue, .purple, .red], center: .center)))
            .frame(width: 30, height: 30)
            .overlay { if !picked { Image(systemName: "plus").font(.system(size: 12, weight: .heavy)).foregroundStyle(.white) } }
            .padding(4)
            .overlay(Circle().strokeBorder(chosen ? p.fg : .clear, lineWidth: 2))
            .contentShape(Circle())
        let pick: (String) -> Void = { hex in customHex = hex; accentRaw = Accent.custom.rawValue }
        Group {
            if picked && !chosen {
                Button { Haptics.tap(); accentRaw = Accent.custom.rawValue } label: { dot }.buttonStyle(.plain)
            } else {
                Button { Haptics.tap(); AccentColorPanel.shared.open(hex: picked ? customHex : CustomAccent.starter, onPick: pick) } label: { dot }
                    .buttonStyle(.plain)
            }
        }
        .accessibilityLabel(picked ? "Custom colour" : "Pick a custom colour")
        .accessibilityAddTraits(chosen ? [.isButton, .isSelected] : .isButton)
    }

    private func appearanceGroup(_ p: Palette) -> some View {
        SettingsGroup(p: p, title: "Appearance") {
            VStack(alignment: .leading, spacing: 10) {
                Text("Theme").font(.system(size: 16, weight: .medium)).foregroundStyle(p.fg)
                Segmented(p: p, titles: Appearance.allCases.map(\.title), selection: Binding(
                    get: { Appearance.allCases.firstIndex { $0.rawValue == appearanceRaw } ?? 0 },
                    set: { appearanceRaw = Appearance.allCases[$0].rawValue }))
            }.padding(16)
            RowDivider(p: p, inset: 16)
            VStack(alignment: .leading, spacing: 10) {
                Text("Accent").font(.system(size: 16, weight: .medium)).foregroundStyle(p.fg)
                HStack(spacing: 0) {
                    ForEach(Accent.presets) { accent in
                        let chosen = accentRaw == accent.rawValue
                        Button { Haptics.tap(); accentRaw = accent.rawValue } label: {
                            Circle().fill(Palette(dark: p.dark, accent: accent).goldFill)
                                .frame(width: 30, height: 30)
                                .padding(4)
                                .overlay(Circle().strokeBorder(chosen ? p.fg : .clear, lineWidth: 2))
                                .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        .frame(maxWidth: .infinity)
                        .accessibilityLabel(accent.title)
                        .accessibilityAddTraits(chosen ? [.isButton, .isSelected] : .isButton)
                    }
                    customSwatch(p).frame(maxWidth: .infinity)
                }
            }.padding(16)
            #if os(iOS)
            RowDivider(p: p, inset: 16)
            VStack(alignment: .leading, spacing: 10) {
                Text("Haptic feedback").font(.system(size: 16, weight: .medium)).foregroundStyle(p.fg)
                Segmented(p: p, titles: Haptics.Level.allCases.map(\.title), selection: Binding(
                    get: { hapticLevel },
                    set: { hapticLevel = $0; Haptics.tap(Haptics.Level(rawValue: $0) ?? .light) }))
            }.padding(16)
            #endif
            RowDivider(p: p, inset: 16)
            VStack(alignment: .leading, spacing: 6) {
                Text("Fan animation speed").font(.system(size: 16, weight: .medium)).foregroundStyle(p.fg)
                Slider(value: $pace, in: 0.5...1.5, step: 0.1).tint(p.gold).accessibilityLabel("Animation pace")
            }.padding(16)
        }
    }

    private func connectionGroup(_ p: Palette) -> some View {
        SettingsGroup(p: p, title: "Connection", footer: "Other Atom Control devices see your \(deviceName)’s name only on the Wi-Fi where your fan is.") {
            ToggleRow(p: p, icon: deviceIcon, title: "Share this \(deviceName)’s name", isOn: $shareName)
            RowDivider(p: p)
            NavRow(p: p, icon: "network", title: "Connect by IP address") { connectOpen = true }
        }
    }

    private func aboutGroup(_ p: Palette) -> some View {
        SettingsGroup(p: p, title: "About", footer: AppInfo.disclaimer + "\n" + AppInfo.copyright) {
            HStack(spacing: 14) {
                Image(systemName: "fanblades.fill").font(.system(size: 24, weight: .medium)).foregroundStyle(p.gold)
                    .frame(width: 48, height: 48)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(p.well))
                VStack(alignment: .leading, spacing: 2) {
                    Text(AppInfo.name).font(.system(size: 17, weight: .semibold)).foregroundStyle(p.fg)
                    Text(AppInfo.versionLine).font(.system(size: 14, weight: .medium)).foregroundStyle(p.muted)
                }
                Spacer()
            }.padding(16)
            RowDivider(p: p, inset: 16)
            KeyValue(p: p, key: "Developer", value: AppInfo.developer).padding(.horizontal, 16)
            RowDivider(p: p, inset: 16)
            Link(destination: AppInfo.supportURL) {
                HStack {
                    Text("Support").font(.system(size: 15, weight: .medium)).foregroundStyle(p.fg)
                    Spacer(minLength: 8)
                    Text(AppInfo.supportEmail).font(.system(size: 15, weight: .medium)).foregroundStyle(p.goldText).lineLimit(1).minimumScaleFactor(0.8)
                }.frame(minHeight: 44).padding(.horizontal, 16)
            }
            RowDivider(p: p, inset: 16)
            KeyValue(p: p, key: "Works with", value: "Renesa Elite S1, S2, S3").padding(.horizontal, 16)
            RowDivider(p: p, inset: 16)
            Text(AppInfo.privacy).font(.system(size: 13, weight: .medium)).foregroundStyle(p.muted).lineSpacing(2).padding(16)
        }
    }
}

// MARK: - Custom colour

extension Color {
    init(hexRGB hex: String) {
        let c = CustomAccent.parse(hex) ?? CustomAccent.parse(CustomAccent.starter)!
        self.init(.sRGB, red: c.r / 255, green: c.g / 255, blue: c.b / 255)
    }
    /// "#RRGGBB" in sRGB, clamped.
    var hexRGB: String {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0
        #if os(macOS)
        if let c = NSColor(self).usingColorSpace(.sRGB) { r = c.redComponent; g = c.greenComponent; b = c.blueComponent }
        #else
        var a: CGFloat = 0
        UIColor(self).getRed(&r, green: &g, blue: &b, alpha: &a)
        #endif
        func clamp(_ v: CGFloat) -> Double { Double(min(max(v, 0), 1)) * 255 }
        return CustomAccent.hex((clamp(r), clamp(g), clamp(b)))
    }
}

#if os(macOS)
/// The Mac colour panel, reporting each colour as it is picked.
final class AccentColorPanel: NSObject {
    static let shared = AccentColorPanel()
    private var onPick: ((String) -> Void)?
    func open(hex: String, onPick: @escaping (String) -> Void) {
        let panel = NSColorPanel.shared
        panel.setTarget(nil); panel.setAction(nil)
        panel.showsAlpha = false
        panel.isContinuous = true
        panel.color = NSColor(Color(hexRGB: hex))
        self.onPick = onPick
        panel.setTarget(self); panel.setAction(#selector(changed(_:)))
        panel.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
    }
    @objc private func changed(_ sender: NSColorPanel) { onPick?(Color(nsColor: sender.color).hexRGB) }
}
#else
/// The iPhone colour picker, shown over whatever is on screen, reporting each colour as it is picked.
final class AccentColorPanel: NSObject, UIColorPickerViewControllerDelegate {
    static let shared = AccentColorPanel()
    private var onPick: ((String) -> Void)?
    func open(hex: String, onPick: @escaping (String) -> Void) {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        guard var top = scenes.compactMap(\.keyWindow).first?.rootViewController else { return }
        while let next = top.presentedViewController { top = next }
        self.onPick = onPick
        let picker = UIColorPickerViewController()
        picker.title = "Custom colour"
        picker.supportsAlpha = false
        picker.selectedColor = UIColor(Color(hexRGB: hex))
        picker.delegate = self
        picker.sheetPresentationController?.detents = [.medium(), .large()]
        top.present(picker, animated: true)
    }
    func colorPickerViewController(_ viewController: UIColorPickerViewController, didSelect color: UIColor, continuously: Bool) {
        onPick?(Color(uiColor: color).hexRGB)
    }
}
#endif
