import GenetikCore
import SwiftData
import SwiftUI
import UniformTypeIdentifiers

/// Export/Import und Einstellungen.
struct DataView: View {
    @Environment(\.modelContext) private var context
    @AppStorage(SettingsKeys.examDate) private var examDate = ExamCountdown.defaultExamDate.timeIntervalSince1970
    @AppStorage(SettingsKeys.newCardsPerDay) private var newPerDay = 20
    @Query private var highlights: [Highlight]
    @Query private var cards: [Flashcard]
    @State private var exportDocument: ExportDocument?
    @State private var exporting = false
    @State private var importing = false
    @State private var message: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Button { startExport() } label: {
                        Label("Lernstand exportieren …", systemImage: "square.and.arrow.up")
                    }
                    Button { importing = true } label: {
                        Label("Lernstand importieren …", systemImage: "square.and.arrow.down")
                    }
                } header: {
                    Text("Sicherung")
                } footer: {
                    Text("Exportiert \(highlights.count) Markierungen und Notizen, \(cards.count) Karteikarten und den Lernverlauf als JSON-Datei, z. B. in iCloud Drive. Das Buch selbst ist nie enthalten. Beim Import wird zusammengeführt, nichts wird gelöscht.")
                }

                Section("Prüfung") {
                    DatePicker("Prüfungstermin", selection: Binding(
                        get: { Date(timeIntervalSince1970: examDate) },
                        set: { examDate = $0.timeIntervalSince1970 }), displayedComponents: .date)
                }

                Section {
                    Stepper("Neue Karten pro Tag: \(newPerDay)", value: $newPerDay, in: 0...200, step: 5)
                } header: {
                    Text("Karteikarten")
                } footer: {
                    Text("Die Abstände plant FSRS-5, ein moderner Spaced-Repetition-Algorithmus. Ziel: 90 % der Karten beim Wiederholen noch zu wissen.")
                }

                Section("Über") {
                    LabeledContent("Version", value: AppInfo.versionLabel)
                    LabeledContent("Daten", value: "nur auf diesem Gerät")
                }
            }
            .navigationTitle("Daten")
            .fileExporter(isPresented: $exporting, document: exportDocument, contentType: .json,
                          defaultFilename: "GenetikFA-Export-\(Date.now.formatted(.iso8601.year().month().day()))") { result in
                if case .failure(let error) = result { message = error.localizedDescription }
            }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.json]) { result in
                handleImport(result)
            }
            .alert("Daten", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(message ?? "")
            }
        }
    }

    private func startExport() {
        do {
            exportDocument = ExportDocument(data: try ExportService.makeExport(context: context).jsonData())
            exporting = true
        } catch {
            message = error.localizedDescription
        }
    }

    private func handleImport(_ result: Result<URL, Error>) {
        do {
            let url = try result.get()
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let export = try StudyExport.from(Data(contentsOf: url))
            let summary = try ExportService.merge(export, into: context)
            message = "Import abgeschlossen: " + summary.text
        } catch {
            message = error.localizedDescription
        }
    }
}
