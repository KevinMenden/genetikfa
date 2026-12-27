import XCTest
@testable import GenetikCore

final class ExportTests: XCTestCase {
    func testRoundTrip() throws {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let book = UUID(), hl = UUID(), card = UUID()
        let anchor = TextAnchor(href: "OEBPS/kap1.xhtml", quote: "50 Prozent", prefix: "Wiederholungsrisiko von ", suffix: ", unabhängig", progression: 0.3)
        let export = StudyExport(
            exportedAt: now, appVersion: "0.2.0 (1)",
            books: [.init(id: book, title: "Buch", author: nil, epubIdentifier: "isbn")],
            highlights: [.init(id: hl, bookID: book, anchor: anchor, chapterTitle: "1", color: "yellow",
                               noteText: "Merken!", drawing: Data([1, 2, 3]), createdAt: now, modifiedAt: now)],
            cards: [.init(id: card, bookID: book, highlightID: hl, front: "Risiko AD?", back: "50 %",
                          memory: .new(at: now), createdAt: now, modifiedAt: now)],
            reviews: [.init(id: UUID(), cardID: card, rating: .good, reviewedAt: now)])
        let back = try StudyExport.from(export.jsonData())
        XCTAssertEqual(back, export)
    }

    func testRejectsForeignJSON() {
        XCTAssertThrowsError(try StudyExport.from(Data(#"{"format":"x","version":1,"exportedAt":"2026-01-01T00:00:00Z","appVersion":"","books":[],"highlights":[],"cards":[],"reviews":[]}"#.utf8)))
    }

    func testMerge() {
        let a = Date(timeIntervalSince1970: 100), b = Date(timeIntervalSince1970: 200)
        XCTAssertEqual(MergeDecision.decide(existingModifiedAt: nil, incomingModifiedAt: a), .insert)
        XCTAssertEqual(MergeDecision.decide(existingModifiedAt: a, incomingModifiedAt: b), .update)
        XCTAssertEqual(MergeDecision.decide(existingModifiedAt: b, incomingModifiedAt: a), .skip)
    }

    func testAnchorPicksOccurrenceByContext() {
        let text = "Risiko 50 Prozent bei AD. Später: Wiederholungsrisiko von 50 Prozent, unabhängig vom Geschlecht."
        let anchor = TextAnchor(href: "", quote: "50 Prozent", prefix: "risiko von ", suffix: ", unab", progression: 0)
        let off = anchor.locate(in: text)
        XCTAssertEqual(off, (text as NSString).range(of: "von 50").location + 4)
    }
}
