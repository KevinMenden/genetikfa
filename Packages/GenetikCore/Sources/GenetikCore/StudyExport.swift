import Foundation

/// Austauschformat für Notizen, Markierungen, Karteikarten und Lernstand.
/// Das Buch selbst ist nie enthalten, Bücher werden nur über ihre Kennung zugeordnet.
public struct StudyExport: Codable, Equatable, Sendable {
    public static let currentVersion = 1

    public var format: String = "genetikfa-export"
    public var version: Int = StudyExport.currentVersion
    public var exportedAt: Date
    public var appVersion: String
    public var books: [BookRef]
    public var highlights: [HighlightRecord]
    public var cards: [CardRecord]
    public var reviews: [ReviewRecord]
    /// Seit App 0.3; fehlt in älteren Exporten
    public var visuals: [VisualRecord]?

    public init(exportedAt: Date, appVersion: String, books: [BookRef], highlights: [HighlightRecord],
                cards: [CardRecord], reviews: [ReviewRecord], visuals: [VisualRecord]? = nil) {
        self.exportedAt = exportedAt
        self.appVersion = appVersion
        self.books = books
        self.highlights = highlights
        self.cards = cards
        self.reviews = reviews
        self.visuals = visuals
    }

    public struct BookRef: Codable, Equatable, Sendable {
        public var id: UUID
        public var title: String
        public var author: String?
        /// dc:identifier aus dem EPUB, um das Buch nach Neuimport wiederzufinden
        public var epubIdentifier: String?
        public init(id: UUID, title: String, author: String?, epubIdentifier: String?) {
            self.id = id; self.title = title; self.author = author; self.epubIdentifier = epubIdentifier
        }
    }

    public struct HighlightRecord: Codable, Equatable, Sendable {
        public var id: UUID
        public var bookID: UUID
        public var anchor: TextAnchor
        public var chapterTitle: String
        public var color: String
        public var noteText: String
        /// PencilKit-Zeichnung (PKDrawing.dataRepresentation), Base64 in JSON
        public var drawing: Data?
        public var createdAt: Date
        public var modifiedAt: Date
        public init(id: UUID, bookID: UUID, anchor: TextAnchor, chapterTitle: String, color: String,
                    noteText: String, drawing: Data?, createdAt: Date, modifiedAt: Date) {
            self.id = id; self.bookID = bookID; self.anchor = anchor; self.chapterTitle = chapterTitle
            self.color = color; self.noteText = noteText; self.drawing = drawing
            self.createdAt = createdAt; self.modifiedAt = modifiedAt
        }
    }

    public struct CardRecord: Codable, Equatable, Sendable {
        public var id: UUID
        public var bookID: UUID?
        public var highlightID: UUID?
        public var front: String
        public var back: String
        public var memory: MemoryState
        public var createdAt: Date
        public var modifiedAt: Date
        /// Seit App 0.3
        public var visualID: UUID?
        public init(id: UUID, bookID: UUID?, highlightID: UUID?, front: String, back: String,
                    memory: MemoryState, createdAt: Date, modifiedAt: Date, visualID: UUID? = nil) {
            self.id = id; self.bookID = bookID; self.highlightID = highlightID; self.front = front
            self.back = back; self.memory = memory; self.createdAt = createdAt; self.modifiedAt = modifiedAt
            self.visualID = visualID
        }
    }

    public struct VisualRecord: Codable, Equatable, Sendable {
        public var id: UUID
        public var title: String
        /// Die Beschreibung als JSON-Text, unverändert (bleibt so auch für Bausteine neuerer Versionen erhalten)
        public var spec: String
        public var bookID: UUID?
        public var highlightID: UUID?
        public var exampleID: String?
        public var noteText: String
        public var favorite: Bool
        public var createdAt: Date
        public var modifiedAt: Date
        public init(id: UUID, title: String, spec: String, bookID: UUID?, highlightID: UUID?, exampleID: String?,
                    noteText: String, favorite: Bool, createdAt: Date, modifiedAt: Date) {
            self.id = id; self.title = title; self.spec = spec; self.bookID = bookID; self.highlightID = highlightID
            self.exampleID = exampleID; self.noteText = noteText; self.favorite = favorite
            self.createdAt = createdAt; self.modifiedAt = modifiedAt
        }
    }

    public struct ReviewRecord: Codable, Equatable, Sendable {
        public var id: UUID
        public var cardID: UUID
        public var rating: Rating
        public var reviewedAt: Date
        public init(id: UUID, cardID: UUID, rating: Rating, reviewedAt: Date) {
            self.id = id; self.cardID = cardID; self.rating = rating; self.reviewedAt = reviewedAt
        }
    }

    // MARK: JSON

    public static func decoder() -> JSONDecoder {
        let d = JSONDecoder()
        d.dateDecodingStrategy = .iso8601
        return d
    }

    public static func encoder() -> JSONEncoder {
        let e = JSONEncoder()
        e.dateEncodingStrategy = .iso8601
        e.outputFormatting = [.prettyPrinted, .sortedKeys]
        return e
    }

    public func jsonData() throws -> Data { try Self.encoder().encode(self) }

    public static func from(_ data: Data) throws -> StudyExport {
        let export = try decoder().decode(StudyExport.self, from: data)
        guard export.format == "genetikfa-export" else { throw ImportError.wrongFormat }
        guard export.version <= currentVersion else { throw ImportError.newerVersion(export.version) }
        return export
    }

    public enum ImportError: Error, LocalizedError, Equatable {
        case wrongFormat
        case newerVersion(Int)
        public var errorDescription: String? {
            switch self {
            case .wrongFormat: "Die Datei ist kein GenetikFA-Export."
            case .newerVersion(let v): "Die Datei stammt aus einer neueren App-Version (Format \(v)). Bitte die App aktualisieren."
            }
        }
    }
}

/// Merge-Regel für den Import: unbekannte Einträge hinzufügen, bekannte nur überschreiben,
/// wenn der importierte Stand neuer ist.
public enum MergeDecision: Equatable, Sendable {
    case insert, update, skip

    public static func decide(existingModifiedAt: Date?, incomingModifiedAt: Date) -> MergeDecision {
        guard let existing = existingModifiedAt else { return .insert }
        return incomingModifiedAt > existing ? .update : .skip
    }
}
