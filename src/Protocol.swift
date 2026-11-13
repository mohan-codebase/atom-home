import Foundation

struct FanState: Equatable, Sendable {
    let power: Bool
    let speed: Int
    let light: Bool
    let sleep: Bool
    let timer: Int
    /// The fan's state bits exactly as reported, so a report can be saved and shared unchanged.
    let raw: UInt32

    init?(stateString: String) {
        guard let field = stateString.split(separator: ",").first,
              let bits = UInt32(field) else { return nil }
        self.init(raw: bits)
    }

    init(raw bits: UInt32) {
        raw = bits
        power = bits & 0x10 != 0
        speed = Int(bits & 0x07)
        light = bits & 0x20 != 0
        sleep = bits & 0x80 != 0
        timer = Int((bits & 0x0F0000) >> 16)
    }
}

enum FanPacket: Sendable {
    case beacon(id: String, series: String)
    case state(id: String, messageID: String, state: FanState)

    static func validID(_ id: String) -> Bool {
        id.count == 12 && id.utf8.allSatisfy { (48...57).contains($0) || (97...102).contains($0) || (65...70).contains($0) }
    }

    static func parse(_ data: Data) -> FanPacket? {
        guard data.count <= 8192, let text = String(data: data, encoding: .utf8) else { return nil }
        let parts = text.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: "_")
        if parts.count == 2, validID(String(parts[0])), parts[1].count <= 3,
           parts[1].allSatisfy({ $0.isASCII && $0.isLetter || $0.isASCII && $0.isNumber }) {
            return .beacon(id: parts[0].lowercased(), series: String(parts[1]))
        }
        struct Report: Decodable { let device_id: String; let message_id: String; let state_string: String }
        // Some S2 firmware broadcasts ASCII hex rather than raw JSON bytes.
        // Decode exactly one bounded layer; ordinary beacons were handled above.
        let bytes = Array(text.trimmingCharacters(in: .whitespacesAndNewlines).utf8)
        let jsonData: Data
        if bytes.count >= 2, bytes.count.isMultiple(of: 2), bytes.allSatisfy({
            (48...57).contains($0) || (65...70).contains($0) || (97...102).contains($0)
        }) {
            func nibble(_ byte: UInt8) -> UInt8 {
                byte <= 57 ? byte - 48 : (byte | 32) - 87
            }
            jsonData = Data(stride(from: 0, to: bytes.count, by: 2).map {
                (nibble(bytes[$0]) << 4) | nibble(bytes[$0 + 1])
            })
        } else { jsonData = data }
        guard let report = try? JSONDecoder().decode(Report.self, from: jsonData), validID(report.device_id),
              let state = FanState(stateString: report.state_string) else { return nil }
        return .state(id: report.device_id.lowercased(), messageID: report.message_id, state: state)
    }
}

enum FanCommand: Equatable, Sendable {
    case power(Bool), speed(Int), light(Bool), sleep(Bool), timer(Int), brightness(Int)

    var label: String {
        switch self {
        case .power(let on): return on ? "Turning on" : "Turning off"
        case .speed(let value): return value == 6 ? "Setting Boost" : "Setting speed \(value)"
        case .light(let on): return on ? "Turning light on" : "Turning light off"
        case .sleep(let on): return on ? "Enabling sleep" : "Disabling sleep"
        case .timer(let value): return value == 0 ? "Cancelling timer" : "Setting timer"
        case .brightness: return "Setting brightness"
        }
    }

    func data() throws -> Data {
        let object: [String: Any]
        switch self {
        case .power(let value): object = ["power": value]
        case .speed(let value):
            guard (1...6).contains(value) else { throw ProtocolError.invalidCommand }
            object = ["power": true, "speed": value]
        case .light(let value): object = ["led": value]
        case .sleep(let value): object = ["sleep": value]
        case .timer(let value):
            guard (0...4).contains(value) else { throw ProtocolError.invalidCommand }
            object = ["timer": value]
        case .brightness(let value):
            guard (10...100).contains(value) else { throw ProtocolError.invalidCommand }
            object = ["brightness": value]
        }
        return try JSONSerialization.data(withJSONObject: object, options: .sortedKeys)
    }

    func confirmed(by state: FanState) -> Bool {
        switch self {
        case .power(let value): return state.power == value
        case .speed(let value): return state.power && state.speed == value
        case .light(let value): return state.light == value
        case .sleep(let value): return state.sleep == value
        case .timer: return false // Broadcast timer units need hardware corroboration.
        case .brightness: return false // S2 brightness feedback is not documented for UDP.
        }
    }

    var hasDocumentedFeedback: Bool {
        switch self {
        case .brightness, .timer: return false
        default: return true
        }
    }
}

enum ProtocolError: LocalizedError {
    case invalidCommand, socket(String)
    var errorDescription: String? {
        switch self {
        case .invalidCommand: return "This command is outside the fan’s supported range."
        case .socket(let message): return message
        }
    }
}
