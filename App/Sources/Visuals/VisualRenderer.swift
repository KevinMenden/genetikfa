import GenetikCore
import SwiftUI

/// Zeichnet eine Visualisierung nativ. `hideAnswers` blendet Lösungen aus (Übungsmodus).
struct VisualRenderer: View {
    let content: VisualContent
    var hideAnswers = false

    var body: some View {
        switch content {
        case .pedigree(let p): PedigreeView(pedigree: p, hideAnswers: hideAnswers)
        case .bayes(let b): BayesTableView(problem: b, hideAnswers: hideAnswers)
        case .punnett(let p): PunnettView(spec: p, hideAnswers: hideAnswers)
        case .flowchart(let f): FlowchartView(chart: f)
        case .comparison(let c): ComparisonView(table: c, hideAnswers: hideAnswers)
        case .repeatRanges(let r): RepeatRangesView(ranges: r, hideAnswers: hideAnswers)
        case .ideogram(let i): IdeogramView(spec: i, hideAnswers: hideAnswers)
        case .imprinting(let i): ImprintingView(scheme: i, hideAnswers: hideAnswers)
        case .acmg(let a): ACMGView(spec: a, hideAnswers: hideAnswers)
        case .unsupported(let kind):
            ContentUnavailableView("Neuer Baustein", systemImage: "sparkles",
                                   description: Text("„\(kind)“ braucht eine neuere App-Version. Die Daten bleiben gespeichert."))
        }
    }
}

enum VisualStyle {
    static let affected = Color(red: 0.82, green: 0.22, blue: 0.24)
    static let carrier = Color(red: 0.93, green: 0.60, blue: 0.12)
    static let unaffected = Color(red: 0.22, green: 0.62, blue: 0.40)
    static let neutral = Color.secondary

    static func color(_ p: PunnettSpec.Phenotype) -> Color {
        switch p {
        case .affected: affected
        case .carrier: carrier
        case .unaffected: unaffected
        }
    }

    static func color(_ c: RepeatRanges.Category) -> Color {
        switch c {
        case .normal: unaffected
        case .intermediate: Color(red: 0.86, green: 0.76, blue: 0.20)
        case .reducedPenetrance, .premutation: carrier
        case .fullPenetrance, .fullMutation: affected
        }
    }

    static func icon(forKind kind: String) -> String {
        switch kind {
        case "pedigree": "figure.2.and.child.holdinghands"
        case "bayes": "percent"
        case "punnett": "square.grid.2x2"
        case "flowchart": "arrow.triangle.branch"
        case "comparison": "tablecells"
        case "repeatRanges": "ruler"
        case "ideogram": "chart.bar.doc.horizontal"
        case "imprinting": "arrow.left.arrow.right.circle"
        case "acmg": "checklist"
        default: "sparkles"
        }
    }

    static func roman(_ n: Int) -> String {
        let table: [(Int, String)] = [(10, "X"), (9, "IX"), (5, "V"), (4, "IV"), (1, "I")]
        var n = n, s = ""
        for (v, r) in table { while n >= v { s += r; n -= v } }
        return s
    }
}

/// Bruch mit Prozentangabe darunter
struct FractionText: View {
    let value: Fraction
    var hidden = false
    var emphasized = false

    var body: some View {
        VStack(spacing: 2) {
            Text(hidden ? "?" : value.description)
                .font(emphasized ? .title3.weight(.bold) : .body.weight(.semibold))
                .monospacedDigit()
            if !hidden && value.denominator != 1 {
                Text(value.percentString).font(.caption2).foregroundStyle(.secondary)
            }
        }
    }
}
