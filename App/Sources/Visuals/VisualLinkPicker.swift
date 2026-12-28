import GenetikCore
import SwiftData
import SwiftUI

/// Verknüpft eine Markierung mit einer gespeicherten Visualisierung oder einer Kopie eines Beispiels
struct VisualLinkPicker: View {
    let highlight: Highlight
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @Query(sort: \Visual.modifiedAt, order: .reverse) private var visuals: [Visual]
    @State private var creating = false

    var body: some View {
        NavigationStack {
            List {
                QuoteView(text: highlight.quote, color: highlight.highlightColor, lineLimit: 3)
                Button { creating = true } label: { Label("Neu mit KI erstellen", systemImage: "sparkles") }
                if !visuals.isEmpty {
                    Section("Meine Visualisierungen") {
                        ForEach(visuals) { v in
                            Button { link(v) } label: {
                                HStack {
                                    Label(v.title, systemImage: VisualStyle.icon(forKind: v.kind))
                                    Spacer()
                                    if v.highlightID == highlight.id {
                                        Image(systemName: "checkmark").foregroundStyle(.tint)
                                    } else if v.highlightID != nil {
                                        Text("schon verknüpft").font(.caption).foregroundStyle(.secondary)
                                    }
                                }
                            }
                        }
                    }
                }
                Section {
                    ForEach(VisualExamples.all) { ex in
                        Button { copy(ex) } label: {
                            Label(ex.spec.title, systemImage: VisualStyle.icon(forKind: ex.spec.content.kind))
                        }
                    }
                } header: {
                    Text("Beispiel als Kopie verknüpfen")
                }
            }
            .navigationTitle("Visualisierung verknüpfen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Abbrechen") { dismiss() } } }
            .sheet(isPresented: $creating) {
                VisualCreateView(highlight: highlight) { _ in dismiss() }
            }
        }
    }

    private func link(_ v: Visual) {
        v.highlightID = highlight.id
        v.bookID = highlight.bookID
        v.touch()
        try? context.save()
        dismiss()
    }

    private func copy(_ ex: VisualExamples.Example) {
        let v = Visual(spec: ex.spec, bookID: highlight.bookID, highlightID: highlight.id, exampleID: ex.id)
        context.insert(v)
        try? context.save()
        dismiss()
    }
}
