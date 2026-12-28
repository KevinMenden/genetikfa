import SwiftData
import SwiftUI

/// iPad: Seitenleiste. iPhone: Tab-Leiste. Beides aus demselben Code (iOS 18 `.sidebarAdaptable`).
struct RootView: View {
    @Environment(AppRouter.self) private var router
    @Query(filter: #Predicate<Flashcard> { $0.phaseRaw != 0 }) private var startedCards: [Flashcard]

    var body: some View {
        @Bindable var router = router
        TabView(selection: $router.tab) {
            Tab("Heute", systemImage: "sun.max", value: AppTab.today) {
                TodayView()
            }
            Tab("Bibliothek", systemImage: "books.vertical", value: AppTab.library) {
                LibraryView()
            }
            Tab("Notizen", systemImage: "highlighter", value: AppTab.notes) {
                NotesView()
            }
            Tab("Karteikarten", systemImage: "rectangle.on.rectangle.angled", value: AppTab.cards) {
                CardsView()
            }
            .badge(dueCount)
            Tab("Visualisierungen", systemImage: "point.3.connected.trianglepath.dotted", value: AppTab.visuals) {
                VisualsView()
            }
            Tab("Daten", systemImage: "square.and.arrow.up.on.square", value: AppTab.data) {
                DataView()
            }
            // iPhone zeigt höchstens fünf Tabs; „Daten“ ist dort über das Zahnrad in „Heute“ erreichbar
            .defaultVisibility(.hidden, for: .tabBar)
        }
        .tabViewStyle(.sidebarAdaptable)
        .tint(Theme.accent)
    }

    private var dueCount: Int {
        let now = Date.now
        return startedCards.filter { $0.due <= now }.count
    }
}
