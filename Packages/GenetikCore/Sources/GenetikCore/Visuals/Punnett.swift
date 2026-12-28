import Foundation

/// Kreuzungsschema. Allele als kurze Zeichenketten, z. B. "A"/"a" oder bei X-chromosomal "XA"/"Xa"/"Y".
public struct PunnettSpec: Codable, Hashable, Sendable {
    public var mode: InheritanceMode
    /// Zwei Allele der Mutter
    public var mother: [String]
    /// Zwei Allele des Vaters (bei X-chromosomal: X-Allel und "Y")
    public var father: [String]
    /// Das krankheitsverursachende Allel, z. B. "a" oder "Xa"
    public var mutantAllele: String

    public init(mode: InheritanceMode, mother: [String], father: [String], mutantAllele: String) {
        self.mode = mode; self.mother = mother; self.father = father; self.mutantAllele = mutantAllele
    }

    public enum Phenotype: String, Hashable, Sendable {
        case affected, carrier, unaffected
        public var label: String {
            switch self {
            case .affected: "betroffen"
            case .carrier: "Anlageträger"
            case .unaffected: "gesund"
            }
        }
    }

    public struct Cell: Hashable, Sendable {
        public var fromMother: String
        public var fromFather: String
        public var sex: Pedigree.Sex
        public var phenotype: Phenotype
        public var genotype: String { fromMother + fromFather }
    }

    public var isXLinked: Bool { mode == .xLinkedDominant || mode == .xLinkedRecessive }

    public func validate() -> [String] {
        var p: [String] = []
        if mode == .mitochondrial { p.append("Für mitochondriale Vererbung gibt es kein Kreuzungsschema.") }
        if mother.count != 2 { p.append("Die Mutter braucht zwei Allele.") }
        if father.count != 2 { p.append("Der Vater braucht zwei Allele.") }
        if isXLinked {
            if mother.contains("Y") { p.append("Die Mutter kann kein Y haben.") }
            if father.count == 2, father.filter({ $0 == "Y" }).count != 1 { p.append("Der Vater braucht genau ein Y.") }
        }
        if !(mother + father).contains(mutantAllele) {
            p.append("Das Allel „\(mutantAllele)“ kommt bei keinem Elternteil vor.")
        }
        return p
    }

    /// Zeilen = Allele der Mutter, Spalten = Allele des Vaters
    public func grid() -> [[Cell]] {
        guard mother.count == 2, father.count == 2 else { return [] }
        return mother.map { m in
            father.map { f in
                let sex: Pedigree.Sex = isXLinked ? (f == "Y" ? .male : .female) : .unknown
                let mutantCount = [m, f].filter { $0 == mutantAllele }.count
                let phenotype: Phenotype
                switch mode {
                case .autosomalDominant, .xLinkedDominant, .mitochondrial:
                    phenotype = mutantCount > 0 ? .affected : .unaffected
                case .autosomalRecessive:
                    phenotype = mutantCount == 2 ? .affected : (mutantCount == 1 ? .carrier : .unaffected)
                case .xLinkedRecessive:
                    if sex == .male { phenotype = mutantCount > 0 ? .affected : .unaffected }
                    else { phenotype = mutantCount == 2 ? .affected : (mutantCount == 1 ? .carrier : .unaffected) }
                }
                return Cell(fromMother: m, fromFather: f, sex: sex, phenotype: phenotype)
            }
        }
    }

    /// Anteile je Ausprägung, bei X-chromosomal getrennt nach Geschlecht (Anteil innerhalb des Geschlechts)
    public struct Summary: Hashable, Sendable {
        public var group: String
        public var shares: [(Phenotype, Fraction)]
        public static func == (a: Summary, b: Summary) -> Bool {
            a.group == b.group && a.shares.map(\.0) == b.shares.map(\.0) && a.shares.map(\.1) == b.shares.map(\.1)
        }
        public func hash(into h: inout Hasher) { h.combine(group) }
    }

    public func summary() -> [Summary] {
        let cells = grid().flatMap { $0 }
        guard !cells.isEmpty else { return [] }
        func shares(_ cs: [Cell]) -> [(Phenotype, Fraction)] {
            [Phenotype.affected, .carrier, .unaffected].compactMap { ph in
                let n = cs.filter { $0.phenotype == ph }.count
                return n == 0 ? nil : (ph, Fraction(Int64(n), Int64(cs.count)))
            }
        }
        if isXLinked {
            return [("Söhne", Pedigree.Sex.male), ("Töchter", .female)].compactMap { name, sex in
                let cs = cells.filter { $0.sex == sex }
                return cs.isEmpty ? nil : Summary(group: name, shares: shares(cs))
            }
        }
        return [Summary(group: "Kinder", shares: shares(cells))]
    }
}
