import SwiftData
import SwiftUI

struct TodayView: View {
    @Environment(AppRouter.self) private var router
    @AppStorage(SettingsKeys.examDate) private var examDate = ExamCountdown.defaultExamDate.timeIntervalSince1970
    @AppStorage(SettingsKeys.newCardsPerDay) private var newPerDay = 20
    @Query(sort: \Book.addedAt) private var books: [Book]
    @Query private var cards: [Flashcard]
    @Query(sort: \Highlight.createdAt, order: .reverse) private var highlights: [Highlight]
    @Query(sort: \ReviewEvent.reviewedAt, order: .reverse) private var reviews: [ReviewEvent]
    @State private var showData = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    header
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 300), spacing: 16)], spacing: 16) {
                        countdownCard
                        reviewCard
                        continueCard
                        statsCard
                    }
                }
                .padding()
                .frame(maxWidth: 1000)
                .frame(maxWidth: .infinity)
            }
            .navigationTitle("Heute")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button { showData = true } label: { Label("Daten und Einstellungen", systemImage: "gearshape") }
                }
            }
            .sheet(isPresented: $showData) { DataView() }
        }
    }

    private var header: some View {
        Text(Date.now.formatted(.dateTime.weekday(.wide).day().month(.wide)))
            .font(.subheadline.weight(.medium))
            .foregroundStyle(.secondary)
    }

    private var daysLeft: Int {
        ExamCountdown.daysRemaining(from: .now, to: Date(timeIntervalSince1970: examDate))
    }

    private var countdownCard: some View {
        Card {
            VStack(alignment: .leading, spacing: 8) {
                Label("Facharztprüfung", systemImage: "graduationcap")
                    .font(.headline)
                    .foregroundStyle(.secondary)
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text("\(daysLeft)")
                        .font(.system(size: 56, weight: .bold, design: .rounded))
                        .contentTransition(.numericText())
                    Text(daysLeft == 1 ? "Tag" : "Tage")
                        .font(.title2.weight(.semibold))
                        .foregroundStyle(.secondary)
                }
                Text("bis \(Date(timeIntervalSince1970: examDate).formatted(date: .long, time: .omitted))")
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var queue: ReviewQueue {
        ReviewQueue(cards: cards, newPerDay: newPerDay, now: .now)
    }

    private var reviewCard: some View {
        Card {
            VStack(alignment: .leading, spacing: 12) {
                Label("Wiederholen", systemImage: "rectangle.on.rectangle.angled")
                    .font(.headline)
                    .foregroundStyle(.secondary)
                if cards.isEmpty {
                    Text("Noch keine Karteikarten. Markiere im Buch eine Stelle und tippe auf „Karte“.")
                        .foregroundStyle(.secondary)
                } else {
                    HStack(spacing: 24) {
                        stat(queue.dueReviews.count, "fällig")
                        stat(queue.newToday.count, "neu")
                        stat(queue.learningSoon.count, "später heute")
                    }
                    Button {
                        router.tab = .cards
                        router.reviewPresented = true
                    } label: {
                        Label(queue.isEmpty ? "Alles erledigt" : "Jetzt lernen", systemImage: queue.isEmpty ? "checkmark.seal" : "play.fill")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.large)
                    .disabled(queue.isEmpty)
                }
            }
        }
    }

    private var continueCard: some View {
        Card {
            VStack(alignment: .leading, spacing: 12) {
                Label("Weiterlesen", systemImage: "book")
                    .font(.headline)
                    .foregroundStyle(.secondary)
                if let book = books.max(by: { ($0.lastOpenedAt ?? .distantPast) < ($1.lastOpenedAt ?? .distantPast) }) {
                    Text(book.title).font(.title3.weight(.semibold)).lineLimit(2)
                    if let href = book.lastHref {
                        Text(book.epub.chapterTitle(for: href)).foregroundStyle(.secondary).lineLimit(1)
                    }
                    Button {
                        router.openReader(bookID: book.id)
                    } label: {
                        Label("Öffnen", systemImage: "arrow.right").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.large)
                } else {
                    Text("Importiere das Lehrbuch in der Bibliothek.").foregroundStyle(.secondary)
                    Button("Zur Bibliothek") { router.tab = .library }
                        .buttonStyle(.bordered)
                }
            }
        }
    }

    private var statsCard: some View {
        Card {
            VStack(alignment: .leading, spacing: 12) {
                Label("Fortschritt", systemImage: "chart.bar")
                    .font(.headline)
                    .foregroundStyle(.secondary)
                HStack(spacing: 24) {
                    stat(highlights.count, "Markierungen")
                    stat(cards.count, "Karten")
                    stat(reviewsToday, "heute geübt")
                }
                Text("\(streak) \(streak == 1 ? "Tag" : "Tage") in Folge gelernt")
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var reviewsToday: Int {
        let start = Calendar.current.startOfDay(for: .now)
        return reviews.prefix(while: { $0.reviewedAt >= start }).count
    }

    /// Aufeinanderfolgende Tage mit mindestens einer Wiederholung (heute oder gestern beginnend).
    private var streak: Int {
        let cal = Calendar.current
        let days = Set(reviews.map { cal.startOfDay(for: $0.reviewedAt) })
        var day = cal.startOfDay(for: .now)
        if !days.contains(day) { day = cal.date(byAdding: .day, value: -1, to: day)! }
        var count = 0
        while days.contains(day) {
            count += 1
            day = cal.date(byAdding: .day, value: -1, to: day)!
        }
        return count
    }

    private func stat(_ value: Int, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("\(value)").font(.title.weight(.bold)).monospacedDigit()
            Text(label).font(.caption).foregroundStyle(.secondary)
        }
    }
}
