import XCTest
@testable import GenetikCore

final class FSRSTests: XCTestCase {
    let fsrs = FSRS()
    let t0 = Date(timeIntervalSince1970: 1_800_000_000)

    func testNewCardGoodGetsDaysInterval() {
        let s = fsrs.schedule(.new(at: t0), rating: .good, at: t0)
        XCTAssertEqual(s.phase, .review)
        XCTAssertEqual(s.reps, 1)
        let days = s.due.timeIntervalSince(t0) / 86_400
        XCTAssertGreaterThanOrEqual(days, 2)
        XCTAssertLessThanOrEqual(days, 5)
    }

    func testAgainComesBackInMinutes() {
        let s = fsrs.schedule(.new(at: t0), rating: .again, at: t0)
        XCTAssertEqual(s.phase, .learning)
        XCTAssertEqual(s.due.timeIntervalSince(t0), 600, accuracy: 1)
    }

    func testIntervalsAreOrdered() {
        var state = fsrs.schedule(.new(at: t0), rating: .good, at: t0)
        let later = state.due
        let p = fsrs.preview(state, at: later)
        XCTAssertLessThan(p[.again]!.due, p[.hard]!.due)
        XCTAssertLessThanOrEqual(p[.hard]!.due, p[.good]!.due)
        XCTAssertLessThan(p[.good]!.due, p[.easy]!.due)
        state = p[.good]!
        XCTAssertGreaterThan(state.stability, fsrs.initialStability(.good))
    }

    func testLapseCountsAndReducesStability() {
        let s1 = fsrs.schedule(.new(at: t0), rating: .good, at: t0)
        let s2 = fsrs.schedule(s1, rating: .again, at: s1.due)
        XCTAssertEqual(s2.lapses, 1)
        XCTAssertEqual(s2.phase, .relearning)
        XCTAssertLessThan(s2.stability, s1.stability)
    }

    func testGoodStreakGrowsIntervals() {
        var s = fsrs.schedule(.new(at: t0), rating: .good, at: t0)
        var last = s.due.timeIntervalSince(t0)
        for _ in 0..<5 {
            let now = s.due
            s = fsrs.schedule(s, rating: .good, at: now)
            let interval = s.due.timeIntervalSince(now)
            XCTAssertGreaterThan(interval, last)
            last = interval
        }
        XCTAssertLessThanOrEqual(last / 86_400, fsrs.maximumInterval)
    }

    func testRetrievabilityAtStabilityIsNinetyPercent() {
        XCTAssertEqual(FSRS.retrievability(elapsedDays: 10, stability: 10), 0.9, accuracy: 0.001)
    }

    func testDifficultyStaysInRange() {
        var s = fsrs.schedule(.new(at: t0), rating: .again, at: t0)
        for i in 0..<20 { s = fsrs.schedule(s, rating: .again, at: t0.addingTimeInterval(Double(i + 1) * 86_400)) }
        XCTAssertLessThanOrEqual(s.difficulty, 10)
        XCTAssertGreaterThanOrEqual(s.difficulty, 1)
    }

    func testIntervalFormatter() {
        XCTAssertEqual(IntervalFormatter.short(from: t0, to: t0.addingTimeInterval(600)), "10 Min")
        XCTAssertEqual(IntervalFormatter.short(from: t0, to: t0.addingTimeInterval(4 * 86_400)), "4 T")
    }
}
