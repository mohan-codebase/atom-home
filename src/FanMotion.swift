import Foundation

/// Display rotation rates, deliberately spaced for clear visual speed feedback.
/// These illustrate the selected level; they are not measured motor RPM.
struct FanMotion {
    static let rates: [Double] = [240, 420, 660, 960, 1320, 1680]
    private(set) var phase = 0.0
    private(set) var velocity = 0.0
    /// True while a finger holds the blades; the finger sets the angle directly.
    private(set) var dragging = false

    // MARK: Finger spin (phone, fan off): visual only, nothing is sent to the fan.

    mutating func grab() { dragging = true; velocity = 0 }
    mutating func turn(by degrees: Double) { phase = (phase + degrees).truncatingRemainder(dividingBy: 360) }
    /// Lets go with the finger's speed; friction then glides the blades to a stop.
    mutating func release(velocity flick: Double) { dragging = false; velocity = min(max(flick, -2400), 2400) }

    mutating func advance(speed: Int, running: Bool, elapsed: Double, pace: Double = 1) {
        guard !dragging else { return }
        let dt = min(max(elapsed, 0), 1 / 15)
        let target = running ? Self.rates[min(max(speed, 1), 6) - 1] * min(max(pace, 0.5), 1.5) : 0
        // Time-based easing keeps the same acceleration at different frame rates.
        velocity += (target - velocity) * (1 - exp(-dt / (running ? 0.45 : 0.9)))
        if abs(velocity) < 0.05 && !running { velocity = 0 }
        phase = (phase + velocity * dt).truncatingRemainder(dividingBy: 360)
    }
}
