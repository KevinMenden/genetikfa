import Foundation
import Observation

enum AppTab: String, Hashable, CaseIterable {
    case today, library, notes, cards, visuals, data
}

/// Ziel im Reader: Buch plus optional Markierung oder Kapitel.
struct ReaderRoute: Hashable {
    var bookID: UUID
    var highlightID: UUID?
    var href: String?
}

@MainActor
@Observable
final class AppRouter {
    var tab: AppTab = .today
    var libraryPath: [ReaderRoute] = []
    var reviewPresented = false
    var visualsPath: [VisualItem] = []
    /// Reader öffnet mit eingeblendetem Visualisierungs-Seitenfenster und dieser Visualisierung (für Screenshots)
    var readerVisual: VisualItem?

    /// Springt aus Notizen oder Karteikarten an die Buchstelle.
    func openReader(bookID: UUID, highlightID: UUID? = nil, href: String? = nil) {
        reviewPresented = false
        tab = .library
        libraryPath = [ReaderRoute(bookID: bookID, highlightID: highlightID, href: href)]
    }

    func openVisual(_ item: VisualItem) {
        reviewPresented = false
        tab = .visuals
        visualsPath = [item]
    }
}
