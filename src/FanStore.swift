import Foundation
import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

struct NearbyFan: Identifiable, Sendable {
    let id: String
    var series: String
    var ip: String
    var lastSeen: Date
    var state: FanState?
    var stateDate: Date?
    var messageID: String?
    var manual = false
    /// Heard through another Atom Control device because this one can't listen to the fan directly.
    var relayed = false
    /// Name of the device that shared the current report; nil when this device heard the fan itself.
    var stateVia: String?
    /// When this device last had proof that the fan is on the network it is on now: the fan's own packet, another
    /// device that hears it, or the user connecting to it by address. A remembered fan has none until then.
    var heardAt: Date?
    /// When the fan itself last reported its state to this device.
    var directAt: Date?
    /// When this device last asked the fan to settle a report from another device that disagreed with the fan's own.
    var verifyAt: Date?
    var supported: Bool { ["S1", "S2", "S3"].contains(series) }
    var online: Bool { manual || Date().timeIntervalSince(lastSeen) < 8 }
}

@MainActor final class FanStore: ObservableObject {
    @Published var fans: [NearbyFan] = []
    @Published var selectedID: String? = UserDefaults.standard.string(forKey: "selectedFan")
    @Published var notice: String?
    @Published var pending: FanCommand?
    @Published var pendingDeviceID: String?
    @Published var discoveryError: String?
    @Published var now = Date()
    /// Other Atom Control apps seen on this Wi-Fi (never includes this device).
    @Published var peers: [Peer] = []
    @Published var presenceError: String?
    /// True for a moment after the user taps Connect, while sockets restart.
    @Published var reconnecting = false
    /// True for a moment after the user taps Sync, while other devices answer with their latest reports.
    @Published var syncing = false
    /// New random identifier each launch, so this device can't be followed across networks.
    let deviceID = UUID().uuidString.lowercased()
    /// When this device last answered each address, to keep replies to one per few seconds (finding #4).
    private var lastReply: [String: Date] = [:]
    /// What this device last asked each fan for ("<fan id>.power" / ".light"). Only used to choose the next
    /// Power or Light toggle while the fan's state is unknown (a device that can't hear its reports),
    /// so a second tap can turn it off again. Never shown as the fan's state.
    private var asked: [String: Bool] = [:]
    private var presence: PeerPresence?
    private var ticks = 0
    private var transport: LANTransport?
    private var tick: Timer?
    private var expiry: Task<Void, Never>?
    private var started = false
    /// When this device last started listening for the fan. The fan reports its state only when something changes, so a
    /// report from before then (saved from an earlier session, or heard before the app went to the background) may be out of date.
    @Published private(set) var listeningSince = Date()
    /// When this app process started, to tell a fresh open from a return from the background.
    let launchedAt = Date()
    /// Fans asked for their state since listening started, so each is asked once.
    private var askedForState: Set<String> = []
    private var failedStarts = 0
    var selected: NearbyFan? { fans.first { $0.id == selectedID } ?? fans.first }

    func start() {
        guard !started else { return }
        listeningSince = Date(); askedForState = []
        UserDefaults.standard.removeObject(forKey: "deviceID")   // old fixed identifier from earlier versions
        startPresence()
        if fans.isEmpty, let saved = UserDefaults.standard.string(forKey: "manualIP"),
           !saved.trimmingCharacters(in: .whitespaces).isEmpty {
            restoreManual(saved)
        }
        startTransport()
        // The fan this device used last time appears at once with its last known state and is asked for its state
        // right away, instead of waiting for its once-a-second beacon (which only says it is there, not how it is).
        if fans.isEmpty, let id = selectedID, FanPacket.validID(id),
           let ip = UserDefaults.standard.string(forKey: Self.addressKey(id)), Self.isLocalAddress(ip),
           let series = UserDefaults.standard.string(forKey: Self.seriesKey(id)) {
            var fan = NearbyFan(id: id, series: series, ip: ip, lastSeen: Date())
            if let saved = Self.savedReport(for: id) { fan.state = saved.state; fan.stateDate = saved.date }
            fans.append(fan)
        }
        if let fan = selected { requestStateIfNeeded(fan) }
        started = true
        tick?.invalidate()
        tick = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in self?.heartbeat() }
        }
    }

    /// Opens the fan listener. On failure the heartbeat retries every few seconds, so a port that is
    /// briefly busy (old socket still closing, or another app holding it) recovers by itself.
    private func startTransport() {
        guard transport == nil else { return }
        let connection = LANTransport()
        connection.onPacket = { [weak self] packet, ip in
            Task { @MainActor [weak self] in self?.accept(packet, ip: ip) }
        }
        do {
            try connection.start()
            transport = connection; discoveryError = nil; failedStarts = 0
        } catch {
            failedStarts += 1
            // Stay quiet for the first quick retries; only explain a port that stays busy.
            // A fan reached through another device works fine, so don't alarm the user then.
            if failedStarts >= 3, selected?.online != true {
                discoveryError = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
            }
        }
    }

    /// Restarts discovery and presence without sending anything to the fan.
    func reconnect() {
        guard !reconnecting else { return }
        reconnecting = true; notice = nil; discoveryError = nil
        expiry?.cancel(); pending = nil; pendingDeviceID = nil
        transport?.stop(); transport = nil; started = false; failedStarts = 0
        presence?.stop(); presence = nil
        start()
        Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: 2_500_000_000)
            self?.reconnecting = false
        }
    }

    /// Asks every Atom Control device on this Wi-Fi for its latest fan report and shows the newest one.
    /// Nothing is sent to the fan: it only reports after a real change, so asking it would change it.
    func sync() {
        guard !syncing else { return }
        syncing = true; notice = nil
        if presence == nil { startPresence() }
        if transport == nil && started { startTransport() }
        let before = selected?.stateDate
        announce(sync: true)
        Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: 700_000_000)
            self?.announce(sync: true)   // once more, in case the first was lost
            try? await Task.sleep(nanoseconds: 1_100_000_000)
            guard let self else { return }
            self.syncing = false
            let others = self.peers(for: self.selected).count
            if let fan = self.selected, let date = fan.stateDate, date != before, let via = fan.stateVia {
                self.notice = "Updated from \(via)"
            } else if others == 0 {
                self.notice = self.selected?.stateDate == nil ? "No report yet · use any control once" : "No other devices to sync with"
            } else {
                self.notice = "In sync with \(others) other device\(others == 1 ? "" : "s")"
            }
            Haptics.confirm()
            let shown = self.notice
            try? await Task.sleep(nanoseconds: 4_000_000_000)
            if self.notice == shown { self.notice = nil }   // the result fades; the status line stays
        }
    }

    func select(_ id: String) {
        let changed = selectedID != id
        selectedID = id; UserDefaults.standard.set(id, forKey: "selectedFan")
        if changed { announce() }
    }

    func stop() {
        announce(bye: true); presence?.stop(); presence = nil; peers = []
        tick?.invalidate(); tick = nil; transport?.stop(); transport = nil; started = false; failedStarts = 0
        expiry?.cancel(); pending = nil; pendingDeviceID = nil
    }

    /// Re-adds the last manually entered fan quietly (no notice); discovery replaces it when the fan is heard.
    private func restoreManual(_ address: String) {
        let ip = address.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = ip.split(separator: ".", omittingEmptySubsequences: false)
        guard parts.count == 4, parts.allSatisfy({ UInt8($0) != nil }) else { return }
        fans.append(NearbyFan(id: "manual-\(ip)", series: "S2", ip: ip, lastSeen: Date(), manual: true))
        if selectedID == nil || selectedID?.hasPrefix("manual-") == true { selectedID = "manual-\(ip)" }
    }

    func connectManually(_ address: String) {
        let ip = address.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = ip.split(separator: ".", omittingEmptySubsequences: false)
        guard parts.count == 4, parts.allSatisfy({ UInt8($0) != nil && !$0.isEmpty }) else {
            notice = "Enter a valid IPv4 address, such as 192.168.1.50."; return
        }
        start()
        let id = "manual-\(ip)"
        fans.removeAll { $0.id == id }
        var fan = NearbyFan(id: id, series: "S2", ip: ip, lastSeen: Date(), manual: true)
        fan.heardAt = Date()   // the user says the fan is on this network
        fans.append(fan)
        select(id)
        notice = "Manual connection · state awaits a fan reply"
    }

    private func accept(_ packet: FanPacket, ip: String) {
        // A real fan is never on this device itself; loopback packets come from local test tools.
        // The iOS Simulator can only hear loopback, so previews there still work with a pretend fan.
        #if !targetEnvironment(simulator)
        guard !ip.hasPrefix("127.") else { return }
        #endif
        let id: String
        switch packet { case .beacon(let value, _), .state(let value, _, _): id = value }
        if let manual = fans.first(where: { $0.manual && $0.ip == ip }) {
            // The fan answered under its real id: carry the selection and any waiting command over to it,
            // so its reply can still confirm a command sent to the address typed by hand.
            if selectedID == manual.id { selectedID = id; UserDefaults.standard.set(id, forKey: "selectedFan") }
            if pendingDeviceID == manual.id { pendingDeviceID = id }
            for key in ["power", "light"] { asked["\(id).\(key)"] = asked.removeValue(forKey: "\(manual.id).\(key)") }
            fans.removeAll { $0.id == manual.id }
        }
        let index: Int
        if let existing = fans.firstIndex(where: { $0.id == id }) {
            // A fan that is still answering from its address can't be moved to another address by a different sender.
            // A fan whose address really changed goes quiet at the old one, and is followed after a few seconds.
            let known = fans[existing]
            if known.ip != ip, !known.relayed, Date().timeIntervalSince(known.lastSeen) < Self.addressHold { return }
            index = existing
        } else {
            makeRoom()
            guard fans.count < 32 else { return }
            var fan = NearbyFan(id: id, series: "", ip: ip, lastSeen: Date())
            if let saved = Self.savedReport(for: id) { fan.state = saved.state; fan.stateDate = saved.date }
            fans.append(fan)
            index = fans.count - 1
        }
        fans[index].ip = ip; fans[index].lastSeen = Date(); fans[index].relayed = false; fans[index].heardAt = Date()
        if UserDefaults.standard.string(forKey: Self.addressKey(id)) != ip { UserDefaults.standard.set(ip, forKey: Self.addressKey(id)) }
        switch packet {
        case .beacon(_, let series):
            fans[index].series = series
            if UserDefaults.standard.string(forKey: Self.seriesKey(id)) != series { UserDefaults.standard.set(series, forKey: Self.seriesKey(id)) }
            requestStateIfNeeded(fans[index])
        case .state(_, let messageID, let state):
            fans[index].directAt = Date()
            // Any report that shows what was asked confirms it, even a repeat of the last one (the fan answers a command
            // that changes nothing with the same state).
            if let command = pending, pendingDeviceID == id, command.confirmed(by: state) {
                expiry?.cancel(); pending = nil; pendingDeviceID = nil; notice = nil; Haptics.confirm()
            }
            // The fan repeats each report; skip only an exact repeat, never a changed state that reuses an id.
            guard fans[index].messageID != messageID || fans[index].state != state else { return }
            fans[index].messageID = messageID
            fans[index].state = state; fans[index].stateDate = Date(); fans[index].stateVia = nil
            Self.saveReport(state, at: Date(), for: id)
            announce()   // share the fresh report with other devices right away
        }
        // Only choose a fan when none is remembered. A remembered fan that hasn't been heard yet keeps its
        // place (the first fan is shown meanwhile), so another fan answering first can't replace it.
        if selectedID == nil { select(id) }
    }

    /// The value the Power button should send next: the opposite of the fan's report, or of what this
    /// device last asked for while the fan's state is unknown.
    func nextPower() -> Bool {
        guard let fan = selected else { return true }
        return !(fan.state?.power ?? asked["\(fan.id).power"] ?? false)
    }

    /// The value the Light button should send next (see `nextPower`).
    func nextLight() -> Bool {
        guard let fan = selected else { return true }
        return !(fan.state?.light ?? asked["\(fan.id).light"] ?? false)
    }

    /// Sends a command. The newest press always wins: one sent while an earlier command is still waiting for the fan
    /// replaces it instead of being ignored. Commands set absolute values, so a lost packet is simply sent again
    /// (twice, within about 1.5 s) until the fan's report confirms it.
    func send(_ command: FanCommand) {
        guard let fan = selected, fan.online, fan.supported else { return }
        Haptics.tap()
        do {
            // Sending uses its own socket, so it works even while listening is unavailable (relayed fan).
            try (transport ?? LANTransport()).send(command, to: fan.ip)
            switch command {
            case .power(let on): asked["\(fan.id).power"] = on
            case .speed: asked["\(fan.id).power"] = true
            case .light(let on): asked["\(fan.id).light"] = on
            default: break
            }
            if !command.hasDocumentedFeedback {
                notice = "Brightness sent · check the light on your fan"
                return
            }
            pending = command; pendingDeviceID = fan.id; notice = nil
            expiry?.cancel()
            let fanID = fan.id
            expiry = Task { [weak self] in
                for wait in [600_000_000, 900_000_000] as [UInt64] {
                    try? await Task.sleep(nanoseconds: wait)
                    guard !Task.isCancelled, let self, self.pending == command,
                          let target = self.fans.first(where: { $0.id == (self.pendingDeviceID ?? fanID) }) else { return }
                    try? (self.transport ?? LANTransport()).send(command, to: target.ip)   // the first packet may have been lost
                }
                try? await Task.sleep(nanoseconds: 2_500_000_000)
                guard !Task.isCancelled else { return }
                self?.pending = nil; self?.pendingDeviceID = nil
                self?.notice = "No confirmation yet. Check the fan or try again."
            }
        } catch { notice = error.localizedDescription }
    }

    // MARK: Device presence

    private func startPresence() {
        guard presence == nil else { return }
        let channel = PeerPresence()
        channel.onAnnouncement = { [weak self] announcement, ip in
            Task { @MainActor [weak self] in self?.acceptPeer(announcement, ip: ip) }
        }
        do { try channel.start(); presence = channel; presenceError = nil; announce(sync: true) }   // ask for the latest reports at once
        catch { presenceError = "Other devices can’t be counted: \(error.localizedDescription)" }
    }

    private func heartbeat() {
        now = Date(); ticks += 1
        if started && transport == nil && (failedStarts < 3 || ticks % 3 == 0) { startTransport() }
        if started && presence == nil && ticks % 5 == 0 { startPresence() }
        if ticks % 3 == 0 { announce() }
        peers.removeAll { now.timeIntervalSince($0.lastSeen) > 30 }
    }

    /// True once the fan is proven to be on the network this device is on now (see `NearbyFan.heardAt`), and recently.
    /// A fan that is only remembered from an earlier session is not: on another Wi-Fi it must not be mentioned at all.
    func isPresent(_ fan: NearbyFan) -> Bool {
        guard let heard = fan.heardAt else { return false }
        return heard >= listeningSince && Date().timeIntervalSince(heard) < 30
    }

    /// Fans that have been silent for a while make room when the list is full, so pretend fans can't block a real one.
    private func makeRoom() {
        guard fans.count >= 32 else { return }
        fans.removeAll { $0.id != selectedID && !$0.manual && Date().timeIntervalSince($0.lastSeen) > 30 }
    }

    /// How long a fan must be silent at its address before a packet from another address may move it.
    private static let addressHold: TimeInterval = 3

    private func ownAnnouncement(bye: Bool = false, reply: Bool = false, sync: Bool = false) -> PeerAnnouncement {
        // The fan, its address and this device's name are only announced on the fan's own network: after the fan has
        // been heard there. Until then (and on any other Wi-Fi) this device says nothing that identifies the user.
        let fan = selected.flatMap { isPresent($0) ? $0 : nil }
        // The device name is shared only on the fan's network (a fan is reachable) and only if allowed in Settings.
        let shareName = fan?.online == true && (UserDefaults.standard.object(forKey: "shareDeviceName") as? Bool ?? true)
        return PeerAnnouncement(id: deviceID, name: shareName ? Self.deviceName : Self.platform, platform: Self.platform,
                                fan: fan.map { $0.id.lowercased() }, fanIP: fan?.ip, bye: bye, reply: reply,
                                state: fan?.state?.raw, stateAt: fan?.stateDate?.timeIntervalSince1970.rounded(.down),
                                series: fan.flatMap { $0.series.isEmpty ? nil : $0.series },
                                direct: transport != nil && fan.map { $0.online && !$0.relayed && !$0.manual } == true,
                                stateAge: fan?.state == nil ? nil : fan?.stateDate.map { max(0, Date().timeIntervalSince($0)) },
                                sync: sync)
    }

    private func announce(bye: Bool = false, sync: Bool = false) {
        guard let presence else { return }
        let message = ownAnnouncement(bye: bye, sync: sync)
        let broadcast = presence.announce(message)
        // Also tell known devices directly: some phones can't receive broadcasts but always receive unicast.
        for peer in peers.filter({ Date().timeIntervalSince($0.lastSeen) < 30 }).prefix(16) { presence.announce(message, to: peer.ip) }
        if broadcast || !peers.isEmpty { if !bye { presenceError = nil } }
        else if !bye { presenceError = "This \(Self.platform) can’t send local broadcasts, so other Atom Control devices may not see it until one of them answers. Controlling the fan is not affected." }
    }

    private func acceptPeer(_ announcement: PeerAnnouncement, ip: String) {
        guard announcement.id != deviceID, Self.isLocalAddress(ip) else { return }   // only devices on this network
        presenceError = nil   // another device can reach us, so counting works
        // Answer directly so devices that can't receive broadcasts still learn about this one,
        // at most once per address every few seconds so this app can't be used to flood others.
        // A Sync request is answered sooner (once a second) so every screen catches up right away.
        if !announcement.bye && !announcement.reply, Date().timeIntervalSince(lastReply[ip] ?? .distantPast) > (announcement.sync ? 1 : 4) {
            lastReply[ip] = Date()
            if lastReply.count > 128 { lastReply = lastReply.filter { Date().timeIntervalSince($0.value) < 10 } }
            presence?.announce(ownAnnouncement(reply: true), to: ip)
        }
        peers.removeAll { $0.id == announcement.id }
        if !announcement.bye, peers.count < 64 { peers.append(Peer(announcement: announcement, ip: ip, lastSeen: Date())) }
        if !announcement.bye { relayFan(from: announcement); adoptReport(from: announcement) }
        peers.sort { $0.announcement.name.localizedCaseInsensitiveCompare($1.announcement.name) == .orderedAscending }
    }

    /// Adopts a newer fan report heard by another device using the same fan. Nothing is sent to the fan.
    private func adoptReport(from announcement: PeerAnnouncement) {
        guard let bits = announcement.state else { return }
        guard let index = fans.firstIndex(where: { fan in
            announcement.fan == fan.id.lowercased() || (announcement.fanIP != nil && announcement.fanIP == fan.ip)
        }) else { return }
        // Prefer the report's age: it doesn't depend on the two devices' clocks agreeing.
        // Older versions only send a timestamp, which can be seconds off between devices.
        let date: Date
        if let age = announcement.stateAge { date = Date().addingTimeInterval(-age) }
        else if let at = announcement.stateAt { date = min(Date(timeIntervalSince1970: at), Date()) }   // never trust a clock that runs ahead
        else { return }
        if let mine = fans[index].stateDate, fans[index].state != nil {
            if fans[index].state?.raw == bits { return }   // same report we already show
            if date <= mine { return }                     // older than ours
        }
        // The fan's own word wins. When this device has heard the fan itself since it started listening, a different
        // report from another device is not believed: the fan is asked instead, and its answer is the truth. Only when
        // the fan doesn't answer (this device can't hear it right now) is the other device's report shown.
        // Not asked while a timer may be running: the question is "no timer", which would cancel it.
        let fan = fans[index], now = Date()
        if let direct = fan.directAt, direct >= listeningSince, fan.online, fan.supported, !fan.manual,
           fan.state?.timer == 0, FanState(raw: bits).timer == 0 {
            if let asked = fan.verifyAt, asked > direct {
                if now.timeIntervalSince(asked) < 1.2 { return }      // still waiting for the fan's answer
            } else if fan.verifyAt.map({ now.timeIntervalSince($0) >= 5 }) ?? true {
                fans[index].verifyAt = now
                try? (transport ?? LANTransport()).send(.requestState, to: fan.ip)
                return
            } else { return }                                      // asked a moment ago and the fan answered: its word stands
        }
        fans[index].state = FanState(raw: bits); fans[index].stateDate = date
        fans[index].stateVia = announcement.name
        // Shared reports are shown (and labelled) but never confirm a command and are never saved:
        // only the fan's own reply can do that, so another device on the Wi-Fi can't fake success.
    }

    /// When this device can't hear the fan (its port is taken, or broadcasts are blocked), another
    /// Atom Control device that hears it directly vouches for it. Commands still go straight to the fan.
    private func relayFan(from announcement: PeerAnnouncement) {
        guard announcement.direct, let id = announcement.fan, FanPacket.validID(id), let ip = announcement.fanIP else { return }
        guard Self.isLocalAddress(ip) else { return }
        if let index = fans.firstIndex(where: { $0.id == id }) {
            guard fans[index].relayed, fans[index].ip == ip else { return }   // our own data wins; a relay can't move the fan
            fans[index].lastSeen = Date(); fans[index].heardAt = Date()
            if let series = announcement.series { fans[index].series = series }
            return
        }
        // If this device has heard the fan itself before, a relay must agree on its address.
        if let known = UserDefaults.standard.string(forKey: Self.addressKey(id)), known != ip { return }
        // A fan connected by address stays as it is; a device that hears a fan there proves it is on this network.
        if let manual = fans.firstIndex(where: { $0.manual && $0.ip == ip }) { fans[manual].heardAt = Date(); return }
        makeRoom()
        guard fans.count < 32 else { return }
        var fan = NearbyFan(id: id, series: announcement.series ?? "", ip: ip, lastSeen: Date())
        fan.relayed = true; fan.heardAt = Date()
        if let saved = Self.savedReport(for: id) { fan.state = saved.state; fan.stateDate = saved.date }
        fans.append(fan)
        discoveryError = nil
        if selectedID == nil { select(id) }
    }

    // MARK: Last fan report, kept across launches

    private static func reportKey(_ id: String) -> String { "lastReport.\(id.lowercased())" }
    /// The fan address this device last heard directly; relays must agree with it.
    private static func addressKey(_ id: String) -> String { "fanAddress.\(id.lowercased())" }
    private static func seriesKey(_ id: String) -> String { "fanSeries.\(id.lowercased())" }

    /// Private, link-local or loopback IPv4 only: Atom Control devices and fans live on the local network.
    nonisolated static func isLocalAddress(_ ip: String) -> Bool {
        // Plain numbers only: no empty parts, signs or leading zeros, which some systems read as another address.
        let pieces = ip.split(separator: ".", omittingEmptySubsequences: false)
        guard pieces.count == 4 else { return false }
        let parts = pieces.compactMap { piece -> UInt8? in
            guard (1...3).contains(piece.count), piece.allSatisfy({ $0.isASCII && $0.isNumber }),
                  piece == "0" || piece.first != "0" else { return nil }
            return UInt8(piece)
        }
        guard parts.count == 4 else { return false }
        guard parts[3] != 255 else { return false }   // never a broadcast address
        switch (parts[0], parts[1]) {
        case (10, _), (127, _), (192, 168), (169, 254), (172, 16...31): return true
        default: return false
        }
    }

    private static func saveReport(_ state: FanState, at date: Date, for id: String) {
        UserDefaults.standard.set([Double(state.raw), date.timeIntervalSince1970], forKey: reportKey(id))
    }

    /// The last report saved for this fan, if it is less than a week old.
    private static func savedReport(for id: String) -> (state: FanState, date: Date)? {
        guard let values = UserDefaults.standard.array(forKey: reportKey(id)) as? [Double], values.count == 2,
              values[0] >= 0, values[0] <= Double(UInt32.max) else { return nil }
        let date = min(Date(timeIntervalSince1970: values[1]), Date())
        guard Date().timeIntervalSince(date) < 7 * 86_400 else { return nil }
        return (FanState(raw: UInt32(values[0])), date)
    }

    /// Other live Atom Control devices controlling the same fan (matched by device id or fan IP).
    func peers(for fan: NearbyFan?) -> [Peer] {
        guard let fan else { return [] }
        return peers.filter { peer in
            Date().timeIntervalSince(peer.lastSeen) < 10 &&
            (peer.announcement.fan == fan.id.lowercased() || (peer.announcement.fanIP != nil && peer.announcement.fanIP == fan.ip))
        }
    }

    static var deviceName: String {
        #if os(macOS)
        return Host.current().localizedName ?? "Mac"
        #else
        return UIDevice.current.name
        #endif
    }

    static var platform: String {
        #if os(macOS)
        return "Mac"
        #else
        return UIDevice.current.userInterfaceIdiom == .pad ? "iPad" : "iPhone"
        #endif
    }

    // MARK: Strict status text shared by every screen

    static func age(_ seconds: TimeInterval) -> String {
        let s = max(0, Int(seconds))
        if s < 3 { return "just now" }
        if s < 60 { return "\(s)s ago" }
        if s < 3600 { return "\(s / 60)m ago" }
        return "\(s / 3600)h ago"
    }

    /// Connection plus device count, e.g. "Connected · 3 devices" or "Offline · seen 12s ago".
    var connectionSummary: String {
        guard let fan = selected else { return "Searching for fan" }
        if !fan.supported && !fan.manual { return "Series \(fan.series.isEmpty ? "?" : fan.series) not supported" }
        if !fan.online { return "Offline · seen \(Self.age(now.timeIntervalSince(fan.lastSeen)))" }
        let count = peers(for: fan).count + 1
        return "\(fan.manual ? "Manual" : "Connected") · \(count) device\(count == 1 ? "" : "s")"
    }

    /// True while another device on this fan shows a different report than this one, so Sync would help.
    /// A difference must outlive normal sharing (a few seconds) before it counts, so Sync doesn't flicker after each change.
    var needsSync: Bool {
        guard let fan = selected, fan.online else { return false }
        let settled = (fan.stateDate ?? .distantPast).addingTimeInterval(4)
        return peers(for: fan).contains { peer in
            guard let bits = peer.announcement.state else { return false }
            return peer.lastSeen > settled && bits != fan.state?.raw
        }
    }

    /// Line under the speed on the main screens: only shown when something needs attention
    /// (waiting, no fan, state unknown). A known state's age stays in the devices list.
    var statusLine: String? {
        if pending != nil { return stateDetail }
        guard let fan = selected, fan.state != nil, fan.stateDate != nil else { return stateDetail }
        return nil
    }

    /// The fan reports only after a change, so a device that just started listening (app opened, or back from the
    /// background) asks once with a command that changes nothing; the fan answers with a fresh report.
    private func requestStateIfNeeded(_ fan: NearbyFan) {
        guard fan.supported, !fan.manual, !isLive(fan), !askedForState.contains(fan.id) else { return }
        // A timer that may still be running is never asked about: the question is "no timer", which would cancel it.
        // Once its full length has passed it has ended, and asking is safe again.
        if let last = fan.state, last.timerMayBeRunning(heard: fan.stateDate ?? Date()) { return }
        askedForState.insert(fan.id)
        // UDP can lose a packet, and just after launch the first one sometimes goes nowhere: try up to three times.
        let id = fan.id
        Task { @MainActor [weak self] in
            for attempt in 0..<3 {
                guard let self, let fan = self.fans.first(where: { $0.id == id }), !self.isLive(fan) else { return }
                try? (self.transport ?? LANTransport()).send(.requestState, to: fan.ip)
                try? await Task.sleep(nanoseconds: attempt == 0 ? 700_000_000 : 1_500_000_000)
            }
        }
    }

    /// True when the fan's state was heard while this device was listening (or shared by a device that heard it),
    /// so it can be shown as the fan's current state rather than as its last known one.
    func isLive(_ fan: NearbyFan?) -> Bool {
        guard let fan, fan.state != nil, let date = fan.stateDate else { return false }
        return fan.stateVia != nil || date >= listeningSince
    }

    /// Exact reported state and its age, or why it is unknown.
    var stateDetail: String {
        if let pending { return "\(pending.label)… waiting for the fan" }
        guard let fan = selected else { return discoveryError ?? "No fan found on this Wi-Fi yet" }
        guard fan.state != nil, let date = fan.stateDate else { return "State unknown · use any control to sync" }
        let via = fan.stateVia.map { " · via \($0)" } ?? ""
        return "\(fan.online ? "Reported" : "Last reported") \(Self.age(now.timeIntervalSince(date)))\(via)"
    }
}
