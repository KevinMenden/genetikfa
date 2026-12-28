import GenetikCore
import SwiftUI

struct PedigreeView: View {
    let pedigree: Pedigree
    var hideAnswers = false

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            PedigreeDiagram(pedigree: pedigree)
            PedigreeLegend()
            if !hideAnswers {
                InheritanceAssessmentView(pedigree: pedigree)
            }
        }
    }
}

/// Stammbaum mit üblichen Symbolen: Quadrat männlich, Kreis weiblich, Raute unbekannt, gefüllt = betroffen,
/// Punkt = Anlageträger, Schrägstrich = verstorben, Pfeil = Indexperson.
struct PedigreeDiagram: View {
    let pedigree: Pedigree
    private let unit: CGFloat = 92
    private let genHeight: CGFloat = 118
    private let symbol: CGFloat = 34
    private let leftMargin: CGFloat = 44
    private let topMargin: CGFloat = 22

    var body: some View {
        let layout = pedigree.layout()
        let size = CGSize(width: leftMargin + CGFloat(layout.width) * unit + 16,
                          height: topMargin + CGFloat(layout.generationCount) * genHeight)
        ScrollView(.horizontal, showsIndicators: false) {
            Canvas { ctx, _ in draw(ctx, layout) }
                .frame(width: size.width, height: size.height)
                .accessibilityElement()
                .accessibilityLabel(accessibilitySummary)
        }
        .scrollBounceBehavior(.basedOnSize)
    }

    private func center(_ id: String, _ l: Pedigree.Layout) -> CGPoint? {
        guard let p = l.position[id] else { return nil }
        return CGPoint(x: leftMargin + CGFloat(p.x) * unit + unit / 2,
                       y: topMargin + CGFloat(p.generation) * genHeight + symbol / 2)
    }

    /// „II-3“: Generation römisch, Nummer von links
    static func numbering(_ l: Pedigree.Layout) -> [String: String] {
        var result: [String: String] = [:]
        let byGen = Dictionary(grouping: l.position, by: { $0.value.generation })
        for (g, entries) in byGen {
            for (i, e) in entries.sorted(by: { $0.value.x < $1.value.x }).enumerated() {
                result[e.key] = "\(VisualStyle.roman(g + 1))-\(i + 1)"
            }
        }
        return result
    }

    private func draw(_ ctx: GraphicsContext, _ l: Pedigree.Layout) {
        let line = GraphicsContext.Shading.color(.primary)
        let stroke = StrokeStyle(lineWidth: 1.6, lineCap: .round)

        // Generationen
        for g in 0..<l.generationCount {
            let y = topMargin + CGFloat(g) * genHeight + symbol / 2
            ctx.draw(Text(VisualStyle.roman(g + 1)).font(.callout.weight(.semibold)).foregroundStyle(.secondary),
                     at: CGPoint(x: 16, y: y))
        }

        // Paare und Kinder
        for c in l.couples {
            guard let a = center(c.left, l), let b = center(c.right, l) else { continue }
            var p = Path()
            let (left, right) = a.x < b.x ? (a, b) : (b, a)
            p.move(to: CGPoint(x: left.x + symbol / 2, y: left.y))
            p.addLine(to: CGPoint(x: right.x - symbol / 2, y: right.y))
            ctx.stroke(p, with: line, style: stroke)

            let kids = c.children.compactMap { center($0, l) }
            guard !kids.isEmpty else { continue }
            let mid = CGPoint(x: (a.x + b.x) / 2, y: a.y)
            let sibY = mid.y + genHeight * 0.5
            var s = Path()
            s.move(to: mid)
            s.addLine(to: CGPoint(x: mid.x, y: sibY))
            let xs = kids.map(\.x) + [mid.x]
            s.move(to: CGPoint(x: xs.min()!, y: sibY))
            s.addLine(to: CGPoint(x: xs.max()!, y: sibY))
            for k in kids {
                s.move(to: CGPoint(x: k.x, y: sibY))
                s.addLine(to: CGPoint(x: k.x, y: k.y - symbol / 2))
            }
            ctx.stroke(s, with: line, style: stroke)
        }

        let numbers = Self.numbering(l)
        for person in pedigree.people {
            guard let c = center(person.id, l) else { continue }
            let rect = CGRect(x: c.x - symbol / 2, y: c.y - symbol / 2, width: symbol, height: symbol)
            let shape: Path
            switch person.sex {
            case .male: shape = Path(rect)
            case .female: shape = Path(ellipseIn: rect)
            case .unknown:
                var d = Path()
                d.move(to: CGPoint(x: c.x, y: rect.minY - 3))
                d.addLine(to: CGPoint(x: rect.maxX + 3, y: c.y))
                d.addLine(to: CGPoint(x: c.x, y: rect.maxY + 3))
                d.addLine(to: CGPoint(x: rect.minX - 3, y: c.y))
                d.closeSubpath()
                shape = d
            }
            let fill: Color = person.affected ? VisualStyle.affected : Color(uiColor: .systemBackground)
            ctx.fill(shape, with: .color(fill))
            ctx.stroke(shape, with: line, style: StrokeStyle(lineWidth: 1.8))
            if person.carrier {
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - 5, y: c.y - 5, width: 10, height: 10)), with: line)
            }
            if person.deceased {
                var d = Path()
                d.move(to: CGPoint(x: rect.minX - 6, y: rect.maxY + 6))
                d.addLine(to: CGPoint(x: rect.maxX + 6, y: rect.minY - 6))
                ctx.stroke(d, with: line, style: StrokeStyle(lineWidth: 1.8))
            }
            if person.proband {
                var a = Path()
                let tip = CGPoint(x: rect.minX - 3, y: rect.maxY + 3)
                a.move(to: CGPoint(x: tip.x - 16, y: tip.y + 16))
                a.addLine(to: tip)
                a.move(to: tip)
                a.addLine(to: CGPoint(x: tip.x - 7, y: tip.y + 1))
                a.move(to: tip)
                a.addLine(to: CGPoint(x: tip.x - 1, y: tip.y + 7))
                ctx.stroke(a, with: line, style: StrokeStyle(lineWidth: 2, lineCap: .round))
            }
            ctx.draw(Text(numbers[person.id] ?? person.id).font(.caption2.weight(.medium)).foregroundStyle(.secondary),
                     at: CGPoint(x: c.x, y: rect.maxY + 6), anchor: .top)
            if let label = person.label, !label.isEmpty {
                ctx.draw(Text(label).font(.caption2).foregroundStyle(.primary),
                         at: CGPoint(x: c.x, y: rect.maxY + 20), anchor: .top)
            }
        }
    }

    private var accessibilitySummary: String {
        let affected = pedigree.people.filter(\.affected).count
        return "Stammbaum mit \(pedigree.people.count) Personen, davon \(affected) betroffen"
    }
}

struct PedigreeLegend: View {
    var body: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 120), spacing: 12, alignment: .leading)], alignment: .leading, spacing: 8) {
            item(Rectangle().fill(VisualStyle.affected), "betroffen")
            item(ZStack { Circle().strokeBorder(.primary, lineWidth: 1.5); Circle().frame(width: 5, height: 5) }, "Anlageträger")
            item(Rectangle().strokeBorder(.primary, lineWidth: 1.5), "männlich")
            item(Circle().strokeBorder(.primary, lineWidth: 1.5), "weiblich")
            item(Image(systemName: "arrow.up.right").font(.caption.bold()), "Indexperson")
        }
        .font(.caption)
        .foregroundStyle(.secondary)
    }

    private func item(_ symbol: some View, _ text: String) -> some View {
        HStack(spacing: 5) {
            symbol.frame(width: 12, height: 12)
            Text(text)
        }
    }
}

/// Welche Erbgänge passen zum Stammbaum? Mit Begründung.
struct InheritanceAssessmentView: View {
    let pedigree: Pedigree

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Welcher Erbgang passt?").font(.headline)
            if let claimed = pedigree.claimedMode, pedigree.assess(claimed).verdict == .excluded {
                Label("Der angegebene Erbgang (\(claimed.label)) passt nicht zum Stammbaum.", systemImage: "exclamationmark.triangle.fill")
                    .foregroundStyle(VisualStyle.affected)
                    .font(.callout.weight(.semibold))
            }
            ForEach(pedigree.assessInheritance(), id: \.mode) { a in
                HStack(alignment: .top, spacing: 10) {
                    Image(systemName: icon(a.verdict))
                        .foregroundStyle(color(a.verdict))
                        .font(.title3)
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            Text(a.mode.label).font(.callout.weight(.semibold))
                            Text(a.verdict.label).font(.caption).foregroundStyle(color(a.verdict))
                            if pedigree.claimedMode == a.mode {
                                Text("dargestellt").font(.caption2.weight(.semibold))
                                    .padding(.horizontal, 6).padding(.vertical, 2)
                                    .background(.tint.opacity(0.15), in: Capsule())
                            }
                        }
                        ForEach(a.reasons, id: \.self) { r in
                            Text(r).font(.caption).foregroundStyle(.secondary)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                }
            }
            Text("Annahmen: seltene Erkrankung, volle Penetranz, keine Neumutation.")
                .font(.caption2).foregroundStyle(.tertiary)
        }
    }

    private func icon(_ v: InheritanceAssessment.Verdict) -> String {
        switch v {
        case .compatible: "checkmark.circle.fill"
        case .unlikely: "questionmark.circle.fill"
        case .excluded: "xmark.circle.fill"
        }
    }

    private func color(_ v: InheritanceAssessment.Verdict) -> Color {
        switch v {
        case .compatible: VisualStyle.unaffected
        case .unlikely: VisualStyle.carrier
        case .excluded: VisualStyle.affected
        }
    }
}
