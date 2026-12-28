import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Erstellt Visualisierungen über ein Sprachmodell (OpenRouter, OpenAI-kompatibel).
/// Gesendet wird nur das Thema, das die Nutzerin selbst eintippt. Nie Buchtext.
/// Das Modell füllt `VisualSpec` als JSON aus; die App prüft und rechnet selbst nach.
public enum VisualGeneration {
    /// Längeres Thema wird abgelehnt, damit nicht versehentlich Buchpassagen eingefügt werden
    public static let maxTopicLength = 300

    public enum Kind: String, CaseIterable, Sendable {
        case automatic, pedigree, bayes, punnett, repeatRanges, comparison, flowchart, ideogram, imprinting, acmg
        public var label: String {
            switch self {
            case .automatic: "Passend wählen"
            case .pedigree: "Stammbaum"
            case .bayes: "Bayes-Risiko"
            case .punnett: "Kreuzungsschema"
            case .repeatRanges: "Repeat-Bereiche"
            case .comparison: "Vergleichstabelle"
            case .flowchart: "Ablaufdiagramm"
            case .ideogram: "Chromosomen-Ideogramm"
            case .imprinting: "Imprinting/UPD"
            case .acmg: "ACMG-Klassifikation"
            }
        }
    }

    public enum GenerationError: Error, LocalizedError, Equatable {
        case emptyTopic, topicTooLong, noKey, http(Int, String), noContent, invalidJSON(String), invalid([String]), budgetExceeded

        public var errorDescription: String? {
            switch self {
            case .emptyTopic: "Bitte ein Thema eingeben."
            case .topicTooLong: "Das Thema ist zu lang (höchstens \(VisualGeneration.maxTopicLength) Zeichen). Bitte nur ein Stichwort oder eine kurze Frage, keine Buchzitate."
            case .noKey: "Kein OpenRouter-Schlüssel hinterlegt (Heute › Zahnrad › KI)."
            case .http(404, let msg) where msg.localizedCaseInsensitiveContains("endpoint"):
                "Für dieses Modell gibt es bei OpenRouter gerade keinen passenden Anbieter. Bitte die Schreibweise prüfen (z. B. „mistralai/…“), die Datenschutz-Einstellungen im OpenRouter-Konto (openrouter.ai/settings/privacy) ansehen oder ein anderes Modell wählen. (\(msg))"
            case .http(let code, let msg): "OpenRouter meldet Fehler \(code): \(msg)"
            case .noContent: "Das Modell hat keine Antwort geliefert."
            case .invalidJSON(let msg): "Die Antwort war kein gültiges Format: \(msg)"
            case .invalid(let problems): "Die Visualisierung ist fehlerhaft: " + problems.joined(separator: " ")
            case .budgetExceeded: "Das Monatslimit für KI-Kosten ist erreicht (Heute › Zahnrad › KI)."
            }
        }
    }

    public static func checkTopic(_ topic: String) throws -> String {
        let t = topic.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty { throw GenerationError.emptyTopic }
        if t.count > maxTopicLength { throw GenerationError.topicTooLong }
        return t
    }

    // MARK: Prompt

    public static let systemPrompt = """
    Du erstellst Lernvisualisierungen für die deutsche Facharztprüfung Humangenetik. \
    Antworte ausschließlich mit einem JSON-Objekt nach dem vorgegebenen Schema, ohne weiteren Text. \
    Alle Texte auf Deutsch, fachlich korrekt, knapp. Keine echten Patientendaten, nur erfundene Beispielfamilien.

    Bausteine (content.kind) und wann sie passen:
    - "pedigree": Stammbaum für einen Erbgang oder Fall. Personen mit id (z. B. "I-1", "II-3"), sex ("male"/"female"/"unknown"), \
    affected, carrier (heterozygot, nur wenn bekannt), deceased, proband, father/mother (ids, immer beide oder keinen), label (kurz, optional). \
    Eingeheiratete Partner ohne Eltern angeben; Paare ohne Kinder in "partners". claimedMode: "AD","AR","XLD","XLR" oder "MT". \
    Der Stammbaum muss zum Erbgang passen (z. B. keine Vater-Sohn-Weitergabe bei X-chromosomal).
    - "bayes": Risikorechnung. hypotheses (meist 2) mit label und prior, observations mit label und likelihoods \
    (je Hypothese, gleiche Reihenfolge), optional followUp (label, factors je Hypothese), claimedPosterior (für die erste Hypothese). \
    Wahrscheinlichkeiten als Bruch-Text, z. B. "1/2", "2/3", "1/25".
    - "punnett": Kreuzungsschema. mode ("AD","AR","XLD","XLR"), mother und father je zwei Allele (bei X-chromosomal "XA"/"Xa" und "Y" beim Vater), mutantAllele.
    - "repeatRanges": Repeat-Erkrankung. gene, repeatUnit, disease, ranges lückenlos aufsteigend (min, max; letzter Bereich max weglassen), \
    category: "normal","intermediate","reducedPenetrance","premutation","fullPenetrance","fullMutation", note optional.
    - "comparison": Vergleichstabelle. columns (2–4 Spaltenköpfe), rows mit label und cells (eine je Spalte, kurz).
    - "flowchart": Ablauf/Diagnostikpfad. nodes (id, text kurz, style: "start","step","decision","result"), edges (from, to, label optional).
    - "ideogram": Chromosomen mit Banden (ISCN, GRCh38). chromosomes (z. B. ["15"]), regions (chromosome, from, to, label, \
    kind: "deletion","duplication","imprinted","gene","other"; Banden wie "q11.2"), optional translocation \
    (kind "reciprocal" oder "robertsonian", chromosomeA, breakpointA, chromosomeB, breakpointB; bei Robertson "q10"), sex "XX"/"XY". \
    Die App berechnet Derivate und Karyotypformel selbst.
    - "imprinting": region, genes (name, expressedFrom "maternal"/"paternal"), lossOfPaternal/lossOfMaternal (Krankheitsbild), \
    mechanisms: Liste aus {type: "normal"|"deletion"|"upd"|"imprintingDefect"|"pointMutation", parent: "maternal"|"paternal", gene}. \
    Bei "upd" ist parent der Elternteil, von dem beide Kopien stammen; bei "imprintingDefect" das Muster, das beide tragen. Die App leitet Expression und Methylierung ab.
    - "acmg": variant (kurz, erfunden), criteria (Codes wie "PVS1","PS3","PM2_Supporting","BP4"), claimedClass (1–5). Die App klassifiziert selbst.

    Außerdem: title (kurz), summary (1–2 Sätze), keyPoints (2–4 prüfungsrelevante Merkpunkte). \
    Wenn du unsicher bist, schreibe das in summary. Erfinde keine Zahlen; nenne nur gut belegte Grenzwerte.
    """

    public static func userPrompt(topic: String, kind: Kind) -> String {
        var s = "Thema: \(topic)"
        if kind != .automatic { s += "\nBaustein: \(kind.rawValue)" }
        return s
    }

    /// JSON-Schema für `response_format`. Bewusst locker (strict = false), die App prüft selbst.
    public static let jsonSchema: String = #"""
    {"type":"object","required":["title","summary","content"],"properties":{
      "title":{"type":"string"},"summary":{"type":"string"},
      "keyPoints":{"type":"array","items":{"type":"string"}},
      "content":{"type":"object","required":["kind"],"properties":{
        "kind":{"type":"string","enum":["pedigree","bayes","punnett","repeatRanges","comparison","flowchart","ideogram","imprinting","acmg"]},
        "ideogram":{"type":"object","properties":{
          "chromosomes":{"type":"array","items":{"type":"string"}},
          "regions":{"type":"array","items":{"type":"object","required":["chromosome","from","label"],"properties":{"chromosome":{"type":"string"},"from":{"type":"string"},"to":{"type":"string"},"label":{"type":"string"},"kind":{"type":"string","enum":["deletion","duplication","imprinted","gene","other"]}}}},
          "translocation":{"type":"object","required":["kind","chromosomeA","breakpointA","chromosomeB","breakpointB"],"properties":{"kind":{"type":"string","enum":["reciprocal","robertsonian"]},"chromosomeA":{"type":"string"},"breakpointA":{"type":"string"},"chromosomeB":{"type":"string"},"breakpointB":{"type":"string"}}},
          "sex":{"type":"string","enum":["XX","XY"]}}},
        "imprinting":{"type":"object","required":["region","genes","mechanisms"],"properties":{
          "region":{"type":"string"},
          "genes":{"type":"array","items":{"type":"object","required":["name","expressedFrom"],"properties":{"name":{"type":"string"},"expressedFrom":{"type":"string","enum":["maternal","paternal"]}}}},
          "lossOfPaternal":{"type":"string"},"lossOfMaternal":{"type":"string"},
          "mechanisms":{"type":"array","items":{"type":"object","required":["type"],"properties":{"type":{"type":"string","enum":["normal","deletion","upd","imprintingDefect","pointMutation"]},"parent":{"type":"string","enum":["maternal","paternal"]},"gene":{"type":"string"}}}}}},
        "acmg":{"type":"object","required":["variant","criteria"],"properties":{
          "variant":{"type":"string"},"criteria":{"type":"array","items":{"type":"string"}},"claimedClass":{"type":"integer"}}},
        "pedigree":{"type":"object","required":["people"],"properties":{
          "people":{"type":"array","items":{"type":"object","required":["id","sex"],"properties":{
            "id":{"type":"string"},"sex":{"type":"string","enum":["male","female","unknown"]},
            "affected":{"type":"boolean"},"carrier":{"type":"boolean"},"deceased":{"type":"boolean"},"proband":{"type":"boolean"},
            "father":{"type":"string"},"mother":{"type":"string"},"label":{"type":"string"}}}},
          "partners":{"type":"array","items":{"type":"array","items":{"type":"string"}}},
          "claimedMode":{"type":"string","enum":["AD","AR","XLD","XLR","MT"]}}},
        "bayes":{"type":"object","required":["question","hypotheses","observations"],"properties":{
          "question":{"type":"string"},
          "hypotheses":{"type":"array","items":{"type":"object","required":["label","prior"],"properties":{"label":{"type":"string"},"prior":{"type":"string"}}}},
          "observations":{"type":"array","items":{"type":"object","required":["label","likelihoods"],"properties":{"label":{"type":"string"},"likelihoods":{"type":"array","items":{"type":"string"}}}}},
          "followUp":{"type":"object","properties":{"label":{"type":"string"},"factors":{"type":"array","items":{"type":"string"}}}},
          "claimedPosterior":{"type":"string"}}},
        "punnett":{"type":"object","required":["mode","mother","father","mutantAllele"],"properties":{
          "mode":{"type":"string","enum":["AD","AR","XLD","XLR"]},
          "mother":{"type":"array","items":{"type":"string"}},"father":{"type":"array","items":{"type":"string"}},
          "mutantAllele":{"type":"string"}}},
        "repeatRanges":{"type":"object","required":["gene","repeatUnit","ranges"],"properties":{
          "gene":{"type":"string"},"repeatUnit":{"type":"string"},"disease":{"type":"string"},
          "ranges":{"type":"array","items":{"type":"object","required":["min","category"],"properties":{
            "min":{"type":"integer"},"max":{"type":"integer"},
            "category":{"type":"string","enum":["normal","intermediate","reducedPenetrance","premutation","fullPenetrance","fullMutation"]},
            "note":{"type":"string"}}}}}},
        "comparison":{"type":"object","required":["columns","rows"],"properties":{
          "columns":{"type":"array","items":{"type":"string"}},
          "rows":{"type":"array","items":{"type":"object","required":["label","cells"],"properties":{"label":{"type":"string"},"cells":{"type":"array","items":{"type":"string"}}}}}}},
        "flowchart":{"type":"object","required":["nodes","edges"],"properties":{
          "nodes":{"type":"array","items":{"type":"object","required":["id","text"],"properties":{"id":{"type":"string"},"text":{"type":"string"},"style":{"type":"string","enum":["start","step","decision","result"]}}}},
          "edges":{"type":"array","items":{"type":"object","required":["from","to"],"properties":{"from":{"type":"string"},"to":{"type":"string"},"label":{"type":"string"}}}}}}
      }}}}
    """#

    // MARK: Anfrage und Antwort (OpenRouter Chat Completions)

    public static let endpoint = URL(string: "https://openrouter.ai/api/v1/chat/completions")!

    public struct Message: Codable, Sendable, Equatable {
        public var role: String
        public var content: String
        public init(role: String, content: String) { self.role = role; self.content = content }
    }

    /// Nachrichten für einen ersten Versuch; bei einer Korrektur werden Antwort und Fehler angehängt
    public static func messages(topic: String, kind: Kind, previous: (answer: String, problems: [String])? = nil) -> [Message] {
        var m = [Message(role: "system", content: systemPrompt), Message(role: "user", content: userPrompt(topic: topic, kind: kind))]
        if let previous {
            m.append(Message(role: "assistant", content: previous.answer))
            m.append(Message(role: "user", content: "Die App hat Fehler gefunden: " + previous.problems.joined(separator: " ")
                             + " Bitte korrigiere und antworte wieder nur mit dem JSON."))
        }
        return m
    }

    /// Wie streng OpenRouter Anbieter auswählt. Nicht jedes Modell hat Anbieter, die strukturierte
    /// Ausgabe und „keine Datenspeicherung“ zugleich können; dann wird schrittweise gelockert.
    /// Die App prüft die Antwort in jedem Fall selbst.
    public enum Routing: Int, CaseIterable, Sendable {
        /// JSON-Schema erzwungen, nur Anbieter ohne Datenspeicherung
        case strict
        /// JSON ohne Schema, nur Anbieter ohne Datenspeicherung
        case relaxed
        /// Keine Vorgaben (Anbieter darf Anfragen speichern; gesendet wird nur das Thema)
        case open

        public var note: String? {
            switch self {
            case .strict: nil
            case .relaxed: "Modell ohne Schema-Unterstützung: Format nur per Anweisung."
            case .open: "Für dieses Modell gab es keinen Anbieter ohne Datenspeicherung; gesendet wurde nur das Thema."
            }
        }
    }

    public static func requestBody(model: String, messages: [Message], routing: Routing = .strict) throws -> Data {
        var body: [String: Any] = [
            "model": model,
            "messages": messages.map { ["role": $0.role, "content": $0.content] },
            "temperature": 0.2,
        ]
        switch routing {
        case .strict:
            let schema = try JSONSerialization.jsonObject(with: Data(jsonSchema.utf8))
            body["response_format"] = ["type": "json_schema",
                                       "json_schema": ["name": "visual_spec", "strict": false, "schema": schema]]
            body["provider"] = ["require_parameters": true, "data_collection": "deny"]
        case .relaxed:
            body["provider"] = ["data_collection": "deny"]
        case .open:
            break
        }
        return try JSONSerialization.data(withJSONObject: body, options: [.sortedKeys])
    }

    /// OpenRouter fand keinen Anbieter für die gewünschten Parameter → nächste Stufe versuchen
    public static func isNoEndpoint(_ error: Error) -> Bool {
        guard case .http(let code, let msg)? = error as? GenerationError else { return false }
        return code == 404 && msg.localizedCaseInsensitiveContains("endpoint")
    }

    public static func request(apiKey: String, body: Data) -> URLRequest {
        var r = URLRequest(url: endpoint)
        r.httpMethod = "POST"
        r.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
        r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        r.setValue("GenetikFA", forHTTPHeaderField: "X-Title")
        r.timeoutInterval = 120
        return r
    }

    public struct Reply: Sendable, Equatable {
        public var content: String
        /// Kosten in OpenRouter-Credits (US-Dollar)
        public var cost: Double?
        public var model: String?
    }

    struct RawResponse: Decodable {
        struct Choice: Decodable {
            struct Msg: Decodable { var content: String? }
            var message: Msg?
        }
        struct Usage: Decodable { var cost: Double? }
        struct Err: Decodable { var message: String? }
        var choices: [Choice]?
        var usage: Usage?
        var model: String?
        var error: Err?
    }

    public static func parseReply(status: Int, data: Data) throws -> Reply {
        let raw = try? JSONDecoder().decode(RawResponse.self, from: data)
        guard (200..<300).contains(status), raw?.error == nil else {
            let msg = raw?.error?.message ?? String(decoding: data.prefix(300), as: UTF8.self)
            throw GenerationError.http(status, msg)
        }
        guard let content = raw?.choices?.first?.message?.content, !content.isEmpty else { throw GenerationError.noContent }
        return Reply(content: content, cost: raw?.usage?.cost, model: raw?.model)
    }

    /// Liest die Antwort als `VisualSpec` (auch mit ```json-Zaun) und prüft sie.
    /// Gibt Spec und Prüfprobleme zurück; Problemliste leer = in Ordnung.
    public static func parseSpec(_ content: String, model: String, date: Date) throws -> (VisualSpec, [String]) {
        var text = content.trimmingCharacters(in: .whitespacesAndNewlines)
        if let start = text.firstIndex(of: "{"), let end = text.lastIndex(of: "}") {
            text = String(text[start...end])
        }
        var spec: VisualSpec
        do {
            spec = try VisualSpec.decode(Data(text.utf8))
        } catch {
            throw GenerationError.invalidJSON(String(describing: error).prefix(300).description)
        }
        spec.source = VisualSource(kind: .ai, detail: model, createdAt: date)
        spec.version = VisualSpec.currentVersion
        return (spec, spec.validate())
    }
}

/// Monatliche Kosten zählen, damit ein Limit greifen kann
public struct SpendingLedger: Codable, Equatable, Sendable {
    public var month: String
    public var total: Double
    public var requests: Int

    public init(month: String = "", total: Double = 0, requests: Int = 0) {
        self.month = month; self.total = total; self.requests = requests
    }

    public static func monthKey(_ date: Date, calendar: Calendar = .current) -> String {
        let c = calendar.dateComponents([.year, .month], from: date)
        return String(format: "%04d-%02d", c.year ?? 0, c.month ?? 0)
    }

    public func current(at date: Date) -> SpendingLedger {
        let key = Self.monthKey(date)
        return key == month ? self : SpendingLedger(month: key)
    }

    public func adding(_ cost: Double?, at date: Date) -> SpendingLedger {
        var l = current(at: date)
        l.total += max(cost ?? 0, 0)
        l.requests += 1
        return l
    }
}
