import GenetikCore
import SwiftUI

/// Imprinting/UPD: je Mechanismus die beiden Homologe, aktive Gene und Folgen
struct ImprintingView: View {
    let scheme: ImprintingScheme
    var hideAnswers = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 14) {
                Text("Region \(scheme.region)").font(.callout).foregroundStyle(.secondary)
                legend(Self.color(.maternal), "mütterliches Muster")
                legend(Self.color(.paternal), "väterliches Muster")
            }
            .font(.caption)
            HStack(spacing: 6) {
                Text("Aktiv vom").font(.caption).foregroundStyle(.secondary)
                ForEach(scheme.genes, id: \.name) { g in
                    Text("\(g.name): \(g.expressedFrom.short)")
                        .font(.caption.weight(.semibold))
                        .padding(.horizontal, 6).padding(.vertical, 2)
                        .background(Self.color(g.expressedFrom).opacity(0.15), in: Capsule())
                }
            }
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 300), spacing: 14)], spacing: 14) {
                ForEach(Array(scheme.mechanisms.enumerated()), id: \.offset) { _, m in
                    card(scheme.outcome(m))
                }
            }
        }
    }

    private func card(_ o: ImprintingScheme.Outcome) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(o.mechanism.label).font(.callout.weight(.semibold))
            HStack(spacing: 18) {
                ForEach(Array(o.homologs.enumerated()), id: \.offset) { _, h in
                    VStack(spacing: 4) {
                        homolog(h)
                        Text("von \(h.origin == .maternal ? "Mutter" : "Vater")").font(.caption2).foregroundStyle(.secondary)
                    }
                }
                Spacer(minLength: 0)
                if !hideAnswers {
                    VStack(alignment: .leading, spacing: 3) {
                        ForEach(scheme.genes, id: \.name) { g in
                            let n = o.activeCopies[g.name] ?? 0
                            HStack(spacing: 4) {
                                Image(systemName: n > 0 ? "checkmark.circle.fill" : "xmark.circle.fill")
                                    .foregroundStyle(n > 0 ? VisualStyle.unaffected : VisualStyle.affected)
                                Text(g.name)
                            }
                            .font(.caption)
                        }
                    }
                }
            }
            if !hideAnswers {
                VStack(alignment: .leading, spacing: 3) {
                    Text(o.phenotype).font(.callout.weight(.bold))
                        .foregroundStyle(o.missingExpression.isEmpty ? VisualStyle.unaffected : VisualStyle.affected)
                    Text("Methylierung: \(o.methylationResult)").font(.caption)
                    Text("Wiederholungsrisiko: \(o.recurrenceRisk)").font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.background.secondary, in: RoundedRectangle(cornerRadius: 14))
    }

    private func homolog(_ h: ImprintingScheme.Homolog) -> some View {
        ZStack {
            Capsule()
                .fill(h.deleted ? Color.clear : Self.color(h.imprint).opacity(0.75))
                .overlay(Capsule().strokeBorder(Self.color(h.imprint), style: StrokeStyle(lineWidth: 2, dash: h.deleted ? [4, 3] : [])))
            if h.deleted {
                Text("Del").font(.caption2.weight(.bold)).foregroundStyle(VisualStyle.affected)
            } else if !h.mutated.isEmpty {
                Image(systemName: "bolt.fill").font(.caption).foregroundStyle(.white)
            }
        }
        .frame(width: 22, height: 64)
    }

    private func legend(_ c: Color, _ t: String) -> some View {
        HStack(spacing: 4) { Capsule().fill(c).frame(width: 8, height: 16); Text(t) }
    }

    static func color(_ p: ImprintingScheme.Parent) -> Color {
        p == .maternal ? Color(red: 0.86, green: 0.35, blue: 0.55) : Color(red: 0.25, green: 0.5, blue: 0.85)
    }
}

/// ACMG/AMP-Rechner: Kriterien an- und abwählen, Klasse nach Regeln und nach Punkten
struct ACMGView: View {
    let spec: ACMGSpec
    var hideAnswers = false
    @State private var selected: [String]

    init(spec: ACMGSpec, hideAnswers: Bool = false) {
        self.spec = spec
        self.hideAnswers = hideAnswers
        _selected = State(initialValue: spec.criteria.compactMap { ACMG.parse($0)?.code })
    }

    private var applied: [ACMG.Applied] { selected.compactMap(ACMG.parse) }

    var body: some View {
        let result = ACMG.classify(selected)
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                Text(spec.variant).font(.callout.monospaced())
                Spacer()
                if selected != spec.criteria.compactMap({ ACMG.parse($0)?.code }) {
                    Button("Zurücksetzen") { selected = spec.criteria.compactMap { ACMG.parse($0)?.code } }
                        .font(.callout)
                }
            }
            if !hideAnswers { resultPanel(result) }
            criteriaGrid(.pathogenic)
            criteriaGrid(.benign)
            Text("Antippen wählt ein Kriterium, gedrückt halten ändert die Stärke. Regeln nach Richards et al. 2015, Punkte nach Tavtigian et al. 2020; ClinGen-Empfehlungen zu einzelnen Kriterien beachten.")
                .font(.caption2).foregroundStyle(.secondary)
        }
    }

    private func resultPanel(_ r: ACMG.Result) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Text("Klasse \(r.richards.classNumber)").font(.title2.weight(.bold).monospacedDigit())
                Text(r.richards.rawValue).font(.title3.weight(.semibold))
            }
            .foregroundStyle(Self.color(r.richards))
            Text("Regel: \(r.rule)").font(.callout)
            if r.conflicting { Label("Pathogene und benigne Kriterien gleichzeitig", systemImage: "exclamationmark.triangle").font(.callout).foregroundStyle(VisualStyle.carrier) }
            PointsScale(points: r.points)
            Text("Punkte: \(r.points) → \(r.pointsCategory.rawValue)\(r.pointsCategory == r.richards ? "" : "  (weicht von den Regeln ab)")")
                .font(.callout.weight(r.pointsCategory == r.richards ? .regular : .semibold))
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Self.color(r.richards).opacity(0.10), in: RoundedRectangle(cornerRadius: 14))
    }

    private func criteriaGrid(_ d: ACMG.Direction) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(d == .pathogenic ? "Pathogen" : "Benigne").font(.headline)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 240), spacing: 8)], spacing: 8) {
                ForEach(ACMG.criteria.filter { $0.direction == d }) { c in
                    chip(c)
                }
            }
        }
    }

    private func chip(_ c: ACMG.Criterion) -> some View {
        let current = applied.first { $0.criterion.code == c.code }
        let on = current != nil
        return Button {
            if on { selected.removeAll { ACMG.parse($0)?.criterion.code == c.code } } else { selected.append(c.code) }
        } label: {
            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Text(current?.code ?? c.code).font(.callout.weight(.bold).monospaced())
                    Spacer()
                    Text((current?.strength ?? c.defaultStrength).label).font(.caption2).foregroundStyle(.secondary)
                }
                Text(c.summary).font(.caption).foregroundStyle(.secondary).lineLimit(3)
                    .multilineTextAlignment(.leading)
            }
            .padding(10)
            .frame(maxWidth: .infinity, minHeight: 78, alignment: .topLeading)
            .background(on ? AnyShapeStyle((c.direction == .pathogenic ? VisualStyle.affected : VisualStyle.unaffected).opacity(0.16))
                           : AnyShapeStyle(.background.secondary), in: RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(on ? (c.direction == .pathogenic ? VisualStyle.affected : VisualStyle.unaffected) : .clear, lineWidth: 1.5))
        }
        .buttonStyle(.plain)
        .contextMenu {
            ForEach(ACMG.Strength.allCases.filter { $0 != .standAlone || c.code == "BA1" }, id: \.self) { s in
                Button(s.label) {
                    selected.removeAll { ACMG.parse($0)?.criterion.code == c.code }
                    selected.append(s == c.defaultStrength ? c.code : "\(c.code)_\(s.rawValue.replacingOccurrences(of: " ", with: ""))")
                }
            }
        }
    }

    static func color(_ c: ACMG.Category) -> Color {
        switch c {
        case .pathogenic: VisualStyle.affected
        case .likelyPathogenic: Color(red: 0.88, green: 0.45, blue: 0.25)
        case .vus: Color.gray
        case .likelyBenign: Color(red: 0.35, green: 0.7, blue: 0.5)
        case .benign: VisualStyle.unaffected
        }
    }
}

/// Punkteskala −10 … +12 mit Klassengrenzen
struct PointsScale: View {
    let points: Int
    private static let lower = -10, upper = 12

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .topLeading) {
                segment(-10, -7, .benign, geo.size.width)
                segment(-6, -1, .likelyBenign, geo.size.width)
                segment(0, 5, .vus, geo.size.width)
                segment(6, 9, .likelyPathogenic, geo.size.width)
                segment(10, 12, .pathogenic, geo.size.width)
                Image(systemName: "arrowtriangle.down.fill")
                    .font(.caption)
                    .position(x: Self.x(points, geo.size.width), y: 2)
            }
        }
        .frame(height: 22)
    }

    static func x(_ v: Int, _ w: CGFloat) -> CGFloat {
        let clamped = min(max(v, lower), upper + 1)
        return w * CGFloat(clamped - lower) / CGFloat(upper + 1 - lower)
    }

    private func segment(_ a: Int, _ b: Int, _ c: ACMG.Category, _ w: CGFloat) -> some View {
        Rectangle()
            .fill(ACMGView.color(c).opacity(0.6))
            .frame(width: max(Self.x(b + 1, w) - Self.x(a, w) - 2, 2), height: 8)
            .offset(x: Self.x(a, w), y: 6)
    }
}
