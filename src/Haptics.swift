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

    /// Settings › Haptic feedback. Medium by default; an older "off" switch carries over.
    static var level: Level {
        if let saved = UserDefaults.standard.object(forKey: key) as? Int, let level = Level(rawValue: saved) { return level }
        if UserDefaults.standard.object(forKey: "haptics") as? Bool == false { return .off }
        return .medium
    }

    #if canImport(UIKit)
    private static let soft = UIImpactFeedbackGenerator(style: .soft)
    private static let medium = UIImpactFeedbackGenerator(style: .medium)
    private static let rigid = UIImpactFeedbackGenerator(style: .rigid)
    #endif

    /// A control was pressed.
    static func tap(_ chosen: Level? = nil) {
        let level = chosen ?? Haptics.level
        #if canImport(UIKit)
        switch level {
        case .off: return
        case .light: soft.impactOccurred(intensity: 0.6)
        case .medium: medium.impactOccurred(intensity: 0.8)
        case .strong: rigid.impactOccurred(intensity: 1.0)
        }
        soft.prepare(); rigid.prepare()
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
        case .light: rigid.impactOccurred(intensity: 0.4)
        case .medium: rigid.impactOccurred(intensity: 0.65)
        case .strong: rigid.impactOccurred(intensity: 0.9)
        }
        #elseif canImport(AppKit)
        guard level != .off else { return }
        NSHapticFeedbackManager.defaultPerformer.perform(.alignment, performanceTime: .now)
        #endif
    }
}
