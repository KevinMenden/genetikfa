import Foundation
import SwiftData

/// Automatische Sicherung des Lernstands als JSON in Documents/Sicherungen.
/// Der Ordner ist in der Dateien-App sichtbar ("Auf meinem iPad › GenetikFA") und übersteht Updates.
/// Er wäre auch nach einem versehentlichen Datenbankfehler noch da.
enum BackupService {
    static let keep = 30
    private static let lastBackupKey = "lastAutomaticBackup"

    static var directory: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let dir = docs.appendingPathComponent("Sicherungen", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static var lastBackup: Date? {
        let t = UserDefaults.standard.double(forKey: lastBackupKey)
        return t > 0 ? Date(timeIntervalSince1970: t) : nil
    }

    /// Sichert höchstens alle 6 Stunden (beim Wechsel in den Hintergrund mit `force` immer).
    /// Eine Datei pro Tag; ältere als die letzten `keep` werden entfernt.
    @MainActor
    static func backUpIfNeeded(context: ModelContext, force: Bool = false) {
        guard !LaunchOptions.inMemoryStore else { return }
        if !force, let last = lastBackup, Date.now.timeIntervalSince(last) < 6 * 3600 { return }
        do {
            let export = try ExportService.makeExport(context: context)
            guard !(export.highlights.isEmpty && export.cards.isEmpty) else { return }
            let day = Date.now.formatted(.iso8601.year().month().day())
            let url = directory.appendingPathComponent("GenetikFA-Sicherung-\(day).json")
            try export.jsonData().write(to: url, options: .atomic)
            UserDefaults.standard.set(Date.now.timeIntervalSince1970, forKey: lastBackupKey)
            prune()
        } catch {
            print("[Backup] fehlgeschlagen: \(error)")
        }
    }

    private static func prune() {
        let fm = FileManager.default
        guard let files = try? fm.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil) else { return }
        let backups = files.filter { $0.lastPathComponent.hasPrefix("GenetikFA-Sicherung-") }
            .sorted { $0.lastPathComponent > $1.lastPathComponent }
        for old in backups.dropFirst(keep) { try? fm.removeItem(at: old) }
    }
}
