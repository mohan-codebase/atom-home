import Foundation
import Darwin

final class LANTransport: @unchecked Sendable {
    private let queue = DispatchQueue(label: "local.atomcontrol.udp")
    private var source: DispatchSourceRead?
    private var socketFD: Int32 = -1
    private let listenPort: UInt16
    var onPacket: (@Sendable (FanPacket, String) -> Void)?

    init(listenPort: UInt16 = 5625) { self.listenPort = listenPort }

    func start() throws {
        guard source == nil else { return }
        let fd = Darwin.socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        guard fd >= 0 else { throw failure("Couldn’t open the local connection") }
        var reuse: Int32 = 1
        setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, &reuse, socklen_t(MemoryLayout.size(ofValue: reuse)))
        // Lets several Atom Control apps on one host (e.g. Mac app + iOS Simulator) each receive the fan’s broadcasts.
        setsockopt(fd, SOL_SOCKET, SO_REUSEPORT, &reuse, socklen_t(MemoryLayout.size(ofValue: reuse)))
        var address = sockaddr_in()
        address.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        address.sin_family = sa_family_t(AF_INET)
        address.sin_port = listenPort.bigEndian
        address.sin_addr = in_addr(s_addr: INADDR_ANY)
        let result = withUnsafePointer(to: &address) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                Darwin.bind(fd, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        guard result == 0 else {
            let busy = errno == EADDRINUSE
            let error = busy ? ProtocolError.socket(Self.portBusy) : failure("Couldn’t listen for fans on port \(listenPort)")
            Darwin.close(fd); throw error
        }
        guard fcntl(fd, F_SETFL, O_NONBLOCK) == 0 else {
            let error = failure("Couldn’t configure discovery"); Darwin.close(fd); throw error
        }
        socketFD = fd
        let reader = DispatchSource.makeReadSource(fileDescriptor: fd, queue: queue)
        reader.setEventHandler { [weak self] in self?.receive(fd) }
        reader.setCancelHandler { Darwin.close(fd) }
        source = reader
        reader.resume()
    }

    private func receive(_ fd: Int32) {
        // Bound each callback so heavy LAN traffic cannot monopolize the queue.
        for _ in 0..<64 {
            var buffer = [UInt8](repeating: 0, count: 8193)
            var sender = sockaddr_in()
            var length = socklen_t(MemoryLayout<sockaddr_in>.size)
            let count = withUnsafeMutablePointer(to: &sender) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                    Darwin.recvfrom(fd, &buffer, buffer.count, 0, $0, &length)
                }
            }
            guard count >= 0 else { break }
            guard count <= 8192, let packet = FanPacket.parse(Data(buffer.prefix(count))) else { continue }
            var ip = [CChar](repeating: 0, count: Int(INET_ADDRSTRLEN))
            guard inet_ntop(AF_INET, &sender.sin_addr, &ip, socklen_t(INET_ADDRSTRLEN)) != nil else { continue }
            onPacket?(packet, String(cString: ip))
        }
    }

    func send(_ command: FanCommand, to ip: String) throws {
        let data = try command.data()
        var target = sockaddr_in()
        target.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        target.sin_family = sa_family_t(AF_INET)
        target.sin_port = UInt16(5600).bigEndian
        guard inet_pton(AF_INET, ip, &target.sin_addr) == 1 else { throw ProtocolError.socket("The fan’s network address is invalid.") }
        let fd = Darwin.socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        guard fd >= 0 else { throw failure("Couldn’t send the command") }
        defer { Darwin.close(fd) }
        let count = data.withUnsafeBytes { bytes in
            withUnsafePointer(to: &target) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                    Darwin.sendto(fd, bytes.baseAddress, bytes.count, 0, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
                }
            }
        }
        guard count == data.count else { throw failure("Couldn’t reach the fan. Allow Local Network access in System Settings") }
    }

    private func failure(_ prefix: String) -> ProtocolError {
        .socket("\(prefix): \(String(cString: strerror(errno))).")
    }

    /// Shown while another app (usually Atomberg Home) holds the fan's port; the store keeps retrying.
    static let portBusy = "Another app is using the fan connection, often Atomberg Home. Close it; Atom Control reconnects by itself."

    /// Stops listening and releases the port now, so a restart can bind again.
    func stop() { source?.cancel(); source = nil; socketFD = -1 }

    deinit { source?.cancel() }
}
