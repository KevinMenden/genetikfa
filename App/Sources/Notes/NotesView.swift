import SwiftData
import SwiftUI

/// Alle Markierungen und Notizen, nach Buch und Kapitel gruppiert.
struct NotesView: View {
    @Query(sort: \Highlight.createdAt, order: .reverse) private var highlights: [Highlight]
    @Query private var books: [Book]
    @State private var search = ""
    @State private var onlyWithNotes = false
    @State private var selected: Highlight?
    @State private var cardDraft: CardDraft?

    var body: some View {
        NavigationStack {
            List {
                ForEach(groups, id: \.title) { group in
                    Section(group.title) {
                        ForEach(group.items) { h in
                            Button { selected = h } label: { NoteRow(highlight: h) }
                                .buttonStyle(.plain)
                        }
                    }
                }
            }
            .overlay {
                if highlights.isEmpty {
                    ContentUnavailableView("Noch keine Notizen", systemImage: "highlighter",
                                           description: Text("Im Reader Text auswählen, dann eine Farbe oder „Notiz“ tippen."))
                } else if groups.isEmpty {
                    ContentUnavailableView.search(text: search)
                }
            }
            .searchable(text: $search, prompt: "Markierungen und Notizen durchsuchen")
            .navigationTitle("Notizen")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Toggle(isOn: $onlyWithNotes) { Label("Nur mit Notiz", systemImage: "note.text") }
                        .toggleStyle(.button)
                }
            }
            .sheet(item: $selected) { h in
                HighlightEditorView(highlight: h, onMakeCard: { cardDraft = CardDraft(highlight: h) }, showJumpToSource: true)
            }
            .sheet(item: $cardDraft) { CardEditorView(draft: $0) }
        }
    }

    private struct NoteGroup { let title: String; let items: [Highlight] }

    private var groups: [NoteGroup] {
        let q = search.trimmingCharacters(in: .whitespaces)
        let items = highlights.filter { h in
            (!onlyWithNotes || h.hasNote) &&
            (q.isEmpty || h.quote.localizedCaseInsensitiveContains(q) || h.noteText.localizedCaseInsensitiveContains(q)
                || h.chapterTitle.localizedCaseInsensitiveContains(q))
        }
        let titles = Dictionary(uniqueKeysWithValues: books.map { ($0.id, $0.title) })
        let grouped = Dictionary(grouping: items) { h in
            "\(titles[h.bookID] ?? "Buch nicht importiert") · \(h.chapterTitle)"
        }
        return grouped.map { NoteGroup(title: $0.key, items: $0.value.sorted { $0.progression < $1.progression }) }
            .sorted { ($0.items.first?.createdAt ?? .distantPast) > ($1.items.first?.createdAt ?? .distantPast) }
    }
}

private struct NoteRow: View {
    let highlight: Highlight

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            QuoteView(text: highlight.quote, color: highlight.highlightColor, lineLimit: 4)
            if !highlight.noteText.isEmpty {
                Text(highlight.noteText).font(.callout).foregroundStyle(.secondary).lineLimit(3)
            }
            if highlight.drawing != nil {
                Label("Skizze", systemImage: "pencil.tip").font(.caption).foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }
}
