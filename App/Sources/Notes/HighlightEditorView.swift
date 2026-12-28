import PencilKit
import SwiftData
import SwiftUI

/// Notiz zu einer Markierung: Text und/oder Apple-Pencil-Skizze.
struct HighlightEditorView: View {
    @Bindable var highlight: Highlight
    var onMakeCard: (() -> Void)?

    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @Environment(AppRouter.self) private var router
    @State private var drawing = PKDrawing()
    @State private var mode: Mode = .text
    @State private var confirmDelete = false
    @State private var linkingVisual = false
    @Query private var linkedVisuals: [Visual]
    var showJumpToSource = false

    init(highlight: Highlight, onMakeCard: (() -> Void)? = nil, showJumpToSource: Bool = false) {
        self.highlight = highlight
        self.onMakeCard = onMakeCard
        self.showJumpToSource = showJumpToSource
        let id: UUID? = highlight.id
        _linkedVisuals = Query(filter: #Predicate<Visual> { $0.highlightID == id }, sort: \Visual.createdAt)
    }

    enum Mode: String, CaseIterable, Identifiable {
        case text = "Text", sketch = "Skizze"
        var id: String { rawValue }
    }

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                QuoteView(text: highlight.quote, color: highlight.highlightColor, lineLimit: 6)
                    .padding(.horizontal)

                HStack {
                    ForEach(HighlightColor.allCases) { c in
                        Button {
                            highlight.color = c.rawValue
                            highlight.touch()
                        } label: {
                            Circle()
                                .fill(Theme.color(for: c))
                                .frame(width: 26, height: 26)
                                .overlay {
                                    if highlight.highlightColor == c {
                                        Image(systemName: "checkmark").font(.caption.bold()).foregroundStyle(.white)
                                    }
                                }
                        }
                        .accessibilityLabel(c.label)
                    }
                    Spacer()
                    Picker("Art", selection: $mode) {
                        ForEach(Mode.allCases) { Text($0.rawValue).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    .frame(maxWidth: 220)
                }
                .padding(.horizontal)

                linkedVisualsRow
                    .padding(.horizontal)

                Group {
                    switch mode {
                    case .text:
                        TextEditor(text: $highlight.noteText)
                            .font(.body)
                            .scrollContentBackground(.hidden)
                            .padding(8)
                            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 12))
                            .overlay(alignment: .topLeading) {
                                if highlight.noteText.isEmpty {
                                    Text("Eigene Gedanken, Merksätze, Querverweise …")
                                        .foregroundStyle(.tertiary)
                                        .padding(16)
                                        .allowsHitTesting(false)
                                }
                            }
                    case .sketch:
                        CanvasView(drawing: $drawing)
                            .background(Color(uiColor: .secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
                .padding(.horizontal)
                .frame(maxHeight: .infinity)
            }
            .padding(.vertical)
            .navigationTitle(highlight.chapterTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Fertig") { save(); dismiss() }
                }
                ToolbarItemGroup(placement: .bottomBar) {
                    Button(role: .destructive) { confirmDelete = true } label: { Label("Löschen", systemImage: "trash") }
                    Spacer()
                    if showJumpToSource {
                        Button {
                            save()
                            router.openReader(bookID: highlight.bookID, highlightID: highlight.id)
                            dismiss()
                        } label: { Label("Zur Stelle", systemImage: "book") }
                    }
                    if let onMakeCard {
                        Button {
                            save()
                            dismiss()
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { onMakeCard() }
                        } label: { Label("Karteikarte", systemImage: "rectangle.on.rectangle.angled") }
                    }
                }
            }
            .confirmationDialog("Markierung löschen?", isPresented: $confirmDelete, titleVisibility: .visible) {
                Button("Löschen", role: .destructive) {
                    context.delete(highlight)
                    try? context.save()
                    dismiss()
                }
            } message: {
                Text("Notiz und Skizze werden ebenfalls gelöscht. Karteikarten bleiben erhalten.")
            }
        }
        .onAppear {
            if let data = highlight.drawing, let d = try? PKDrawing(data: data) { drawing = d }
            if highlight.noteText.isEmpty && highlight.drawing != nil { mode = .sketch }
        }
        .onDisappear(perform: save)
    }

    private var linkedVisualsRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(linkedVisuals) { v in
                    Button {
                        save()
                        router.openVisual(.saved(v.id))
                        dismiss()
                    } label: {
                        Label(v.title, systemImage: VisualStyle.icon(forKind: v.kind))
                            .font(.callout)
                            .padding(.horizontal, 10).padding(.vertical, 6)
                            .background(.tint.opacity(0.12), in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
                Button { linkingVisual = true } label: {
                    Label(linkedVisuals.isEmpty ? "Visualisierung verknüpfen" : "Weitere", systemImage: "plus")
                        .font(.callout)
                }
            }
        }
        .sheet(isPresented: $linkingVisual) {
            VisualLinkPicker(highlight: highlight)
        }
    }

    private func save() {
        guard !highlight.isDeleted else { return }
        let data = drawing.strokes.isEmpty ? nil : drawing.dataRepresentation()
        if data != highlight.drawing { highlight.drawing = data }
        highlight.touch()
        try? context.save()
    }
}

/// PencilKit-Zeichenfläche mit Werkzeugpalette.
struct CanvasView: UIViewRepresentable {
    @Binding var drawing: PKDrawing

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> PKCanvasView {
        let canvas = PKCanvasView()
        canvas.drawing = drawing
        canvas.delegate = context.coordinator
        canvas.drawingPolicy = .anyInput
        canvas.backgroundColor = .clear
        canvas.isOpaque = false
        canvas.tool = PKInkingTool(.pen, color: .label, width: 3)
        context.coordinator.toolPicker.addObserver(canvas)
        context.coordinator.toolPicker.setVisible(true, forFirstResponder: canvas)
        DispatchQueue.main.async { canvas.becomeFirstResponder() }
        return canvas
    }

    func updateUIView(_ canvas: PKCanvasView, context: Context) {
        if canvas.drawing.strokes.count != drawing.strokes.count { canvas.drawing = drawing }
    }

    static func dismantleUIView(_ canvas: PKCanvasView, coordinator: Coordinator) {
        coordinator.toolPicker.setVisible(false, forFirstResponder: canvas)
        coordinator.toolPicker.removeObserver(canvas)
    }

    @MainActor
    final class Coordinator: NSObject, PKCanvasViewDelegate {
        var parent: CanvasView
        let toolPicker = PKToolPicker()
        init(_ parent: CanvasView) { self.parent = parent }

        func canvasViewDrawingDidChange(_ canvasView: PKCanvasView) {
            parent.drawing = canvasView.drawing
        }
    }
}
