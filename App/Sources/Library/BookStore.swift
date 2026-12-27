import CryptoKit
import Foundation
import SwiftData
import GenetikCore

/// Import, Ablage und Löschen von Büchern. Bücher liegen entpackt in Application Support/Books
/// und verlassen das Gerät nie (nicht im Export, nicht im Repo).
enum BookStore {
    static var booksDirectory: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        let dir = base.appendingPathComponent("Books", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    enum ImportResult {
        case added(Book)
        case alreadyPresent(Book)
    }

    /// Importiert eine EPUB-Datei aus dem Datei-Dialog.
    @MainActor
    static func importEPUB(from url: URL, into context: ModelContext) throws -> ImportResult {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }

        let folder = UUID().uuidString
        let destination = booksDirectory.appendingPathComponent(folder, isDirectory: true)
        let package: EPUBPackage
        do {
            package = try EPUBReader.unpack(url, to: destination)
        } catch {
            try? FileManager.default.removeItem(at: destination)
            throw error
        }

        if let identifier = package.identifier, let existing = try findBook(identifier: identifier, in: context) {
            try? FileManager.default.removeItem(at: destination)
            return .alreadyPresent(existing)
        }
        let book = Book(id: stableID(for: package.identifier), package: package, folderName: folder)
        context.insert(book)
        try context.save()
        return .added(book)
    }

    /// Gleiches EPUB ergibt immer dieselbe Buch-ID (auf jedem Gerät). So finden Markierungen,
    /// Notizen und Karten nach Löschen und Neuimport oder nach einem Import auf dem iPhone wieder zum Buch.
    static func stableID(for identifier: String?) -> UUID {
        guard let identifier, !identifier.isEmpty else { return UUID() }
        var bytes = Array(SHA256.hash(data: Data(("genetikfa-book:" + identifier).utf8)).prefix(16))
        bytes[6] = (bytes[6] & 0x0F) | 0x50  // Version 5 (namensbasiert)
        bytes[8] = (bytes[8] & 0x3F) | 0x80  // RFC-4122-Variante
        return UUID(uuid: (bytes[0], bytes[1], bytes[2], bytes[3], bytes[4], bytes[5], bytes[6], bytes[7],
                           bytes[8], bytes[9], bytes[10], bytes[11], bytes[12], bytes[13], bytes[14], bytes[15]))
    }

    @MainActor
    static func findBook(identifier: String, in context: ModelContext) throws -> Book? {
        let descriptor = FetchDescriptor<Book>(predicate: #Predicate { $0.epubIdentifier == identifier })
        return try context.fetch(descriptor).first
    }

    /// Löscht das Buch samt Dateien. Markierungen, Notizen und Karten bleiben erhalten
    /// und hängen sich wieder an, wenn dasselbe Buch erneut importiert wird.
    @MainActor
    static func delete(_ book: Book, in context: ModelContext) throws {
        try? FileManager.default.removeItem(at: book.folderURL)
        context.delete(book)
        try context.save()
    }

    /// Fügt das eingebaute Beispielbuch hinzu (falls noch nicht vorhanden).
    @MainActor
    @discardableResult
    static func addDemoBook(into context: ModelContext) throws -> Book {
        if let existing = try findBook(identifier: DemoBook.identifier, in: context) { return existing }
        let folder = "demo-" + UUID().uuidString
        let destination = booksDirectory.appendingPathComponent(folder, isDirectory: true)
        try DemoBook.write(to: destination)
        let package = try EPUBReader.parse(directory: destination)
        let book = Book(id: stableID(for: package.identifier), package: package, folderName: folder)
        context.insert(book)
        try context.save()
        return book
    }
}
