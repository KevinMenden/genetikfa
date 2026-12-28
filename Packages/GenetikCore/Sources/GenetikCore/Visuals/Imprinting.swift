import Foundation

/// Imprinting und uniparentale Disomie: welche Allele exprimiert werden, je nach Mechanismus.
public struct ImprintingScheme: Codable, Hashable, Sendable {
    public enum Parent: String, Codable, CaseIterable, Sendable {
        case maternal, paternal
        public var label: String { self == .maternal ? "mütterlich" : "väterlich" }
        public var short: String { self == .maternal ? "mat" : "pat" }
        public var other: Parent { self == .maternal ? .paternal : .maternal }
    }

    public struct Gene: Codable, Hashable, Sendable {
        public var name: String
        /// Allel, das normalerweise aktiv ist
        public var expressedFrom: Parent
        public init(name: String, expressedFrom: Parent) { self.name = name; self.expressedFrom = expressedFrom }
    }

    public enum Mechanism: Codable, Hashable, Sendable {
        case normal
        case deletion(Parent)
        case upd(Parent)
        case imprintingDefect(Parent)
        case pointMutation(gene: String)

        public var label: String {
            switch self {
            case .normal: "Normal"
            case .deletion(let p): "Deletion auf dem \(p == .maternal ? "mütterlichen" : "väterlichen") Chromosom"
            case .upd(let p): "\(p == .maternal ? "Mütterliche" : "Väterliche") UPD"
            case .imprintingDefect(let p): "Imprintingdefekt: beide mit \(p == .maternal ? "mütterlichem" : "väterlichem") Muster"
            case .pointMutation(let g): "Mutation in \(g)"
            }
        }

        enum CodingKeys: String, CodingKey { case type, parent, gene }
        public init(from decoder: Decoder) throws {
            let c = try decoder.container(keyedBy: CodingKeys.self)
            let type = try c.decode(String.self, forKey: .type)
            let parent = (try? c.decode(Parent.self, forKey: .parent)) ?? .paternal
            switch type {
            case "deletion": self = .deletion(parent)
            case "upd": self = .upd(parent)
            case "imprintingDefect": self = .imprintingDefect(parent)
            case "pointMutation": self = .pointMutation(gene: try c.decodeIfPresent(String.self, forKey: .gene) ?? "")
            default: self = .normal
            }
        }
        public func encode(to encoder: Encoder) throws {
            var c = encoder.container(keyedBy: CodingKeys.self)
            switch self {
            case .normal: try c.encode("normal", forKey: .type)
            case .deletion(let p): try c.encode("deletion", forKey: .type); try c.encode(p, forKey: .parent)
            case .upd(let p): try c.encode("upd", forKey: .type); try c.encode(p, forKey: .parent)
            case .imprintingDefect(let p): try c.encode("imprintingDefect", forKey: .type); try c.encode(p, forKey: .parent)
            case .pointMutation(let g): try c.encode("pointMutation", forKey: .type); try c.encode(g, forKey: .gene)
            }
        }
    }

    public var region: String
    public var genes: [Gene]
    /// Krankheitsbild, wenn die väterlich bzw. mütterlich exprimierten Gene ausfallen
    public var lossOfPaternal: String?
    public var lossOfMaternal: String?
    public var mechanisms: [Mechanism]

    public init(region: String, genes: [Gene], lossOfPaternal: String? = nil, lossOfMaternal: String? = nil, mechanisms: [Mechanism]) {
        self.region = region; self.genes = genes; self.lossOfPaternal = lossOfPaternal
        self.lossOfMaternal = lossOfMaternal; self.mechanisms = mechanisms
    }

    enum CodingKeys: String, CodingKey { case region, genes, lossOfPaternal, lossOfMaternal, mechanisms }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        region = try c.decodeIfPresent(String.self, forKey: .region) ?? ""
        genes = try c.decode([Gene].self, forKey: .genes)
        lossOfPaternal = try c.decodeIfPresent(String.self, forKey: .lossOfPaternal)
        lossOfMaternal = try c.decodeIfPresent(String.self, forKey: .lossOfMaternal)
        mechanisms = try c.decodeIfPresent([Mechanism].self, forKey: .mechanisms) ?? [.normal]
    }

    /// Ein Homolog in einer Zelle
    public struct Homolog: Hashable, Sendable {
        /// Von welchem Elternteil stammt es
        public var origin: Parent
        /// Welches Prägungsmuster trägt es (Methylierung)
        public var imprint: Parent
        public var deleted: Bool
        /// Gene mit Mutation auf diesem Homolog
        public var mutated: Set<String>
    }

    public struct Outcome: Hashable, Sendable {
        public var mechanism: Mechanism
        public var homologs: [Homolog]
        /// Gen → Anzahl aktiver, intakter Kopien
        public var activeCopies: [String: Int]
        /// Welche Prägungsmuster der Methylierungstest findet
        public var methylationPatterns: Set<Parent>
        public var missingExpression: Set<Parent>
        public var phenotype: String
        public var methylationResult: String
        public var recurrenceRisk: String
    }

    public func outcome(_ m: Mechanism) -> Outcome {
        var homologs = [Homolog(origin: .maternal, imprint: .maternal, deleted: false, mutated: []),
                        Homolog(origin: .paternal, imprint: .paternal, deleted: false, mutated: [])]
        switch m {
        case .normal: break
        case .deletion(let p): homologs[p == .maternal ? 0 : 1].deleted = true
        case .upd(let p): homologs = [Homolog(origin: p, imprint: p, deleted: false, mutated: []),
                                      Homolog(origin: p, imprint: p, deleted: false, mutated: [])]
        case .imprintingDefect(let p):
            homologs[0].imprint = p
            homologs[1].imprint = p
        case .pointMutation(let gene):
            if let g = genes.first(where: { $0.name == gene }) {
                homologs[g.expressedFrom == .maternal ? 0 : 1].mutated.insert(gene)
            }
        }
        var active: [String: Int] = [:]
        for g in genes {
            active[g.name] = homologs.filter { !$0.deleted && $0.imprint == g.expressedFrom && !$0.mutated.contains(g.name) }.count
        }
        let patterns = Set(homologs.filter { !$0.deleted }.map(\.imprint))
        var missing = Set<Parent>()
        for p in Parent.allCases {
            let genesOfP = genes.filter { $0.expressedFrom == p }
            if !genesOfP.isEmpty && genesOfP.contains(where: { active[$0.name] == 0 }) { missing.insert(p) }
        }
        var phenotype = "unauffällig"
        if missing.contains(.paternal), let s = lossOfPaternal { phenotype = s }
        if missing.contains(.maternal), let s = lossOfMaternal { phenotype = missing.contains(.paternal) ? phenotype + " und " + s : s }
        if !missing.isEmpty && phenotype == "unauffällig" {
            phenotype = "Ausfall der " + missing.map(\.label).sorted().joined(separator: " und ") + " exprimierten Gene"
        }
        let methylation: String
        if patterns.count == 2 { methylation = "beide Muster (normal)" }
        else if let only = patterns.first { methylation = "nur \(only.label)es Muster – auffällig" }
        else { methylation = "kein Signal" }
        let risk: String = switch m {
        case .normal: "–"
        case .deletion: "gering (meist neu entstanden); höher bei elterlicher Translokation"
        case .upd: "gering (< 1 %); bei Robertson-Translokation eines Elternteils erhöht"
        case .imprintingDefect: "bis 50 % bei Deletion des Imprintingzentrums, sonst gering"
        case .pointMutation: "bis 50 %, wenn die Mutter Anlageträgerin ist"
        }
        return Outcome(mechanism: m, homologs: homologs, activeCopies: active, methylationPatterns: patterns,
                       missingExpression: missing, phenotype: phenotype,
                       methylationResult: methylation, recurrenceRisk: risk)
    }

    public func validate() -> [String] {
        var p: [String] = []
        if genes.isEmpty { p.append("Keine Gene angegeben.") }
        if mechanisms.isEmpty { p.append("Keine Mechanismen angegeben.") }
        for m in mechanisms {
            if case .pointMutation(let g) = m, !genes.contains(where: { $0.name == g }) {
                p.append("Mutation in „\(g)“: Gen fehlt in der Liste.")
            }
        }
        return p
    }
}
