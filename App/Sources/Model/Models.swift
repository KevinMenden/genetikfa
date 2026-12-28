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
    /// Karte zu einer Visualisierung (seit Schema 2)
    var visualID: UUID?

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

/// Gespeicherte Visualisierung (seit Schema 2). Die Beschreibung liegt als JSON (`VisualSpec`) vor,
/// damit neue Bausteine ohne Schemaänderung möglich sind.
@Model
final class Visual {
    @Attribute(.unique) var id: UUID
    var title: String
    /// Baustein, z. B. "pedigree" (für Filter und Symbole)
    var kind: String
    var specData: Data
    var bookID: UUID?
    var highlightID: UUID?
    /// Kennung des eingebauten Beispiels, aus dem sie stammt
    var exampleID: String?
    var noteText: String = ""
    var favorite: Bool = false
    var createdAt: Date
    var modifiedAt: Date

    init(id: UUID = UUID(), spec: VisualSpec, bookID: UUID? = nil, highlightID: UUID? = nil, exampleID: String? = nil) {
        self.id = id
        self.title = spec.title
        self.kind = spec.content.kind
        self.specData = (try? spec.jsonData()) ?? Data()
        self.bookID = bookID
        self.highlightID = highlightID
        self.exampleID = exampleID
        self.createdAt = .now
        self.modifiedAt = .now
    }

    /// nil, wenn die Daten nicht lesbar sind (dann bleiben sie trotzdem gespeichert)
    var spec: VisualSpec? { try? VisualSpec.decode(specData) }

    func update(spec: VisualSpec) {
        guard let data = try? spec.jsonData() else { return }
        specData = data
        title = spec.title
        kind = spec.content.kind
        modifiedAt = .now
    }

    func touch() { modifiedAt = .now }
}

// MARK: - Schema-Versionen
//
// WICHTIG für Updates: Die Daten (Notizen, Karten, Lernstand) müssen jedes TestFlight-Update überleben.
// Regeln für Änderungen an den Modellen stehen in CLAUDE.md ("Datenmodell ändern").
// Kurz: Jede Änderung an den Modellen oben (auch neue Eigenschaften oder neue Modelle) bekommt eine
// neue Schema-Version: Modelle der bisherigen Version als eingefrorene Kopien in ein eigenes enum,
// neue Version mit den Modellen oben, Stufe im Migrationsplan, `CurrentSchema` umstellen.
// `MigrationTests` prüft, dass eine Datenbank der alten Version mit allen Daten geöffnet wird.

/// Schema 2 (v0.3): Visualisierungen. Verwendet die Modelle oben; bei der nächsten Änderung
/// müssen sie wie bei SchemaV1 als Kopien eingefroren werden.
enum SchemaV2: VersionedSchema {
    static var versionIdentifier: Schema.Version { Schema.Version(2, 0, 0) }
    static var models: [any PersistentModel.Type] {
        [Book.self, Highlight.self, Flashcard.self, ReviewEvent.self, Visual.self]
    }
}

/// Neueste Version, mit der die App die Datenbank öffnet
typealias CurrentSchema = SchemaV2

enum AppMigrationPlan: SchemaMigrationPlan {
    static var schemas: [any VersionedSchema.Type] { [SchemaV1.self, SchemaV2.self] }
    /// V1 → V2: neues Modell Visual, neue optionale Eigenschaft Flashcard.visualID
    static var stages: [MigrationStage] { [.lightweight(fromVersion: SchemaV1.self, toVersion: SchemaV2.self)] }
}

// MARK: - Eingefrorene Modelle von Schema 1 (Stand v0.2, nie mehr ändern)

enum SchemaV1: VersionedSchema {
    static var versionIdentifier: Schema.Version { Schema.Version(1, 0, 0) }
    static var models: [any PersistentModel.Type] {
        [SchemaV1.Book.self, SchemaV1.Highlight.self, SchemaV1.Flashcard.self, SchemaV1.ReviewEvent.self]
    }

    @Model
    final class Book {
        @Attribute(.unique) var id: UUID
        var title: String
        var author: String?
        var epubIdentifier: String?
        var folderName: String
        var packageData: Data
        var addedAt: Date
        var lastOpenedAt: Date?
        var lastHref: String?
        var lastProgression: Double

        init(id: UUID, title: String, folderName: String, packageData: Data) {
            self.id = id; self.title = title; self.folderName = folderName; self.packageData = packageData
            self.addedAt = .now; self.lastProgression = 0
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

        init(id: UUID, bookID: UUID, href: String, quote: String) {
            self.id = id; self.bookID = bookID; self.href = href; self.quote = quote
            self.prefix = ""; self.suffix = ""; self.progression = 0; self.chapterTitle = ""
            self.color = "yellow"; self.noteText = ""; self.createdAt = .now; self.modifiedAt = .now
        }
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

        init(id: UUID, front: String, back: String) {
            self.id = id; self.front = front; self.back = back
            self.phaseRaw = 0; self.stability = 0; self.difficulty = 0; self.due = .now
            self.reps = 0; self.lapses = 0; self.createdAt = .now; self.modifiedAt = .now
        }
    }

    @Model
    final class ReviewEvent {
        @Attribute(.unique) var id: UUID
        var cardID: UUID
        var ratingRaw: Int
        var reviewedAt: Date

        init(id: UUID, cardID: UUID, ratingRaw: Int, reviewedAt: Date) {
            self.id = id; self.cardID = cardID; self.ratingRaw = ratingRaw; self.reviewedAt = reviewedAt
        }
    }
}
