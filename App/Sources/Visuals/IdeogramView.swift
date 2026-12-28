import GenetikCore
import SwiftUI

/// Chromosomen-Ideogramm mit Banden, markierten Regionen und Derivaten bei Translokationen
struct IdeogramView: View {
    let spec: IdeogramSpec
    var hideAnswers = false

    private struct Column: Identifiable {
        var id: String { name }
        var name: String
        var pieces: [IdeogramSpec.Piece]
        var centromere: Int
        var isDerivative: Bool
    }

    private var columns: [Column] {
        var cols = spec.shownChromosomes.filter(Cytobands.isValid).map { c in
            Column(name: c, pieces: [.init(chromosome: c, start: 0, end: Cytobands.length(c), reversed: false)],
                   centromere: Cytobands.centromere(c), isDerivative: false)
        }
        if !hideAnswers {
            cols += spec.derivatives().map { Column(name: $0.name, pieces: $0.pieces, centromere: $0.centromereOffset, isDerivative: true) }
        }
        return cols
    }

    /// Farbe je beteiligtem Chromosom in Derivaten
    private func tint(_ chromosome: String) -> Color {
        guard let t = spec.translocation else { return .clear }
        return chromosome == IdeogramSpecNames.normalize(t.chromosomeA) ? Color.blue : Color.orange
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            if let k = spec.karyotype {
                HStack(spacing: 8) {
                    Text("Karyotyp des Trägers").font(.callout).foregroundStyle(.secondary)
                    Text(hideAnswers ? "?" : k).font(.callout.monospaced().weight(.semibold))
                }
            }
            let cols = columns
            let maxLen = cols.map { c in c.pieces.reduce(0) { $0 + $1.length } }.max() ?? 1
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 26) {
                    ForEach(cols) { col in
                        let len = col.pieces.reduce(0) { $0 + $1.length }
                        let height = max(80, 380 * CGFloat(len) / CGFloat(maxLen))
                        let regions = col.isDerivative ? [] : spec.regions.filter { IdeogramSpecNames.normalize($0.chromosome) == col.name }
                        VStack(spacing: 8) {
                            ChromosomeCanvas(pieces: col.pieces, centromere: col.centromere, regions: regions,
                                             breakpoints: col.isDerivative ? [] : breakpoints(for: col.name),
                                             tint: col.isDerivative ? tint : nil, hideLabels: hideAnswers)
                                .frame(width: regions.isEmpty ? 110 : 200, height: height + 20)
                            Text(col.isDerivative ? col.name : "Chr. \(col.name)")
                                .font(.callout.weight(.semibold))
                        }
                    }
                }
                .padding(.vertical, 4)
            }
            if spec.translocation != nil && !hideAnswers {
                HStack(spacing: 14) {
                    if let t = spec.translocation {
                        legend(.blue, "Anteil Chr. \(IdeogramSpecNames.normalize(t.chromosomeA))")
                        legend(.orange, "Anteil Chr. \(IdeogramSpecNames.normalize(t.chromosomeB))")
                    }
                }
                .font(.caption).foregroundStyle(.secondary)
            }
            Text("Banden nach ISCN (ca. 400 Banden, GRCh38), vereinfacht.").font(.caption2).foregroundStyle(.tertiary)
        }
    }

    private func breakpoints(for chromosome: String) -> [String] {
        guard let t = spec.translocation, t.kind == .reciprocal else { return [] }
        var list: [String] = []
        if IdeogramSpecNames.normalize(t.chromosomeA) == chromosome { list.append(t.breakpointA) }
        if IdeogramSpecNames.normalize(t.chromosomeB) == chromosome { list.append(t.breakpointB) }
        return list
    }

    private func legend(_ c: Color, _ text: String) -> some View {
        HStack(spacing: 5) {
            RoundedRectangle(cornerRadius: 3).fill(c.opacity(0.45)).frame(width: 14, height: 10)
            Text(text)
        }
    }
}

enum IdeogramSpecNames {
    static func normalize(_ s: String) -> String {
        var t = s.trimmingCharacters(in: .whitespaces)
        if t.lowercased().hasPrefix("chr") { t.removeFirst(3) }
        return t.uppercased() == "X" || t.uppercased() == "Y" ? t.uppercased() : t
    }
}

/// Zeichnet ein Chromosom (oder Derivat) aus Stücken, oben = pter
struct ChromosomeCanvas: View {
    let pieces: [IdeogramSpec.Piece]
    let centromere: Int
    var regions: [IdeogramSpec.Region] = []
    var breakpoints: [String] = []
    var tint: ((String) -> Color)?
    var hideLabels = false

    private let barWidth: CGFloat = 24

    var body: some View {
        Canvas { ctx, size in
            let total = CGFloat(pieces.reduce(0) { $0 + $1.length })
            guard total > 0 else { return }
            let top: CGFloat = 10
            let h = size.height - 20
            let x0: CGFloat = 46
            func y(_ offset: Int) -> CGFloat { top + h * CGFloat(offset) / total }

            let cenY = y(centromere)
            let outline = Path { p in
                p.addRoundedRect(in: CGRect(x: x0, y: top, width: barWidth, height: max(cenY - top, 1)),
                                 cornerSize: CGSize(width: barWidth / 2.2, height: barWidth / 2.2))
                p.addRoundedRect(in: CGRect(x: x0, y: cenY, width: barWidth, height: max(top + h - cenY, 1)),
                                 cornerSize: CGSize(width: barWidth / 2.2, height: barWidth / 2.2))
            }
            var inner = ctx
            inner.clip(to: outline)
            var cursor = 0
            for piece in pieces {
                for band in Cytobands.bands[piece.chromosome] ?? [] {
                    let s = max(band.start, piece.start), e = min(band.end, piece.end)
                    guard e > s else { continue }
                    let a = piece.reversed ? piece.end - e : s - piece.start
                    let b = piece.reversed ? piece.end - s : e - piece.start
                    let rect = CGRect(x: x0, y: y(cursor + a), width: barWidth, height: max(y(cursor + b) - y(cursor + a), 0.5))
                    inner.fill(Path(rect), with: .color(Self.color(band.stain)))
                }
                if let tint {
                    let rect = CGRect(x: x0, y: y(cursor), width: barWidth, height: y(cursor + piece.length) - y(cursor))
                    inner.fill(Path(rect), with: .color(tint(piece.chromosome).opacity(0.35)))
                }
                cursor += piece.length
            }
            ctx.stroke(outline, with: .color(.primary.opacity(0.7)), lineWidth: 1)

            // p/q
            ctx.draw(Text("p").font(.caption2).foregroundStyle(.secondary), at: CGPoint(x: x0 - 30, y: (top + cenY) / 2))
            ctx.draw(Text("q").font(.caption2).foregroundStyle(.secondary), at: CGPoint(x: x0 - 30, y: (cenY + top + h) / 2))

            // Regionen rechts als Klammer
            guard pieces.count == 1, let chr = pieces.first?.chromosome else { return }
            for r in regions {
                guard let span = r.span else { continue }
                let y1 = y(span.lowerBound), y2 = max(y(span.upperBound), y1 + 3)
                let color = Self.regionColor(r.kind)
                let bx = x0 + barWidth + 6
                var bracket = Path()
                bracket.move(to: CGPoint(x: bx, y: y1)); bracket.addLine(to: CGPoint(x: bx + 6, y: y1))
                bracket.addLine(to: CGPoint(x: bx + 6, y: y2)); bracket.addLine(to: CGPoint(x: bx, y: y2))
                ctx.stroke(bracket, with: .color(color), lineWidth: 2.5)
                ctx.fill(Path(CGRect(x: x0, y: y1, width: barWidth, height: y2 - y1)), with: .color(color.opacity(0.35)))
                if !hideLabels {
                    ctx.draw(Text(r.label).font(.caption.weight(.semibold)).foregroundStyle(color),
                             at: CGPoint(x: bx + 12, y: (y1 + y2) / 2 - 7), anchor: .leading)
                    let bandText = "\(r.from)\(r.to.map { $0 == r.from ? "" : "–\($0)" } ?? "")"
                    ctx.draw(Text(bandText).font(.caption2).foregroundStyle(.secondary),
                             at: CGPoint(x: bx + 12, y: (y1 + y2) / 2 + 8), anchor: .leading)
                }
            }
            // Bruchpunkte links als Pfeil
            for bp in breakpoints {
                guard let r = Cytobands.range(bp, on: chr) else { continue }
                let q = bp.lowercased().contains("q")
                let yy = y(q ? r.lowerBound : r.upperBound)
                var a = Path()
                a.move(to: CGPoint(x: x0 - 14, y: yy)); a.addLine(to: CGPoint(x: x0 - 2, y: yy))
                ctx.stroke(a, with: .color(VisualStyle.affected), lineWidth: 2)
                ctx.draw(Text(bp).font(.caption2.weight(.semibold)).foregroundStyle(VisualStyle.affected),
                         at: CGPoint(x: x0 - 16, y: yy), anchor: .trailing)
            }
        }
    }

    static func color(_ stain: String) -> Color {
        switch stain {
        case "gneg": Color(white: 0.97)
        case "gpos25": Color(white: 0.78)
        case "gpos50": Color(white: 0.6)
        case "gpos75": Color(white: 0.42)
        case "gpos100": Color(white: 0.22)
        case "acen": Color(red: 0.75, green: 0.35, blue: 0.35)
        case "gvar": Color(red: 0.65, green: 0.75, blue: 0.85)
        case "stalk": Color(red: 0.8, green: 0.85, blue: 0.9)
        default: Color(white: 0.85)
        }
    }

    static func regionColor(_ kind: IdeogramSpec.RegionKind) -> Color {
        switch kind {
        case .deletion: VisualStyle.affected
        case .duplication: Color.blue
        case .imprinted: Color.purple
        case .gene: VisualStyle.unaffected
        case .other: VisualStyle.carrier
        }
    }
}
