import GenetikCore
import SwiftData
import SwiftUI

/// Was angezeigt wird: eine gespeicherte Visualisierung oder ein eingebautes Beispiel
enum VisualItem: Hashable {
    case saved(UUID)
    case example(String)
}

/// Kopf, Zeichnung, Merkpunkte, Herkunft und Prüfergebnis einer Visualisierung
struct VisualSheet: View {
    let spec: VisualSpec
    var hideAnswers = false

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            VStack(alignment: .leading, spacing: 6) {
                Label(spec.content.kindLabel, systemImage: VisualStyle.icon(forKind: spec.content.kind))
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.tint)
                Text(spec.title).font(.title2.weight(.bold))
                if !spec.summary.isEmpty && !hideAnswers {
                    Text(spec.summary).font(.body).foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }

            let problems = spec.validate()
            if !problems.isEmpty {
                VStack(alignment: .leading, spacing: 4) {
                    Label("Bei der Prüfung aufgefallen", systemImage: "exclamationmark.triangle.fill").font(.callout.weight(.semibold))
                    ForEach(problems, id: \.self) { Text($0).font(.caption) }
                }
                .foregroundStyle(VisualStyle.affected)
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(VisualStyle.affected.opacity(0.1), in: RoundedRectangle(cornerRadius: 12))
            }

            VisualRenderer(content: spec.content, hideAnswers: hideAnswers)

            if !spec.keyPoints.isEmpty && !hideAnswers {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Merkpunkte").font(.headline)
                    ForEach(spec.keyPoints, id: \.self) { point in
                        HStack(alignment: .firstTextBaseline, spacing: 8) {
                            Image(systemName: "checkmark.seal").foregroundStyle(.tint)
                            Text(point).fixedSize(horizontal: false, vertical: true)
                        }
                        .font(.callout)
                    }
                }
            }

            if let source = spec.source {
                Label(source.label, systemImage: source.kind == .ai ? "sparkles" : "info.circle")
                    .font(.caption)
                    .foregroundStyle(source.kind == .ai ? VisualStyle.carrier : .secondary)
            }
        }
    }
}

struct VisualDetailView: View {
    let item: VisualItem
    /// Buch, in dessen Reader die Ansicht gerade offen ist
    var bookID: UUID?
    /// Im Reader-Seitenfenster: zur Buchstelle springen, ohne den Reader zu verlassen
    var onOpenPassage: ((Highlight) -> Void)?
    /// Eingebettet (Reader-Seitenfenster): eigene Kopfzeile statt Navigationsleiste
    var onClose: (() -> Void)?

    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Environment(AppRouter.self) private var router
    @Query private var visuals: [Visual]
    @Query private var highlights: [Highlight]
    @State private var hideAnswers = false
    @State private var confirmDelete = false
    @State private var linking = false
    @State private var savedExampleID: UUID?
    @State private var cardCreated = false

    init(item: VisualItem, bookID: UUID? = nil, onOpenPassage: ((Highlight) -> Void)? = nil, onClose: (() -> Void)? = nil) {
        self.item = item
        self.bookID = bookID
        self.onOpenPassage = onOpenPassage
        self.onClose = onClose
        if case .saved(let id) = item {
            _visuals = Query(filter: #Predicate<Visual> { $0.id == id })
        } else {
            let none = UUID()
            _visuals = Query(filter: #Predicate<Visual> { $0.id == none })
        }
    }

    private var visual: Visual? { visuals.first }

    private var spec: VisualSpec? {
        switch item {
        case .saved: visual?.spec
        case .example(let id): VisualExamples.example(id: id)?.spec
        }
    }

    private var linkedHighlight: Highlight? {
        guard let id = visual?.highlightID else { return nil }
        return highlights.first { $0.id == id }
    }

    var body: some View {
        Group {
            if onClose == nil {
                content
                    .navigationTitle(spec?.title ?? "Visualisierung")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar { ToolbarItemGroup(placement: .primaryAction) { actionButtons } }
            } else {
                content
            }
        }
        .confirmationDialog("Visualisierung löschen?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Löschen", role: .destructive) {
                if let visual { context.delete(visual); try? context.save() }
                if let onClose { onClose() } else { dismiss() }
            }
        } message: {
            Text("Markierungen und Karteikarten bleiben erhalten.")
        }
        .alert("Karteikarte erstellt", isPresented: $cardCreated) {
            Button("OK") {}
        } message: {
            Text("Beim Lernen erscheint die Visualisierung mit ausgeblendeten Lösungen; beim Aufdecken die Antwort, von der App berechnet.")
        }
        .sheet(isPresented: $linking) {
            if let visual { HighlightPickerView(visual: visual) }
        }
    }

    private var content: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                if let onClose {
                    HStack(spacing: 16) {
                        Button { onClose() } label: { Label("Übersicht", systemImage: "chevron.left") }
                        Spacer()
                        actionButtons
                    }
                    .labelStyle(.iconOnly)
                    .font(.title3)
                }
                if let spec {
                    VisualSheet(spec: spec, hideAnswers: hideAnswers)
                    if let visual { savedExtras(visual) }
                } else {
                    ContentUnavailableView("Nicht lesbar", systemImage: "questionmark.square.dashed",
                                           description: Text("Diese Visualisierung stammt vermutlich aus einer neueren App-Version. Sie bleibt gespeichert."))
                }
            }
            .padding(20)
            .frame(maxWidth: 900, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
    }

    @ViewBuilder
    private var actionButtons: some View {
            Toggle(isOn: $hideAnswers) { Label("Üben", systemImage: hideAnswers ? "eye.slash" : "eye") }
                .toggleStyle(.button)
                .help("Lösungen ausblenden und selbst überlegen")
            if case .example(let id) = item {
                Button { saveExample(id) } label: {
                    Label(savedExampleID == nil ? "Speichern" : "Gespeichert",
                          systemImage: savedExampleID == nil ? "square.and.arrow.down" : "checkmark")
                }
                .disabled(savedExampleID != nil)
            }
            if let visual {
                Menu {
                    Button { visual.favorite.toggle(); visual.touch(); try? context.save() } label: {
                        Label(visual.favorite ? "Kein Favorit" : "Favorit", systemImage: visual.favorite ? "star.slash" : "star")
                    }
                    Button { linking = true } label: { Label("Mit Markierung verknüpfen", systemImage: "link") }
                    Button { makeCard(visual) } label: { Label("Karteikarte daraus", systemImage: "rectangle.on.rectangle.angled") }
                    Divider()
                    Button(role: .destructive) { confirmDelete = true } label: { Label("Löschen", systemImage: "trash") }
                } label: { Label("Mehr", systemImage: "ellipsis.circle") }
            }
    }

    @ViewBuilder
    private func savedExtras(_ saved: Visual) -> some View {
        @Bindable var visual = saved
        Divider()
        if let h = linkedHighlight {
            VStack(alignment: .leading, spacing: 8) {
                Text("Buchstelle").font(.headline)
                QuoteView(text: h.quote, color: h.highlightColor, lineLimit: 4)
                Button {
                    if let onOpenPassage { onOpenPassage(h) } else { router.openReader(bookID: h.bookID, highlightID: h.id) }
                } label: { Label("Im Buch ansehen", systemImage: "book") }
                .buttonStyle(.bordered)
            }
        }
        VStack(alignment: .leading, spacing: 8) {
            Text("Eigene Notiz").font(.headline)
            TextField("Was ist mir wichtig, was verwechsle ich?", text: $visual.noteText, axis: .vertical)
                .lineLimit(2...8)
                .padding(10)
                .background(.background.secondary, in: RoundedRectangle(cornerRadius: 10))
                .onSubmit { visual.touch() }
        }
        .onDisappear { visual.touch(); try? context.save() }
    }

    private func makeCard(_ visual: Visual) {
        guard let spec = visual.spec else { return }
        let q = VisualQuiz.question(for: spec)
        let card = Flashcard(bookID: visual.bookID, highlightID: visual.highlightID, front: q.front, back: q.back)
        card.visualID = visual.id
        context.insert(card)
        try? context.save()
        cardCreated = true
    }

    private func saveExample(_ id: String) {
        guard let ex = VisualExamples.example(id: id) else { return }
        let v = Visual(spec: ex.spec, bookID: bookID, exampleID: ex.id)
        context.insert(v)
        try? context.save()
        savedExampleID = v.id
        // In der Galerie direkt zur gespeicherten Kopie wechseln (dort lässt sie sich verknüpfen)
        if onOpenPassage == nil { router.visualsPath = [.saved(v.id)] }
    }
}

/// Markierung auswählen, mit der eine Visualisierung verknüpft wird
struct HighlightPickerView: View {
    @Bindable var visual: Visual
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @Query(sort: \Highlight.createdAt, order: .reverse) private var highlights: [Highlight]

    var body: some View {
        NavigationStack {
            List {
                if visual.highlightID != nil {
                    Button("Verknüpfung lösen", role: .destructive) { set(nil) }
                }
                ForEach(highlights) { h in
                    Button { set(h) } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                QuoteView(text: h.quote, color: h.highlightColor, lineLimit: 3)
                                Text(h.chapterTitle).font(.caption).foregroundStyle(.secondary)
                            }
                            if visual.highlightID == h.id { Spacer(); Image(systemName: "checkmark").foregroundStyle(.tint) }
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
            .overlay {
                if highlights.isEmpty {
                    ContentUnavailableView("Noch keine Markierungen", systemImage: "highlighter",
                                           description: Text("Im Reader Text auswählen und markieren."))
                }
            }
            .navigationTitle("Mit Markierung verknüpfen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Abbrechen") { dismiss() } } }
        }
    }

    private func set(_ h: Highlight?) {
        visual.highlightID = h?.id
        visual.bookID = h?.bookID ?? visual.bookID
        visual.touch()
        try? context.save()
        dismiss()
    }
}
