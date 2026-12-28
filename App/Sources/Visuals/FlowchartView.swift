import GenetikCore
import SwiftUI

/// Ablaufdiagramm: Ebenen untereinander, Pfeile über die Rahmen der Schritte
struct FlowchartView: View {
    let chart: Flowchart

    private struct BoundsKey: PreferenceKey {
        static var defaultValue: [String: Anchor<CGRect>] { [:] }
        static func reduce(value: inout [String: Anchor<CGRect>], nextValue: () -> [String: Anchor<CGRect>]) {
            value.merge(nextValue()) { $1 }
        }
    }

    var body: some View {
        VStack(spacing: 34) {
            ForEach(Array(chart.levels().enumerated()), id: \.offset) { _, level in
                HStack(alignment: .top, spacing: 18) {
                    ForEach(level) { node in
                        box(node)
                            .anchorPreference(key: BoundsKey.self, value: .bounds) { [node.id: $0] }
                    }
                }
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 6)
        .overlayPreferenceValue(BoundsKey.self) { anchors in
            GeometryReader { proxy in
                ZStack {
                    ForEach(chart.edges.indices, id: \.self) { i in
                        let e = chart.edges[i]
                        if let a = anchors[e.from].map({ proxy[$0] }), let b = anchors[e.to].map({ proxy[$0] }) {
                            arrow(from: a, to: b)
                                .stroke(.secondary, style: StrokeStyle(lineWidth: 1.5, lineCap: .round, lineJoin: .round))
                            if let label = e.label, !label.isEmpty {
                                Text(label)
                                    .font(.caption.weight(.semibold))
                                    .padding(.horizontal, 6).padding(.vertical, 2)
                                    .background(.background, in: Capsule())
                                    .position(x: (a.midX + b.midX) / 2, y: (a.maxY + b.minY) / 2)
                            }
                        }
                    }
                }
            }
            .allowsHitTesting(false)
        }
    }

    private func box(_ node: Flowchart.Node) -> some View {
        let color: Color = switch node.style {
        case .start: .accentColor
        case .step: .secondary
        case .decision: VisualStyle.carrier
        case .result: VisualStyle.unaffected
        }
        return HStack(spacing: 6) {
            if node.style == .decision { Image(systemName: "questionmark.diamond") }
            Text(node.text).multilineTextAlignment(.center)
        }
        .font(.callout.weight(node.style == .step ? .regular : .semibold))
        .padding(.horizontal, 14).padding(.vertical, 10)
        .frame(minWidth: 120, maxWidth: 240)
        .background(color.opacity(node.style == .step ? 0.08 : 0.16),
                    in: RoundedRectangle(cornerRadius: node.style == .start ? 22 : 10))
        .overlay(RoundedRectangle(cornerRadius: node.style == .start ? 22 : 10).strokeBorder(color.opacity(0.7), lineWidth: 1.2))
    }

    private func arrow(from a: CGRect, to b: CGRect) -> Path {
        var p = Path()
        let down = b.minY > a.maxY
        let start = down ? CGPoint(x: a.midX, y: a.maxY) : CGPoint(x: a.maxX, y: a.midY)
        let end = down ? CGPoint(x: b.midX, y: b.minY - 2) : CGPoint(x: b.maxX, y: b.midY)
        p.move(to: start)
        if down {
            let midY = (start.y + end.y) / 2
            p.addCurve(to: end, control1: CGPoint(x: start.x, y: midY), control2: CGPoint(x: end.x, y: midY))
        } else {
            let out = max(a.maxX, b.maxX) + 30
            p.addCurve(to: end, control1: CGPoint(x: out, y: start.y), control2: CGPoint(x: out, y: end.y))
        }
        // Pfeilspitze
        let angle = down ? CGFloat.pi / 2 : CGFloat.pi
        let size: CGFloat = 7
        for delta in [-0.45, 0.45] {
            p.move(to: end)
            p.addLine(to: CGPoint(x: end.x - size * cos(angle + delta), y: end.y - size * sin(angle + delta)))
        }
        return p
    }
}
