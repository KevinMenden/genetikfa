import GenetikCore
import SwiftData
import SwiftUI

/// Galerie: eigene Visualisierungen und eingebaute Beispiele
struct VisualsView: View {
    @Environment(AppRouter.self) private var router
    @Query(sort: \Visual.modifiedAt, order: .reverse) private var visuals: [Visual]
    @State private var filter: String?
    @State private var creating = false

    var body: some View {
        @Bindable var router = router
        NavigationStack(path: $router.visualsPath) {
            ScrollView {
                VStack(alignment: .leading, spacing: 28) {
                    kindFilter
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Meine Visualisierungen").font(.title3.weight(.semibold))
                        if filteredSaved.isEmpty {
                            Text("Noch nichts gespeichert. Beispiele unten öffnen und speichern, oder aus einer Markierung heraus verknüpfen.")
                                .font(.callout).foregroundStyle(.secondary)
                        } else {
                            grid(filteredSaved.map { v in
                                Tile(item: .saved(v.id), title: v.title, kind: v.kind, summary: v.spec?.summary ?? "",
                                     favorite: v.favorite, linked: v.highlightID != nil)
                            })
                        }
                    }
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Beispiele").font(.title3.weight(.semibold))
                        Text("Zum Ansehen und Üben. Mit „Speichern“ in die eigene Sammlung übernehmen, dann lassen sie sich mit Markierungen verknüpfen.")
                            .font(.callout).foregroundStyle(.secondary)
                        grid(filteredExamples.map { ex in
                            Tile(item: .example(ex.id), title: ex.spec.title, kind: ex.spec.content.kind,
                                 summary: ex.spec.summary, favorite: false, linked: false)
                        })
                    }
                }
                .padding(20)
            }
            .navigationTitle("Visualisierungen")
            .navigationDestination(for: VisualItem.self) { item in
                VisualDetailView(item: item)
            }
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button { creating = true } label: { Label("Mit KI erstellen", systemImage: "sparkles") }
                }
            }
            .sheet(isPresented: $creating) {
                VisualCreateView { v in router.visualsPath = [.saved(v.id)] }
            }
        }
    }

    private var kinds: [(String, String)] {
        [("pedigree", "Stammbaum"), ("bayes", "Bayes"), ("punnett", "Erbgang"), ("repeatRanges", "Repeats"),
         ("comparison", "Vergleich"), ("flowchart", "Ablauf"), ("ideogram", "Chromosomen"),
         ("imprinting", "Imprinting"), ("acmg", "ACMG")]
    }

    private var kindFilter: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                chip(nil, "Alle")
                ForEach(kinds, id: \.0) { chip($0.0, $0.1) }
            }
        }
    }

    private func chip(_ kind: String?, _ label: String) -> some View {
        Button { filter = kind } label: {
            Label(label, systemImage: kind.map(VisualStyle.icon(forKind:)) ?? "square.grid.2x2")
                .font(.callout.weight(.medium))
                .padding(.horizontal, 12).padding(.vertical, 7)
                .background(filter == kind ? AnyShapeStyle(.tint.opacity(0.18)) : AnyShapeStyle(.background.secondary), in: Capsule())
        }
        .buttonStyle(.plain)
    }

    private var filteredSaved: [Visual] {
        visuals.filter { filter == nil || $0.kind == filter }
            .sorted { ($0.favorite ? 1 : 0, $0.modifiedAt) > ($1.favorite ? 1 : 0, $1.modifiedAt) }
    }

    private var filteredExamples: [VisualExamples.Example] {
        VisualExamples.all.filter { filter == nil || $0.spec.content.kind == filter }
    }

    private func grid(_ tiles: [Tile]) -> some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 260), spacing: 16)], spacing: 16) {
            ForEach(tiles) { t in
                NavigationLink(value: t.item) { TileView(tile: t) }
                    .buttonStyle(.plain)
            }
        }
    }

    struct Tile: Identifiable {
        var item: VisualItem
        var title: String
        var kind: String
        var summary: String
        var favorite: Bool
        var linked: Bool
        var id: VisualItem { item }
    }

    struct TileView: View {
        let tile: Tile
        var body: some View {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Image(systemName: VisualStyle.icon(forKind: tile.kind))
                        .font(.title2)
                        .foregroundStyle(.tint)
                        .frame(width: 44, height: 44)
                        .background(.tint.opacity(0.12), in: RoundedRectangle(cornerRadius: 12))
                    Spacer()
                    if tile.linked { Image(systemName: "link").foregroundStyle(.secondary) }
                    if tile.favorite { Image(systemName: "star.fill").foregroundStyle(.yellow) }
                }
                Text(tile.title).font(.headline).lineLimit(2)
                Text(tile.summary).font(.callout).foregroundStyle(.secondary).lineLimit(3)
                Spacer(minLength: 0)
            }
            .padding(16)
            .frame(maxWidth: .infinity, minHeight: 170, alignment: .topLeading)
            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .contentShape(RoundedRectangle(cornerRadius: 18))
        }
    }
}

/// Seitenfenster im Reader (iPad: neben dem Text, iPhone: als Blatt).
/// Ohne eigenen NavigationStack: verschachtelte Stapel würden in den Stapel der Bibliothek schieben.
struct ReaderVisualsPanel: View {
    let bookID: UUID
    var onOpenPassage: (Highlight) -> Void

    @Query(sort: \Visual.modifiedAt, order: .reverse) private var visuals: [Visual]
    @State private var selected: VisualItem?
    @State private var creating = false

    init(bookID: UUID, initial: VisualItem? = nil, onOpenPassage: @escaping (Highlight) -> Void) {
        self.bookID = bookID
        self.onOpenPassage = onOpenPassage
        _selected = State(initialValue: initial)
    }

    var body: some View {
        if let selected {
            VisualDetailView(item: selected, bookID: bookID, onOpenPassage: onOpenPassage,
                             onClose: { self.selected = nil })
                .id(selected)
        } else {
            List {
                Section {
                    Button { creating = true } label: { Label("Mit KI erstellen", systemImage: "sparkles") }
                } header: {
                    Text("Visualisierungen").font(.headline).textCase(nil)
                }
                let forBook = visuals.filter { $0.bookID == bookID }
                let others = visuals.filter { $0.bookID != bookID }
                if !forBook.isEmpty {
                    Section("Zu diesem Buch") { ForEach(forBook) { row(.saved($0.id), $0.title, $0.kind, linked: $0.highlightID != nil) } }
                }
                if !others.isEmpty {
                    Section("Weitere") { ForEach(others) { row(.saved($0.id), $0.title, $0.kind, linked: $0.highlightID != nil) } }
                }
                Section("Beispiele") {
                    ForEach(VisualExamples.all) { row(.example($0.id), $0.spec.title, $0.spec.content.kind, linked: false) }
                }
            }
            .sheet(isPresented: $creating) {
                VisualCreateView { v in selected = .saved(v.id) }
            }
        }
    }

    private func row(_ item: VisualItem, _ title: String, _ kind: String, linked: Bool) -> some View {
        Button { selected = item } label: {
            HStack {
                Label(title, systemImage: VisualStyle.icon(forKind: kind))
                Spacer()
                if linked { Image(systemName: "link").foregroundStyle(.secondary).font(.caption) }
                Image(systemName: "chevron.right").foregroundStyle(.tertiary).font(.caption)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
