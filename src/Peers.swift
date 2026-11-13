import Foundation
import Darwin

/// Presence announcement exchanged between Atom Control apps on the same Wi-Fi (UDP 5627).
/// The fan never receives these: it listens on 5600 and broadcasts on 5625.
struct PeerAnnouncement: Equatable, Sendable {
    static let port: UInt16 = 5627
    static let platforms: Set<String> = ["Mac", "iPhone", "iPad", "Android", "Windows"]

    var id: String          // random per-install identifier, not tied to hardware
    var name: String        // device name shown to other devices
    var platform: String
    var fan: String?        // selected fan's device id (lowercase hex) or nil
    var fanIP: String?      // selected fan's IPv4 address, so manual and discovered entries match
    var bye = false         // sent when the app goes to the background or quits
    var reply = false       // direct answer to an announcement; never answered again (prevents ping-pong)
    var state: UInt32? = nil    // last state bits this device heard from the fan
    var stateAt: Double? = nil  // when it heard them (Unix seconds)
    var series: String? = nil   // fan series, e.g. "S2", so a relayed fan can be controlled
    var direct = false          // this device hears the fan itself, so others may connect through it
    var stateAge: Double? = nil // seconds since it heard them; clock-independent, preferred over stateAt
    var sync = false            // asks every device to answer right away with its latest report

    func data() -> Data {
        var object: [String: Any] = ["app": "atomcontrol", "v": 1, "id": id, "name": name, "platform": platform]
        if let fan { object["fan"] = fan }
        if let fanIP { object["fanIP"] = fanIP }
        if bye { object["bye"] = true }
        if reply { object["reply"] = true }
        if let state, let stateAt { object["state"] = state; object["stateAt"] = Int(stateAt) }
        if state != nil, let stateAge { object["stateAge"] = (max(0, stateAge) * 10).rounded() / 10 }
        if sync { object["sync"] = true }
        if let series { object["series"] = series }
        if direct { object["direct"] = true }
        return (try? JSONSerialization.data(withJSONObject: object, options: [.sortedKeys])) ?? Data()
    }

    static func parse(_ data: Data) -> PeerAnnouncement? {
        guard data.count <= 1024,
              let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              object["app"] as? String == "atomcontrol", object["v"] as? Int == 1,
              let id = object["id"] as? String, (8...64).contains(id.count),
              id.allSatisfy({ $0.isLetter || $0.isNumber || $0 == "-" }),
              let platform = object["platform"] as? String, platforms.contains(platform)
        else { return nil }
        let rawName = (object["name"] as? String ?? platform).trimmingCharacters(in: .whitespacesAndNewlines)
        // Drop control, format (including bidi overrides) and separator characters that could disguise a name.
        let cleaned = String(String.UnicodeScalarView(rawName.unicodeScalars.filter { scalar in
            switch scalar.properties.generalCategory {
            case .control, .format, .lineSeparator, .paragraphSeparator, .surrogate, .privateUse, .unassigned: return false
            default: return true
            }
        })).trimmingCharacters(in: .whitespacesAndNewlines)
        let name = String((cleaned.isEmpty ? platform : cleaned).prefix(40))
        var fan = (object["fan"] as? String)?.lowercased()
        if let value = fan, !(value.count == 12 && value.allSatisfy(\.isHexDigit)) && !value.hasPrefix("manual-") { fan = nil }
        var fanIP = object["fanIP"] as? String
        if let value = fanIP, value.split(separator: ".").count != 4 || value.count > 15 { fanIP = nil }
        var state: UInt32?, stateAt: Double?, stateAge: Double?
        if let bits = (object["state"] as? NSNumber)?.int64Value, (0...0xFFFF_FFFF).contains(bits) {
            if let at = (object["stateAt"] as? NSNumber)?.doubleValue, at > 1_600_000_000, at < 4_000_000_000 { stateAt = at.rounded(.down) }
            if let age = (object["stateAge"] as? NSNumber)?.doubleValue, age.isFinite, age >= 0, age < 7 * 86_400 { stateAge = age }
            if stateAt != nil || stateAge != nil { state = UInt32(bits) } else { stateAt = nil }
        }
        var series = object["series"] as? String
        if let value = series, !((1...4).contains(value.count) && value.allSatisfy { $0.isASCII && ($0.isLetter || $0.isNumber) }) { series = nil }
        return PeerAnnouncement(id: id, name: name, platform: platform, fan: fan, fanIP: fanIP,
                                bye: object["bye"] as? Bool == true, reply: object["reply"] as? Bool == true,
                                state: state, stateAt: stateAt, series: series, direct: object["direct"] as? Bool == true,
                                stateAge: stateAge, sync: object["sync"] as? Bool == true)
    }
}

struct Peer: Identifiable, Sendable {
    var announcement: PeerAnnouncement
    var ip: String
    var lastSeen: Date
    var id: String { announcement.id }
    var online: Bool { Date().timeIntervalSince(lastSeen) < 10 }
}

/// Broadcasts this device's presence and listens for other Atom Control apps.
final class PeerPresence: @unchecked Sendable {
    private let queue = DispatchQueue(label: "local.atomcontrol.peers")
    private var source: DispatchSourceRead?
    private var socketFD: Int32 = -1
    private let port: UInt16
    var onAnnouncement: (@Sendable (PeerAnnouncement, String) -> Void)?

    init(port: UInt16 = PeerAnnouncement.port) { self.port = port }

    func start() throws {
        guard source == nil else { return }
        let fd = Darwin.socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        guard fd >= 0 else { throw failure("Couldn’t open device presence") }
        var on: Int32 = 1
        let size = socklen_t(MemoryLayout.size(ofValue: on))
        setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, &on, size)
        setsockopt(fd, SOL_SOCKET, SO_REUSEPORT, &on, size)   // several apps on one host each get every broadcast
        setsockopt(fd, SOL_SOCKET, SO_BROADCAST, &on, size)
        var address = sockaddr_in()
        address.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        address.sin_family = sa_family_t(AF_INET)
        address.sin_port = port.bigEndian
        address.sin_addr = in_addr(s_addr: INADDR_ANY)
        let bound = withUnsafePointer(to: &address) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { Darwin.bind(fd, $0, socklen_t(MemoryLayout<sockaddr_in>.size)) }
        }
        guard bound == 0, fcntl(fd, F_SETFL, O_NONBLOCK) == 0 else {
            let error = failure("Couldn’t listen for other devices on port \(port)"); Darwin.close(fd); throw error
        }
        socketFD = fd
        let reader = DispatchSource.makeReadSource(fileDescriptor: fd, queue: queue)
        reader.setEventHandler { [weak self] in self?.receive(fd) }
        reader.setCancelHandler { Darwin.close(fd) }
        source = reader
        reader.resume()
    }

    private func receive(_ fd: Int32) {
        for _ in 0..<64 {
            var buffer = [UInt8](repeating: 0, count: 1025)
            var sender = sockaddr_in()
            var length = socklen_t(MemoryLayout<sockaddr_in>.size)
            let count = withUnsafeMutablePointer(to: &sender) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { Darwin.recvfrom(fd, &buffer, buffer.count, 0, $0, &length) }
            }
            guard count >= 0 else { break }
            guard count <= 1024, let announcement = PeerAnnouncement.parse(Data(buffer.prefix(count))) else { continue }
            var ip = [CChar](repeating: 0, count: Int(INET_ADDRSTRLEN))
            guard inet_ntop(AF_INET, &sender.sin_addr, &ip, socklen_t(INET_ADDRSTRLEN)) != nil else { continue }
            onAnnouncement?(announcement, String(cString: ip))
        }
    }

    /// Broadcasts to the local network. Returns false when the OS refuses (for example iOS without the multicast entitlement).
    @discardableResult func announce(_ announcement: PeerAnnouncement, to host: String = "255.255.255.255") -> Bool {
        guard socketFD >= 0 else { return false }
        let data = announcement.data()
        var target = sockaddr_in()
        target.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        target.sin_family = sa_family_t(AF_INET)
        target.sin_port = port.bigEndian
        guard inet_pton(AF_INET, host, &target.sin_addr) == 1 else { return false }
        let fd = socketFD
        let sent = data.withUnsafeBytes { bytes in
            withUnsafePointer(to: &target) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                    Darwin.sendto(fd, bytes.baseAddress, bytes.count, 0, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
                }
            }
        }
        return sent == data.count
    }

    func stop() { source?.cancel(); source = nil; socketFD = -1 }

    private func failure(_ prefix: String) -> ProtocolError { .socket("\(prefix): \(String(cString: strerror(errno))).") }

    deinit { source?.cancel() }
}
