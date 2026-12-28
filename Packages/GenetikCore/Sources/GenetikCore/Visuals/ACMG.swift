import Foundation

/// ACMG/AMP-Variantenklassifikation (Richards et al. 2015) mit Punkte-Variante (Tavtigian et al. 2020).
public enum ACMG {
    public enum Direction: String, Sendable { case pathogenic, benign }

    public enum Strength: String, CaseIterable, Sendable, Comparable {
        case standAlone = "Stand-alone", veryStrong = "Very strong", strong = "Strong", moderate = "Moderate", supporting = "Supporting"
        var rank: Int { [.supporting: 0, .moderate: 1, .strong: 2, .veryStrong: 3, .standAlone: 4][self]! }
        public static func < (a: Strength, b: Strength) -> Bool { a.rank < b.rank }
        public var label: String {
            switch self {
            case .standAlone: "eigenständig"
            case .veryStrong: "sehr stark"
            case .strong: "stark"
            case .moderate: "mittel"
            case .supporting: "unterstützend"
            }
        }
        /// Punkte nach Tavtigian (positiv = pathogen)
        var points: Int {
            switch self {
            case .standAlone: 8
            case .veryStrong: 8
            case .strong: 4
            case .moderate: 2
            case .supporting: 1
            }
        }
        static func fromSuffix(_ s: String) -> Strength? {
            switch s.lowercased().replacingOccurrences(of: " ", with: "") {
            case "verystrong", "vs": .veryStrong
            case "strong", "s": .strong
            case "moderate", "m": .moderate
            case "supporting", "p", "sup": .supporting
            default: nil
            }
        }
    }

    public enum Category: String, Sendable {
        case pathogenic = "Pathogen", likelyPathogenic = "Wahrscheinlich pathogen", vus = "Unklare Signifikanz (VUS)",
             likelyBenign = "Wahrscheinlich benigne", benign = "Benigne"
        public var classNumber: Int {
            switch self {
            case .pathogenic: 5
            case .likelyPathogenic: 4
            case .vus: 3
            case .likelyBenign: 2
            case .benign: 1
            }
        }
    }

    public struct Criterion: Sendable, Hashable, Identifiable {
        public var code: String
        public var direction: Direction
        public var defaultStrength: Strength
        public var summary: String
        public var id: String { code }
    }

    /// Kurzbeschreibungen (eigene Formulierung, vereinfacht)
    public static let criteria: [Criterion] = [
        .init(code: "PVS1", direction: .pathogenic, defaultStrength: .veryStrong, summary: "Nullvariante (Nonsense, Frameshift, kanonische Spleißstelle, Startcodon, Deletion) in einem Gen, bei dem Funktionsverlust die Erkrankung verursacht"),
        .init(code: "PS1", direction: .pathogenic, defaultStrength: .strong, summary: "Gleicher Aminosäureaustausch wie eine bekannte pathogene Variante (andere Nukleotidänderung)"),
        .init(code: "PS2", direction: .pathogenic, defaultStrength: .strong, summary: "De novo, Elternschaft bestätigt, passender Phänotyp"),
        .init(code: "PS3", direction: .pathogenic, defaultStrength: .strong, summary: "Gut etablierte funktionelle Studien zeigen schädlichen Effekt"),
        .init(code: "PS4", direction: .pathogenic, defaultStrength: .strong, summary: "Bei Betroffenen deutlich häufiger als bei Kontrollen"),
        .init(code: "PM1", direction: .pathogenic, defaultStrength: .moderate, summary: "In einem Mutations-Hotspot oder einer kritischen funktionellen Domäne ohne benigne Varianten"),
        .init(code: "PM2", direction: .pathogenic, defaultStrength: .moderate, summary: "In Populationsdatenbanken fehlend oder extrem selten (ClinGen: meist nur unterstützend)"),
        .init(code: "PM3", direction: .pathogenic, defaultStrength: .moderate, summary: "Rezessiv: in trans mit einer pathogenen Variante gefunden"),
        .init(code: "PM4", direction: .pathogenic, defaultStrength: .moderate, summary: "Proteinlängenänderung (In-frame-Indel außerhalb von Repeats, Stoppverlust)"),
        .init(code: "PM5", direction: .pathogenic, defaultStrength: .moderate, summary: "Neuer Missense-Austausch an einer Position, an der ein anderer Austausch pathogen ist"),
        .init(code: "PM6", direction: .pathogenic, defaultStrength: .moderate, summary: "Angenommen de novo, Elternschaft nicht bestätigt"),
        .init(code: "PP1", direction: .pathogenic, defaultStrength: .supporting, summary: "Kosegregation mit der Erkrankung in mehreren Betroffenen der Familie"),
        .init(code: "PP2", direction: .pathogenic, defaultStrength: .supporting, summary: "Missense in einem Gen mit wenig benignen Missense-Varianten, in dem Missense häufig pathogen ist"),
        .init(code: "PP3", direction: .pathogenic, defaultStrength: .supporting, summary: "Mehrere Vorhersageprogramme sprechen für einen schädlichen Effekt"),
        .init(code: "PP4", direction: .pathogenic, defaultStrength: .supporting, summary: "Phänotyp oder Familienanamnese sehr spezifisch für eine Erkrankung mit einer Ursache"),
        .init(code: "PP5", direction: .pathogenic, defaultStrength: .supporting, summary: "Seriöse Quelle meldet pathogen (von ClinGen nicht mehr empfohlen)"),
        .init(code: "BA1", direction: .benign, defaultStrength: .standAlone, summary: "Allelfrequenz > 5 % in großen Populationsdatenbanken"),
        .init(code: "BS1", direction: .benign, defaultStrength: .strong, summary: "Allelfrequenz höher als für die Erkrankung zu erwarten"),
        .init(code: "BS2", direction: .benign, defaultStrength: .strong, summary: "Bei gesunden Erwachsenen gefunden, obwohl volle Penetranz im frühen Alter zu erwarten wäre"),
        .init(code: "BS3", direction: .benign, defaultStrength: .strong, summary: "Gut etablierte funktionelle Studien zeigen keinen schädlichen Effekt"),
        .init(code: "BS4", direction: .benign, defaultStrength: .strong, summary: "Fehlende Kosegregation bei Betroffenen der Familie"),
        .init(code: "BP1", direction: .benign, defaultStrength: .supporting, summary: "Missense in einem Gen, in dem fast nur trunkierende Varianten pathogen sind"),
        .init(code: "BP2", direction: .benign, defaultStrength: .supporting, summary: "In trans mit pathogener Variante bei dominanter Erkrankung, oder in cis mit pathogener Variante"),
        .init(code: "BP3", direction: .benign, defaultStrength: .supporting, summary: "In-frame-Indel in einer Repeat-Region ohne bekannte Funktion"),
        .init(code: "BP4", direction: .benign, defaultStrength: .supporting, summary: "Mehrere Vorhersageprogramme sprechen gegen einen Effekt"),
        .init(code: "BP5", direction: .benign, defaultStrength: .supporting, summary: "Gefunden in einem Fall mit anderer molekularer Erklärung"),
        .init(code: "BP6", direction: .benign, defaultStrength: .supporting, summary: "Seriöse Quelle meldet benigne (von ClinGen nicht mehr empfohlen)"),
        .init(code: "BP7", direction: .benign, defaultStrength: .supporting, summary: "Synonym ohne vorhergesagten Spleißeffekt, Position nicht hoch konserviert"),
    ]

    public static func criterion(_ code: String) -> Criterion? {
        criteria.first { $0.code.caseInsensitiveCompare(code) == .orderedSame }
    }

    /// Ein angewendetes Kriterium, z. B. "PM2_Supporting"
    public struct Applied: Hashable, Sendable {
        public var criterion: Criterion
        public var strength: Strength
        public var code: String { strength == criterion.defaultStrength ? criterion.code : "\(criterion.code)_\(strength.rawValue.replacingOccurrences(of: " ", with: ""))" }
    }

    public static func parse(_ raw: String) -> Applied? {
        let parts = raw.trimmingCharacters(in: .whitespaces).split(separator: "_", maxSplits: 1).map(String.init)
        guard let c = criterion(parts.first ?? "") else { return nil }
        var s = c.defaultStrength
        if parts.count == 2 {
            guard let mod = Strength.fromSuffix(parts[1]) else { return nil }
            s = mod
        }
        return Applied(criterion: c, strength: s)
    }

    public struct Result: Hashable, Sendable {
        public var richards: Category
        /// Welche Kombinationsregel gegriffen hat
        public var rule: String
        public var points: Int
        public var pointsCategory: Category
        public var conflicting: Bool
    }

    public static func classify(_ codes: [String]) -> Result {
        let applied = codes.compactMap(parse)
        func count(_ d: Direction, _ s: Strength) -> Int { applied.filter { $0.criterion.direction == d && $0.strength == s }.count }
        let pvs = count(.pathogenic, .veryStrong), ps = count(.pathogenic, .strong)
        let pm = count(.pathogenic, .moderate), pp = count(.pathogenic, .supporting)
        let ba = count(.benign, .standAlone) + count(.benign, .veryStrong), bs = count(.benign, .strong) + count(.benign, .moderate)
        let bp = count(.benign, .supporting)

        var path: (Category, String)?
        if pvs >= 1 && (ps >= 1 || pm >= 2 || (pm == 1 && pp == 1) || pp >= 2) { path = (.pathogenic, "PVS + (≥1 PS oder ≥2 PM oder PM+PP oder ≥2 PP)") }
        else if ps >= 2 { path = (.pathogenic, "≥2 PS") }
        else if ps == 1 && (pm >= 3 || (pm == 2 && pp >= 2) || (pm == 1 && pp >= 4)) { path = (.pathogenic, "PS + (≥3 PM oder 2 PM+≥2 PP oder PM+≥4 PP)") }
        else if pvs >= 1 && pm == 1 { path = (.likelyPathogenic, "PVS + PM") }
        else if ps == 1 && (1...2).contains(pm) { path = (.likelyPathogenic, "PS + 1–2 PM") }
        else if ps == 1 && pp >= 2 { path = (.likelyPathogenic, "PS + ≥2 PP") }
        else if pm >= 3 { path = (.likelyPathogenic, "≥3 PM") }
        else if pm == 2 && pp >= 2 { path = (.likelyPathogenic, "2 PM + ≥2 PP") }
        else if pm == 1 && pp >= 4 { path = (.likelyPathogenic, "PM + ≥4 PP") }

        var benign: (Category, String)?
        if ba >= 1 { benign = (.benign, "BA1") }
        else if bs >= 2 { benign = (.benign, "≥2 BS") }
        else if bs == 1 && bp >= 1 { benign = (.likelyBenign, "BS + BP") }
        else if bp >= 2 { benign = (.likelyBenign, "≥2 BP") }

        let anyPath = applied.contains { $0.criterion.direction == .pathogenic }
        let anyBenign = applied.contains { $0.criterion.direction == .benign }
        var category = Category.vus
        var rule = "keine Kombinationsregel erfüllt"
        var conflicting = false
        if let path, let benign {
            conflicting = true
            rule = "widersprüchlich (\(path.1) und \(benign.1))"
        } else if let path {
            category = path.0; rule = path.1
            if anyBenign { conflicting = true }
        } else if let benign {
            category = benign.0; rule = benign.1
            if anyPath { conflicting = true }
        }

        let points = applied.reduce(0) { $0 + ($1.criterion.direction == .pathogenic ? 1 : -1) * $1.strength.points }
        let pc: Category = points >= 10 ? .pathogenic : points >= 6 ? .likelyPathogenic : points >= 0 ? .vus : points >= -6 ? .likelyBenign : .benign
        return Result(richards: category, rule: rule, points: points, pointsCategory: pc, conflicting: conflicting)
    }
}

/// Visualisierung: eine Variante mit angewendeten Kriterien
public struct ACMGSpec: Codable, Hashable, Sendable {
    public var variant: String
    public var criteria: [String]
    /// Optional: Klasse, die die KI angibt; die App rechnet selbst
    public var claimedClass: Int?

    public init(variant: String, criteria: [String], claimedClass: Int? = nil) {
        self.variant = variant; self.criteria = criteria; self.claimedClass = claimedClass
    }

    public func validate() -> [String] {
        var p: [String] = []
        for c in criteria where ACMG.parse(c) == nil { p.append("Kriterium „\(c)“ unbekannt.") }
        let codes = criteria.compactMap(ACMG.parse).map(\.criterion.code)
        if Set(codes).count != codes.count { p.append("Ein Kriterium ist doppelt angegeben.") }
        if let claimed = claimedClass, p.isEmpty, claimed != ACMG.classify(criteria).richards.classNumber {
            p.append("Angegebene Klasse \(claimed) stimmt nicht; nach den Regeln ist es Klasse \(ACMG.classify(criteria).richards.classNumber).")
        }
        return p
    }
}
