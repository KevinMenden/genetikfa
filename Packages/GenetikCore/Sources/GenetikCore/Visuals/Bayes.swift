import Foundation

/// Bayes-Tabelle wie in der genetischen Beratung: Hypothesen (z. B. „Mutter ist Anlageträgerin“ / „nicht“),
/// A-priori-Wahrscheinlichkeiten, bedingte Wahrscheinlichkeiten je Beobachtung, gemeinsame und A-posteriori-Wahrscheinlichkeit.
/// Die App rechnet selbst mit exakten Brüchen; Werte der KI werden nur verglichen.
public struct BayesProblem: Codable, Hashable, Sendable {
    public struct Hypothesis: Codable, Hashable, Sendable {
        public var label: String
        public var prior: Fraction
        public init(label: String, prior: Fraction) { self.label = label; self.prior = prior }
    }

    public struct Observation: Codable, Hashable, Sendable {
        public var label: String
        /// Je Hypothese (gleiche Reihenfolge) die Wahrscheinlichkeit dieser Beobachtung
        public var likelihoods: [Fraction]
        public init(label: String, likelihoods: [Fraction]) { self.label = label; self.likelihoods = likelihoods }
    }

    public var question: String
    public var hypotheses: [Hypothesis]
    public var observations: [Observation]
    /// Optional: Folgerisiko aus der A-posteriori-Wahrscheinlichkeit, z. B. „Risiko für einen betroffenen Sohn“ =
    /// P(Anlageträgerin) × 1/4. Je Hypothese der Faktor.
    public var followUp: FollowUp?
    /// Optional: Ergebnis, das die KI angibt; die App zeigt eine Warnung, wenn es nicht stimmt.
    public var claimedPosterior: Fraction?

    public struct FollowUp: Codable, Hashable, Sendable {
        public var label: String
        public var factors: [Fraction]
        public init(label: String, factors: [Fraction]) { self.label = label; self.factors = factors }
    }

    public init(question: String, hypotheses: [Hypothesis], observations: [Observation],
                followUp: FollowUp? = nil, claimedPosterior: Fraction? = nil) {
        self.question = question; self.hypotheses = hypotheses; self.observations = observations
        self.followUp = followUp; self.claimedPosterior = claimedPosterior
    }

    public struct Result: Hashable, Sendable {
        /// Produkt aller bedingten Wahrscheinlichkeiten je Hypothese
        public var combinedLikelihood: [Fraction]
        public var joint: [Fraction]
        public var posterior: [Fraction]
        public var followUpRisk: Fraction?
    }

    public func validate() -> [String] {
        var problems: [String] = []
        if hypotheses.count < 2 { problems.append("Mindestens zwei Hypothesen nötig.") }
        let sum = hypotheses.reduce(Fraction.zero) { $0 + $1.prior }
        if sum != .one { problems.append("Die A-priori-Wahrscheinlichkeiten ergeben \(sum), nicht 1.") }
        for h in hypotheses where h.prior < .zero || h.prior > .one {
            problems.append("A-priori von „\(h.label)“ liegt nicht zwischen 0 und 1.")
        }
        for o in observations {
            if o.likelihoods.count != hypotheses.count {
                problems.append("„\(o.label)“ braucht \(hypotheses.count) Werte, hat \(o.likelihoods.count).")
            }
            for l in o.likelihoods where l < .zero || l > .one {
                problems.append("Wert \(l) bei „\(o.label)“ liegt nicht zwischen 0 und 1.")
            }
        }
        if let f = followUp, f.factors.count != hypotheses.count {
            problems.append("Folgerisiko braucht \(hypotheses.count) Faktoren.")
        }
        if problems.isEmpty, let r = result(), let claimed = claimedPosterior, claimed != r.posterior[0] {
            problems.append("Angegebenes Ergebnis \(claimed) stimmt nicht; richtig ist \(r.posterior[0]).")
        }
        if problems.isEmpty, result() == nil { problems.append("Die Beobachtungen sind unter keiner Hypothese möglich.") }
        return problems
    }

    /// nil, wenn die Eingaben nicht zusammenpassen oder die Summe 0 ist
    public func result() -> Result? {
        guard hypotheses.count >= 2, observations.allSatisfy({ $0.likelihoods.count == hypotheses.count }) else { return nil }
        let combined = hypotheses.indices.map { i in
            observations.reduce(Fraction.one) { $0 * $1.likelihoods[i] }
        }
        let joint = hypotheses.indices.map { hypotheses[$0].prior * combined[$0] }
        let total = joint.reduce(Fraction.zero, +)
        guard total != .zero else { return nil }
        let posterior = joint.map { $0 / total }
        var follow: Fraction?
        if let f = followUp, f.factors.count == hypotheses.count {
            follow = zip(posterior, f.factors).reduce(Fraction.zero) { $0 + $1.0 * $1.1 }
        }
        return Result(combinedLikelihood: combined, joint: joint, posterior: posterior, followUpRisk: follow)
    }
}
