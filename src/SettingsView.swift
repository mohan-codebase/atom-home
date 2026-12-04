import SwiftUI
import AppKit

private let gold = Color(red: 0.85, green: 0.72, blue: 0.49)

/// Shows the Settings page inside the main window. Callers open the window first if it may be closed.
@MainActor func openSettingsWindow() {
    NSApp.activate(ignoringOtherApps: true)
    DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) { NotificationCenter.default.post(name: .openAtomSettings, object: nil) }
}

/// Standard About panel with production details, shown from the app menu.
@MainActor func showAboutPanel() {
    let credits = NSMutableAttributedString()
    let body: [NSAttributedString.Key: Any] = [.font: NSFont.systemFont(ofSize: 11, weight: .medium), .foregroundColor: NSColor.secondaryLabelColor]
    credits.append(NSAttributedString(string: "Designed and developed by\n\(AppInfo.developer)\n", attributes: [.font: NSFont.systemFont(ofSize: 11, weight: .semibold), .foregroundColor: NSColor.labelColor]))
    credits.append(NSAttributedString(string: AppInfo.supportEmail + "\n\n", attributes: [.font: NSFont.systemFont(ofSize: 11, weight: .medium), .link: AppInfo.supportURL]))
    credits.append(NSAttributedString(string: AppInfo.disclaimer, attributes: body))
    let centered = NSMutableParagraphStyle(); centered.alignment = .center
    credits.addAttribute(.paragraphStyle, value: centered, range: NSRange(location: 0, length: credits.length))
    NSApp.activate(ignoringOtherApps: true)
    NSApp.orderFrontStandardAboutPanel(options: [
        .applicationName: AppInfo.name,
        .applicationVersion: AppInfo.version,
        .version: "Build \(AppInfo.build)",
        .credits: credits,
        NSApplication.AboutPanelOptionKey(rawValue: "Copyright"): AppInfo.copyright,
    ])
}

struct SettingsView: View {
    @ObservedObject var store: FanStore
    var body: some View {
        TabView {
            GeneralSettings(store: store).tabItem { Label("General", systemImage: "fanblades") }
            ConnectionSettings(store: store).tabItem { Label("Status", systemImage: "wifi") }
            AboutSettings().tabItem { Label("About", systemImage: "info.circle") }
        }
        .frame(width: 460)
        .frame(maxHeight: 640)
        .tint(Color.goldText)
    }
}

private struct GeneralSettings: View {
    @ObservedObject var store: FanStore
    @AppStorage("lightBrightness") private var brightness = 100.0   // shared with the Light button, which applies it when the light turns on
    @State private var timer = 0
    @AppStorage("animationPace") private var pace = 1.0
    @AppStorage(Haptics.key) private var hapticLevel = Haptics.level.rawValue
    @AppStorage(Appearance.key) private var appearanceRaw = Appearance.system.rawValue
    private var ready: Bool { store.selected?.online == true && store.selected?.supported == true && store.pending == nil }

    var body: some View {
        Form {
            Section {
                // Moved here from the main window, as on iPhone and Android. Shows the fan's reported state.
                Toggle("Sleep mode", isOn: Binding(get: { store.selected?.state?.sleep == true }, set: { store.send(.sleep($0)) }))
                LabeledContent("Light brightness") {
                    HStack {
                        Slider(value: $brightness, in: 10...100, step: 10, onEditingChanged: { editing in
                            if !editing { store.send(.brightness(Int(brightness))) }
                        }).frame(width: 190).accessibilityLabel("Light brightness")
                        Text("\(Int(brightness))%").monospacedDigit().foregroundStyle(.secondary).frame(width: 38, alignment: .trailing)
                    }
                }
                LabeledContent("Turn off after") {
                    HStack {
                        Picker("Timer", selection: $timer) {
                            Text("Off").tag(0); Text("1h").tag(1); Text("2h").tag(2); Text("3h").tag(3); Text("6h").tag(4)
                        }.pickerStyle(.segmented).labelsHidden().frame(width: 190)
                        Button("Set") { store.send(.timer(timer)) }
                    }
                }
            } header: { Text("Sleep, light & timer") } footer: {
                Text("Sleep mode is confirmed by the fan. Brightness and timer are sent to the fan but not confirmed by it.").foregroundStyle(.secondary)
            }.disabled(!ready)
            Section {
                LabeledContent("Theme") {
                    Picker("Theme", selection: $appearanceRaw) {
                        ForEach(Appearance.allCases) { Text($0.title).tag($0.rawValue) }
                    }
                    .pickerStyle(.segmented).labelsHidden().frame(width: 240)
                }
                LabeledContent("Animation pace") {
                    HStack {
                        Slider(value: $pace, in: 0.5...1.5, step: 0.1).frame(width: 190).accessibilityLabel("Animation pace")
                        Text(String(format: "%.1f×", pace)).monospacedDigit().foregroundStyle(.secondary).frame(width: 38, alignment: .trailing)
                    }
                }
                LabeledContent("Haptic feedback") {
                    Picker("Haptic feedback", selection: $hapticLevel) {
                        ForEach(Haptics.Level.allCases) { Text($0.title).tag($0.rawValue) }
                    }
                    .pickerStyle(.segmented).labelsHidden().frame(width: 240)
                    .onChange(of: hapticLevel) { value in Haptics.tap(Haptics.Level(rawValue: value) ?? .light) }
                }
            } header: { Text("Appearance") } footer: {
                Text("Automatic follows your Mac’s light or dark setting. Animation is visual only. Haptics play on Force Touch trackpads when you press a control and when the fan confirms. Strong uses a firmer click.").foregroundStyle(.secondary)
            }
        }
        .formStyle(.grouped).padding(.vertical, 6)
        .frame(minHeight: 500)   // room for every General row without scrolling
    }
}

private struct ConnectionSettings: View {
    @ObservedObject var store: FanStore
    @AppStorage("manualIP") private var manualIP = ""
    @AppStorage("shareDeviceName") private var shareName = true

    var body: some View {
        Form {
            FanStatusSection(store: store)
            ConnectedDevicesSection(store: store)
            Section {
                Toggle("Share this Mac’s name", isOn: $shareName)
            } footer: {
                Text("Other Atom Control devices see your name only on the Wi-Fi where your fan is. Off shows just “Mac”. Elsewhere this Mac stays anonymous.").foregroundStyle(.secondary)
            }
            Section {
                LabeledContent("Fan IP address") {
                    HStack {
                        TextField("192.168.1.50", text: $manualIP).textFieldStyle(.roundedBorder).frame(width: 170)
                            .onSubmit { store.connectManually(manualIP) }
                        Button("Connect") { store.connectManually(manualIP) }
                    }
                }
            } header: { Text("Manual connection") } footer: {
                Text(store.discoveryError ?? store.notice ?? "Use this if your fan isn’t found automatically. Your router shows its IP address.")
                    .foregroundStyle(.secondary)
            }
        }
        .formStyle(.grouped).padding(.vertical, 6)
    }
}

private struct AboutSettings: View {
    var body: some View {
        VStack(spacing: 14) {
            Image(nsImage: NSApp.applicationIconImage).resizable().frame(width: 84, height: 84)
            VStack(spacing: 4) {
                Text(AppInfo.name).font(.title2.weight(.bold))
                Text(AppInfo.versionLine).foregroundStyle(.secondary)
            }
            Form {
                LabeledContent("Developer", value: AppInfo.developer)
                LabeledContent("Support") { Link(AppInfo.supportEmail, destination: AppInfo.supportURL) }
                LabeledContent("Supported fans", value: AppInfo.supported)
                LabeledContent("Privacy") { Text(AppInfo.privacy).multilineTextAlignment(.trailing).fixedSize(horizontal: false, vertical: true) }
            }
            .formStyle(.grouped).scrollDisabled(true).frame(height: 262)
            VStack(spacing: 4) {
                Text(AppInfo.disclaimer).fixedSize(horizontal: false, vertical: true)
                Text(AppInfo.copyright)
            }
            .font(.caption.weight(.medium)).foregroundStyle(.secondary).multilineTextAlignment(.center)
            .padding(.horizontal, 24)
        }
        .padding(.top, 18).padding(.bottom, 20)
    }
}
