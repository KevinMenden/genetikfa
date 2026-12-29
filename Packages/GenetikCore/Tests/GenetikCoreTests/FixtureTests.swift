import XCTest
@testable import GenetikCore

/// Gemeinsame Testdaten für die Swift- und die Kotlin-Version (Tests/Fixtures im Repo).
/// Die Kotlin-Tests (android/core) prüfen gegen dieselben Dateien, damit beide gleich rechnen.
/// Neu erzeugen: GENETIKFA_WRITE_FIXTURES=1 swift test --filter FixtureTests
final class FixtureTests: XCTestCase {
    static let dir = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        .deletingLastPathComponent().deletingLastPathComponent().appendingPathComponent("Tests/Fixtures")

    func check(_ name: String, _ value: Any) throws {
        let data = try JSONSerialization.data(withJSONObject: value, options: [.prettyPrinted, .sortedKeys, .withoutEscapingSlashes])
        let url = Self.dir.appendingPathComponent(name)
        if ProcessInfo.processInfo.environment["GENETIKFA_WRITE_FIXTURES"] == "1" {
            try FileManager.default.createDirectory(at: Self.dir, withIntermediateDirectories: true)
            try (data + Data("\n".utf8)).write(to: url)
            return
        }
        let stored = try JSONSerialization.jsonObject(with: Data(contentsOf: url))
        let now = try JSONSerialization.jsonObject(with: data)
        XCTAssertEqual(stored as? NSObject, now as? NSObject, "\(name) weicht ab; bei Absicht neu erzeugen")
    }

    func testVisualExamples() throws {
        var out: [[String: Any]] = []
        for ex in VisualExamples.all {
            var e: [String: Any] = ["id": ex.id]
            e["spec"] = try JSONSerialization.jsonObject(with: ex.spec.jsonData())
            e["problems"] = ex.spec.validate()
            let q = VisualQuiz.question(for: ex.spec)
            e["quiz"] = ["front": q.front, "back": q.back]
            switch ex.spec.content {
            case .pedigree(let p):
                let l = p.layout()
                e["layout"] = Dictionary(uniqueKeysWithValues: l.position.map { ($0.key, [Double($0.value.generation), $0.value.x]) })
                e["couples"] = l.couples.map { ["left": $0.left, "right": $0.right, "children": $0.children] }
                e["assessments"] = p.assessInheritance().map { ["mode": $0.mode.rawValue, "verdict": $0.verdict.label, "reasons": $0.reasons] }
            case .bayes(let b):
                if let r = b.result() {
                    e["result"] = ["combined": r.combinedLikelihood.map(\.description), "joint": r.joint.map(\.description),
                                   "posterior": r.posterior.map(\.description), "followUp": r.followUpRisk?.description ?? NSNull(),
                                   "percent": r.posterior.map(\.percentString)]
                }
            case .punnett(let p):
                e["grid"] = p.grid().map { $0.map { ["genotype": $0.genotype, "sex": $0.sex.rawValue, "phenotype": $0.phenotype.rawValue] } }
            case .flowchart(let f):
                e["levels"] = f.levels().map { $0.map(\.id) }
            case .ideogram(let i):
                e["karyotype"] = i.karyotype ?? NSNull()
                e["derivatives"] = i.derivatives().map { d in
                    ["name": d.name, "centromereOffset": d.centromereOffset,
                     "pieces": d.pieces.map { ["chromosome": $0.chromosome, "start": $0.start, "end": $0.end, "reversed": $0.reversed] }]
                }
                e["spans"] = i.regions.map { r in r.span.map { [$0.lowerBound, $0.upperBound] } ?? [] }
            case .imprinting(let s):
                e["outcomes"] = s.mechanisms.map { m -> [String: Any] in
                    let o = s.outcome(m)
                    return ["label": m.label, "phenotype": o.phenotype, "methylation": o.methylationResult, "risk": o.recurrenceRisk,
                            "active": o.activeCopies]
                }
            case .acmg(let a):
                let r = ACMG.classify(a.criteria)
                e["acmg"] = ["richards": r.richards.rawValue, "rule": r.rule, "points": r.points,
                             "pointsCategory": r.pointsCategory.rawValue, "conflicting": r.conflicting]
            default: break
            }
            out.append(e)
        }
        try check("visual-examples.json", out)
    }

    func testFSRSSequences() throws {
        let fsrs = FSRS()
        let t0 = Date(timeIntervalSince1970: 1_800_000_000)
        let sequences: [[Int]] = [[3, 3, 3, 3, 3], [1, 3, 3, 1, 3, 4], [2, 2, 3, 4, 4], [4, 1, 1, 3, 2, 3], [3, 1, 2, 3, 3, 3, 3]]
        // Wiederholung jeweils bei Fälligkeit plus Verspätung (Tage) aus dieser Liste
        let delays: [Double] = [0, 0.5, 2, 0, 7, 1]
        var out: [[String: Any]] = []
        for seq in sequences {
            var s = MemoryState.new(at: t0)
            var now = t0
            var steps: [[String: Any]] = []
            for (i, r) in seq.enumerated() {
                s = fsrs.schedule(s, rating: Rating(rawValue: r)!, at: now)
                steps.append(["rating": r, "at": now.timeIntervalSince1970, "phase": s.phase.rawValue, "stability": s.stability,
                              "difficulty": s.difficulty, "due": s.due.timeIntervalSince1970, "reps": s.reps, "lapses": s.lapses,
                              "label": IntervalFormatter.short(from: now, to: s.due)])
                now = s.due.addingTimeInterval(delays[i % delays.count] * 86_400)
            }
            out.append(["ratings": seq, "steps": steps])
        }
        try check("fsrs-sequences.json", out)
    }

    func testExportFile() throws {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let book = UUID(uuidString: "11111111-1111-4111-8111-111111111111")!
        let hl = UUID(uuidString: "22222222-2222-4222-8222-222222222222")!
        let card = UUID(uuidString: "33333333-3333-4333-8333-333333333333")!
        let visual = UUID(uuidString: "44444444-4444-4444-8444-444444444444")!
        let anchor = TextAnchor(href: "OEBPS/kap1.xhtml", quote: "50 Prozent", prefix: "Wiederholungsrisiko von ", suffix: ", unabhängig", progression: 0.3)
        let memory = FSRS().schedule(.new(at: now), rating: .good, at: now)
        let spec = String(decoding: try VisualExamples.bayesXLR.jsonData(), as: UTF8.self)
        let export = StudyExport(
            exportedAt: now, appVersion: "0.4.0 (1)",
            books: [.init(id: book, title: DemoBook.title, author: "GenetikFA", epubIdentifier: DemoBook.identifier)],
            highlights: [.init(id: hl, bookID: book, anchor: anchor, chapterTitle: "1 Mendel'sche Erbgänge", color: "yellow",
                               noteText: "Merken!", drawing: nil, createdAt: now, modifiedAt: now)],
            cards: [.init(id: card, bookID: book, highlightID: hl, front: "Risiko AD?", back: "50 %", memory: memory,
                          createdAt: now, modifiedAt: now, visualID: visual)],
            reviews: [.init(id: UUID(uuidString: "55555555-5555-4555-8555-555555555555")!, cardID: card, rating: .good, reviewedAt: now)],
            visuals: [.init(id: visual, title: "Bayes", spec: spec, bookID: nil, highlightID: hl, exampleID: "example.bayes.xlr-carrier",
                            noteText: "", favorite: true, createdAt: now, modifiedAt: now)])
        try check("export-v1.json", try JSONSerialization.jsonObject(with: export.jsonData()))
    }
}
