import Foundation
import SwiftData
import GenetikCore

@Model
final class Book {
    @Attribute(.unique) var id: UUID
    var title: String
    var author: String?
    var epubIdentifier: String?
    /// Ordnername unter Application Support/Books
    var folderName: String
    /// JSON von `EPUBPackage`
    var packageData: Data
    var addedAt: Date
    var lastOpenedAt: Date?
    var lastHref: String?
    var lastProgression: Double

    init(id: UUID = UUID(), epub: EPUBPackage, folderName: String) {
        self.id = id
        self.title = epub.title
        self.author = epub.author
        self.epubIdentifier = epub.identifier
        self.folderName = folderName
        self.packageData = (try? JSONEncoder().encode(epub)) ?? Data()
        self.addedAt = .now
        self.lastProgression = 0
    }

    /// Dekodiert bei jedem Zugriff; Ansichten, die es oft brauchen, halten eine Kopie.
    var epub: EPUBPackage {
        (try? JSONDecoder().decode(EPUBPackage.self, from: packageData))
            ?? EPUBPackage(title: title, author: author, identifier: epubIdentifier, language: nil, coverHref: nil, spine: [], toc: [])
    }

    var folderURL: URL { BookStore.booksDirectory.appendingPathComponent(folderName, isDirectory: true) }

    var coverURL: URL? { epub.coverHref.map { folderURL.appendingPathComponent($0) } }

    var isDemo: Bool { epubIdentifier == DemoBook.identifier }
}

enum HighlightColor: String, CaseIterable, Identifiable {
    case yellow, green, blue, pink
    var id: String { rawValue }
    var label: String {
        switch self {
        case .yellow: "Gelb"
        case .green: "Grün"
        case .blue: "Blau"
        case .pink: "Rosa"
        }
    }
}

@Model
final class Highlight {
    @Attribute(.unique) var id: UUID
    var bookID: UUID
    var href: String
    var quote: String
    var prefix: String
    var suffix: String
    var progression: Double
    var chapterTitle: String
    var color: String
    var noteText: String
    @Attribute(.externalStorage) var drawing: Data?
    var createdAt: Date
    var modifiedAt: Date

    init(id: UUID = UUID(), bookID: UUID, anchor: TextAnchor, chapterTitle: String, color: HighlightColor = .yellow) {
        self.id = id
        self.bookID = bookID
        self.href = anchor.href
        self.quote = anchor.quote
        self.prefix = anchor.prefix
        self.suffix = anchor.suffix
        self.progression = anchor.progression
        self.chapterTitle = chapterTitle
        self.color = color.rawValue
        self.noteText = ""
        self.createdAt = .now
        self.modifiedAt = .now
    }

    var anchor: TextAnchor {
        TextAnchor(href: href, quote: quote, prefix: prefix, suffix: suffix, progression: progression)
    }

    var highlightColor: HighlightColor { HighlightColor(rawValue: color) ?? .yellow }

    var hasNote: Bool { !noteText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || drawing != nil }

    func touch() { modifiedAt = .now }
}

@Model
final class Flashcard {
    @Attribute(.unique) var id: UUID
    var bookID: UUID?
    var highlightID: UUID?
    var front: String
    var back: String
    var phaseRaw: Int
    var stability: Double
    var difficulty: Double
    var due: Date
    var lastReview: Date?
    var reps: Int
    var lapses: Int
    var firstReviewedAt: Date?
    var createdAt: Date
    var modifiedAt: Date

    init(id: UUID = UUID(), bookID: UUID?, highlightID: UUID?, front: String, back: String) {
        self.id = id
        self.bookID = bookID
        self.highlightID = highlightID
        self.front = front
        self.back = back
        self.phaseRaw = CardPhase.new.rawValue
        self.stability = 0
        self.difficulty = 0
        self.due = .now
        self.reps = 0
        self.lapses = 0
        self.createdAt = .now
        self.modifiedAt = .now
    }

    var phase: CardPhase { CardPhase(rawValue: phaseRaw) ?? .new }

    var memory: MemoryState {
        get {
            MemoryState(phase: phase, stability: stability, difficulty: difficulty, due: due,
                        lastReview: lastReview, reps: reps, lapses: lapses)
        }
        set {
            phaseRaw = newValue.phase.rawValue
            stability = newValue.stability
            difficulty = newValue.difficulty
            due = newValue.due
            lastReview = newValue.lastReview
            reps = newValue.reps
            lapses = newValue.lapses
            modifiedAt = .now
        }
    }
}

@Model
final class ReviewEvent {
    @Attribute(.unique) var id: UUID
    var cardID: UUID
    var ratingRaw: Int
    var reviewedAt: Date

    init(id: UUID = UUID(), cardID: UUID, rating: Rating, reviewedAt: Date) {
        self.id = id
        self.cardID = cardID
        self.ratingRaw = rating.rawValue
        self.reviewedAt = reviewedAt
    }

    var rating: Rating { Rating(rawValue: ratingRaw) ?? .good }
}

// MARK: - Schema-Versionen
//
// WICHTIG für Updates: Die Daten (Notizen, Karten, Lernstand) müssen jedes TestFlight-Update überleben.
// Regeln für Änderungen an den Modellen stehen in CLAUDE.md ("Datenmodell ändern").
// Kurz: Neue Eigenschaften immer mit Standardwert oder optional. Für alles andere eine neue
// Schema-Version mit Migrationsstufe anlegen; dabei SchemaV1 mit eingefrorenen Kopien der Modelle füllen.

enum SchemaV1: VersionedSchema {
    static var versionIdentifier: Schema.Version { Schema.Version(1, 0, 0) }
    static var models: [any PersistentModel.Type] { [Book.self, Highlight.self, Flashcard.self, ReviewEvent.self] }
}

enum AppMigrationPlan: SchemaMigrationPlan {
    static var schemas: [any VersionedSchema.Type] { [SchemaV1.self] }
    static var stages: [MigrationStage] { [] }
}
