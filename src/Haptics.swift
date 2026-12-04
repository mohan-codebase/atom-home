import Foundation
#if canImport(UIKit)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

/// Quiet haptics: a tap when a control is pressed and a tick when the fan confirms.
/// Strength is chosen in Settings (Off, Light, Medium, Strong). iPhone also follows the system
/// haptics setting; on Mac it plays on Force Touch trackpads only.
@MainActor enum Haptics {
    enum Level: Int, CaseIterable, Identifiable {
        case off, light, medium, strong
        var id: Int { rawValue }
        var title: String { ["Off", "Light", "Medium", "Strong"][rawValue] }
    }

    static let key = "hapticLevel"

    /// Settings › Haptic feedback. Strong by default; an older "off" switch carries over.
    static var level: Level {
        if let saved = UserDefaults.standard.object(forKey: key) as? Int, let level = Level(rawValue: saved) { return level }
        if UserDefaults.standard.object(forKey: "haptics") as? Bool == false { return .off }
        return .strong
    }

    #if canImport(UIKit)
    private static let medium = UIImpactFeedbackGenerator(style: .medium)
    private static let heavy = UIImpactFeedbackGenerator(style: .heavy)
    private static let rigid = UIImpactFeedbackGenerator(style: .rigid)
    private static let notice = UINotificationFeedbackGenerator()
    #endif

    /// A control was pressed.
    static func tap(_ chosen: Level? = nil) {
        let level = chosen ?? Haptics.level
        #if canImport(UIKit)
        switch level {
        case .off: return
        case .light: medium.impactOccurred(intensity: 1.0)
        case .medium: heavy.impactOccurred(intensity: 0.9)
        case .strong: heavy.impactOccurred(intensity: 1.0); rigid.impactOccurred(intensity: 1.0)   // a firm, crisp knock
        }
        heavy.prepare(); rigid.prepare()
        #elseif canImport(AppKit)
        guard level != .off else { return }
        NSHapticFeedbackManager.defaultPerformer.perform(level == .strong ? .levelChange : .generic, performanceTime: .now)
        #endif
    }

    /// The fan confirmed the change.
    static func confirm() {
        let level = Haptics.level
        #if canImport(UIKit)
        switch level {
        case .off: return
        case .light: rigid.impactOccurred(intensity: 0.8)
        case .medium, .strong: notice.notificationOccurred(.success)   // a double pulse, unlike a tap
        }
        #elseif canImport(AppKit)
        guard level != .off else { return }
        NSHapticFeedbackManager.defaultPerformer.perform(.alignment, performanceTime: .now)
        #endif
    }
}
