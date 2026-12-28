import GenetikCore
import SwiftUI

/// Bayes-Tabelle, wie sie in der Beratung aufgeschrieben wird. Alle Werte rechnet die App selbst.
struct BayesTableView: View {
    let problem: BayesProblem
    var hideAnswers = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(problem.question).font(.callout).foregroundStyle(.secondary)
            if let r = problem.result() {
                Grid(alignment: .center, horizontalSpacing: 12, verticalSpacing: 0) {
                    GridRow {
                        Text("").gridColumnAlignment(.leading)
                        ForEach(problem.hypotheses.indices, id: \.self) { i in
                            Text(problem.hypotheses[i].label).font(.subheadline.weight(.semibold))
                                .multilineTextAlignment(.center)
                                .padding(.vertical, 10)
                        }
                    }
                    Divider()
                    row("A priori") { i in FractionText(value: problem.hypotheses[i].prior) }
                    ForEach(problem.observations.indices, id: \.self) { o in
                        row("Bedingt: \(problem.observations[o].label)") { i in
                            FractionText(value: problem.observations[o].likelihoods[i])
                        }
                    }
                    row("Gemeinsam", note: "A priori × bedingt") { i in
                        FractionText(value: r.joint[i], hidden: hideAnswers)
                    }
                    row("A posteriori", note: "Gemeinsam ÷ Summe", highlighted: true) { i in
                        FractionText(value: r.posterior[i], hidden: hideAnswers, emphasized: true)
                    }
                }
                .padding(.horizontal, 12)
                .background(.background.secondary, in: RoundedRectangle(cornerRadius: 14))

                if !hideAnswers {
                    let total = r.joint.reduce(Fraction.zero, +)
                    Text("Summe der gemeinsamen Wahrscheinlichkeiten: \(r.joint.map(\.description).joined(separator: " + ")) = \(total.description). A posteriori „\(problem.hypotheses[0].label)“ = \(r.joint[0].description) ÷ \(total.description) = \(r.posterior[0].description) (\(r.posterior[0].percentString)).")
                        .font(.callout)
                        .fixedSize(horizontal: false, vertical: true)
                    if let follow = problem.followUp, let risk = r.followUpRisk {
                        HStack {
                            Text(follow.label).font(.callout.weight(.semibold))
                            Spacer()
                            FractionText(value: risk, emphasized: true)
                        }
                        .padding(12)
                        .background(VisualStyle.carrier.opacity(0.12), in: RoundedRectangle(cornerRadius: 12))
                    }
                }
            } else {
                Label("Die Angaben passen nicht zusammen.", systemImage: "exclamationmark.triangle")
            }
        }
    }

    @ViewBuilder
    private func row<V: View>(_ label: String, note: String? = nil, highlighted: Bool = false,
                              @ViewBuilder value: @escaping (Int) -> V) -> some View {
        GridRow {
            VStack(alignment: .leading, spacing: 1) {
                Text(label).font(highlighted ? .callout.weight(.bold) : .callout)
                    .foregroundStyle(highlighted ? AnyShapeStyle(.tint) : AnyShapeStyle(.primary))
                if let note { Text(note).font(.caption2).foregroundStyle(.secondary) }
            }
            .padding(.vertical, 8)
            .gridColumnAlignment(.leading)
            ForEach(problem.hypotheses.indices, id: \.self) { i in
                value(i).padding(.vertical, 8)
            }
        }
        Divider()
    }
}

/// Kreuzungsschema: Zeilen Mutter, Spalten Vater
struct PunnettView: View {
    let spec: PunnettSpec
    var hideAnswers = false

    var body: some View {
        let grid = spec.grid()
        VStack(alignment: .leading, spacing: 14) {
            Text(spec.mode.label).font(.callout).foregroundStyle(.secondary)
            Grid(horizontalSpacing: 6, verticalSpacing: 6) {
                GridRow {
                    VStack(spacing: 0) {
                        Text("♂ Vater →").font(.caption2)
                        Text("♀ Mutter ↓").font(.caption2)
                    }
                    .foregroundStyle(.secondary)
                    ForEach(spec.father.indices, id: \.self) { i in header(spec.father[i]) }
                }
                ForEach(grid.indices, id: \.self) { r in
                    GridRow {
                        header(spec.mother[r])
                        ForEach(grid[r].indices, id: \.self) { c in cell(grid[r][c]) }
                    }
                }
            }
            if !hideAnswers {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(spec.summary(), id: \.group) { s in
                        HStack(spacing: 6) {
                            Text("\(s.group):").font(.callout.weight(.semibold))
                            Text(s.shares.map { "\($0.1.description) \($0.0.label)" }.joined(separator: ", "))
                                .font(.callout)
                        }
                    }
                }
            }
        }
    }

    private func header(_ allele: String) -> some View {
        Text(allele)
            .font(.title3.weight(.semibold).monospaced())
            .frame(minWidth: 70, minHeight: 44)
    }

    private func cell(_ c: PunnettSpec.Cell) -> some View {
        VStack(spacing: 4) {
            Text(c.genotype).font(.title3.monospaced())
            if !hideAnswers {
                HStack(spacing: 3) {
                    if c.sex == .male { Text("♂") } else if c.sex == .female { Text("♀") }
                    Text(c.phenotype.label)
                }
                .font(.caption.weight(.semibold))
                .foregroundStyle(VisualStyle.color(c.phenotype))
            }
        }
        .frame(minWidth: 110, minHeight: 74)
        .background((hideAnswers ? Color.secondary : VisualStyle.color(c.phenotype)).opacity(0.12),
                    in: RoundedRectangle(cornerRadius: 12))
    }
}

/// Vergleichstabelle
struct ComparisonView: View {
    let table: ComparisonTable
    var hideAnswers = false

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            Grid(alignment: .topLeading, horizontalSpacing: 16, verticalSpacing: 0) {
                GridRow {
                    Text("")
                    ForEach(table.columns.indices, id: \.self) { i in
                        Text(table.columns[i]).font(.headline).padding(.vertical, 10)
                    }
                }
                Divider()
                ForEach(table.rows.indices, id: \.self) { r in
                    let row = table.rows[r]
                    GridRow {
                        Text(row.label).font(.callout.weight(.semibold))
                            .frame(maxWidth: 170, alignment: .leading)
                            .padding(.vertical, 10)
                        ForEach(row.cells.indices, id: \.self) { c in
                            Text(hideAnswers ? "…" : row.cells[c])
                                .font(.callout)
                                .frame(minWidth: 150, maxWidth: 280, alignment: .leading)
                                .fixedSize(horizontal: false, vertical: true)
                                .padding(.vertical, 10)
                        }
                    }
                    Divider()
                }
            }
            .padding(.horizontal, 4)
        }
    }
}

/// Repeat-Bereiche als farbige Leiste, gleich breite Abschnitte mit Grenzwerten
struct RepeatRangesView: View {
    let ranges: RepeatRanges
    var hideAnswers = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("\(ranges.gene) · \(ranges.repeatUnit)-Repeats\(ranges.disease.isEmpty ? "" : " · \(ranges.disease)")")
                .font(.callout).foregroundStyle(.secondary)
            HStack(spacing: 3) {
                ForEach(ranges.ranges.indices, id: \.self) { i in
                    let r = ranges.ranges[i]
                    VStack(spacing: 4) {
                        Text(r.label).font(.headline.monospacedDigit())
                        Text(hideAnswers ? "?" : r.category.label).font(.caption.weight(.semibold))
                            .multilineTextAlignment(.center)
                    }
                    .foregroundStyle(.white)
                    .padding(.vertical, 14)
                    .padding(.horizontal, 6)
                    .frame(maxWidth: .infinity, minHeight: 70)
                    .background(hideAnswers ? Color.gray : VisualStyle.color(r.category))
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 14))
            ForEach(ranges.ranges.indices, id: \.self) { i in
                let r = ranges.ranges[i]
                if let note = r.note, !hideAnswers {
                    Text("\(r.label): \(note)").font(.caption).foregroundStyle(.secondary)
                }
            }
            ForEach(ranges.markers, id: \.self) { m in
                let cat = ranges.category(for: m.value)
                Label("\(m.label): \(m.value) Repeats\(hideAnswers ? "" : cat.map { " → \($0.label)" } ?? "")",
                      systemImage: "arrowtriangle.up.fill")
                    .font(.callout)
                    .foregroundStyle(cat.map { VisualStyle.color($0) } ?? Color.primary)
            }
        }
    }
}
