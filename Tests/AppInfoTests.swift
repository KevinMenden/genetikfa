import XCTest
@testable import GenetikFA

final class AppInfoTests: XCTestCase {
    func testCountdownCountsWholeDays() {
        let cal = Calendar(identifier: .gregorian)
        let today = cal.date(from: DateComponents(year: 2026, month: 12, day: 27, hour: 22))!
        let exam = cal.date(from: DateComponents(year: 2026, month: 12, day: 31, hour: 8))!
        XCTAssertEqual(ExamCountdown.daysRemaining(from: today, to: exam, calendar: cal), 4)
    }

    func testCountdownNeverNegative() {
        let cal = Calendar(identifier: .gregorian)
        let today = cal.date(from: DateComponents(year: 2028, month: 7, day: 1))!
        let exam = cal.date(from: DateComponents(year: 2028, month: 6, day: 1))!
        XCTAssertEqual(ExamCountdown.daysRemaining(from: today, to: exam, calendar: cal), 0)
    }
}
