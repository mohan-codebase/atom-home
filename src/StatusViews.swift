import SwiftUI

/// Strict fan status rows: every value is either reported by the fan or shown as Unknown.
struct FanStatusSection: View {
    @ObservedObject var store: FanStore

    var body: some View {
        let fan = store.selected
        let state = fan?.state
        Section {
            LabeledContent("Connection", value: connection(fan))
            if let fan {
                LabeledContent("Last fan report", value: fan.stateDate.map { FanStore.age(store.now.timeIntervalSince($0)) } ?? "None yet")
                LabeledContent("Power", value: state.map { $0.power ? "On" : "Off" } ?? "Unknown")
                LabeledContent("Speed", value: state.map { $0.power ? ($0.speed == 6 ? "Boost (6)" : "\($0.speed) of 5") : "Off" } ?? "Unknown")
                LabeledContent("Light", value: state.map { $0.light ? "On" : "Off" } ?? "Unknown")
                LabeledContent("Sleep mode", value: state.map { $0.sleep ? "On" : "Off" } ?? "Unknown")
                if let pending = store.pending { LabeledContent("Command", value: "\(pending.label)… waiting") }
                else if let notice = store.notice { LabeledContent("Last command", value: notice) }
                LabeledContent("Model", value: fan.series.isEmpty ? "Unknown" : "Renesa Elite \(fan.series)")
                LabeledContent("IP address", value: fan.ip)
                if !fan.manual { LabeledContent("Device", value: "…" + fan.id.suffix(4).uppercased()) }
            }
        } header: { Text("Fan") } footer: {
            if fan?.state != nil, fan?.online == false {
                Text("The fan stopped reporting. Values above are its last report.")
            }
        }
    }

    private func connection(_ fan: NearbyFan?) -> String {
        guard let fan else { return "Searching" }
        if !fan.online { return "Offline (seen \(FanStore.age(store.now.timeIntervalSince(fan.lastSeen))))" }
        if !fan.supported { return "Unsupported series" }
        return fan.manual ? "Connected manually" : "Connected"
    }
}

/// Atom Control devices currently using the selected fan, this device first.
struct ConnectedDevicesSection: View {
    @ObservedObject var store: FanStore

    var body: some View {
        let others = store.peers(for: store.selected)
        Section {
            if store.selected == nil {
                Text("Devices appear once a fan is found.").foregroundStyle(.secondary)
            } else {
                device(icon: icon(FanStore.platform), name: FanStore.deviceName, detail: "This \(FanStore.platform)")
                ForEach(others) { peer in
                    device(icon: icon(peer.announcement.platform), name: peer.announcement.name,
                           detail: "\(peer.announcement.platform) · \(peer.ip) · \(FanStore.age(store.now.timeIntervalSince(peer.lastSeen)))")
                }
            }
        } header: {
            Text(store.selected == nil ? "Connected devices" : "Connected devices · \(others.count + 1)")
        } footer: {
            Text(store.presenceError ?? "Counts Atom Control apps on this Wi-Fi that are open and using this fan. The Atomberg Home app and the remote can’t be seen by the fan’s local protocol.")
        }
    }

    private func icon(_ platform: String) -> String {
        switch platform { case "Mac", "Windows": return "laptopcomputer"; case "iPad": return "ipad"; case "Android": return "candybarphone"; default: return "iphone" }
    }

    private func device(icon: String, name: String, detail: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).frame(width: 22).foregroundStyle(.secondary)
            VStack(alignment: .leading, spacing: 2) {
                Text(name).lineLimit(1)
                Text(detail).font(.caption.weight(.medium)).foregroundStyle(.secondary).lineLimit(1)
            }
        }
    }
}

/// "Made with ♥ by Mohan" — dim text with a red heart, shown under the controls on every screen.
struct CreditLine: View {
    var size: CGFloat = 11
    var body: some View {
        (Text("Made with ").foregroundColor(Color.ink.opacity(0.32))
         + Text(Image(systemName: "heart.fill")).foregroundColor(Color(red: 0.92, green: 0.23, blue: 0.27))
         + Text(" by Mohan").foregroundColor(Color.ink.opacity(0.32)))
            .font(.system(size: size, weight: .medium, design: .rounded))
            .tracking(0.6)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("Made with love by Mohanavenkatesh A")
    }
}

/// Pill under the status line. Gold "Connect" while the fan is missing or offline; green "Connected" once it's online.
/// It never sends anything to the fan: Connect opens the connect screen or restarts listening,
/// and tapping Connected syncs with the other devices ("Syncing…" while they answer).
struct ConnectButton: View {
    var busy: Bool
    var connected = false
    var syncing = false
    var height: CGFloat = 44
    var fontSize: CGFloat = 18
    var sidePadding: CGFloat = 20
    var fullWidth = false
    var action: () -> Void

    private static let green = Color(red: 0.2, green: 0.78, blue: 0.35)
    private var showsConnected: Bool { connected && !busy }

    var body: some View {
        Button { Haptics.tap(); action() } label: {
            HStack(spacing: 7) {
                if busy { ProgressView().controlSize(.small).tint(.black) }
                else if connected && syncing { ProgressView().controlSize(.small).tint(Self.green) }
                else if connected { Image(systemName: "checkmark.circle.fill") }
                Text(busy ? "Connecting…" : connected ? (syncing ? "Syncing…" : "Connected") : "Connect")
            }
            .font(.system(size: fontSize, weight: .bold, design: .rounded))
            .foregroundStyle(showsConnected ? Self.green : Color.black.opacity(0.85))
            .padding(.horizontal, sidePadding)
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .frame(height: height)
            .background(Capsule().fill(showsConnected ? Self.green.opacity(0.16) : Color(red: 0.85, green: 0.72, blue: 0.49)))
            .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .disabled(busy || syncing)
        .animation(.easeInOut(duration: 0.2), value: connected)
        .accessibilityHint(connected ? "Gets the latest fan state from your other devices without changing the fan" : "Reconnects to your fan without changing it")
    }
}

/// Connected devices and strict fan status, shown in a popover on the Mac.
struct DevicesPopover: View {
    @ObservedObject var store: FanStore
    var body: some View {
        Form {
            ConnectedDevicesSection(store: store)
            FanStatusSection(store: store)
        }
        .formStyle(.grouped)
        .frame(width: 340, height: 460)
    }
}

/// Connection status that opens the list of connected devices when clicked (Mac window and menu-bar panel).
struct ConnectionStatusButton: View {
    @ObservedObject var store: FanStore
    var fontSize: CGFloat = 12
    @State private var open = false

    var body: some View {
        Button { open.toggle() } label: {
            HStack(spacing: 6) {
                Circle().fill(store.selected?.online == true ? Color.green : Color(red: 0.85, green: 0.72, blue: 0.49)).frame(width: 6, height: 6)
                Text(store.connectionSummary).lineLimit(1)
                Image(systemName: "chevron.down").font(.system(size: fontSize - 3, weight: .bold)).opacity(0.6)
            }
            .font(.system(size: fontSize, weight: .medium)).foregroundStyle(Color.ink.opacity(0.5))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .help("Show connected devices")
        .accessibilityHint("Shows the devices connected to this fan")
        .popover(isPresented: $open, arrowEdge: .bottom) { DevicesPopover(store: store) }
    }
}

/// The one control under the fan, shown only when it's useful:
/// Connect while the fan can't be reached, a short "Connected" note when it connects,
/// Sync only while another device shows a different report, and nothing otherwise.
struct ConnectionSlot: View {
    @ObservedObject var store: FanStore
    var height: CGFloat = 44
    var fontSize: CGFloat = 18
    var sidePadding: CGFloat = 20
    var fullWidth = false
    /// Opens the connect screen when no fan has been found at all.
    var onConnect: () -> Void
    @State private var justConnected = false
    @State private var noteTimer: Task<Void, Never>?

    private static let gold = Color(red: 0.85, green: 0.72, blue: 0.49)
    private static let green = Color(red: 0.2, green: 0.78, blue: 0.35)
    private enum Mode: Equatable { case connect, connected, sync, hidden }

    private var connected: Bool { store.selected?.online == true }
    private var mode: Mode {
        if !connected || store.reconnecting { return .connect }
        if store.syncing || store.needsSync { return .sync }
        return justConnected ? .connected : .hidden
    }

    var body: some View {
        ZStack {
            switch mode {
            case .connect:
                ConnectButton(busy: store.reconnecting, height: height, fontSize: fontSize, sidePadding: sidePadding, fullWidth: fullWidth) {
                    if store.selected == nil { onConnect() } else { store.reconnect() }
                }
                .transition(.opacity.combined(with: .scale(scale: 0.95)))
            case .connected:
                HStack(spacing: 8) {
                    Circle().fill(Self.green).frame(width: 7, height: 7).shadow(color: Self.green.opacity(0.8), radius: 4)
                    Text("Connected")
                }
                .font(.system(size: fontSize * 0.85, weight: .semibold, design: .rounded))
                .foregroundStyle(Color.ink.opacity(0.75))
                .frame(height: height)
                .transition(.opacity)
                .accessibilityElement(children: .combine)
            case .sync:
                syncButton.transition(.opacity.combined(with: .scale(scale: 0.95)))
            case .hidden:
                EmptyView()
            }
        }
        .animation(.spring(response: 0.45, dampingFraction: 0.85), value: mode)
        .onChange(of: connected) { now in flashConnected(now) }
        .onAppear { if connected { flashConnected(true) } }
    }

    private var syncButton: some View {
        Button { Haptics.tap(); store.sync() } label: {
            HStack(spacing: 7) {
                if store.syncing { ProgressView().controlSize(.small).tint(Self.gold) }
                else { Image(systemName: "arrow.triangle.2.circlepath") }
                Text(store.syncing ? "Syncing…" : "Sync")
            }
            .font(.system(size: fontSize, weight: .bold, design: .rounded))
            .foregroundStyle(Self.gold)
            .padding(.horizontal, sidePadding)
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .frame(height: height)
            .background(Capsule().fill(Color.ink.opacity(0.06)))
            .overlay(Capsule().strokeBorder(Self.gold.opacity(0.35), lineWidth: 1))
            .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .disabled(store.syncing)
        .accessibilityHint("Another device shows a different fan state. Gets the latest state without changing the fan")
    }

    /// Shows "Connected" for a moment, then the slot clears.
    private func flashConnected(_ now: Bool) {
        noteTimer?.cancel()
        justConnected = now
        guard now else { return }
        noteTimer = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 2_200_000_000)
            guard !Task.isCancelled else { return }
            justConnected = false
        }
    }
}
