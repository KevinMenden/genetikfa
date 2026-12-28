import GenetikCore
import SwiftData
import SwiftUI

/// Visualisierung von der KI erstellen lassen. Gesendet wird nur das eingetippte Thema.
struct VisualCreateView: View {
    /// Optional: Markierung, mit der das Ergebnis verknüpft wird (ihr Text wird NICHT gesendet)
    var highlight: Highlight?
    var onSaved: ((Visual) -> Void)?

    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @State private var topic = ""
    @State private var kind: VisualGeneration.Kind = .automatic
    @State private var running = false
    @State private var error: String?
    @State private var result: AIService.Result?
    @State private var hasKey = Keychain.read() != nil

    var body: some View {
        NavigationStack {
            Form {
                if !hasKey {
                    Section {
                        Label("Zuerst unter Heute › Zahnrad › KI einen OpenRouter-Schlüssel eintragen.", systemImage: "key")
                    }
                }
                Section {
                    TextField("z. B. „Bayes bei X-rezessiv mit gesunden Söhnen“", text: $topic, axis: .vertical)
                        .lineLimit(1...4)
                    Picker("Baustein", selection: $kind) {
                        ForEach(VisualGeneration.Kind.allCases, id: \.self) { Text($0.label).tag($0) }
                    }
                } header: {
                    Text("Thema")
                } footer: {
                    Text("Nur Stichworte oder eine kurze Frage, keine Buchzitate (höchstens \(VisualGeneration.maxTopicLength) Zeichen, \(topic.count) bisher). Der Buchtext wird nie gesendet. Modell: \(AISettings.model). Diesen Monat: \(AISettings.formatUSD(AISettings.ledger.total)) von \(AISettings.formatUSD(AISettings.monthlyLimit)).")
                }
                if let highlight {
                    Section("Wird verknüpft mit") {
                        QuoteView(text: highlight.quote, color: highlight.highlightColor, lineLimit: 3)
                    }
                }
                Section {
                    Button {
                        Task { await generate() }
                    } label: {
                        HStack {
                            Label(result == nil ? "Erstellen" : "Neu erstellen", systemImage: "sparkles")
                            if running { Spacer(); ProgressView() }
                        }
                    }
                    .disabled(running || !hasKey || topic.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                if let error {
                    Section { Text(error).foregroundStyle(VisualStyle.affected) }
                }
                if let result {
                    Section {
                        if !result.problems.isEmpty {
                            Label("Die App hat Fehler gefunden. Bitte prüfen oder neu erstellen.", systemImage: "exclamationmark.triangle.fill")
                                .foregroundStyle(VisualStyle.affected)
                        } else {
                            Label("Von der App geprüft: Format, Stammbaum und Rechenwerte stimmen überein. Inhaltlich bitte mit dem Buch abgleichen.",
                                  systemImage: "checkmark.shield")
                                .foregroundStyle(VisualStyle.unaffected)
                        }
                        VisualSheet(spec: result.spec)
                            .padding(.vertical, 8)
                        Text("Kosten: \(AISettings.formatUSD(result.cost))").font(.caption).foregroundStyle(.secondary)
                        if let note = result.note {
                            Text(note).font(.caption).foregroundStyle(.secondary)
                        }
                    } header: {
                        Text("Vorschau")
                    }
                }
            }
            .navigationTitle("Mit KI erstellen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Abbrechen") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Speichern") { save() }.disabled(result == nil || running)
                }
            }
        }
    }

    private func generate() async {
        running = true
        error = nil
        defer { running = false }
        do {
            result = try await AIService.generate(topic: topic, kind: kind)
        } catch {
            self.error = error.localizedDescription
        }
    }

    private func save() {
        guard let result else { return }
        let v = Visual(spec: result.spec, bookID: highlight?.bookID, highlightID: highlight?.id)
        context.insert(v)
        try? context.save()
        dismiss()
        onSaved?(v)
    }
}

/// Einstellungen für die KI (Heute › Zahnrad)
struct AISettingsSection: View {
    @AppStorage(SettingsKeys.aiModel) private var model = AISettings.defaultModel
    @AppStorage(SettingsKeys.aiMonthlyLimit) private var limit = AISettings.defaultMonthlyLimit
    @State private var keyInput = ""
    @State private var hasKey = Keychain.read() != nil

    var body: some View {
        Section {
            if hasKey {
                LabeledContent("OpenRouter-Schlüssel", value: "im Schlüsselbund")
                Button("Schlüssel entfernen", role: .destructive) { Keychain.delete(); hasKey = false }
            } else {
                SecureField("OpenRouter-Schlüssel (sk-or-…)", text: $keyInput)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                Button("Im Schlüsselbund speichern") {
                    hasKey = Keychain.save(keyInput) && Keychain.read() != nil
                    keyInput = ""
                }
                .disabled(keyInput.trimmingCharacters(in: .whitespaces).isEmpty)
            }
            TextField("Modell", text: $model)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            Menu("Vorschläge") {
                ForEach(AISettings.suggestedModels, id: \.self) { m in Button(m) { model = m } }
            }
            Stepper("Monatslimit: \(AISettings.formatUSD(limit))", value: $limit, in: 1...100, step: 1)
            LabeledContent("Diesen Monat", value: "\(AISettings.formatUSD(AISettings.ledger.total)) · \(AISettings.ledger.requests) Anfragen")
        } header: {
            Text("KI (OpenRouter)")
        } footer: {
            Text("Die KI bekommt nur das Thema, das du eintippst, nie Text aus dem Buch. Die App prüft jede Antwort (Format, Stammbaum, Rechnung) und zeigt die Quelle „KI“. Inhalte trotzdem mit dem Buch abgleichen. Der Schlüssel bleibt auf diesem Gerät und ist nicht in Export oder Sicherung.")
        }
    }
}
