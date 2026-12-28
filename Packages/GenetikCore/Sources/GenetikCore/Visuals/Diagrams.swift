import Foundation

/// Ablaufdiagramm, z. B. Diagnostikpfad. Knoten werden in Ebenen angeordnet.
public struct Flowchart: Codable, Hashable, Sendable {
    public enum Style: String, Codable, Sendable { case start, step, decision, result }

    public struct Node: Codable, Hashable, Sendable, Identifiable {
        public var id: String
        public var text: String
        public var style: Style
        public init(id: String, text: String, style: Style = .step) { self.id = id; self.text = text; self.style = style }
        enum CodingKeys: String, CodingKey { case id, text, style }
        public init(from decoder: Decoder) throws {
            let c = try decoder.container(keyedBy: CodingKeys.self)
            id = try c.decode(String.self, forKey: .id)
            text = try c.decode(String.self, forKey: .text)
            style = (try? c.decode(Style.self, forKey: .style)) ?? .step
        }
    }

    public struct Edge: Codable, Hashable, Sendable {
        public var from: String
        public var to: String
        public var label: String?
        public init(from: String, to: String, label: String? = nil) { self.from = from; self.to = to; self.label = label }
    }

    public var nodes: [Node]
    public var edges: [Edge]

    public init(nodes: [Node], edges: [Edge]) { self.nodes = nodes; self.edges = edges }

    public func validate() -> [String] {
        var p: [String] = []
        if nodes.isEmpty { p.append("Das Ablaufdiagramm hat keine Schritte.") }
        var seen = Set<String>()
        for n in nodes where !seen.insert(n.id).inserted { p.append("Schritt „\(n.id)“ kommt doppelt vor.") }
        for e in edges {
            if !seen.contains(e.from) { p.append("Pfeil von unbekanntem Schritt „\(e.from)“.") }
            if !seen.contains(e.to) { p.append("Pfeil zu unbekanntem Schritt „\(e.to)“.") }
        }
        return p
    }

    /// Ebene je Knoten (längster Weg ab einem Startknoten; Rückwärtspfeile werden ignoriert)
    public func levels() -> [[Node]] {
        let ids = nodes.map(\.id)
        var level: [String: Int] = [:]
        let incoming = Dictionary(grouping: edges, by: \.to)
        var visiting = Set<String>()
        func depth(_ id: String) -> Int {
            if let l = level[id] { return l }
            if visiting.contains(id) { return 0 }
            visiting.insert(id)
            let parents = (incoming[id] ?? []).map(\.from).filter { ids.contains($0) }
            let d = parents.map { depth($0) + 1 }.max() ?? 0
            visiting.remove(id)
            level[id] = d
            return d
        }
        for id in ids { _ = depth(id) }
        let maxLevel = level.values.max() ?? -1
        guard maxLevel >= 0 else { return [] }
        return (0...maxLevel).map { l in nodes.filter { level[$0.id] == l } }
    }
}

/// Vergleichstabelle, z. B. Prader-Willi vs. Angelman.
public struct ComparisonTable: Codable, Hashable, Sendable {
    public struct Row: Codable, Hashable, Sendable {
        public var label: String
        public var cells: [String]
        public init(label: String, cells: [String]) { self.label = label; self.cells = cells }
    }
    public var columns: [String]
    public var rows: [Row]

    public init(columns: [String], rows: [Row]) { self.columns = columns; self.rows = rows }

    public func validate() -> [String] {
        var p: [String] = []
        if columns.count < 2 { p.append("Ein Vergleich braucht mindestens zwei Spalten.") }
        for r in rows where r.cells.count != columns.count {
            p.append("Zeile „\(r.label)“ hat \(r.cells.count) statt \(columns.count) Einträge.")
        }
        return p
    }
}

/// Repeat-Bereiche einer Repeat-Erkrankung, z. B. HTT CAG.
public struct RepeatRanges: Codable, Hashable, Sendable {
    public enum Category: String, Codable, Sendable {
        case normal, intermediate, reducedPenetrance, premutation, fullPenetrance, fullMutation
        public var label: String {
            switch self {
            case .normal: "normal"
            case .intermediate: "Grauzone"
            case .reducedPenetrance: "reduzierte Penetranz"
            case .premutation: "Prämutation"
            case .fullPenetrance: "volle Penetranz"
            case .fullMutation: "Vollmutation"
            }
        }
    }

    public struct Range: Codable, Hashable, Sendable {
        public var min: Int
        /// nil = nach oben offen
        public var max: Int?
        public var category: Category
        public var note: String?
        public init(min: Int, max: Int?, category: Category, note: String? = nil) {
            self.min = min; self.max = max; self.category = category; self.note = note
        }
        public var label: String { max.map { min == $0 ? "\(min)" : "\(min)–\($0)" } ?? "≥ \(min)" }
    }

    public struct Marker: Codable, Hashable, Sendable {
        public var label: String
        public var value: Int
        public init(label: String, value: Int) { self.label = label; self.value = value }
    }

    public var gene: String
    public var repeatUnit: String
    public var disease: String
    public var ranges: [Range]
    /// z. B. Messwerte eines Falls
    public var markers: [Marker]

    public init(gene: String, repeatUnit: String, disease: String, ranges: [Range], markers: [Marker] = []) {
        self.gene = gene; self.repeatUnit = repeatUnit; self.disease = disease; self.ranges = ranges; self.markers = markers
    }

    enum CodingKeys: String, CodingKey { case gene, repeatUnit, disease, ranges, markers }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        gene = try c.decode(String.self, forKey: .gene)
        repeatUnit = try c.decode(String.self, forKey: .repeatUnit)
        disease = try c.decodeIfPresent(String.self, forKey: .disease) ?? ""
        ranges = try c.decode([Range].self, forKey: .ranges)
        markers = try c.decodeIfPresent([Marker].self, forKey: .markers) ?? []
    }

    public func validate() -> [String] {
        var p: [String] = []
        if ranges.isEmpty { p.append("Keine Bereiche angegeben.") }
        for (i, r) in ranges.enumerated() {
            if let m = r.max, m < r.min { p.append("Bereich \(r.label) endet vor seinem Anfang.") }
            if r.max == nil && i != ranges.count - 1 { p.append("Nur der letzte Bereich darf nach oben offen sein.") }
            if i > 0, let prevMax = ranges[i - 1].max, r.min != prevMax + 1 {
                p.append(r.min <= prevMax ? "Bereiche \(ranges[i - 1].label) und \(r.label) überlappen."
                                          : "Lücke zwischen \(ranges[i - 1].label) und \(r.label).")
            }
        }
        return p
    }

    public func category(for value: Int) -> Category? {
        ranges.first { value >= $0.min && value <= ($0.max ?? Int.max) }?.category
    }
}
