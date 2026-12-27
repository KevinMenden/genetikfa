import Foundation

/// Bewertung einer Wiederholung (wie in Anki/FSRS).
public enum Rating: Int, Codable, CaseIterable, Sendable {
    case again = 1, hard = 2, good = 3, easy = 4

    public var label: String {
        switch self {
        case .again: "Nochmal"
        case .hard: "Schwer"
        case .good: "Gut"
        case .easy: "Leicht"
        }
    }
}

/// Lernzustand einer Karte.
public enum CardPhase: Int, Codable, Sendable {
    case new = 0, learning = 1, review = 2, relearning = 3
}

/// Der für die Planung relevante Zustand einer Karte.
public struct MemoryState: Codable, Equatable, Sendable {
    public var phase: CardPhase
    public var stability: Double   // Tage, bis die Abrufwahrscheinlichkeit auf 90 % fällt
    public var difficulty: Double  // 1 (leicht) … 10 (schwer)
    public var due: Date
    public var lastReview: Date?
    public var reps: Int
    public var lapses: Int

    public init(phase: CardPhase = .new, stability: Double = 0, difficulty: Double = 0,
                due: Date, lastReview: Date? = nil, reps: Int = 0, lapses: Int = 0) {
        self.phase = phase
        self.stability = stability
        self.difficulty = difficulty
        self.due = due
        self.lastReview = lastReview
        self.reps = reps
        self.lapses = lapses
    }

    public static func new(at date: Date) -> MemoryState { MemoryState(due: date) }
}

/// FSRS-5 (Free Spaced Repetition Scheduler), vereinfacht: keine konfigurierbaren Lernschritte,
/// "Nochmal" und "Schwer" bei neuen Karten kommen nach Minuten wieder, sonst Intervalle in Tagen.
/// Formeln: https://github.com/open-spaced-repetition/fsrs4anki/wiki/The-Algorithm
public struct FSRS: Sendable {
    public static let defaultWeights: [Double] = [
        0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
        1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621,
    ]
    static let decay = -0.5
    static let factor = 19.0 / 81.0

    public var w: [Double]
    /// Gewünschte Abrufwahrscheinlichkeit beim Fälligwerden.
    public var desiredRetention: Double
    public var maximumInterval: Double

    public init(weights: [Double] = FSRS.defaultWeights, desiredRetention: Double = 0.9, maximumInterval: Double = 365) {
        precondition(weights.count == 19)
        self.w = weights
        self.desiredRetention = desiredRetention
        self.maximumInterval = maximumInterval
    }

    // MARK: Grundformeln

    public static func retrievability(elapsedDays t: Double, stability s: Double) -> Double {
        guard s > 0 else { return 0 }
        return pow(1 + factor * t / s, decay)
    }

    func interval(for stability: Double) -> Double {
        let raw = stability / Self.factor * (pow(desiredRetention, 1 / Self.decay) - 1)
        return min(max(raw.rounded(), 1), maximumInterval)
    }

    func initialStability(_ g: Rating) -> Double { max(w[g.rawValue - 1], 0.1) }

    func initialDifficulty(_ g: Rating) -> Double {
        clampD(w[4] - exp(w[5] * Double(g.rawValue - 1)) + 1)
    }

    func nextDifficulty(_ d: Double, _ g: Rating) -> Double {
        let delta = -w[6] * Double(g.rawValue - 3)
        let damped = d + delta * (10 - d) / 9
        let reverted = w[7] * initialDifficulty(.easy) + (1 - w[7]) * damped
        return clampD(reverted)
    }

    func stabilityAfterRecall(d: Double, s: Double, r: Double, g: Rating) -> Double {
        let hardPenalty = g == .hard ? w[15] : 1
        let easyBonus = g == .easy ? w[16] : 1
        return s * (exp(w[8]) * (11 - d) * pow(s, -w[9]) * (exp(w[10] * (1 - r)) - 1) * hardPenalty * easyBonus + 1)
    }

    func stabilityAfterForgetting(d: Double, s: Double, r: Double) -> Double {
        let sf = w[11] * pow(d, -w[12]) * (pow(s + 1, w[13]) - 1) * exp(w[14] * (1 - r))
        return min(sf, s)
    }

    func shortTermStability(s: Double, g: Rating) -> Double {
        s * exp(w[17] * (Double(g.rawValue) - 3 + w[18]))
    }

    private func clampD(_ d: Double) -> Double { min(max(d, 1), 10) }

    // MARK: Planung

    /// Berechnet den neuen Zustand nach einer Wiederholung.
    public func review(_ state: MemoryState, rating g: Rating, at now: Date) -> MemoryState {
        var next = state
        next.reps += 1
        next.lastReview = now

        if state.phase == .new {
            next.stability = initialStability(g)
            next.difficulty = initialDifficulty(g)
        } else {
            let elapsed = max(0, now.timeIntervalSince(state.lastReview ?? now) / 86_400)
            let s = max(state.stability, 0.1)
            if elapsed < 1 {
                next.stability = shortTermStability(s: s, g: g)
            } else {
                let r = Self.retrievability(elapsedDays: elapsed, stability: s)
                next.stability = g == .again
                    ? stabilityAfterForgetting(d: state.difficulty, s: s, r: r)
                    : stabilityAfterRecall(d: state.difficulty, s: s, r: r, g: g)
            }
            next.difficulty = nextDifficulty(state.difficulty, g)
        }
        next.stability = max(next.stability, 0.1)

        switch g {
        case .again:
            if state.phase == .review { next.lapses += 1 }
            next.phase = state.phase == .new || state.phase == .learning ? .learning : .relearning
            next.due = now.addingTimeInterval(10 * 60)
        case .hard where state.phase == .new || state.phase == .learning || state.phase == .relearning:
            next.phase = state.phase == .relearning ? .relearning : .learning
            next.due = now.addingTimeInterval(30 * 60)
        default:
            next.phase = .review
            next.due = now.addingTimeInterval(interval(for: next.stability) * 86_400)
        }
        return next
    }

    /// Vorschau aller vier Bewertungen, z. B. für die Beschriftung der Knöpfe.
    public func preview(_ state: MemoryState, at now: Date) -> [Rating: MemoryState] {
        var out: [Rating: MemoryState] = [:]
        for g in Rating.allCases { out[g] = review(state, rating: g, at: now) }
        // Reihenfolge der Intervalle garantieren: Schwer ≤ Gut ≤ Leicht
        if let good = out[.good], let easy = out[.easy], easy.due <= good.due {
            out[.easy]?.due = good.due.addingTimeInterval(86_400)
        }
        if let hard = out[.hard], let good = out[.good], hard.due > good.due {
            out[.hard]?.due = good.due
        }
        return out
    }

    /// Wie `review`, hält aber dieselbe Reihenfolge ein wie `preview`.
    public func schedule(_ state: MemoryState, rating g: Rating, at now: Date) -> MemoryState {
        preview(state, at: now)[g]!
    }
}

public enum IntervalFormatter {
    /// "10 Min", "3 Std", "4 T", "2 Mon", "1,2 J"
    public static func short(from now: Date, to due: Date) -> String {
        let s = max(0, due.timeIntervalSince(now))
        let min = s / 60, h = min / 60, d = h / 24
        if min < 60 { return "\(Int(min.rounded())) Min" }
        if h < 24 { return "\(Int(h.rounded())) Std" }
        if d < 31 { return "\(Int(d.rounded())) T" }
        if d < 365 { return "\(Int((d / 30).rounded())) Mon" }
        let y = (d / 365 * 10).rounded() / 10
        return String(format: "%.1f J", y).replacingOccurrences(of: ".", with: ",")
    }
}
