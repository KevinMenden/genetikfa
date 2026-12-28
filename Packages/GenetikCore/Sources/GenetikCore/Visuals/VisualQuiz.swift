import Foundation

/// Übungsfragen zu einer Visualisierung. Die Antwort berechnet die App, nicht die KI.
public enum VisualQuiz {
    public struct Question: Sendable, Equatable {
        public var front: String
        public var back: String
    }

    public static func question(for spec: VisualSpec) -> Question {
        switch spec.content {
        case .pedigree(let p):
            let fitting = p.assessInheritance().filter { $0.verdict == .compatible }.map(\.mode.label)
            let excluded = p.assessInheritance().filter { $0.verdict == .excluded }.map(\.mode.label)
            var back = fitting.isEmpty ? "Kein Erbgang passt ohne Zusatzannahmen." : "Passt: " + fitting.joined(separator: ", ") + "."
            if !excluded.isEmpty { back += "\nAusgeschlossen: " + excluded.joined(separator: ", ") + "." }
            if let claimed = p.claimedMode { back += "\nDargestellt: \(claimed.label)." }
            return Question(front: "Welcher Erbgang passt zu diesem Stammbaum? Begründe.", back: back)
        case .bayes(let b):
            guard let r = b.result() else { return generic(spec) }
            var back = "A posteriori „\(b.hypotheses[0].label)“: \(r.posterior[0]) (\(r.posterior[0].percentString))"
            if let f = b.followUp, let risk = r.followUpRisk { back += "\n\(f.label): \(risk) (\(risk.percentString))" }
            return Question(front: b.question + "\nWie hoch ist die A-posteriori-Wahrscheinlichkeit?", back: back)
        case .punnett(let p):
            let back = p.summary().map { s in
                "\(s.group): " + s.shares.map { "\($0.1) \($0.0.label)" }.joined(separator: ", ")
            }.joined(separator: "\n")
            return Question(front: "Kreuzung \(p.mother.joined()) × \(p.father.joined()) (\(p.mode.label)): Welche Anteile erwartest du?", back: back)
        case .repeatRanges(let r):
            let back = r.ranges.map { "\($0.label): \($0.category.label)" }.joined(separator: "\n")
            return Question(front: "\(r.gene) (\(r.repeatUnit)): Welche Repeat-Bereiche gibt es?", back: back)
        case .comparison(let t):
            let back = t.rows.map { "\($0.label): " + $0.cells.joined(separator: " | ") }.joined(separator: "\n")
            return Question(front: "Vergleiche: " + t.columns.joined(separator: " vs. "), back: back)
        case .ideogram(let i):
            if let k = i.karyotype {
                let der = i.derivatives().map(\.name).joined(separator: ", ")
                return Question(front: "Welche Karyotypformel hat der balancierte Träger, und welche Derivate entstehen?",
                                back: k + (der.isEmpty ? "" : "\nDerivate: " + der))
            }
            let back = i.regions.map { "\($0.label): \($0.chromosome)\($0.from)\($0.to.map { "–\($0)" } ?? "")" }.joined(separator: "\n")
            return back.isEmpty ? generic(spec) : Question(front: "Welche Regionen sind markiert, und was bedeuten sie?", back: back)
        case .imprinting(let s):
            let back = s.mechanisms.map { m -> String in
                let o = s.outcome(m)
                return "\(m.label): \(o.phenotype); Methylierung: \(o.methylationResult)"
            }.joined(separator: "\n")
            return Question(front: "\(s.region): Was folgt aus den einzelnen Mechanismen?", back: back)
        case .acmg(let a):
            let r = ACMG.classify(a.criteria)
            return Question(front: "\(a.variant) mit \(a.criteria.joined(separator: ", ")): Welche Klasse?",
                            back: "\(r.richards.rawValue) (Klasse \(r.richards.classNumber)), Regel: \(r.rule). Punkte: \(r.points) → \(r.pointsCategory.rawValue)")
        case .flowchart, .unsupported:
            return generic(spec)
        }
    }

    static func generic(_ spec: VisualSpec) -> Question {
        Question(front: "\(spec.title): Was sind die Kernpunkte?",
                 back: spec.keyPoints.isEmpty ? spec.summary : spec.keyPoints.map { "• \($0)" }.joined(separator: "\n"))
    }
}
