import Foundation

/// Production details shown in Settings › About on macOS and iOS.
enum AppInfo {
    static let name = "Atom Control"
    static let developer = "Mohanavenkatesh A"
    static let supportEmail = "mohanavenkatesh.a@icloud.com"
    static let copyright = "© 2026 Mohanavenkatesh A. All rights reserved."
    static let privacy = "No account, cloud service or analytics. Atom Control talks only to fans and other Atom Control apps on your local Wi-Fi, and stores nothing but your settings on this device."
    static let disclaimer = "Independent app. Not affiliated with or endorsed by Atomberg. Atomberg and Renesa are trademarks of their respective owners."
    static let supported = "Atomberg Renesa Elite · S1, S2, S3"
    /// Quiet credit line shown at the bottom of every main screen.
    static let credit = "Made with ♥ by Mohan"

    static var version: String { Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0.0" }
    static var build: String { Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "1" }
    static var versionLine: String { "Version \(version) (\(build))" }
    static var supportURL: URL {
        URL(string: "mailto:\(supportEmail)?subject=\(name)%20\(version)%20support")!
    }
}
