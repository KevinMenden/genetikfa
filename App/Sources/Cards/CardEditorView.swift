import SwiftData
import SwiftUI

/// Entwurf für eine neue oder zu bearbeitende Karte.
struct CardDraft: Identifiable {
    let id = UUID()
    var card: Flashcard?
    var bookID: UUID?
    var highlightID: UUID?
    var quote: String?
    var front: String
    var back: String

    init(highlight: Highlight) {
        bookID = highlight.bookID
        highlightID = highlight.id
        quote = highlight.quote
        front = ""
        back = highlight.quote
    }

    init(card: Flashcard, quote: String?) {
        self.card = card
        bookID = card.bookID
        highlightID = card.highlightID
        self.quote = quote
        front = card.front
        back = card.back
    }

    init() {
        front = ""
        back = ""
    }
}

struct CardEditorView: View {
    @State var draft: CardDraft
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @FocusState private var focus: Field?
    @State private var confirmDelete = false

    enum Field { case front, back }

    var body: some View {
        NavigationStack {
            Form {
                if let quote = draft.quote {
                    Section("Aus dem Buch") {
                        Text(quote).font(.system(.callout, design: .serif)).foregroundStyle(.secondary)
                    }
                }
                Section {
                    TextField("z. B. Wiederholungsrisiko bei autosomal-dominantem Erbgang?", text: $draft.front, axis: .vertical)
                        .lineLimit(2...6)
                        .focused($focus, equals: .front)
                } header: {
                    Text("Frage (Vorderseite)")
                }
                Section {
                    TextField("Antwort", text: $draft.back, axis: .vertical)
                        .lineLimit(2...10)
                        .focused($focus, equals: .back)
                } header: {
                    Text("Antwort (Rückseite)")
                } footer: {
                    Text("Tipp: Frag so, wie eine Prüferin fragen würde, und halte die Antwort kurz.")
                }
                if draft.card != nil {
                    Section {
                        Button("Karte löschen", role: .destructive) { confirmDelete = true }
                    }
                }
            }
            .navigationTitle(draft.card == nil ? "Neue Karteikarte" : "Karteikarte")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Abbrechen") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Sichern") { save(); dismiss() }
                        .disabled(draft.front.trimmingCharacters(in: .whitespaces).isEmpty || draft.back.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear { focus = draft.front.isEmpty ? .front : nil }
            .confirmationDialog("Karte löschen?", isPresented: $confirmDelete, titleVisibility: .visible) {
                Button("Löschen", role: .destructive) {
                    if let card = draft.card { context.delete(card); try? context.save() }
                    dismiss()
                }
            }
        }
    }

    private func save() {
        let front = draft.front.trimmingCharacters(in: .whitespacesAndNewlines)
        let back = draft.back.trimmingCharacters(in: .whitespacesAndNewlines)
        if let card = draft.card {
            card.front = front
            card.back = back
            card.modifiedAt = .now
        } else {
            context.insert(Flashcard(bookID: draft.bookID, highlightID: draft.highlightID, front: front, back: back))
        }
        try? context.save()
    }
}
