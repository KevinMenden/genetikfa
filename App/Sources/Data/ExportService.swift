import Foundation
import GenetikCore
import SwiftData
import SwiftUI
import UniformTypeIdentifiers

/// Übersetzt zwischen der Datenbank und dem Austauschformat `StudyExport`.
enum ExportService {
    @MainActor
    static func makeExport(context: ModelContext) throws -> StudyExport {
        let books = try context.fetch(FetchDescriptor<Book>())
        let highlights = try context.fetch(FetchDescriptor<Highlight>())
        let cards = try context.fetch(FetchDescriptor<Flashcard>())
        let reviews = try context.fetch(FetchDescriptor<ReviewEvent>())
        let visuals = try context.fetch(FetchDescriptor<Visual>())
        return StudyExport(
            exportedAt: .now,
            appVersion: AppInfo.versionLabel,
            books: books.map { .init(id: $0.id, title: $0.title, author: $0.author, epubIdentifier: $0.epubIdentifier) },
            highlights: highlights.map {
                .init(id: $0.id, bookID: $0.bookID, anchor: $0.anchor, chapterTitle: $0.chapterTitle, color: $0.color,
                      noteText: $0.noteText, drawing: $0.drawing, createdAt: $0.createdAt, modifiedAt: $0.modifiedAt)
            },
            cards: cards.map {
                .init(id: $0.id, bookID: $0.bookID, highlightID: $0.highlightID, front: $0.front, back: $0.back,
                      memory: $0.memory, createdAt: $0.createdAt, modifiedAt: $0.modifiedAt, visualID: $0.visualID)
            },
            reviews: reviews.map { .init(id: $0.id, cardID: $0.cardID, rating: $0.rating, reviewedAt: $0.reviewedAt) },
            visuals: visuals.map {
                .init(id: $0.id, title: $0.title, spec: String(decoding: $0.specData, as: UTF8.self), bookID: $0.bookID,
                      highlightID: $0.highlightID, exampleID: $0.exampleID, noteText: $0.noteText, favorite: $0.favorite,
                      createdAt: $0.createdAt, modifiedAt: $0.modifiedAt)
            })
    }

    struct ImportSummary {
        var inserted = 0
        var updated = 0
        var skipped = 0
        var missingBooks: [String] = []

        var text: String {
            var s = "\(inserted) neu, \(updated) aktualisiert, \(skipped) unverändert."
            if !missingBooks.isEmpty {
                s += "\n\nNoch nicht importierte Bücher: \(missingBooks.joined(separator: ", ")). Die Notizen erscheinen, sobald das Buch importiert ist."
            }
            return s
        }
    }

    /// Führt einen Export mit dem Bestand zusammen. Bekannte Einträge werden nur überschrieben,
    /// wenn der importierte Stand neuer ist. Es wird nichts gelöscht.
    @MainActor
    static func merge(_ export: StudyExport, into context: ModelContext) throws -> ImportSummary {
        var summary = ImportSummary()

        let existingBooks = try context.fetch(FetchDescriptor<Book>())
        let bookIDs = Set(existingBooks.map(\.id))
        summary.missingBooks = export.books.filter { !bookIDs.contains($0.id) }.map(\.title)

        let highlights = Dictionary(uniqueKeysWithValues: try context.fetch(FetchDescriptor<Highlight>()).map { ($0.id, $0) })
        for r in export.highlights {
            let existing = highlights[r.id]
            switch MergeDecision.decide(existingModifiedAt: existing?.modifiedAt, incomingModifiedAt: r.modifiedAt) {
            case .insert:
                let h = Highlight(id: r.id, bookID: r.bookID, anchor: r.anchor, chapterTitle: r.chapterTitle,
                                  color: HighlightColor(rawValue: r.color) ?? .yellow)
                h.noteText = r.noteText
                h.drawing = r.drawing
                h.createdAt = r.createdAt
                h.modifiedAt = r.modifiedAt
                context.insert(h)
                summary.inserted += 1
            case .update:
                guard let h = existing else { continue }
                h.color = r.color
                h.noteText = r.noteText
                h.drawing = r.drawing
                h.chapterTitle = r.chapterTitle
                h.modifiedAt = r.modifiedAt
                summary.updated += 1
            case .skip:
                summary.skipped += 1
            }
        }

        let cards = Dictionary(uniqueKeysWithValues: try context.fetch(FetchDescriptor<Flashcard>()).map { ($0.id, $0) })
        for r in export.cards {
            let existing = cards[r.id]
            switch MergeDecision.decide(existingModifiedAt: existing?.modifiedAt, incomingModifiedAt: r.modifiedAt) {
            case .insert:
                let c = Flashcard(id: r.id, bookID: r.bookID, highlightID: r.highlightID, front: r.front, back: r.back)
                c.memory = r.memory
                c.visualID = r.visualID
                c.createdAt = r.createdAt
                c.modifiedAt = r.modifiedAt
                context.insert(c)
                summary.inserted += 1
            case .update:
                guard let c = existing else { continue }
                c.front = r.front
                c.back = r.back
                c.memory = r.memory
                c.visualID = r.visualID ?? c.visualID
                c.modifiedAt = r.modifiedAt
                summary.updated += 1
            case .skip:
                summary.skipped += 1
            }
        }

        let visuals = Dictionary(uniqueKeysWithValues: try context.fetch(FetchDescriptor<Visual>()).map { ($0.id, $0) })
        for r in export.visuals ?? [] {
            let existing = visuals[r.id]
            switch MergeDecision.decide(existingModifiedAt: existing?.modifiedAt, incomingModifiedAt: r.modifiedAt) {
            case .insert:
                let v = Visual(id: r.id, spec: VisualSpec(title: r.title, summary: "", content: .unsupported(kind: "")),
                               bookID: r.bookID, highlightID: r.highlightID, exampleID: r.exampleID)
                v.specData = Data(r.spec.utf8)
                v.kind = v.spec?.content.kind ?? ""
                v.noteText = r.noteText
                v.favorite = r.favorite
                v.createdAt = r.createdAt
                v.modifiedAt = r.modifiedAt
                context.insert(v)
                summary.inserted += 1
            case .update:
                guard let v = existing else { continue }
                v.specData = Data(r.spec.utf8)
                v.title = r.title
                v.kind = v.spec?.content.kind ?? v.kind
                v.highlightID = r.highlightID
                v.noteText = r.noteText
                v.favorite = r.favorite
                v.modifiedAt = r.modifiedAt
                summary.updated += 1
            case .skip:
                summary.skipped += 1
            }
        }

        let reviewIDs = Set(try context.fetch(FetchDescriptor<ReviewEvent>()).map(\.id))
        let firstReview = Dictionary(grouping: export.reviews, by: \.cardID).mapValues { $0.map(\.reviewedAt).min()! }
        for r in export.reviews where !reviewIDs.contains(r.id) {
            context.insert(ReviewEvent(id: r.id, cardID: r.cardID, rating: r.rating, reviewedAt: r.reviewedAt))
        }
        for card in try context.fetch(FetchDescriptor<Flashcard>()) where card.firstReviewedAt == nil {
            card.firstReviewedAt = firstReview[card.id]
        }
        try context.save()
        return summary
    }
}

/// JSON-Datei für den Datei-Export.
struct ExportDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data

    init(data: Data) { self.data = data }

    init(configuration: ReadConfiguration) throws {
        data = configuration.file.regularFileContents ?? Data()
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}
