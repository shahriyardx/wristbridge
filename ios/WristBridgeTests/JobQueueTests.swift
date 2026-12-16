import XCTest
@testable import WristBridge

@MainActor
final class JobQueueTests: XCTestCase {
    func testJobsRunOneAfterAnother() async {
        let queue = JobQueue()
        var log: [String] = []
        queue.enqueue("Sending a") { log.append("a start"); try await Task.sleep(for: .milliseconds(100)); log.append("a end") }
        queue.enqueue("Saving b") { log.append("b start"); log.append("b end") }
        XCTAssertEqual(queue.waiting, 1)
        await queue.idle()
        XCTAssertEqual(log, ["a start", "a end", "b start", "b end"])
        XCTAssertNil(queue.current)
        XCTAssertEqual(queue.waiting, 0)
    }

    func testCancelStopsOnlyTheRunningJob() async {
        let queue = JobQueue()
        var ran: [String] = []
        queue.enqueue("long") { try await Task.sleep(for: .seconds(5)); ran.append("long") }
        queue.enqueue("next") { ran.append("next") }
        try? await Task.sleep(for: .milliseconds(50))
        queue.cancelCurrent()
        await queue.idle()
        XCTAssertEqual(ran, ["next"])
    }

    func testErrorsAreReported() async {
        let queue = JobQueue()
        var reported: String?
        queue.onError = { reported = $0.localizedDescription }
        queue.enqueue("fail") { throw URLError(.timedOut) }
        await queue.idle()
        XCTAssertNotNil(reported)
    }
}
