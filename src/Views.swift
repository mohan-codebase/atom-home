import SwiftUI
import Combine

private let gold = Color(red: 0.85, green: 0.72, blue: 0.49)
private let soft = Color.ink.opacity(0.5)

struct FanView: View {
    @ObservedObject var store: FanStore

    private var fan: NearbyFan? { store.selected }
    private var state: FanState? { fan?.state }
    private var available: Bool { fan?.online == true && fan?.supported == true && store.pending == nil }

    private var connection: String {
        guard let fan else { return "Searching" }
        if !fan.online { return "Offline" }
        if !fan.supported { return "Series \(fan.series) unsupported" }
        return fan.manual ? "Manual" : "Connected"
    }
    private var headline: String {
        guard let state else { return "—" }
        guard state.power else { return "Off" }
        return state.speed == 6 ? "Boost" : "Speed \(state.speed)"
    }
    private var message: String? {
        if store.pending != nil { return nil }
        let text = store.discoveryError ?? store.notice
        return text == store.stateDetail ? nil : text   // never repeat the line above
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                ConnectionStatusButton(store: store)
                Spacer()
                Button { openSettingsWindow() } label: {
                    Image(systemName: "slider.horizontal.3").font(.system(size: 14, weight: .medium)).frame(width: 28, height: 28).contentShape(Rectangle())
                }
                .buttonStyle(.plain).foregroundStyle(soft).accessibilityLabel("Settings").help("Settings (⌘,)")
            }
            .frame(height: 32)
            .padding(.top, 28)

            Spacer(minLength: 4)
            FanArtwork(running: fan?.online == true && state?.power == true, speed: state?.speed ?? 1, light: state?.light ?? false,
                       size: 250)
            if store.fans.count > 1 {
                Picker("Fan", selection: Binding(get: { fan?.id ?? "" }, set: { store.select($0) })) {
                    ForEach(store.fans) { item in Text("\(item.series) · \(item.id.suffix(4))").tag(item.id) }
                }.labelsHidden().frame(width: 180).padding(.top, 4)
            }
            // Same deck as the iPhone: speed, what the fan is doing, a speed slider and Connect/Sync/Light/Power pills.
            FanDeck(store: store, height: 272, sliderWidth: 128, headlineSize: 30, infoHeight: 76) { openSettingsWindow() }
                .padding(.top, 8)
            Spacer(minLength: 8)
            CreditLine(size: 10).padding(.bottom, 16)
        }
        .padding(.horizontal, 24)
        .frame(width: 380, height: 730)
        .background(Color.canvas)
        .followAppearance()
        .tint(Color.goldText)
        .animation(.easeInOut(duration: 0.25), value: state)
        .onAppear { store.start() }
    }

    /// Fixed-height slot under the status line (Connect or the latest notice) so the layout never jumps.
    private var statusSlot: some View {
        let connected = fan?.online == true
        return VStack(spacing: 8) {
            ConnectButton(busy: store.reconnecting, connected: connected, syncing: store.syncing, height: 36, fontSize: 15, sidePadding: 16) {
                if connected { store.sync() } else if fan == nil { openSettingsWindow() } else { store.reconnect() }
            }
            if let message {
                Text(message)
                    .font(.system(size: 11, weight: .medium)).foregroundStyle(Color.goldText)
                    .multilineTextAlignment(.center).lineLimit(2)
            }
        }
        .frame(minHeight: 36, alignment: .top)
    }

    private func round(_ symbol: String, label: String, size: CGFloat, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol)
                .font(.system(size: size * 0.36, weight: .medium))
                .frame(width: size, height: size)
                .foregroundStyle(active ? Color.black.opacity(0.85) : Color.ink)
                .background(Circle().fill(active ? gold : Color.ink.opacity(0.07)))
                .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .help(label)
        .accessibilityLabel(label)
        .accessibilityValue(active ? "On" : "Off")
    }

}
