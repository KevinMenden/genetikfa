import GenetikCore
import SwiftData
import SwiftUI

/// Lernsitzung: Frage zeigen, aufdecken, selbst bewerten. Planung per FSRS.
struct ReviewView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @Environment(AppRouter.self) private var router
    @AppStorage(SettingsKeys.newCardsPerDay) private var newPerDay = 20
    @Query private var cards: [Flashcard]
    @Query private var highlights: [Highlight]
    @Query private var visuals: [Visual]
    @State private var revealed = false
    @State private var reviewedInSession = 0
    @State private var now = Date.now
    @State private var editing: CardDraft?

    private let fsrs = FSRS()

    var body: some View {
        NavigationStack {
            Group {
                if let card = queue.next {
                    session(card)
                } else {
                    finished
                }
            }
            .navigationTitle(reviewedInSession == 0 ? "Lernen" : "\(reviewedInSession) geschafft")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Beenden") { dismiss() }
                }
                if let card = queue.next {
                    ToolbarItem(placement: .primaryAction) {
                        Button { editing = CardDraft(card: card, quote: highlight(for: card)?.quote) } label: {
                            Label("Bearbeiten", systemImage: "pencil")
                        }
                    }
                }
            }
            .sheet(item: $editing) { CardEditorView(draft: $0) }
        }
    }

    private var queue: ReviewQueue { ReviewQueue(cards: cards, newPerDay: newPerDay, now: now) }

    private func visualSpec(for card: Flashcard) -> VisualSpec? {
        guard let id = card.visualID else { return nil }
        return visuals.first { $0.id == id }?.spec
    }

    private func highlight(for card: Flashcard) -> Highlight? {
        guard let id = card.highlightID else { return nil }
        return highlights.first { $0.id == id }
    }

    // MARK: Sitzung

    private func session(_ card: Flashcard) -> some View {
        VStack(spacing: 0) {
            ProgressView(value: Double(reviewedInSession), total: Double(reviewedInSession + queue.remaining))
                .tint(Theme.accent)
                .padding(.horizontal)
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    if card.phase == .new {
                        Text("NEU").font(.caption.weight(.bold)).foregroundStyle(.blue)
                    }
                    Text(card.front)
                        .font(.system(.title2, design: .rounded).weight(.semibold))
                        .frame(maxWidth: .infinity, alignment: .leading)

                    if let spec = visualSpec(for: card) {
                        VisualRenderer(content: spec.content, hideAnswers: !revealed)
                    }

                    if revealed {
                        Divider()
                        Text(card.back)
                            .font(.title3)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .transition(.opacity.combined(with: .move(edge: .top)))
                        if let h = highlight(for: card) {
                            source(h)
                        }
                    }
                }
                .padding(28)
                .frame(maxWidth: 720)
                .frame(maxWidth: .infinity)
            }
            .contentShape(Rectangle())
            .onTapGesture { reveal() }

            controls(card)
                .padding()
                .background(.bar)
        }
        .id(card.id)
    }

    private func source(_ h: Highlight) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(h.chapterTitle).font(.caption).foregroundStyle(.secondary)
            QuoteView(text: h.quote, color: h.highlightColor, lineLimit: 6)
            if !h.noteText.isEmpty {
                Text(h.noteText).font(.callout).foregroundStyle(.secondary)
            }
            Button {
                router.openReader(bookID: h.bookID, highlightID: h.id)
            } label: {
                Label("Im Buch ansehen", systemImage: "book")
            }
            .buttonStyle(.bordered)
        }
        .padding(16)
        .background(.background.secondary, in: RoundedRectangle(cornerRadius: 14))
    }

    @ViewBuilder private func controls(_ card: Flashcard) -> some View {
        if revealed {
            let preview = fsrs.preview(card.memory, at: now)
            HStack(spacing: 10) {
                ForEach(Rating.allCases, id: \.self) { rating in
                    Button { rate(card, rating) } label: {
                        VStack(spacing: 2) {
                            Text(rating.label).font(.headline)
                            Text(IntervalFormatter.short(from: now, to: preview[rating]?.due ?? now))
                                .font(.caption).opacity(0.85)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 6)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(color(for: rating))
                    .keyboardShortcut(KeyEquivalent(Character(String(rating.rawValue))), modifiers: [])
                }
            }
            .frame(maxWidth: 720)
        } else {
            Button(action: reveal) {
                Text("Antwort zeigen").font(.headline).frame(maxWidth: .infinity).padding(.vertical, 8)
            }
            .buttonStyle(.borderedProminent)
            .keyboardShortcut(.space, modifiers: [])
            .frame(maxWidth: 720)
        }
    }

    private func color(for rating: Rating) -> Color {
        switch rating {
        case .again: .red
        case .hard: .orange
        case .good: .green
        case .easy: .blue
        }
    }

    private func reveal() {
        withAnimation(.snappy) { revealed = true }
    }

    private func rate(_ card: Flashcard, _ rating: Rating) {
        let t = Date.now
        if card.firstReviewedAt == nil { card.firstReviewedAt = t }
        card.memory = fsrs.schedule(card.memory, rating: rating, at: t)
        context.insert(ReviewEvent(cardID: card.id, rating: rating, reviewedAt: t))
        try? context.save()
        reviewedInSession += 1
        revealed = false
        now = .now
    }

    // MARK: Fertig

    private var finished: some View {
        VStack(spacing: 20) {
            Image(systemName: "checkmark.seal.fill")
                .font(.system(size: 64))
                .foregroundStyle(.green)
                .symbolEffect(.bounce, value: reviewedInSession)
            Text(reviewedInSession == 0 ? "Gerade ist nichts fällig" : "Geschafft!")
                .font(.largeTitle.weight(.bold))
            if let next = queue.learningSoon.first {
                Text("\(queue.learningSoon.count) \(queue.learningSoon.count == 1 ? "Karte kommt" : "Karten kommen") \(next.due.formatted(.relative(presentation: .named))) wieder.")
                    .foregroundStyle(.secondary)
                Button("Jetzt schon wiederholen") { now = next.due.addingTimeInterval(1) }
                    .buttonStyle(.bordered)
            }
            Button("Schließen") { dismiss() }
                .buttonStyle(.borderedProminent)
        }
        .padding()
    }
}
