import Foundation
import GenetikCore

/// Welche Karten jetzt dran sind: fällige Wiederholungen plus begrenzt viele neue Karten pro Tag.
struct ReviewQueue {
    var dueReviews: [Flashcard]
    var newToday: [Flashcard]
    var learningSoon: [Flashcard]

    init(cards: [Flashcard], newPerDay: Int, now: Date, calendar: Calendar = .current) {
        let startOfDay = calendar.startOfDay(for: now)
        let endOfDay = calendar.date(byAdding: .day, value: 1, to: startOfDay)!
        let introducedToday = cards.filter { ($0.firstReviewedAt ?? .distantPast) >= startOfDay }.count
        let remainingNew = max(0, newPerDay - introducedToday)

        dueReviews = cards.filter { $0.phase != .new && $0.due <= now }.sorted { $0.due < $1.due }
        newToday = Array(cards.filter { $0.phase == .new }.sorted { $0.createdAt < $1.createdAt }.prefix(remainingNew))
        learningSoon = cards.filter { $0.phase != .new && $0.due > now && $0.due < endOfDay }.sorted { $0.due < $1.due }
    }

    var isEmpty: Bool { dueReviews.isEmpty && newToday.isEmpty }

    /// Nächste Karte: erst fällige, dann neue.
    var next: Flashcard? { dueReviews.first ?? newToday.first }

    var remaining: Int { dueReviews.count + newToday.count }
}
