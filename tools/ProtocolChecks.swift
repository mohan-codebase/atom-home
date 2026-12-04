import Foundation
import Darwin

@main struct ProtocolChecks {
    static func check(_ condition: @autoclosure () -> Bool, _ message: String) {
        if !condition() { fputs("FAIL: \(message)\n", stderr); exit(1) }
    }

    static func main() throws {
        for speed in 1...6 {
            var motion = FanMotion()
            for _ in 0..<360 { motion.advance(speed: speed, running: true, elapsed: 1 / 60) }
            check(abs(motion.velocity - FanMotion.rates[speed - 1]) < 0.02, "Distinct rotation rate for speed \(speed)")
            let before = motion.velocity
            motion.advance(speed: speed, running: false, elapsed: 1 / 60)
            check(motion.velocity > 0 && motion.velocity < before, "Fan coasts down rather than jumping to rest")
            for _ in 0..<600 { motion.advance(speed: speed, running: false, elapsed: 1 / 60) }
            check(motion.velocity == 0, "Fan stops after coasting")
        }
        let state = FanState(stateString: "20,1,B,5,50.00,0,0,R1,END")!
        check(state.power && state.speed == 4 && !state.light, "Official decimal state example")
        let packed: UInt32 = 0x10 | 0x20 | 0x80 | 6 | (4 << 16)
        let full = FanState(stateString: "\(packed),END")!
        check(full.power && full.light && full.sleep && full.speed == 6 && full.timer == 4, "Bitfield masks")
        check(FanState(stateString: "-1,END") == nil, "Reject signed bitfields")
        check(FanState(stateString: "4294967296,END") == nil, "Reject overflow")
        check(FanPacket.parse(Data("bad_packet".utf8)) == nil, "Reject invalid beacon")
        check(FanPacket.parse(Data(repeating: 65, count: 8193)) == nil, "Bound packets")
        if case .beacon(let id, let series) = FanPacket.parse(Data("A1B2C3D4E5F6_S2".utf8)) {
            check(id == "a1b2c3d4e5f6" && series == "S2", "Normalize documented beacon")
        } else { check(false, "Parse beacon") }
        let report = Data(#"{"device_id":"a1b2c3d4e5f6","message_id":"one","state_string":"20,END"}"#.utf8)
        if case .state(_, let messageID, let value) = FanPacket.parse(report) {
            check(messageID == "one" && value == state, "Parse state envelope")
        } else { check(false, "Parse state") }
        let firmwareReport = Data(#"{"device_id":"a1b2c3d4e5f6","message_id":"firmware","state_string":"35379,1,B,0,88,89,156,S2,END"}"#.utf8)
        let encoded = Data(firmwareReport.map { String(format: "%02x", $0) }.joined().utf8)
        if case .state(let id, _, let value) = FanPacket.parse(encoded) {
            check(id == "a1b2c3d4e5f6" && value.power && value.speed == 3, "Real S2 hex-encoded reply")
        } else { check(false, "Parse hex-encoded firmware state") }
        check(FanPacket.parse(encoded.dropLast()) == nil, "Reject odd-length hex")
        check(FanPacket.parse(Data("7bZZ7d".utf8)) == nil, "Reject malformed hex")
        check(FanCommand.speed(4).confirmed(by: state), "Confirm requested speed")
        check(!FanCommand.power(false).confirmed(by: state), "Reject unrelated confirmation")
        check(!FanCommand.brightness(50).confirmed(by: full), "Do not invent S2 brightness feedback")
        // The fan reports its timer in hours (checked on a Renesa Elite S2): the six-hour setting comes back as 6.
        let oneHour = FanState(raw: 0x1e411), sixHours = FanState(raw: 0x6e411), none = FanState(raw: 0xe411)
        check(oneHour.timerPreset == 1 && sixHours.timerPreset == 4 && none.timerPreset == 0 && full.timerPreset == 4, "Timer setting from the reported hours")
        check(FanCommand.timer(4).confirmed(by: sixHours) && FanCommand.timer(1).confirmed(by: oneHour) && FanCommand.timer(0).confirmed(by: none), "The fan's report confirms a timer")
        check(!FanCommand.timer(1).confirmed(by: FanState(raw: 0x2e411)) && !FanCommand.timer(2).confirmed(by: none), "A different timer does not confirm")
        let timerHeard = Date(timeIntervalSince1970: 1_800_000_000)
        check(oneHour.timerMinutesLeft(heard: timerHeard, now: timerHeard.addingTimeInterval(600)) == 50, "Time left counts down from when the report was heard")
        check(FanState(raw: 0x0201e411).timerMinutesLeft(heard: timerHeard, now: timerHeard) == 52, "Time already used in the report is taken off")
        check(none.timerMinutesLeft(heard: timerHeard, now: timerHeard) == nil && oneHour.timerMinutesLeft(heard: timerHeard, now: timerHeard.addingTimeInterval(3700)) == nil, "No time left without a timer or after it ends")
        check(oneHour.timerMayBeRunning(heard: timerHeard, now: timerHeard.addingTimeInterval(3600)) && !oneHour.timerMayBeRunning(heard: timerHeard, now: timerHeard.addingTimeInterval(3800)) && !none.timerMayBeRunning(heard: timerHeard, now: timerHeard), "A timer is only left alone while it can still be running")
        for invalid in [FanCommand.speed(0), .speed(7), .timer(5), .brightness(9), .brightness(101)] {
            do { _ = try invalid.data(); check(false, "Reject invalid command") } catch {}
        }
        let command = try JSONSerialization.jsonObject(with: FanCommand.speed(4).data()) as! [String: Any]
        check(command.count == 2 && command["speed"] as? Int == 4 && command["power"] as? Bool == true, "Documented command envelope without cloud wrapper")

        // Exercise the real UDP receive path with a synthetic beacon on loopback.
        let received = DispatchSemaphore(value: 0)
        let transport = LANTransport(listenPort: 15625)
        transport.onPacket = { packet, ip in
            if case .beacon(let id, let series) = packet, id == "001122334455", series == "S2", ip == "127.0.0.1" { received.signal() }
        }
        try transport.start()
        let sender = Darwin.socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        defer { Darwin.close(sender) }
        var address = sockaddr_in()
        address.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        address.sin_family = sa_family_t(AF_INET)
        address.sin_port = UInt16(15625).bigEndian
        inet_pton(AF_INET, "127.0.0.1", &address.sin_addr)
        let beacon = Data("001122334455_S2".utf8)
        _ = beacon.withUnsafeBytes { bytes in
            withUnsafePointer(to: &address) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                    Darwin.sendto(sender, bytes.baseAddress, bytes.count, 0, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
                }
            }
        }
        check(received.wait(timeout: .now() + 2) == .success, "Real UDP discovery receive")

        // Capture an actual outgoing command at 127.0.0.1:5600, never at the fan.
        let receiver = Darwin.socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        defer { Darwin.close(receiver) }
        address.sin_port = UInt16(5600).bigEndian
        let bound = withUnsafePointer(to: &address) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                Darwin.bind(receiver, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        check(bound == 0, "Bind loopback command receiver")
        var timeout = timeval(tv_sec: 2, tv_usec: 0)
        setsockopt(receiver, SOL_SOCKET, SO_RCVTIMEO, &timeout, socklen_t(MemoryLayout<timeval>.size))
        try transport.send(.timer(4), to: "127.0.0.1")
        var buffer = [UInt8](repeating: 0, count: 1024)
        let count = Darwin.recv(receiver, &buffer, buffer.count, 0)
        check(count > 0, "Outgoing command received")
        let actual = try JSONSerialization.jsonObject(with: Data(buffer.prefix(max(0, count)))) as! [String: Int]
        check(actual == ["timer": 4], "Six-hour timer serializes to preset 4")
        // Device presence packets
        let hello = PeerAnnouncement(id: "abcdef12-3456", name: "Mohan’s Mac", platform: "Mac", fan: "a1b2c3d4e5f6", fanIP: "192.168.1.50")
        check(PeerAnnouncement.parse(hello.data()) == hello, "Peer announcement round trip")
        for bad in [#"{}"#, #"{"app":"atomcontrol","v":2,"id":"abcdef12","platform":"Mac"}"#, #"{"app":"atomcontrol","v":1,"id":"x","platform":"Mac"}"#,
                    #"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Linux"}"#, "not json"] {
            check(PeerAnnouncement.parse(Data(bad.utf8)) == nil, "Reject bad peer \(bad)")
        }
        let windows = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Windows","name":"Desk PC"}"#.utf8))
        check(windows?.platform == "Windows" && windows?.name == "Desk PC", "Accept Windows devices")
        let odd = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Android","fan":"zzz","fanIP":"nope","name":"  "}"#.utf8))
        check(odd?.fan == nil && odd?.fanIP == nil && odd?.name == "Android", "Sanitize peer fields")
        check(PeerAnnouncement.parse(Data(repeating: 32, count: 1025)) == nil, "Bound peer packets")
        let shared = PeerAnnouncement(id: "abcdef12-3456", name: "Phone", platform: "iPhone", fan: "a1b2c3d4e5f6", fanIP: nil, state: 17, stateAt: 1_793_960_000)
        check(PeerAnnouncement.parse(shared.data()) == shared, "Shared fan report round trip")
        let relay = PeerAnnouncement(id: "abcdef12-3456", name: "Mac", platform: "Mac", fan: "a1b2c3d4e5f6", fanIP: "192.168.1.50", state: 17, stateAt: 1_793_960_000, series: "S2", direct: true)
        check(PeerAnnouncement.parse(relay.data()) == relay, "Relay announcement round trip")
        let badSeries = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Mac","series":"S2; rm"}"#.utf8))
        check(badSeries != nil && badSeries?.series == nil && badSeries?.direct == false, "Reject malformed series")
        let disguised = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Mac","name":"Mohan\u202e\u200b\u0007’s iPhone"}"#.utf8))
        check(disguised?.name == "Mohan’s iPhone", "Strip bidi, zero-width and control characters from peer names")
        check(FanState(raw: 17).power && FanState(raw: 17).speed == 1 && !FanState(raw: 17).light, "Shared report decodes power and speed")
        let aged = PeerAnnouncement(id: "abcdef12-3456", name: "Phone", platform: "iPhone", fan: "a1b2c3d4e5f6", fanIP: nil, state: 21, stateAt: 1_793_960_000, stateAge: 2.34, sync: true)
        let agedBack = PeerAnnouncement.parse(aged.data())
        check(agedBack?.stateAge == 2.3 && agedBack?.sync == true && agedBack?.state == 21, "Report age and sync request round trip")
        let ageOnly = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Android","state":21,"stateAge":1.5}"#.utf8))
        check(ageOnly?.state == 21 && ageOnly?.stateAge == 1.5, "Accept a report that carries only its age")
        let badAge = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Android","state":21,"stateAge":-4}"#.utf8))
        check(badAge != nil && badAge?.state == nil, "Reject a negative report age")
        let oldPeer = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Mac","state":21,"stateAt":1793960000}"#.utf8))
        check(oldPeer?.state == 21 && oldPeer?.stateAge == nil && oldPeer?.sync == false, "Older versions without an age still share reports")
        let fakeReport = PeerAnnouncement.parse(Data(#"{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Mac","state":-1,"stateAt":5}"#.utf8))
        check(fakeReport != nil && fakeReport?.state == nil && fakeReport?.stateAt == nil, "Reject out-of-range shared report")

        // Two presence sockets on one host both receive a loopback announcement (SO_REUSEPORT).
        let first = PeerPresence(port: 5737), second = PeerPresence(port: 5737)
        let heard = DispatchSemaphore(value: 0)
        nonisolated(unsafe) var peerMessages: [PeerAnnouncement] = []
        let lock = NSLock()
        for channel in [first, second] {
            channel.onAnnouncement = { message, _ in lock.lock(); peerMessages.append(message); lock.unlock(); heard.signal() }
            try channel.start()
        }
        check(first.announce(hello, to: "127.0.0.1"), "Announce over loopback")
        _ = heard.wait(timeout: .now() + 2)
        _ = heard.wait(timeout: .now() + 0.5)
        lock.lock(); let got = peerMessages; lock.unlock()
        check(!got.isEmpty && got.allSatisfy { $0 == hello }, "Presence announcement received intact")
        first.stop(); second.stop()
        print("PASS: protocol parsing, ranges, confirmations, UDP loopback transport and device presence")
    }
}
