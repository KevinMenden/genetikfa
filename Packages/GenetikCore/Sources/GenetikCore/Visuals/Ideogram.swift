import Foundation

// MARK: Banden

public struct ChromosomeBand: Hashable, Sendable {
    public var chromosome: String
    public var arm: String       // "p" oder "q"
    public var band: String      // "11.2"
    public var start: Int
    public var end: Int
    /// gneg, gpos25…gpos100, acen, gvar, stalk
    public var stain: String
    public var name: String { arm + band }
}

public enum Cytobands {
    /// Reihenfolge wie im Karyogramm
    public static let chromosomeNames: [String] = (1...22).map(String.init) + ["X", "Y"]
    public static let acrocentric: Set<String> = ["13", "14", "15", "21", "22"]

    public static let bands: [String: [ChromosomeBand]] = {
        var result: [String: [ChromosomeBand]] = [:]
        for line in ChromosomeBandData.raw.split(separator: "\n") {
            let p = line.split(separator: " ").map(String.init)
            guard p.count == 6, let s = Int(p[3]), let e = Int(p[4]) else { continue }
            result[p[0], default: []].append(ChromosomeBand(chromosome: p[0], arm: p[1], band: p[2], start: s, end: e, stain: p[5]))
        }
        return result.mapValues { $0.sorted { $0.start < $1.start } }
    }()

    public static func length(_ chromosome: String) -> Int { bands[chromosome]?.last?.end ?? 0 }

    /// Position des Zentromers (Grenze p/q)
    public static func centromere(_ chromosome: String) -> Int {
        bands[chromosome]?.first { $0.arm == "q" }?.start ?? 0
    }

    /// Normalisiert "15q11.2", "q11.2", "Q11" → ("q", "11.2")
    static func parse(_ raw: String, chromosome: String) -> (arm: String, band: String)? {
        var s = raw.trimmingCharacters(in: .whitespaces).lowercased()
        if s.hasPrefix(chromosome.lowercased()) { s.removeFirst(chromosome.count) }
        guard let arm = s.first, arm == "p" || arm == "q" else { return nil }
        return (String(arm), String(s.dropFirst()))
    }

    /// Bereich einer Bande in Basenpaaren. "q11" umfasst q11.1 und q11.2; "q10"/"p10" = Zentromer.
    /// "pter"/"qter" = Chromosomenende.
    public static func range(_ raw: String, on chromosome: String) -> ClosedRange<Int>? {
        guard let list = bands[chromosome], !list.isEmpty else { return nil }
        let lower = raw.trimmingCharacters(in: .whitespaces).lowercased()
        if lower == "pter" { return 0...0 }
        if lower == "qter" { return length(chromosome)...length(chromosome) }
        guard let (arm, band) = parse(raw, chromosome: chromosome), !band.isEmpty else { return nil }
        if band == "10" { let c = centromere(chromosome); return c...c }
        let matching = list.filter { b in
            b.arm == arm && (b.band == band || b.band.hasPrefix(band + ".")
                             || (band.count == 1 && b.band.hasPrefix(band)))
        }
        guard let first = matching.first, let last = matching.last else {
            // Feinere Bande als in den Daten (z. B. q11.21 bei 400 Banden): auf die gröbere zurückfallen
            var shorter = band
            shorter.removeLast()
            if shorter.hasSuffix(".") { shorter.removeLast() }
            return shorter.isEmpty || shorter == band ? nil : range(arm + shorter, on: chromosome)
        }
        return first.start...last.end
    }

    public static func isValid(_ chromosome: String) -> Bool { bands[chromosome] != nil }
}

// MARK: Darstellung

/// Chromosomen-Ideogramm mit markierten Regionen und optional einer Translokation.
public struct IdeogramSpec: Codable, Hashable, Sendable {
    public enum RegionKind: String, Codable, Sendable { case deletion, duplication, imprinted, gene, other }

    public struct Region: Codable, Hashable, Sendable {
        public var chromosome: String
        /// Bande, z. B. "q11.2"
        public var from: String
        /// Bande, bis einschließlich (leer = wie `from`)
        public var to: String?
        public var label: String
        public var kind: RegionKind
        public init(chromosome: String, from: String, to: String? = nil, label: String, kind: RegionKind = .other) {
            self.chromosome = chromosome; self.from = from; self.to = to; self.label = label; self.kind = kind
        }
        enum CodingKeys: String, CodingKey { case chromosome, from, to, label, kind }
        public init(from decoder: Decoder) throws {
            let c = try decoder.container(keyedBy: CodingKeys.self)
            chromosome = try c.decode(String.self, forKey: .chromosome)
            from = try c.decode(String.self, forKey: .from)
            to = try c.decodeIfPresent(String.self, forKey: .to)
            label = try c.decodeIfPresent(String.self, forKey: .label) ?? ""
            kind = (try? c.decode(RegionKind.self, forKey: .kind)) ?? .other
        }

        /// Basenpaare von–bis (nil = Bande unbekannt)
        public var span: ClosedRange<Int>? {
            guard let a = Cytobands.range(from, on: chromosome), let b = Cytobands.range(to ?? from, on: chromosome) else { return nil }
            return min(a.lowerBound, b.lowerBound)...max(a.upperBound, b.upperBound)
        }
    }

    public struct Translocation: Codable, Hashable, Sendable {
        public enum Kind: String, Codable, Sendable { case reciprocal, robertsonian }
        public var kind: Kind
        public var chromosomeA: String
        public var breakpointA: String
        public var chromosomeB: String
        public var breakpointB: String
        public init(kind: Kind, chromosomeA: String, breakpointA: String, chromosomeB: String, breakpointB: String) {
            self.kind = kind; self.chromosomeA = chromosomeA; self.breakpointA = breakpointA
            self.chromosomeB = chromosomeB; self.breakpointB = breakpointB
        }
    }

    /// Welche Chromosomen gezeichnet werden (bei Translokation werden die beteiligten ergänzt)
    public var chromosomes: [String]
    public var regions: [Region]
    public var translocation: Translocation?
    /// "XX" oder "XY" für die Karyotypformel
    public var sex: String?

    public init(chromosomes: [String], regions: [Region] = [], translocation: Translocation? = nil, sex: String? = nil) {
        self.chromosomes = chromosomes; self.regions = regions; self.translocation = translocation; self.sex = sex
    }

    enum CodingKeys: String, CodingKey { case chromosomes, regions, translocation, sex }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        chromosomes = try c.decodeIfPresent([String].self, forKey: .chromosomes) ?? []
        regions = try c.decodeIfPresent([Region].self, forKey: .regions) ?? []
        translocation = try c.decodeIfPresent(Translocation.self, forKey: .translocation)
        sex = try c.decodeIfPresent(String.self, forKey: .sex)
    }

    /// Normale Chromosomen in Anzeige-Reihenfolge, ohne Doppelte
    public var shownChromosomes: [String] {
        var list = chromosomes.map(Self.normalize)
        list += regions.map { Self.normalize($0.chromosome) }
        if let t = translocation { list += [Self.normalize(t.chromosomeA), Self.normalize(t.chromosomeB)] }
        var seen = Set<String>()
        return list.filter { seen.insert($0).inserted }
    }

    static func normalize(_ s: String) -> String {
        var t = s.trimmingCharacters(in: .whitespaces)
        if t.lowercased().hasPrefix("chr") { t.removeFirst(3) }
        return t.uppercased() == "X" || t.uppercased() == "Y" ? t.uppercased() : t
    }

    public func validate() -> [String] {
        var p: [String] = []
        if shownChromosomes.isEmpty { p.append("Kein Chromosom angegeben.") }
        for c in shownChromosomes where !Cytobands.isValid(c) { p.append("Chromosom „\(c)“ gibt es nicht.") }
        for r in regions where Cytobands.isValid(Self.normalize(r.chromosome)) {
            var copy = r
            copy.chromosome = Self.normalize(r.chromosome)
            if copy.span == nil { p.append("Bande \(r.from)\(r.to.map { "–\($0)" } ?? "") auf Chromosom \(copy.chromosome) unbekannt.") }
        }
        if let t = translocation {
            let a = Self.normalize(t.chromosomeA), b = Self.normalize(t.chromosomeB)
            if a == b { p.append("Eine Translokation braucht zwei verschiedene Chromosomen.") }
            if t.kind == .robertsonian {
                for c in [a, b] where !Cytobands.acrocentric.contains(c) {
                    p.append("Robertson-Translokationen betreffen nur akrozentrische Chromosomen (13, 14, 15, 21, 22), nicht \(c).")
                }
            } else {
                if Cytobands.isValid(a), Cytobands.range(t.breakpointA, on: a) == nil { p.append("Bruchpunkt \(t.breakpointA) auf \(a) unbekannt.") }
                if Cytobands.isValid(b), Cytobands.range(t.breakpointB, on: b) == nil { p.append("Bruchpunkt \(t.breakpointB) auf \(b) unbekannt.") }
            }
        }
        return p
    }

    // MARK: Derivative

    /// Stück eines Chromosoms in einem Derivat, von oben (pter-Seite) nach unten
    public struct Piece: Hashable, Sendable {
        public var chromosome: String
        public var start: Int
        public var end: Int
        /// true: von `end` nach `start` gezeichnet (umgedreht angesetzt)
        public var reversed: Bool
        public var length: Int { end - start }
        public init(chromosome: String, start: Int, end: Int, reversed: Bool) {
            self.chromosome = chromosome; self.start = start; self.end = end; self.reversed = reversed
        }
    }

    public struct Derivative: Hashable, Sendable {
        public var name: String
        public var pieces: [Piece]
        /// Position des Zentromers vom oberen Ende (bp)
        public var centromereOffset: Int
        public var length: Int { pieces.reduce(0) { $0 + $1.length } }
    }

    /// Distales Stück ab dem Bruchpunkt (bei q: Bande bis qter, bei p: pter bis Bande)
    static func distal(_ chromosome: String, _ breakpoint: String) -> (piece: Piece, arm: String)? {
        guard let (arm, _) = Cytobands.parse(breakpoint, chromosome: chromosome),
              let r = Cytobands.range(breakpoint, on: chromosome) else { return nil }
        let len = Cytobands.length(chromosome)
        return arm == "q" ? (Piece(chromosome: chromosome, start: r.lowerBound, end: len, reversed: false), "q")
                          : (Piece(chromosome: chromosome, start: 0, end: r.upperBound, reversed: false), "p")
    }

    public func derivatives() -> [Derivative] {
        guard let t = translocation, validate().isEmpty else { return [] }
        let a = Self.normalize(t.chromosomeA), b = Self.normalize(t.chromosomeB)
        if t.kind == .robertsonian {
            let ca = Cytobands.centromere(a), cb = Cytobands.centromere(b)
            // q-Arm von A, Zentromer, q-Arm von B (B umgedreht oben)
            let top = Piece(chromosome: b, start: cb, end: Cytobands.length(b), reversed: true)
            let bottom = Piece(chromosome: a, start: ca, end: Cytobands.length(a), reversed: false)
            return [Derivative(name: "der(\(a);\(b))(q10;q10)", pieces: [top, bottom], centromereOffset: top.length)]
        }
        guard let da = Self.distal(a, t.breakpointA), let db = Self.distal(b, t.breakpointB) else { return [] }
        func derivative(of x: String, losing lost: (piece: Piece, arm: String), gaining gained: (piece: Piece, arm: String)) -> Derivative {
            let len = Cytobands.length(x)
            let kept = lost.arm == "q" ? Piece(chromosome: x, start: 0, end: lost.piece.start, reversed: false)
                                       : Piece(chromosome: x, start: lost.piece.end, end: len, reversed: false)
            // Das fremde Stück wird mit seinem Bruchende an den Bruch angesetzt
            var g = gained.piece
            if lost.arm == "q" {
                g.reversed = gained.arm == "p"   // p-Stück endet am Bruch: umdrehen
                return Derivative(name: "der(\(x))", pieces: [kept, g], centromereOffset: Cytobands.centromere(x))
            } else {
                g.reversed = gained.arm == "q"
                return Derivative(name: "der(\(x))", pieces: [g, kept],
                                  centromereOffset: g.length + Cytobands.centromere(x) - kept.start)
            }
        }
        return [derivative(of: a, losing: da, gaining: db), derivative(of: b, losing: db, gaining: da)]
    }

    /// Karyotypformel des balancierten Trägers, z. B. "46,XX,t(11;22)(q23;q11.2)"
    public var karyotype: String? {
        guard let t = translocation else { return nil }
        let a = Self.normalize(t.chromosomeA), b = Self.normalize(t.chromosomeB)
        let sex = (self.sex ?? "XX").uppercased()
        func band(_ s: String, _ c: String) -> String {
            guard let (arm, band) = Cytobands.parse(s, chromosome: c) else { return s }
            return arm + band
        }
        switch t.kind {
        case .robertsonian: return "45,\(sex),der(\(a);\(b))(q10;q10)"
        case .reciprocal: return "46,\(sex),t(\(a);\(b))(\(band(t.breakpointA, a));\(band(t.breakpointB, b)))"
        }
    }
}
