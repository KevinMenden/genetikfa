import GenetikCore
import SwiftData
import XCTest
@testable import GenetikFA

/// Prüft, dass eine Datenbank einer älteren App-Version mit allen Daten geöffnet wird.
@MainActor
final class MigrationTests: XCTestCase {
    func testV1StoreOpensWithCurrentSchema() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: dir) }
        let url = dir.appendingPathComponent("default.store")
        let bookID = UUID(), highlightID = UUID(), cardID = UUID()

        // 1. Datenbank wie in v0.2 anlegen
        do {
            let container = try ModelContainer(for: Schema(versionedSchema: SchemaV1.self),
                                               configurations: ModelConfiguration(url: url))
            let ctx = ModelContext(container)
            ctx.insert(SchemaV1.Book(id: bookID, title: "Buch", folderName: "b", packageData: Data()))
            let h = SchemaV1.Highlight(id: highlightID, bookID: bookID, href: "k1.xhtml", quote: "Zitat")
            h.noteText = "Notiz"
            ctx.insert(h)
            let c = SchemaV1.Flashcard(id: cardID, front: "Frage", back: "Antwort")
            c.reps = 3
            ctx.insert(c)
            ctx.insert(SchemaV1.ReviewEvent(id: UUID(), cardID: cardID, ratingRaw: 3, reviewedAt: .now))
            try ctx.save()
        }

        // 2. Mit der aktuellen Version und Migrationsplan öffnen, wie die App es tut
        let container = try ModelContainer(for: Schema(versionedSchema: CurrentSchema.self),
                                           migrationPlan: AppMigrationPlan.self,
                                           configurations: ModelConfiguration(url: url))
        let ctx = ModelContext(container)
        XCTAssertEqual(try ctx.fetch(FetchDescriptor<Book>()).map(\.id), [bookID])
        let highlights = try ctx.fetch(FetchDescriptor<Highlight>())
        XCTAssertEqual(highlights.map(\.noteText), ["Notiz"])
        let cards = try ctx.fetch(FetchDescriptor<Flashcard>())
        XCTAssertEqual(cards.map(\.reps), [3])
        XCTAssertNil(cards.first?.visualID)
        XCTAssertEqual(try ctx.fetchCount(FetchDescriptor<ReviewEvent>()), 1)

        // 3. Neue Modelle funktionieren
        let v = Visual(spec: VisualExamples.bayesXLR, highlightID: highlightID)
        ctx.insert(v)
        try ctx.save()
        XCTAssertEqual(try ctx.fetch(FetchDescriptor<Visual>()).first?.spec, VisualExamples.bayesXLR)
    }
}
