import Foundation
import SwiftData
import GenetikCore

/// Startparameter für automatische Screenshots in CI, z. B.
/// `xcrun simctl launch <udid> <bundle> -demo -tab cards`
enum LaunchOptions {
    static let args = ProcessInfo.processInfo.arguments

    static var inMemoryStore: Bool { args.contains("-demo") }

    static func value(after flag: String) -> String? {
        guard let i = args.firstIndex(of: flag), i + 1 < args.count else { return nil }
        return args[i + 1]
    }

    @MainActor
    static func apply(router: AppRouter, context: ModelContext) async {
        guard args.contains("-demo") else { return }
        do {
            try DemoData.seed(into: context)
        } catch {
            print("Demo-Daten fehlgeschlagen: \(error)")
        }
        if let tab = value(after: "-tab").flatMap(AppTab.init(rawValue:)) {
            router.tab = tab
        }
        if args.contains("-reader"), let book = try? BookStore.findBook(identifier: DemoBook.identifier, in: context) {
            let firstHighlight = try? context.fetch(FetchDescriptor<Highlight>(sortBy: [SortDescriptor(\.createdAt)])).first
            router.openReader(bookID: book.id, highlightID: firstHighlight?.id)
        }
        func visualItem(_ exampleID: String) -> VisualItem {
            let saved = try? context.fetch(FetchDescriptor<Visual>()).first { $0.exampleID == exampleID }
            return saved.map { .saved($0.id) } ?? .example(exampleID)
        }
        if let id = value(after: "-visuals-panel") {
            router.readerVisual = visualItem(id)
        }
        if let id = value(after: "-visual") {
            router.openVisual(visualItem(id))
        }
        if args.contains("-review") {
            router.tab = .cards
            router.reviewPresented = true
        }
    }
}

/// Beispielinhalte: Demo-Buch, Markierungen mit Notiz, drei Karten, drei Visualisierungen.
enum DemoData {
    @MainActor
    static func seed(into context: ModelContext) throws {
        let book = try BookStore.addDemoBook(into: context)
        let existing = try context.fetchCount(FetchDescriptor<Highlight>())
        guard existing == 0 else { return }
        let pkg = book.epub
        let ch1 = pkg.spine[0].href, ch2 = pkg.spine[1].href

        let h1 = Highlight(bookID: book.id,
                           anchor: TextAnchor(href: ch1, quote: "Jedes Kind einer betroffenen Person hat ein Wiederholungsrisiko von 50 Prozent",
                                              prefix: "damit sich das Merkmal ausprägt. ", suffix: ", unabhängig vom Geschlecht", progression: 0.25),
                           chapterTitle: pkg.chapterTitle(for: ch1), color: .yellow)
        h1.noteText = "AD: 50 % für jedes Kind. Penetranz beachten!"
        let h2 = Highlight(bookID: book.id,
                           anchor: TextAnchor(href: ch1, quote: "Eine Vater-zu-Sohn-Vererbung kommt nicht vor.",
                                              prefix: "Töchter meist Überträgerinnen. ", suffix: "", progression: 0.9),
                           chapterTitle: pkg.chapterTitle(for: ch1), color: .green)
        let h3 = Highlight(bookID: book.id,
                           anchor: TextAnchor(href: ch2, quote: "Diagnostisch steht die Methylierungsanalyse am Anfang",
                                              prefix: "", suffix: ", weil sie alle", progression: 0.7),
                           chapterTitle: pkg.chapterTitle(for: ch2), color: .blue)
        h3.noteText = "Erst Methylierung, dann Mechanismus (Deletion, UPD, Imprintingdefekt) für das Wiederholungsrisiko."
        for h in [h1, h2, h3] { context.insert(h) }

        let cards = [
            Flashcard(bookID: book.id, highlightID: h1.id, front: "Wiederholungsrisiko für Kinder bei autosomal-dominantem Erbgang?", back: h1.quote),
            Flashcard(bookID: book.id, highlightID: h2.id, front: "Welche Vererbung schließt einen X-chromosomalen Erbgang aus?", back: "Vater-zu-Sohn-Vererbung"),
            Flashcard(bookID: book.id, highlightID: h3.id, front: "Erster diagnostischer Schritt bei Verdacht auf Prader-Willi-Syndrom?", back: "Methylierungsanalyse 15q11–q13"),
        ]
        for c in cards { context.insert(c) }

        // Gespeicherte Visualisierungen, zwei davon mit Buchstellen verknüpft
        let visuals = [
            Visual(spec: VisualExamples.adPedigree, bookID: book.id, highlightID: h1.id, exampleID: "example.pedigree.ad"),
            Visual(spec: VisualExamples.comparisonPWSAS, bookID: book.id, highlightID: h3.id, exampleID: "example.comparison.pws-as"),
            Visual(spec: VisualExamples.bayesXLR, exampleID: "example.bayes.xlr-carrier"),
        ]
        visuals[2].favorite = true
        visuals[0].noteText = "Vater-Sohn-Weitergabe in Generation II → nicht X-chromosomal."
        for v in visuals { context.insert(v) }
        try context.save()
    }
}
