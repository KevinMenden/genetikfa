import SwiftData
import SwiftUI

struct CardsView: View {
    @Environment(AppRouter.self) private var router
    @AppStorage(SettingsKeys.newCardsPerDay) private var newPerDay = 20
    @Query(sort: \Flashcard.createdAt, order: .reverse) private var cards: [Flashcard]
    @Query private var highlights: [Highlight]
    @State private var search = ""
    @State private var draft: CardDraft?

    var body: some View {
        @Bindable var router = router
        NavigationStack {
            List {
                Section {
                    summary
                        .listRowInsets(EdgeInsets())
                        .listRowBackground(Color.clear)
                }
                Section("\(filtered.count) Karten") {
                    ForEach(filtered) { card in
                        Button { draft = CardDraft(card: card, quote: quote(for: card)) } label: {
                            CardRow(card: card)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .overlay {
                if cards.isEmpty {
                    ContentUnavailableView("Noch keine Karten", systemImage: "rectangle.on.rectangle.angled",
                                           description: Text("Markiere im Buch eine Stelle und tippe auf „Karte“, oder lege hier eine an."))
                }
            }
            .searchable(text: $search, prompt: "Karten durchsuchen")
            .navigationTitle("Karteikarten")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button { draft = CardDraft() } label: { Label("Neue Karte", systemImage: "plus") }
                }
            }
            .sheet(item: $draft) { CardEditorView(draft: $0) }
            .fullScreenCover(isPresented: $router.reviewPresented) {
                ReviewView()
            }
        }
    }

    private var queue: ReviewQueue { ReviewQueue(cards: cards, newPerDay: newPerDay, now: .now) }

    private var summary: some View {
        Card {
            HStack(alignment: .center, spacing: 24) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("\(queue.remaining)")
                        .font(.system(size: 44, weight: .bold, design: .rounded))
                    Text(queue.remaining == 1 ? "Karte jetzt fällig" : "Karten jetzt fällig")
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Button {
                    router.reviewPresented = true
                } label: {
                    Label("Lernen", systemImage: "play.fill").lineLimit(1).fixedSize().padding(.horizontal, 12)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .disabled(queue.isEmpty)
            }
        }
        .padding(.vertical, 8)
    }

    private var filtered: [Flashcard] {
        let q = search.trimmingCharacters(in: .whitespaces)
        guard !q.isEmpty else { return cards }
        return cards.filter { $0.front.localizedCaseInsensitiveContains(q) || $0.back.localizedCaseInsensitiveContains(q) }
    }

    private func quote(for card: Flashcard) -> String? {
        guard let id = card.highlightID else { return nil }
        return highlights.first { $0.id == id }?.quote
    }
}

private struct CardRow: View {
    let card: Flashcard

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(card.front).font(.body.weight(.medium)).lineLimit(2)
            Text(card.back).font(.callout).foregroundStyle(.secondary).lineLimit(2)
            HStack(spacing: 8) {
                Text(status).font(.caption2.weight(.semibold))
                    .padding(.horizontal, 6).padding(.vertical, 2)
                    .background(statusColor.opacity(0.15), in: Capsule())
                    .foregroundStyle(statusColor)
                if card.phase != .new {
                    Text("fällig \(card.due.formatted(.relative(presentation: .named)))")
                        .font(.caption2).foregroundStyle(.secondary)
                }
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }

    private var status: String {
        switch card.phase {
        case .new: "Neu"
        case .learning, .relearning: "Lernen"
        case .review: card.stability > 21 ? "Sitzt" : "Wiederholen"
        }
    }

    private var statusColor: Color {
        switch card.phase {
        case .new: .blue
        case .learning, .relearning: .orange
        case .review: card.stability > 21 ? .green : .teal
        }
    }
}
