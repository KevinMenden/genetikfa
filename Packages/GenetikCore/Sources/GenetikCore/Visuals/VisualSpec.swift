import Foundation

/// Beschreibung einer Visualisierung. Eine KI (oder ein Beispiel, oder die Nutzerin) füllt dieses
/// Format aus, die App zeichnet es nativ. Neue Bausteine nur hinzufügen, nie umbenennen.
public struct VisualSpec: Codable, Hashable, Sendable {
    public static let currentVersion = 1

    public var version: Int
    public var title: String
    /// Kurze Erklärung in 1–3 Sätzen
    public var summary: String
    public var content: VisualContent
    /// Merkpunkte für die mündliche Prüfung
    public var keyPoints: [String]
    /// Herkunft (Beispiel, KI, selbst erstellt). Optional, damit alte Daten lesbar bleiben.
    public var source: VisualSource?

    public init(title: String, summary: String, content: VisualContent, keyPoints: [String] = [], source: VisualSource? = nil) {
        self.version = Self.currentVersion
        self.title = title
        self.summary = summary
        self.content = content
        self.keyPoints = keyPoints
        self.source = source
    }

    enum CodingKeys: String, CodingKey { case version, title, summary, content, keyPoints, source }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        version = try c.decodeIfPresent(Int.self, forKey: .version) ?? 1
        title = try c.decode(String.self, forKey: .title)
        summary = try c.decodeIfPresent(String.self, forKey: .summary) ?? ""
        content = try c.decode(VisualContent.self, forKey: .content)
        keyPoints = try c.decodeIfPresent([String].self, forKey: .keyPoints) ?? []
        source = try? c.decodeIfPresent(VisualSource.self, forKey: .source)
    }

    public static func decode(_ data: Data) throws -> VisualSpec {
        try JSONDecoder().decode(VisualSpec.self, from: data)
    }

    public func jsonData() throws -> Data {
        let e = JSONEncoder()
        e.outputFormatting = [.sortedKeys]
        return try e.encode(self)
    }

    /// Prüft die Beschreibung; leere Liste = in Ordnung.
    public func validate() -> [String] {
        var problems: [String] = []
        if title.trimmingCharacters(in: .whitespaces).isEmpty { problems.append("Titel fehlt.") }
        problems += content.validate()
        return problems
    }
}

/// Baustein. JSON: {"kind": "pedigree", "pedigree": {...}}
public enum VisualContent: Hashable, Sendable {
    case pedigree(Pedigree)
    case bayes(BayesProblem)
    case punnett(PunnettSpec)
    case flowchart(Flowchart)
    case comparison(ComparisonTable)
    case repeatRanges(RepeatRanges)
    case ideogram(IdeogramSpec)
    case imprinting(ImprintingScheme)
    case acmg(ACMGSpec)
    /// Unbekannter Baustein aus einer neueren App-Version: bleibt erhalten, wird als "nicht unterstützt" angezeigt.
    case unsupported(kind: String)

    public var kind: String {
        switch self {
        case .pedigree: "pedigree"
        case .bayes: "bayes"
        case .punnett: "punnett"
        case .flowchart: "flowchart"
        case .comparison: "comparison"
        case .repeatRanges: "repeatRanges"
        case .ideogram: "ideogram"
        case .imprinting: "imprinting"
        case .acmg: "acmg"
        case .unsupported(let k): k
        }
    }

    public var kindLabel: String {
        switch self {
        case .pedigree: "Stammbaum"
        case .bayes: "Bayes-Risiko"
        case .punnett: "Erbgang"
        case .flowchart: "Ablauf"
        case .comparison: "Vergleich"
        case .repeatRanges: "Repeat-Bereiche"
        case .ideogram: "Chromosomen"
        case .imprinting: "Imprinting/UPD"
        case .acmg: "ACMG-Klassifikation"
        case .unsupported: "Unbekannt"
        }
    }

    public func validate() -> [String] {
        switch self {
        case .pedigree(let p): p.validate()
        case .bayes(let b): b.validate()
        case .punnett(let p): p.validate()
        case .flowchart(let f): f.validate()
        case .comparison(let c): c.validate()
        case .repeatRanges(let r): r.validate()
        case .ideogram(let i): i.validate()
        case .imprinting(let i): i.validate()
        case .acmg(let a): a.validate()
        case .unsupported(let k): ["Baustein „\(k)“ wird von dieser App-Version nicht unterstützt."]
        }
    }
}

extension VisualContent: Codable {
    enum CodingKeys: String, CodingKey {
        case kind, pedigree, bayes, punnett, flowchart, comparison, repeatRanges, ideogram, imprinting, acmg
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let kind = try c.decode(String.self, forKey: .kind)
        switch kind {
        case "pedigree": self = .pedigree(try c.decode(Pedigree.self, forKey: .pedigree))
        case "bayes": self = .bayes(try c.decode(BayesProblem.self, forKey: .bayes))
        case "punnett": self = .punnett(try c.decode(PunnettSpec.self, forKey: .punnett))
        case "flowchart": self = .flowchart(try c.decode(Flowchart.self, forKey: .flowchart))
        case "comparison": self = .comparison(try c.decode(ComparisonTable.self, forKey: .comparison))
        case "repeatRanges": self = .repeatRanges(try c.decode(RepeatRanges.self, forKey: .repeatRanges))
        case "ideogram": self = .ideogram(try c.decode(IdeogramSpec.self, forKey: .ideogram))
        case "imprinting": self = .imprinting(try c.decode(ImprintingScheme.self, forKey: .imprinting))
        case "acmg": self = .acmg(try c.decode(ACMGSpec.self, forKey: .acmg))
        default: self = .unsupported(kind: kind)
        }
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(kind, forKey: .kind)
        switch self {
        case .pedigree(let v): try c.encode(v, forKey: .pedigree)
        case .bayes(let v): try c.encode(v, forKey: .bayes)
        case .punnett(let v): try c.encode(v, forKey: .punnett)
        case .flowchart(let v): try c.encode(v, forKey: .flowchart)
        case .comparison(let v): try c.encode(v, forKey: .comparison)
        case .repeatRanges(let v): try c.encode(v, forKey: .repeatRanges)
        case .ideogram(let v): try c.encode(v, forKey: .ideogram)
        case .imprinting(let v): try c.encode(v, forKey: .imprinting)
        case .acmg(let v): try c.encode(v, forKey: .acmg)
        case .unsupported: break
        }
    }
}

public struct VisualSource: Codable, Hashable, Sendable {
    public enum Kind: String, Codable, Sendable { case example, ai, user }
    public var kind: Kind
    /// z. B. Modellname bei KI
    public var detail: String?
    public var createdAt: Date?

    public init(kind: Kind, detail: String? = nil, createdAt: Date? = nil) {
        self.kind = kind
        self.detail = detail
        self.createdAt = createdAt
    }

    public var label: String {
        switch kind {
        case .example: "Beispiel aus der App"
        case .ai: "KI" + (detail.map { " (\($0))" } ?? "") + " – bitte prüfen"
        case .user: "Selbst erstellt"
        }
    }
}
