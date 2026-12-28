import Foundation

/// Stammbaum. Personen verweisen auf ihre Eltern; Generationen und Anordnung berechnet die App.
public struct Pedigree: Codable, Hashable, Sendable {
    public enum Sex: String, Codable, Sendable { case male, female, unknown }

    public struct Person: Codable, Hashable, Sendable, Identifiable {
        public var id: String
        public var sex: Sex
        public var affected: Bool
        /// Heterozygote Anlageträgerin/Anlageträger (Punkt im Symbol)
        public var carrier: Bool
        public var deceased: Bool
        public var proband: Bool
        public var father: String?
        public var mother: String?
        /// Kurzer Text unter dem Symbol, z. B. Alter oder Genotyp
        public var label: String?

        public init(id: String, sex: Sex, affected: Bool = false, carrier: Bool = false, deceased: Bool = false,
                    proband: Bool = false, father: String? = nil, mother: String? = nil, label: String? = nil) {
            self.id = id; self.sex = sex; self.affected = affected; self.carrier = carrier
            self.deceased = deceased; self.proband = proband; self.father = father; self.mother = mother; self.label = label
        }

        enum CodingKeys: String, CodingKey { case id, sex, affected, carrier, deceased, proband, father, mother, label }

        public init(from decoder: Decoder) throws {
            let c = try decoder.container(keyedBy: CodingKeys.self)
            id = try c.decode(String.self, forKey: .id)
            sex = (try? c.decode(Sex.self, forKey: .sex)) ?? .unknown
            affected = try c.decodeIfPresent(Bool.self, forKey: .affected) ?? false
            carrier = try c.decodeIfPresent(Bool.self, forKey: .carrier) ?? false
            deceased = try c.decodeIfPresent(Bool.self, forKey: .deceased) ?? false
            proband = try c.decodeIfPresent(Bool.self, forKey: .proband) ?? false
            father = try c.decodeIfPresent(String.self, forKey: .father)
            mother = try c.decodeIfPresent(String.self, forKey: .mother)
            label = try c.decodeIfPresent(String.self, forKey: .label)
        }
    }

    public var people: [Person]
    /// Paare ohne gemeinsame Kinder im Stammbaum (Paare mit Kindern ergeben sich aus den Eltern)
    public var partners: [[String]]
    /// Erbgang, den die Darstellung zeigen soll (optional, wird gegen den Stammbaum geprüft)
    public var claimedMode: InheritanceMode?

    public init(people: [Person], partners: [[String]] = [], claimedMode: InheritanceMode? = nil) {
        self.people = people; self.partners = partners; self.claimedMode = claimedMode
    }

    enum CodingKeys: String, CodingKey { case people, partners, claimedMode }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        people = try c.decode([Person].self, forKey: .people)
        partners = try c.decodeIfPresent([[String]].self, forKey: .partners) ?? []
        claimedMode = try? c.decodeIfPresent(InheritanceMode.self, forKey: .claimedMode)
    }

    public func person(_ id: String?) -> Person? {
        guard let id else { return nil }
        return people.first { $0.id == id }
    }

    public func children(of id: String) -> [Person] {
        people.filter { $0.father == id || $0.mother == id }
    }

    // MARK: Prüfung

    public func validate() -> [String] {
        var problems: [String] = []
        if people.isEmpty { return ["Der Stammbaum enthält keine Personen."] }
        var seen = Set<String>()
        for p in people where !seen.insert(p.id).inserted { problems.append("Person „\(p.id)“ kommt doppelt vor.") }
        let ids = Set(people.map(\.id))
        for p in people {
            if let f = p.father {
                if !ids.contains(f) { problems.append("Vater „\(f)“ von „\(p.id)“ fehlt.") }
                else if person(f)?.sex == .female { problems.append("Vater „\(f)“ von „\(p.id)“ ist weiblich.") }
            }
            if let m = p.mother {
                if !ids.contains(m) { problems.append("Mutter „\(m)“ von „\(p.id)“ fehlt.") }
                else if person(m)?.sex == .male { problems.append("Mutter „\(m)“ von „\(p.id)“ ist männlich.") }
            }
            if (p.father == nil) != (p.mother == nil) {
                problems.append("„\(p.id)“ hat nur einen Elternteil; bitte beide angeben.")
            }
            if p.affected && p.carrier { problems.append("„\(p.id)“ ist zugleich betroffen und Anlageträger.") }
        }
        for pair in partners {
            if pair.count != 2 { problems.append("Ein Paar muss genau zwei Personen haben."); continue }
            for id in pair where !ids.contains(id) { problems.append("Partner „\(id)“ fehlt.") }
        }
        if people.filter(\.proband).count > 1 { problems.append("Mehr als ein Indexpatient markiert.") }
        if hasCycle() { problems.append("Der Stammbaum enthält einen Kreis (jemand ist sein eigener Vorfahr).") }
        return problems
    }

    private func hasCycle() -> Bool {
        var state: [String: Int] = [:] // 1 = in Arbeit, 2 = fertig
        func visit(_ id: String) -> Bool {
            if state[id] == 1 { return true }
            if state[id] == 2 { return false }
            state[id] = 1
            if let p = person(id) {
                for parent in [p.father, p.mother].compactMap({ $0 }) where visit(parent) { return true }
            }
            state[id] = 2
            return false
        }
        return people.contains { visit($0.id) }
    }

    // MARK: Anordnung

    /// Paar mit Kindern oder ohne
    public struct Couple: Hashable, Sendable {
        public var left: String
        public var right: String
        public var children: [String]
    }

    public struct Layout: Sendable {
        /// Generation (0 = oben) und Position in der Reihe, je Person
        public var position: [String: (generation: Int, x: Double)]
        public var couples: [Couple]
        public var generationCount: Int
        public var width: Double
    }

    /// Ordnet Personen in Generationen an. Eingeheiratete Partner stehen neben ihrem Partner,
    /// Geschwister in Reihenfolge der Eingabe, Kinder mittig unter den Eltern.
    public func layout() -> Layout {
        guard validate().filter({ $0.contains("Kreis") || $0.contains("doppelt") }).isEmpty else {
            return Layout(position: [:], couples: [], generationCount: 0, width: 0)
        }
        // Paare sammeln
        var couples: [Couple] = []
        func coupleIndex(_ a: String, _ b: String) -> Int {
            if let i = couples.firstIndex(where: { Set([$0.left, $0.right]) == Set([a, b]) }) { return i }
            // Mann links, wenn bekannt
            let left = person(b)?.sex == .male && person(a)?.sex != .male ? b : a
            couples.append(Couple(left: left, right: left == a ? b : a, children: []))
            return couples.count - 1
        }
        for p in people {
            if let f = p.father, let m = p.mother {
                couples[coupleIndex(f, m)].children.append(p.id)
            }
        }
        for pair in partners where pair.count == 2 { _ = coupleIndex(pair[0], pair[1]) }

        // Generationen: Kinder eine unter dem tieferen Elternteil; Partner auf gleiche Höhe
        var gen: [String: Int] = [:]
        for p in people { gen[p.id] = 0 }
        for _ in 0..<(people.count * 2 + 2) {
            var changed = false
            for p in people {
                let parentGen = [p.father, p.mother].compactMap { $0 }.compactMap { gen[$0] }.max()
                if let pg = parentGen, gen[p.id]! < pg + 1 { gen[p.id] = pg + 1; changed = true }
            }
            for c in couples {
                let g = max(gen[c.left] ?? 0, gen[c.right] ?? 0)
                for id in [c.left, c.right] where gen[id] != g {
                    // Nur Personen ohne eigene Eltern im Stammbaum dürfen nach unten rutschen
                    if person(id)?.father == nil { gen[id] = g; changed = true }
                }
            }
            if !changed { break }
        }

        // Reihenfolge: Tiefensuche ab den Gründern, Geschwister in Eingabereihenfolge
        let generationCount = (gen.values.max() ?? 0) + 1
        var rows: [[String]] = Array(repeating: [], count: generationCount)
        var placed = Set<String>()
        func place(_ id: String) {
            guard !placed.contains(id), let g = gen[id] else { return }
            placed.insert(id)
            rows[g].append(id)
            // Partner direkt daneben
            for c in couples where c.left == id || c.right == id {
                let other = c.left == id ? c.right : c.left
                if !placed.contains(other), person(other)?.father == nil, gen[other] == g {
                    placed.insert(other)
                    rows[g].append(other)
                }
            }
            for c in couples where c.left == id || c.right == id {
                for child in c.children { place(child) }
            }
        }
        for p in people where p.father == nil { place(p.id) }
        for p in people { place(p.id) }

        // x-Positionen: erst gleichmäßig, dann Kinder unter Eltern zentrieren (von oben nach unten),
        // Überlappungen nach rechts auflösen
        var x: [String: Double] = [:]
        for row in rows { for (i, id) in row.enumerated() { x[id] = Double(i) } }
        for g in 1..<max(generationCount, 1) {
            var cursor = -Double.infinity
            var row = rows[g]
            // Wunschposition: Mitte der Eltern, Geschwister nebeneinander
            var desired: [String: Double] = [:]
            for c in couples where !c.children.isEmpty && c.children.allSatisfy({ gen[$0] == g }) {
                let mid = ((x[c.left] ?? 0) + (x[c.right] ?? 0)) / 2
                let start = mid - Double(c.children.count - 1) / 2
                for (i, child) in c.children.enumerated() { desired[child] = start + Double(i) }
            }
            for (i, id) in row.enumerated() {
                var want = desired[id] ?? (x[id] ?? Double(i))
                // eingeheiratete Partner: rechts neben dem vorherigen
                if desired[id] == nil, i > 0 { want = cursor + 1 }
                let pos = max(want, cursor + 1)
                x[id] = pos
                cursor = pos
            }
            row.sort { (x[$0] ?? 0) < (x[$1] ?? 0) }
            rows[g] = row
        }
        // Eltern über breiten Geschwisterreihen: Eltern auf die Mitte ihrer Kinder schieben, wenn Platz
        for g in stride(from: generationCount - 2, through: 0, by: -1) {
            var cursor = -Double.infinity
            for id in rows[g] {
                if let c = couples.first(where: { ($0.left == id) && !$0.children.isEmpty }) {
                    let kids = c.children.compactMap { x[$0] }
                    let mid = (kids.min()! + kids.max()!) / 2
                    let leftWant = max(mid - 0.5, cursor + 1)
                    if leftWant > (x[id] ?? 0) {
                        let shift = leftWant - (x[id] ?? 0)
                        // ganze Reihe ab hier verschieben, damit nichts überlappt
                        var after = false
                        for other in rows[g] {
                            if other == id { after = true }
                            if after { x[other] = (x[other] ?? 0) + shift }
                        }
                    }
                }
                cursor = x[id] ?? cursor
            }
        }
        let minX = x.values.min() ?? 0
        for k in x.keys { x[k]! -= minX }
        var position: [String: (generation: Int, x: Double)] = [:]
        for p in people { position[p.id] = (gen[p.id] ?? 0, x[p.id] ?? 0) }
        return Layout(position: position, couples: couples, generationCount: generationCount,
                      width: (x.values.max() ?? 0) + 1)
    }
}

// MARK: Erbgänge

public enum InheritanceMode: String, Codable, CaseIterable, Sendable {
    case autosomalDominant = "AD"
    case autosomalRecessive = "AR"
    case xLinkedDominant = "XLD"
    case xLinkedRecessive = "XLR"
    case mitochondrial = "MT"

    public var label: String {
        switch self {
        case .autosomalDominant: "Autosomal-dominant"
        case .autosomalRecessive: "Autosomal-rezessiv"
        case .xLinkedDominant: "X-chromosomal-dominant"
        case .xLinkedRecessive: "X-chromosomal-rezessiv"
        case .mitochondrial: "Mitochondrial"
        }
    }
}

public struct InheritanceAssessment: Hashable, Sendable {
    public enum Verdict: Int, Comparable, Sendable {
        case excluded = 0, unlikely = 1, compatible = 2
        public static func < (a: Verdict, b: Verdict) -> Bool { a.rawValue < b.rawValue }
        public var label: String {
            switch self {
            case .compatible: "passt"
            case .unlikely: "unwahrscheinlich"
            case .excluded: "ausgeschlossen"
            }
        }
    }
    public var mode: InheritanceMode
    public var verdict: Verdict
    /// Begründungen, bezogen auf Personen im Stammbaum
    public var reasons: [String]
}

extension Pedigree {
    /// Prüft jeden Erbgang gegen den Stammbaum. Annahmen: seltene Erkrankung, volle Penetranz,
    /// keine Neumutation. Abweichungen davon führen zu „unwahrscheinlich“, nicht zu „ausgeschlossen“.
    public func assessInheritance() -> [InheritanceAssessment] {
        InheritanceMode.allCases.map(assess)
    }

    private func name(_ p: Person) -> String { p.label.map { "\(p.id) (\($0))" } ?? p.id }

    public func assess(_ mode: InheritanceMode) -> InheritanceAssessment {
        var excluded: [String] = []
        var unlikely: [String] = []
        let affected = people.filter(\.affected)
        if affected.isEmpty {
            return .init(mode: mode, verdict: .compatible, reasons: ["Niemand ist als betroffen markiert."])
        }

        for child in people {
            guard let f = person(child.father), let m = person(child.mother) else { continue }
            let c = name(child)
            switch mode {
            case .autosomalDominant:
                if child.affected && !f.affected && !m.affected {
                    unlikely.append("\(c) ist betroffen, beide Eltern nicht (nur mit Neumutation oder reduzierter Penetranz).")
                }
            case .autosomalRecessive:
                if !child.affected && f.affected && m.affected {
                    excluded.append("\(c) ist gesund, obwohl beide Eltern betroffen sind.")
                }
                if child.affected && (f.affected != m.affected) {
                    let healthy = f.affected ? m : f
                    if !healthy.carrier {
                        unlikely.append("\(c) ist betroffen; dann müsste der gesunde Elternteil \(name(healthy)) Anlageträger sein (Pseudodominanz).")
                    }
                }
            case .xLinkedDominant:
                if f.affected && child.sex == .female && !child.affected {
                    excluded.append("Tochter \(c) eines betroffenen Vaters ist gesund (er gibt sein X an alle Töchter).")
                }
                if f.affected && !m.affected && child.sex == .male && child.affected {
                    excluded.append("Sohn \(c) ist betroffen, nur der Vater ist betroffen (Vater-Sohn-Weitergabe).")
                }
                if child.affected && !f.affected && !m.affected {
                    unlikely.append("\(c) ist betroffen, beide Eltern nicht (nur mit Neumutation).")
                }
            case .xLinkedRecessive:
                if child.sex == .female && child.affected && !f.affected {
                    excluded.append("Tochter \(c) ist betroffen, ihr Vater \(name(f)) nicht.")
                }
                if m.affected && child.sex == .male && !child.affected {
                    excluded.append("Sohn \(c) einer betroffenen Mutter ist gesund.")
                }
                if child.sex == .male && child.affected && f.affected && !m.affected && !m.carrier {
                    unlikely.append("\(c) ist betroffen wie sein Vater; X-chromosomal geht das nur über die Mutter \(name(m)), die dann Anlageträgerin sein müsste.")
                }
            case .mitochondrial:
                if child.affected && !m.affected {
                    unlikely.append("\(c) ist betroffen, die Mutter \(name(m)) nicht (nur bei geringer Heteroplasmie der Mutter).")
                }
                if f.affected && !m.affected && child.affected {
                    excluded.append("Weitergabe vom Vater \(name(f)) an \(c): Mitochondrien werden nur mütterlich vererbt.")
                }
            }
        }

        // Geschlechterverteilung bei X-chromosomal-rezessiv
        if mode == .xLinkedRecessive {
            let females = affected.filter { $0.sex == .female }.count
            let males = affected.filter { $0.sex == .male }.count
            if females > males {
                unlikely.append("Mehr betroffene Frauen als Männer; bei X-rezessiv sind fast nur Männer betroffen.")
            }
        }
        if mode == .autosomalRecessive {
            let affectedGenerations = Set(affected.compactMap { layout().position[$0.id]?.generation })
            if affectedGenerations.count >= 3 {
                unlikely.append("Betroffene in \(affectedGenerations.count) Generationen; autosomal-rezessiv tritt meist nur in einer Geschwisterschaft auf.")
            }
        }

        // Mitochondrial: alle Kinder einer betroffenen Mutter sind (variabel) betroffen – kein Ausschluss, nur Hinweis
        if !excluded.isEmpty { return .init(mode: mode, verdict: .excluded, reasons: excluded + unlikely) }
        if !unlikely.isEmpty { return .init(mode: mode, verdict: .unlikely, reasons: unlikely) }
        return .init(mode: mode, verdict: .compatible, reasons: ["Keine Widersprüche im Stammbaum."])
    }
}
