import SwiftUI
#if canImport(UIKit)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

/// Light, dark or follow the system. Stored under `Appearance.key`.
enum Appearance: String, CaseIterable, Identifiable {
    case system, light, dark
    static let key = "appearance"
    var id: String { rawValue }
    var title: String {
        switch self {
        case .system: return "Automatic"
        case .light: return "Light"
        case .dark: return "Dark"
        }
    }
    /// nil follows the system setting.
    var scheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

/// The colour of the dial, the fan and the lit controls. Stored under `Accent.key`. Blue is kept for Boost.
enum Accent: String, CaseIterable, Identifiable {
    case gold, rose, sage, lavender, silver, custom
    static let key = "accent"
    /// The colour picked for `.custom`, as "#RRGGBB".
    static let customKey = "customAccent"
    static let presets: [Accent] = [.gold, .rose, .sage, .lavender, .silver]
    var id: String { rawValue }
    var title: String { rawValue.prefix(1).uppercased() + rawValue.dropFirst() }
}

/// Turns one picked colour into the four accent tones (base, highlight, shade, text) for dark or light mode.
/// The Windows (renderer/app.js) and Android (MainActivity) apps take the same steps, so a colour looks alike everywhere.
enum CustomAccent {
    typealias RGB = (r: Double, g: Double, b: Double)   // 0...255
    static let starter = "#4FB6A8"
    private static let white: RGB = (255, 255, 255), black: RGB = (0, 0, 0)
    /// Drawn on the accent (Power glyph, chosen pills) and the light-mode ground the text tone sits on.
    private static let ink: RGB = (23, 25, 29), paper: RGB = (241, 236, 228)

    static func parse(_ hex: String) -> RGB? {
        let digits = hex.hasPrefix("#") ? String(hex.dropFirst()) : hex
        guard digits.count == 6, let v = Int(digits, radix: 16) else { return nil }
        return (Double((v >> 16) & 255), Double((v >> 8) & 255), Double(v & 255))
    }
    static func hex(_ c: RGB) -> String {
        String(format: "#%02X%02X%02X", Int(c.r.rounded()), Int(c.g.rounded()), Int(c.b.rounded()))
    }
    static func tones(_ hex: String, dark: Bool) -> [RGB] {
        var base = parse(hex) ?? parse(starter)!
        // Lighten a deep colour until the dark glyphs drawn on it stay readable.
        for _ in 0..<20 where contrast(base, ink) < 4.5 { base = mix(base, white, 0.12) }
        if dark { return [base, mix(base, white, 0.5), mix(base, black, 0.25), base] }
        var text = mix(base, black, 0.35)
        for _ in 0..<20 where contrast(text, paper) < 4.5 { text = mix(text, black, 0.12) }
        return [mix(base, black, 0.06), mix(base, white, 0.4), mix(base, black, 0.2), text]
    }
    private static func mix(_ a: RGB, _ b: RGB, _ t: Double) -> RGB {
        ((a.r + (b.r - a.r) * t).rounded(), (a.g + (b.g - a.g) * t).rounded(), (a.b + (b.b - a.b) * t).rounded())
    }
    private static func luminance(_ c: RGB) -> Double {
        func lin(_ v: Double) -> Double { let s = v / 255; return s <= 0.04045 ? s / 12.92 : pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(c.r) + 0.7152 * lin(c.g) + 0.0722 * lin(c.b)
    }
    private static func contrast(_ a: RGB, _ b: RGB) -> Double {
        let x = luminance(a), y = luminance(b)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }
}

/// Colours that switch between light and dark mode. Gold stays the same in both.
extension Color {
    /// Text and icons.
    static let ink = adaptive(light: Color(red: 0.09, green: 0.09, blue: 0.10), dark: .white)
    /// Screen background.
    static let canvas = adaptive(light: Color(red: 0.95, green: 0.95, blue: 0.96), dark: Color(red: 0.07, green: 0.08, blue: 0.085))
    /// Raised controls: the speed slider track and the off pills. White cards in light mode.
    static let surface = adaptive(light: .white, dark: Color.white.opacity(0.08))
    /// Connected pill: a white card with a green tick in light mode, a green-tinted pill in dark mode.
    static let successFill = adaptive(light: .white, dark: Color(red: 0.2, green: 0.78, blue: 0.35).opacity(0.14))
    /// Icon circle on a gold (on) pill: a light lift in light mode, a dark dip in dark mode.
    static let onIconFill = adaptive(light: Color.white.opacity(0.45), dark: Color.black.opacity(0.12))
    /// Gold for text and links: darker in light mode so it stays readable on white.
    static let goldText = adaptive(light: Color(red: 0.55, green: 0.40, blue: 0.14), dark: Color(red: 0.85, green: 0.72, blue: 0.49))
    /// Soft shadow under cards in light mode; none in dark mode.
    static let cardShadow = adaptive(light: Color.black.opacity(0.07), dark: .clear)

    private static func adaptive(light: Color, dark: Color) -> Color {
        #if canImport(UIKit)
        let l = UIColor(light), d = UIColor(dark)
        return Color(UIColor { $0.userInterfaceStyle == .dark ? d : l })
        #else
        let l = NSColor(light), d = NSColor(dark)
        return Color(nsColor: NSColor(name: nil) { $0.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua ? d : l })
        #endif
    }
}

#if os(macOS)
/// On the Mac the whole app (window, menu-bar panel, settings) follows the Theme setting through NSApp.appearance,
/// which the menu-bar window respects where SwiftUI's preferredColorScheme does not.
private struct FollowAppearance: ViewModifier {
    @AppStorage(Appearance.key) private var raw = Appearance.system.rawValue
    func body(content: Content) -> some View {
        content
            .onAppear { apply(raw) }
            .onChange(of: raw) { apply($0) }
    }
    private func apply(_ raw: String) {
        switch Appearance(rawValue: raw) ?? .system {
        case .system: NSApp.appearance = nil
        case .light: NSApp.appearance = NSAppearance(named: .aqua)
        case .dark: NSApp.appearance = NSAppearance(named: .darkAqua)
        }
    }
}

extension View {
    func followAppearance() -> some View { modifier(FollowAppearance()) }
}
#endif
