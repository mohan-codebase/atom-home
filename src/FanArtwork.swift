import SwiftUI
import Combine

private let gold = Color(red: 0.85, green: 0.72, blue: 0.49)

struct FanArtwork: View {
    let running: Bool
    var speed: Int = 1
    var light: Bool = false
    /// Drawn size in points; artwork is designed at 310 and scales as vectors.
    var size: CGFloat = 310
    /// Phone only: while the fan is off, the blades can be spun with a finger (visual only).
    var spinnable = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @AppStorage("animationPace") private var animationPace = 1.0
    @State private var motion = FanMotion()
    @State private var lastFrame = ProcessInfo.processInfo.systemUptime
    private let frames = Timer.publish(every: 1 / 60, on: .main, in: .common).autoconnect()
    private var phase: Double { motion.phase }
    @State private var lastAngle: Double?
    @State private var lastTime: Double = 0
    @State private var flick: Double = 0
    private var canSpin: Bool { spinnable && !running }

    var body: some View {
        let k = size / 310
        return ZStack {
            Circle().fill(RadialGradient(colors: [gold.opacity(light ? 0.32 : 0.09), .clear], center: .center, startRadius: 5 * k, endRadius: 150 * k))
                .scaleEffect(light ? 1.12 : 0.85)
                .animation(.easeInOut(duration: 1.2), value: light)
            Canvas { context, size in
                let center = CGPoint(x: size.width / 2, y: size.height / 2)
                context.translateBy(x: center.x, y: center.y)
                context.scaleBy(x: k, y: k)
                for ring in 0..<4 {
                    let radius = CGFloat(88 + ring * 19)
                    let rect = CGRect(x: -radius, y: -radius, width: radius * 2, height: radius * 2)
                    context.stroke(Path(ellipseIn: rect), with: .color(Color.ink.opacity(0.06)), lineWidth: 1)
                    if running {
                        var arc = Path()
                        arc.addArc(center: .zero, radius: radius, startAngle: .degrees(phase * 0.3 + Double(ring * 80)), endAngle: .degrees(phase * 0.3 + Double(ring * 80) + 52), clockwise: false)
                        context.stroke(arc, with: .color(gold.opacity(0.12 - Double(ring) * 0.02)), style: StrokeStyle(lineWidth: 1, lineCap: .round))
                    }
                }
                context.rotate(by: .degrees(phase))
                for _ in 0..<3 {
                    var blade = Path()
                    blade.move(to: CGPoint(x: -9, y: -10))
                    blade.addCurve(to: CGPoint(x: -23, y: -114), control1: CGPoint(x: -15, y: -40), control2: CGPoint(x: -34, y: -102))
                    blade.addQuadCurve(to: CGPoint(x: 11, y: -116), control: CGPoint(x: -4, y: -123))
                    blade.addCurve(to: CGPoint(x: 13, y: -22), control1: CGPoint(x: 23, y: -84), control2: CGPoint(x: 8, y: -44))
                    blade.addQuadCurve(to: CGPoint(x: -9, y: -10), control: CGPoint(x: 20, y: 0))
                    context.fill(blade, with: .linearGradient(Gradient(colors: [Color(red: 0.32, green: 0.21, blue: 0.12), gold, Color(red: 0.53, green: 0.36, blue: 0.20)]), startPoint: CGPoint(x: -30, y: -80), endPoint: CGPoint(x: 24, y: -50)))
                    context.stroke(blade, with: .color(gold.opacity(0.4)), lineWidth: 0.5)
                    context.rotate(by: .degrees(120))
                }
            }
            Circle().fill(LinearGradient(colors: [Color(white: 0.24), Color(white: 0.09)], startPoint: .topLeading, endPoint: .bottomTrailing)).frame(width: 43 * k, height: 43 * k)
                .overlay(Circle().stroke(gold.opacity(0.6), lineWidth: 1))
                .shadow(color: .black.opacity(0.5), radius: 8 * k, y: 3 * k)
            Circle().fill(gold).frame(width: 6 * k, height: 6 * k)
        }
        .frame(width: size, height: size)
        .contentShape(Circle())
        .gesture(spin, including: canSpin ? .all : .subviews)
        .onChange(of: running) { on in if on && motion.dragging { motion.release(velocity: 0); lastAngle = nil } }
        .onReceive(frames) { _ in
            let now = ProcessInfo.processInfo.systemUptime
            let elapsed = now - lastFrame
            lastFrame = now
            guard !reduceMotion else { return }
            motion.advance(speed: speed, running: running, elapsed: elapsed, pace: animationPace)
        }
        .accessibilityLabel(running ? "Fan running at speed \(speed)" : "Renesa Elite fan")
    }

    /// Rotational drag around the hub: the blades follow the finger exactly, then glide on release.
    private var spin: some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                let dx = value.location.x - size / 2, dy = value.location.y - size / 2
                guard dx * dx + dy * dy > 18 * 18 else { lastAngle = nil; return }   // the hub has no clear direction
                let angle = atan2(dy, dx) * 180 / .pi
                let now = ProcessInfo.processInfo.systemUptime
                if let previous = lastAngle {
                    var delta = angle - previous
                    if delta > 180 { delta -= 360 } else if delta < -180 { delta += 360 }
                    motion.turn(by: delta)
                    let dt = now - lastTime
                    if dt > 0.001 { flick = flick * 0.35 + (delta / dt) * 0.65 }   // smoothed finger speed
                } else {
                    motion.grab(); flick = 0
                }
                lastAngle = angle; lastTime = now
            }
            .onEnded { value in
                var thrown = flick
                if #available(iOS 17.0, macOS 14.0, *) {
                    // The system's finger velocity (zero when the finger paused), turned into spin around the hub.
                    let rx = value.location.x - size / 2, ry = value.location.y - size / 2
                    let r2 = rx * rx + ry * ry
                    thrown = r2 > 18 * 18 ? Double((rx * value.velocity.height - ry * value.velocity.width) / r2) * 180 / .pi : 0
                } else if ProcessInfo.processInfo.systemUptime - lastTime > 0.08 {
                    thrown = 0   // a finger that stopped before lifting shouldn't throw the blades
                }
                motion.release(velocity: thrown)
                lastAngle = nil; flick = 0
            }
    }
}

