@preconcurrency import CoreBluetooth
import Foundation
import Observation

/// The iPhone's side of the link: a background-capable Bluetooth central talking to the watch's WristBridge service.
@MainActor @Observable
final class WatchLink: NSObject {
    enum State: String { case off = "Bluetooth off", searching = "Searching", connecting = "Connecting", ready = "Connected" }

    static let service = CBUUID(string: "6E1A0001-7A6B-4C8E-9F3B-57A1B2C3D4E5")
    static let control = CBUUID(string: "6E1A0002-7A6B-4C8E-9F3B-57A1B2C3D4E5")
    static let events = CBUUID(string: "6E1A0003-7A6B-4C8E-9F3B-57A1B2C3D4E5")
    static let l2capPsm = CBUUID(string: "6E1A0004-7A6B-4C8E-9F3B-57A1B2C3D4E5")
    private static let restoreId = "dev.wristbridge.central"
    private static let savedPeripheralKey = "watchPeripheral"

    private(set) var state: State = .off
    private(set) var watchName: String?
    private(set) var watchBattery: Int?
    private(set) var l2capPSM: UInt16?
    private(set) var peripheral: CBPeripheral?
    /// Bulk L2CAP stream; opened automatically once the link is ready.
    @ObservationIgnored let bulk = BulkChannel()

    @ObservationIgnored private var central: CBCentralManager!
    @ObservationIgnored private var controlChar: CBCharacteristic?
    @ObservationIgnored private let assembler = FrameAssembler()
    @ObservationIgnored private var subscribers: [UUID: AsyncStream<Frame>.Continuation] = [:]
    @ObservationIgnored private var writeWaiter: CheckedContinuation<Void, Error>?
    @ObservationIgnored private var sendTail: Task<Void, Error>?

    override init() {
        super.init()
        #if DEBUG
        if DemoData.isOn {
            state = .ready
            watchName = "Galaxy Watch7"
            watchBattery = 76
            return
        }
        #endif
        bulk.onClose = { [weak self] in
            // Only the L2CAP channel dropped: reopen it while the GATT link is still up.
            guard let self, self.state == .ready, let psm = self.l2capPSM, let peripheral = self.peripheral else { return }
            Task { @MainActor in
                try? await Task.sleep(for: .seconds(1))
                if self.state == .ready, !self.bulk.isOpen { peripheral.openL2CAPChannel(psm) }
            }
        }
        central = CBCentralManager(delegate: self, queue: .main, options: [CBCentralManagerOptionRestoreIdentifierKey: Self.restoreId])
    }

    /// A stream of every frame from the watch; each caller gets its own stream.
    func frames() -> AsyncStream<Frame> {
        let id = UUID()
        return AsyncStream { continuation in
            subscribers[id] = continuation
            continuation.onTermination = { _ in Task { @MainActor in self.subscribers[id] = nil } }
        }
    }

    /// Sends a frame, one write-with-response per chunk; sends are serialized.
    func send(_ frame: Frame) async throws {
        let previous = sendTail
        let task = Task { @MainActor in
            _ = try? await previous?.value
            guard state == .ready, let peripheral, let controlChar else { throw LinkError.notConnected }
            // MTU-sized chunks: larger "long writes" use prepared writes, which the watch doesn't support.
            for chunk in frame.chunks(max: peripheral.maximumWriteValueLength(for: .withoutResponse)) {
                do {
                    try await withCheckedThrowingContinuation { (c: CheckedContinuation<Void, Error>) in
                        writeWaiter = c
                        peripheral.writeValue(chunk, for: controlChar, type: .withResponse)
                    }
                } catch {
                    let ns = error as NSError
                    LinkLog.shared.append("write failed: \(ns.domain) \(ns.code)")
                    recoverAfterWriteFailure()
                    throw error
                }
            }
        }
        sendTail = task
        try await task.value
    }

    @ObservationIgnored private var lastRecovery = Date.distantPast

    /// A rejected write usually means our cached handles are stale (the watch app restarted). Rediscover them,
    /// at most every 10 s, without re-subscribing, so a failure can't set off a resubscribe/sync loop.
    private func recoverAfterWriteFailure() {
        guard Date.now.timeIntervalSince(lastRecovery) > 10, let peripheral else { return }
        lastRecovery = .now
        controlChar = nil
        assembler.reset()
        peripheral.discoverServices([Self.service])
    }

    /// Re-discovers and re-subscribes. If the watch app restarted (e.g. was updated) while the Bluetooth link
    /// stayed up, the watch lost our subscription without iOS noticing; this restores it. Harmless otherwise.
    func revalidate() {
        guard central != nil else { return }  // demo mode has no Bluetooth manager
        guard let peripheral, peripheral.state == .connected else {
            if central.state == .poweredOn { findWatch() }
            return
        }
        LinkLog.shared.append("revalidate")
        // Re-writing the subscription makes the watch see us again after it restarted; toggling forces a real
        // CCCD write. The bulk channel is left alone, so a transfer in progress keeps going.
        if let events = peripheral.services?.first(where: { $0.uuid == Self.service })?.characteristics?.first(where: { $0.uuid == Self.events }) {
            peripheral.setNotifyValue(false, for: events)
            peripheral.setNotifyValue(true, for: events)
        } else {
            peripheral.discoverServices([Self.service])
        }
    }

    enum LinkError: LocalizedError {
        case notConnected, writeFailed, timeout
        var errorDescription: String? {
            switch self {
            case .notConnected: "The watch isn't connected"
            case .writeFailed: "Sending to the watch failed"
            case .timeout: "The watch didn't answer"
            }
        }
    }

    /// Sends a frame and waits for the first reply of `type` that `matches`.
    func request(_ frame: Frame, expecting type: FrameType, timeout: Duration = .seconds(10),
                 matches: @escaping @Sendable (Frame) -> Bool = { _ in true }) async throws -> Frame {
        let replies = frames()
        try await send(frame)
        return try await Self.waitFor(replies, type: type, timeout: timeout, matches: matches)
    }

    /// Waits on an already-open stream (open it before sending, so the reply can't be missed).
    nonisolated static func waitFor(_ replies: AsyncStream<Frame>, type: FrameType, timeout: Duration,
                                    matches: @escaping @Sendable (Frame) -> Bool = { _ in true }) async throws -> Frame {
        try await withThrowingTaskGroup(of: Frame.self) { group in
            group.addTask {
                for await reply in replies where reply.type == type && matches(reply) { return reply }
                throw LinkError.notConnected
            }
            group.addTask {
                try await Task.sleep(for: timeout)
                throw LinkError.timeout
            }
            let reply = try await group.next()!
            group.cancelAll()
            return reply
        }
    }

    // MARK: - Finding the watch

    private func findWatch() {
        if let saved = UserDefaults.standard.string(forKey: Self.savedPeripheralKey).flatMap(UUID.init(uuidString:)),
           let known = central.retrievePeripherals(withIdentifiers: [saved]).first {
            connect(known)
        } else if let connected = central.retrieveConnectedPeripherals(withServices: [Self.service]).first {
            connect(connected)
        } else {
            state = .searching
            central.scanForPeripherals(withServices: [Self.service])
            LinkLog.shared.append("scanning")
        }
    }

    private func connect(_ p: CBPeripheral) {
        central.stopScan()
        peripheral = p
        p.delegate = self
        watchName = p.name
        state = .connecting
        // A pending connect never times out: iOS completes it (and relaunches us) when the watch is back.
        central.connect(p)
        LinkLog.shared.append("connect \(p.identifier.uuidString.prefix(8))")
    }

    private func reset() {
        bulk.close()
        controlChar = nil
        l2capPSM = nil
        assembler.reset()
        writeWaiter?.resume(throwing: LinkError.notConnected)
        writeWaiter = nil
    }
}

extension WatchLink: @MainActor CBCentralManagerDelegate {
    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        LinkLog.shared.append("central \(central.state.rawValue)")
        if central.state == .poweredOn {
            if let peripheral { connect(peripheral) } else { findWatch() }
        } else {
            state = .off
            reset()
        }
    }

    func centralManager(_ central: CBCentralManager, willRestoreState dict: [String: Any]) {
        LinkLog.shared.append("restored by iOS")
        if let restored = (dict[CBCentralManagerRestoredStatePeripheralsKey] as? [CBPeripheral])?.first {
            peripheral = restored
            restored.delegate = self
        }
    }

    func centralManager(_ central: CBCentralManager, didDiscover peripheral: CBPeripheral, advertisementData: [String: Any], rssi RSSI: NSNumber) {
        connect(peripheral)
    }

    func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        UserDefaults.standard.set(peripheral.identifier.uuidString, forKey: Self.savedPeripheralKey)
        LinkLog.shared.append("connected")
        peripheral.discoverServices([Self.service])
    }

    func centralManager(_ central: CBCentralManager, didFailToConnect peripheral: CBPeripheral, error: Error?) {
        LinkLog.shared.append("connect failed: \(error?.localizedDescription ?? "?")")
        connect(peripheral)
    }

    func centralManager(_ central: CBCentralManager, didDisconnectPeripheral peripheral: CBPeripheral, error: Error?) {
        LinkLog.shared.append("disconnected")
        reset()
        connect(peripheral)
    }
}

extension WatchLink: @MainActor CBPeripheralDelegate {
    func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        guard let service = peripheral.services?.first(where: { $0.uuid == Self.service }) else {
            LinkLog.shared.append("WristBridge service not found")
            return
        }
        peripheral.discoverCharacteristics([Self.control, Self.events, Self.l2capPsm], for: service)
    }

    func peripheral(_ peripheral: CBPeripheral, didDiscoverCharacteristicsFor service: CBService, error: Error?) {
        for c in service.characteristics ?? [] {
            switch c.uuid {
            case Self.control: controlChar = c
            case Self.events: peripheral.setNotifyValue(true, for: c)
            case Self.l2capPsm: peripheral.readValue(for: c)
            default: break
            }
        }
    }

    func peripheral(_ peripheral: CBPeripheral, didUpdateNotificationStateFor characteristic: CBCharacteristic, error: Error?) {
        if characteristic.uuid == Self.events, characteristic.isNotifying {
            assembler.reset() // the watch resets its side on every subscribe, so start clean too
            state = .ready
            LinkLog.shared.append("ready")
        }
    }

    func peripheral(_ peripheral: CBPeripheral, didUpdateValueFor characteristic: CBCharacteristic, error: Error?) {
        guard let value = characteristic.value else { return }
        switch characteristic.uuid {
        case Self.l2capPsm where value.count >= 2:
            let psm = UInt16(value[value.startIndex]) | UInt16(value[value.startIndex + 1]) << 8
            l2capPSM = psm
            if psm != 0 && !bulk.isOpen { peripheral.openL2CAPChannel(psm) }
        case Self.events:
            for frame in assembler.feed(value) {
                if frame.type == .hello, let hello = try? frame.decode(Hello.self) { watchBattery = hello.battery }
                LinkLog.shared.append("rx \(frame.type)")
                subscribers.values.forEach { $0.yield(frame) }
            }
        default: break
        }
    }

    func peripheral(_ peripheral: CBPeripheral, didWriteValueFor characteristic: CBCharacteristic, error: Error?) {
        let waiter = writeWaiter
        writeWaiter = nil
        if let error { waiter?.resume(throwing: error) } else { waiter?.resume() }
    }

    func peripheral(_ peripheral: CBPeripheral, didOpen channel: CBL2CAPChannel?, error: Error?) {
        if let channel { bulk.attach(channel) } else { LinkLog.shared.append("bulk open failed: \(error?.localizedDescription ?? "?")") }
    }

    func peripheral(_ peripheral: CBPeripheral, didModifyServices invalidatedServices: [CBService]) {
        reset()
        peripheral.discoverServices([Self.service])
    }
}

private struct Hello: Decodable { let v: Int; let battery: Int }
