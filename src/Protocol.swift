import Foundation

struct FanState: Equatable, Sendable {
    let power: Bool
    let speed: Int
    let light: Bool
    let sleep: Bool
    /// The running timer as the fan reports it: its length in hours (1, 2, 3 or 6), or 0 when none runs.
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

    /// The timer as the setting the apps send: 0 off, 1 = 1 hour, 2 = 2 hours, 3 = 3 hours, 4 = 6 hours.
    /// The fan reports the hours (6 for the six-hour setting); 4 is accepted too, in case a fan reports the setting.
    var timerPreset: Int {
        switch timer {
        case 1...3: return timer
        case 4, 6: return 4
        default: return 0
        }
    }
    static let timerHours = [0, 1, 2, 3, 6]
    /// Minutes of the timer already used when this report was made (the fan counts in steps of four minutes).
    var timerElapsedMinutes: Int { Int((raw >> 24) & 0xFF) * 4 }
    /// Minutes left on the timer now, for a report heard at `heard`; nil when no timer runs or it has ended.
    func timerMinutesLeft(heard: Date, now: Date = Date()) -> Int? {
        guard timerPreset != 0 else { return nil }
        let left = Double(Self.timerHours[timerPreset] * 60 - timerElapsedMinutes) - now.timeIntervalSince(heard) / 60
        return left > 0 ? Int(left.rounded(.up)) : nil
    }
    /// A reported timer may still be running: its full length (plus a margin) has not passed since the report.
    func timerMayBeRunning(heard: Date, now: Date = Date()) -> Bool {
        guard timer != 0 else { return false }
        let hours = timerPreset == 0 ? 6 : Self.timerHours[timerPreset]
        return now.timeIntervalSince(heard) < Double(hours) * 3600 + 120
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
    /// Asks for the fan's current state: the fan reports only after a command or a change. It re-sends "no timer",
    /// which changes nothing when no timer is running, and never changes power. Tested on a Renesa Elite S2 (15 Nov 2026):
    /// nothing else does the job. A zero speed change ("speedDelta": 0) is answered and keeps a timer, but turns a fan
    /// that is off back on; a zero brightness change and an empty message get no answer; an unknown key gets an error.
    /// So never replace this with speedDelta.
    case requestState

    var label: String {
        switch self {
        case .power(let on): return on ? "Turning on" : "Turning off"
        case .speed(let value): return value == 6 ? "Setting Boost" : "Setting speed \(value)"
        case .light(let on): return on ? "Turning light on" : "Turning light off"
        case .sleep(let on): return on ? "Enabling sleep" : "Disabling sleep"
        case .timer(let value): return value == 0 ? "Cancelling timer" : "Setting timer"
        case .brightness: return "Setting brightness"
        case .requestState: return "Checking the fan"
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
        case .requestState: object = ["timer": 0]
        }
        return try JSONSerialization.data(withJSONObject: object, options: .sortedKeys)
    }

    func confirmed(by state: FanState) -> Bool {
        switch self {
        case .power(let value): return state.power == value
        case .speed(let value): return state.power && state.speed == value
        case .light(let value): return state.light == value
        case .sleep(let value): return state.sleep == value
        case .timer(let value): return state.timerPreset == value   // the fan reports its timer (checked on an S2, Nov 2026)
        case .brightness: return false // S2 brightness feedback is not documented for UDP.
        case .requestState: return false
        }
    }

    var hasDocumentedFeedback: Bool {
        switch self {
        case .brightness, .requestState: return false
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
