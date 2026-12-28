import GenetikCore
import SwiftData
import SwiftUI
import WebKit

struct ReaderView: View {
    let book: Book
    let initialHighlightID: UUID?
    let initialHref: String?

    @Environment(\.modelContext) private var context
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(AppRouter.self) private var router
    @AppStorage(SettingsKeys.readerTextScale) private var zoom = 1.0
    @AppStorage(SettingsKeys.readerFont) private var font = ReaderFont.serif.rawValue
    @Query private var highlights: [Highlight]
    @State private var controller: ReaderController
    @State private var epub: EPUBPackage
    @State private var showTOC = false
    @State private var showHighlights = false
    @State private var editingHighlight: Highlight?
    @State private var cardDraft: CardDraft?
    @State private var started = false
    @State private var showVisuals = false
    @State private var initialVisual: VisualItem?

    init(book: Book, initialHighlightID: UUID? = nil, initialHref: String? = nil) {
        self.book = book
        self.initialHighlightID = initialHighlightID
        self.initialHref = initialHref
        let id = book.id
        _highlights = Query(filter: #Predicate<Highlight> { $0.bookID == id }, sort: \Highlight.progression)
        _controller = State(initialValue: ReaderController(bookRoot: book.folderURL))
        _epub = State(initialValue: book.epub)
    }

    var body: some View {
        WebViewContainer(webView: controller.webView)
            .ignoresSafeArea(edges: .bottom)
            .overlay(alignment: .bottom) { bottomBar }
            .navigationTitle(chapterTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            .sheet(isPresented: $showTOC) {
                TOCView(epub: epub, currentHref: controller.currentHref) { href in
                    showTOC = false
                    controller.load(href: href)
                }
                .presentationDetents([.medium, .large])
            }
            .sheet(isPresented: $showHighlights) {
                BookHighlightsView(highlights: highlights) { h in
                    showHighlights = false
                    go(to: h)
                }
                .presentationDetents([.medium, .large])
            }
            .sheet(item: $editingHighlight) { h in
                HighlightEditorView(highlight: h) { cardDraft = CardDraft(highlight: h) }
            }
            .sheet(item: $cardDraft) { draft in
                CardEditorView(draft: draft)
            }
            .inspector(isPresented: $showVisuals) {
                ReaderVisualsPanel(bookID: book.id, initial: initialVisual) { h in
                    if sizeClass == .compact { showVisuals = false }
                    go(to: h)
                }
                .inspectorColumnWidth(min: 340, ideal: 460, max: 680)
            }
            .onAppear(perform: start)
            .onChange(of: highlightSignature) { controller.setHighlights(highlights) }
            .onChange(of: zoom) { controller.setZoom(zoom) }
            .onChange(of: font) { controller.setFont(ReaderFont(rawValue: font)?.css ?? ReaderFont.serif.css) }
            .onChange(of: controller.isLoading) {
                if !controller.isLoading { controller.setFont(ReaderFont(rawValue: font)?.css ?? ReaderFont.serif.css) }
            }
    }

    // MARK: Start und Navigation

    private func start() {
        guard !started else { return }
        started = true
        controller.setZoom(zoom)
        controller.setHighlights(highlights)
        controller.onTapHighlight = { id in
            editingHighlight = highlights.first { $0.id == id }
        }
        controller.onProgression = { href, p in
            book.lastHref = href
            book.lastProgression = p
        }
        book.lastOpenedAt = .now
        if let item = router.readerVisual {
            router.readerVisual = nil
            initialVisual = item
            showVisuals = true
        }

        if let id = initialHighlightID, let h = highlights.first(where: { $0.id == id }) {
            go(to: h)
        } else if let href = initialHref {
            controller.load(href: href)
        } else if let href = book.lastHref, epub.spine.contains(where: { $0.href == href }) {
            controller.load(href: href, scroll: .progression(book.lastProgression))
        } else if let first = epub.spine.first {
            controller.load(href: first.href)
        }
    }

    private func go(to h: Highlight) {
        controller.load(href: h.href, scroll: .highlight(h.id))
    }

    private var spineIndex: Int? {
        epub.spine.firstIndex { $0.href == controller.currentHref }
    }

    private var chapterTitle: String {
        controller.currentHref.map { epub.chapterTitle(for: $0) } ?? book.title
    }

    private var highlightSignature: [String] {
        highlights.map { "\($0.id)|\($0.color)|\($0.hasNote)|\($0.quote.count)" }
    }

    private func step(_ delta: Int) {
        guard let i = spineIndex else { return }
        let j = i + delta
        guard epub.spine.indices.contains(j) else { return }
        controller.load(href: epub.spine[j].href, scroll: delta < 0 ? .progression(1) : nil)
    }

    // MARK: Aktionen auf der Auswahl

    @discardableResult
    private func createHighlight(_ color: HighlightColor) -> Highlight? {
        guard let sel = controller.selection, let href = controller.currentHref else { return nil }
        let anchor = TextAnchor(href: href, quote: sel.quote, prefix: sel.prefix, suffix: sel.suffix, progression: sel.progression)
        let h = Highlight(bookID: book.id, anchor: anchor, chapterTitle: epub.chapterTitle(for: href), color: color)
        context.insert(h)
        try? context.save()
        controller.clearSelection()
        return h
    }

    // MARK: Oberfläche

    @ViewBuilder private var bottomBar: some View {
        if controller.selection != nil {
            SelectionBar(
                onColor: { _ = createHighlight($0) },
                onNote: { if let h = createHighlight(.yellow) { editingHighlight = h } },
                onCard: { if let h = createHighlight(.blue) { cardDraft = CardDraft(highlight: h) } },
                onCancel: { controller.clearSelection() })
            .padding(.bottom, 12)
            .transition(.move(edge: .bottom).combined(with: .opacity))
        } else {
            chapterBar
        }
    }

    private var chapterBar: some View {
        HStack(spacing: 16) {
            Button { step(-1) } label: { Image(systemName: "chevron.left") }
                .disabled((spineIndex ?? 0) == 0)
            VStack(spacing: 4) {
                ProgressView(value: chapterProgress)
                    .tint(Theme.accent)
                Text("Abschnitt \((spineIndex ?? 0) + 1) von \(epub.spine.count)")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: 320)
            Button { step(1) } label: { Image(systemName: "chevron.right") }
                .disabled((spineIndex ?? 0) >= epub.spine.count - 1)
        }
        .font(.title3.weight(.semibold))
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
        .background(.regularMaterial, in: Capsule())
        .padding(.bottom, 12)
    }

    private var chapterProgress: Double {
        guard let i = spineIndex, !epub.spine.isEmpty else { return 0 }
        return (Double(i) + controller.progression) / Double(epub.spine.count)
    }

    @ToolbarContentBuilder private var toolbar: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            Button { showTOC = true } label: { Label("Inhalt", systemImage: "list.bullet") }
            Button { showHighlights = true } label: { Label("Markierungen", systemImage: "highlighter") }
            Button { showVisuals.toggle() } label: {
                Label("Visualisierungen", systemImage: "point.3.connected.trianglepath.dotted")
            }
            Menu {
                Section("Schriftgröße") {
                    Button { zoom = max(0.7, zoom - 0.1) } label: { Label("Kleiner", systemImage: "textformat.size.smaller") }
                    Button { zoom = min(2.0, zoom + 0.1) } label: { Label("Größer", systemImage: "textformat.size.larger") }
                    Button("Standard") { zoom = 1.0 }
                }
                Picker("Schrift", selection: $font) {
                    ForEach(ReaderFont.allCases) { Text($0.label).tag($0.rawValue) }
                }
            } label: {
                Label("Darstellung", systemImage: "textformat.size")
            }
        }
    }
}

enum ReaderFont: String, CaseIterable, Identifiable {
    case serif, sans, publisher
    var id: String { rawValue }
    var label: String {
        switch self {
        case .serif: "Serif (New York)"
        case .sans: "Sans (San Francisco)"
        case .publisher: "Wie im Buch"
        }
    }
    var css: String {
        switch self {
        case .serif: "ui-serif, 'New York', Georgia, serif"
        case .sans: "-apple-system, system-ui, sans-serif"
        case .publisher: "inherit"
        }
    }
}

struct WebViewContainer: UIViewRepresentable {
    let webView: WKWebView
    func makeUIView(context: Context) -> WKWebView { webView }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}

/// Leiste, die erscheint, sobald Text ausgewählt ist.
struct SelectionBar: View {
    var onColor: (HighlightColor) -> Void
    var onNote: () -> Void
    var onCard: () -> Void
    var onCancel: () -> Void

    var body: some View {
        HStack(spacing: 14) {
            ForEach(HighlightColor.allCases) { c in
                Button { onColor(c) } label: {
                    Circle()
                        .fill(Theme.color(for: c))
                        .frame(width: 28, height: 28)
                        .overlay(Circle().strokeBorder(.white.opacity(0.7), lineWidth: 2))
                }
                .accessibilityLabel("Markieren \(c.label)")
            }
            Divider().frame(height: 28)
            Button(action: onNote) { Label("Notiz", systemImage: "square.and.pencil") }
            Button(action: onCard) { Label("Karte", systemImage: "rectangle.on.rectangle.angled") }
            Button(action: onCancel) { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary) }
                .accessibilityLabel("Abbrechen")
        }
        .labelStyle(.titleAndIcon)
        .font(.body.weight(.semibold))
        .padding(.horizontal, 18)
        .padding(.vertical, 12)
        .background(.regularMaterial, in: Capsule())
        .shadow(color: .black.opacity(0.15), radius: 12, y: 4)
    }
}

struct TOCView: View {
    let epub: EPUBPackage
    let currentHref: String?
    let onSelect: (String) -> Void

    var body: some View {
        NavigationStack {
            List {
                TOCRows(entries: epub.toc, currentHref: currentHref, depth: 0, onSelect: onSelect)
            }
            .navigationTitle("Inhalt")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}

private struct TOCRows: View {
    let entries: [TOCEntry]
    let currentHref: String?
    let depth: Int
    let onSelect: (String) -> Void

    var body: some View {
        ForEach(entries) { entry in
            Button { onSelect(entry.href) } label: {
                HStack {
                    Text(entry.title)
                        .font(depth == 0 ? .body.weight(.semibold) : .body)
                        .foregroundStyle(.primary)
                    Spacer()
                    if entry.file == currentHref && entry.fragment == nil {
                        Image(systemName: "book.fill").foregroundStyle(Theme.accent)
                    }
                }
                .padding(.leading, CGFloat(depth) * 18)
            }
            if !entry.children.isEmpty, depth < 3 {
                TOCRows(entries: entry.children, currentHref: currentHref, depth: depth + 1, onSelect: onSelect)
            }
        }
    }
}

struct BookHighlightsView: View {
    let highlights: [Highlight]
    let onSelect: (Highlight) -> Void

    var body: some View {
        NavigationStack {
            Group {
                if highlights.isEmpty {
                    ContentUnavailableView("Keine Markierungen", systemImage: "highlighter",
                                           description: Text("Text auswählen und eine Farbe tippen."))
                } else {
                    List(highlights) { h in
                        Button { onSelect(h) } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                Text(h.chapterTitle).font(.caption).foregroundStyle(.secondary)
                                QuoteView(text: h.quote, color: h.highlightColor, lineLimit: 3)
                                if !h.noteText.isEmpty {
                                    Text(h.noteText).font(.callout).foregroundStyle(.secondary).lineLimit(2)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("Markierungen")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}
