import XCTest
@testable import GenetikCore

final class FractionTests: XCTestCase {
    func testArithmetic() {
        XCTAssertEqual(Fraction(2, 4), Fraction(1, 2))
        XCTAssertEqual(Fraction(1, 2) + Fraction(1, 3), Fraction(5, 6))
        XCTAssertEqual(Fraction(2, 3) * Fraction(3, 4), Fraction(1, 2))
        XCTAssertEqual(Fraction(1, 8) / Fraction(5, 8), Fraction(1, 5))
        XCTAssertEqual(Fraction(1, -2), Fraction(-1, 2))
        XCTAssertTrue(Fraction(1, 3) < Fraction(1, 2))
    }

    func testParsing() throws {
        XCTAssertEqual(Fraction(string: "1/4"), Fraction(1, 4))
        XCTAssertEqual(Fraction(string: "0,25"), Fraction(1, 4))
        XCTAssertEqual(Fraction(string: "25 %"), Fraction(1, 4))
        XCTAssertEqual(Fraction(string: "0.3333333333"), Fraction(1, 3))
        XCTAssertNil(Fraction(string: "viel"))
        let decoded = try JSONDecoder().decode([Fraction].self, from: Data(#"["2/3", 0.5, "1"]"#.utf8))
        XCTAssertEqual(decoded, [Fraction(2, 3), Fraction(1, 2), .one])
        XCTAssertEqual(String(data: try JSONEncoder().encode([Fraction(1, 9)]), encoding: .utf8), #"["1\/9"]"#)
        XCTAssertEqual(Fraction(1, 9).percentString, "11,1 %")
        XCTAssertEqual(Fraction(1, 4).percentString, "25 %")
    }
}

final class VisualSpecTests: XCTestCase {
    func testAllExamplesValidAndRoundTrip() throws {
        for ex in VisualExamples.all {
            XCTAssertEqual(ex.spec.validate(), [], ex.id)
            let back = try VisualSpec.decode(ex.spec.jsonData())
            XCTAssertEqual(back, ex.spec, ex.id)
        }
    }

    func testUnknownKindIsKept() throws {
        let json = #"{"title":"Neu","content":{"kind":"zukunft","zukunft":{}}}"#
        let spec = try VisualSpec.decode(Data(json.utf8))
        XCTAssertEqual(spec.content, .unsupported(kind: "zukunft"))
        XCTAssertEqual(spec.version, 1)
        XCTAssertFalse(spec.validate().isEmpty)
    }

    func testMinimalJSONFromModel() throws {
        // So knapp kann eine KI-Antwort aussehen: fehlende optionale Felder werden ergänzt
        let json = #"""
        {"title":"AR","content":{"kind":"pedigree","pedigree":{"people":[
          {"id":"a","sex":"male"},{"id":"b","sex":"female"},
          {"id":"c","sex":"female","affected":true,"father":"a","mother":"b"}]}}}
        """#
        let spec = try VisualSpec.decode(Data(json.utf8))
        XCTAssertEqual(spec.validate(), [])
        guard case .pedigree(let p) = spec.content else { return XCTFail() }
        XCTAssertEqual(p.people.count, 3)
        XCTAssertEqual(p.partners, [])
    }
}

final class PedigreeTests: XCTestCase {
    typealias P = Pedigree.Person

    func testValidation() {
        let p = Pedigree(people: [
            P(id: "a", sex: .female), P(id: "b", sex: .female),
            P(id: "c", sex: .male, father: "a", mother: "b"),
            P(id: "d", sex: .male, father: "x", mother: "b"),
            P(id: "a", sex: .male),
        ])
        let problems = p.validate()
        XCTAssertTrue(problems.contains { $0.contains("doppelt") })
        XCTAssertTrue(problems.contains { $0.contains("„x“") })
        XCTAssertTrue(problems.contains { $0.contains("weiblich") })
    }

    func testCycleDetected() {
        let p = Pedigree(people: [
            P(id: "a", sex: .male, father: "c", mother: "b"), P(id: "b", sex: .female),
            P(id: "c", sex: .male, father: "a", mother: "b"),
        ])
        XCTAssertTrue(p.validate().contains { $0.contains("Kreis") })
        XCTAssertEqual(p.layout().generationCount, 0)
    }

    func testLayoutGenerationsAndNoOverlap() {
        guard case .pedigree(let p) = VisualExamples.adPedigree.content else { return XCTFail() }
        let l = p.layout()
        XCTAssertEqual(l.generationCount, 3)
        XCTAssertEqual(l.position["I-1"]?.generation, 0)
        XCTAssertEqual(l.position["II-2"]?.generation, 1, "eingeheiratete Partnerin auf Höhe des Partners")
        XCTAssertEqual(l.position["II-5"]?.generation, 1)
        XCTAssertEqual(l.position["III-3"]?.generation, 2)
        for g in 0..<l.generationCount {
            let xs = l.position.values.filter { $0.generation == g }.map(\.x).sorted()
            for (a, b) in zip(xs, xs.dropFirst()) { XCTAssertGreaterThanOrEqual(b - a, 1 - 1e-9, "Generation \(g)") }
        }
        // Partner stehen nebeneinander
        XCTAssertEqual(abs((l.position["II-1"]?.x ?? 0) - (l.position["II-2"]?.x ?? 9)), 1, accuracy: 1e-9)
        XCTAssertEqual(l.couples.count, 3)
    }

    func testChildlessPartnersAndMarriedInDepth() {
        let p = Pedigree(people: [
            P(id: "gf", sex: .male), P(id: "gm", sex: .female),
            P(id: "son", sex: .male, father: "gf", mother: "gm"),
            P(id: "wife", sex: .female),
        ], partners: [["son", "wife"]])
        let l = p.layout()
        XCTAssertEqual(l.position["wife"]?.generation, 1)
        XCTAssertEqual(l.couples.count, 2)
    }

    func verdicts(_ spec: VisualSpec) -> [InheritanceMode: InheritanceAssessment.Verdict] {
        guard case .pedigree(let p) = spec.content else { return [:] }
        return Dictionary(uniqueKeysWithValues: p.assessInheritance().map { ($0.mode, $0.verdict) })
    }

    func testADExample() {
        let v = verdicts(VisualExamples.adPedigree)
        XCTAssertEqual(v[.autosomalDominant], .compatible)
        XCTAssertEqual(v[.xLinkedDominant], .excluded, "Vater-Sohn-Weitergabe, gesunde Tochter")
        XCTAssertEqual(v[.mitochondrial], .excluded)
        XCTAssertNotEqual(v[.autosomalRecessive], .compatible)
    }

    func testXLRExample() {
        let v = verdicts(VisualExamples.xlrPedigree)
        XCTAssertEqual(v[.xLinkedRecessive], .compatible)
        XCTAssertEqual(v[.autosomalRecessive], .compatible)
        XCTAssertEqual(v[.autosomalDominant], .unlikely)
    }

    func testARExample() {
        let v = verdicts(VisualExamples.arPedigree)
        XCTAssertEqual(v[.autosomalRecessive], .compatible)
        XCTAssertEqual(v[.xLinkedRecessive], .excluded, "betroffene Tochter, gesunder Vater")
    }

    func testMitochondrialPattern() {
        let p = Pedigree(people: [
            P(id: "f", sex: .male), P(id: "m", sex: .female, affected: true),
            P(id: "s", sex: .male, affected: true, father: "f", mother: "m"),
            P(id: "d", sex: .female, affected: true, father: "f", mother: "m"),
            P(id: "w", sex: .female),
            P(id: "gs", sex: .male, father: "s", mother: "w"),
        ])
        XCTAssertEqual(p.assess(.mitochondrial).verdict, .compatible)
        XCTAssertEqual(p.assess(.xLinkedRecessive).verdict, .excluded)
    }
}

final class BayesTests: XCTestCase {
    func testXLRCarrierExample() throws {
        guard case .bayes(let b) = VisualExamples.bayesXLR.content else { return XCTFail() }
        let r = try XCTUnwrap(b.result())
        XCTAssertEqual(r.combinedLikelihood, [Fraction(1, 4), .one])
        XCTAssertEqual(r.joint, [Fraction(1, 8), Fraction(1, 2)])
        XCTAssertEqual(r.posterior, [Fraction(1, 5), Fraction(4, 5)])
        XCTAssertEqual(r.followUpRisk, Fraction(1, 10))
    }

    func testWrongClaimAndBadPriors() {
        var b = BayesProblem(question: "?", hypotheses: [.init(label: "A", prior: Fraction(1, 2)), .init(label: "B", prior: Fraction(1, 2))],
                             observations: [.init(label: "x", likelihoods: [Fraction(1, 2), .one])], claimedPosterior: Fraction(1, 2))
        XCTAssertTrue(b.validate().contains { $0.contains("richtig ist 1/3") })
        b.claimedPosterior = Fraction(1, 3)
        XCTAssertEqual(b.validate(), [])
        b.hypotheses[0].prior = Fraction(1, 3)
        XCTAssertTrue(b.validate().contains { $0.contains("5/6") })
    }
}

final class PunnettTests: XCTestCase {
    func testAR() {
        guard case .punnett(let p) = VisualExamples.punnettAR.content else { return XCTFail() }
        let s = p.summary()
        XCTAssertEqual(s.count, 1)
        XCTAssertEqual(s[0].shares.map(\.1), [Fraction(1, 4), Fraction(1, 2), Fraction(1, 4)])
    }

    func testXLR() {
        guard case .punnett(let p) = VisualExamples.punnettXLR.content else { return XCTFail() }
        let s = p.summary()
        XCTAssertEqual(s.map(\.group), ["Söhne", "Töchter"])
        XCTAssertEqual(s[0].shares.map(\.0), [.affected, .unaffected])
        XCTAssertEqual(s[0].shares.map(\.1), [Fraction(1, 2), Fraction(1, 2)])
        XCTAssertEqual(s[1].shares.map(\.0), [.carrier, .unaffected])
    }

    func testInvalid() {
        let p = PunnettSpec(mode: .xLinkedRecessive, mother: ["Xa", "Y"], father: ["XA", "XA"], mutantAllele: "Xa")
        XCTAssertGreaterThanOrEqual(p.validate().count, 2)
    }
}

final class DiagramTests: XCTestCase {
    func testFlowLevels() {
        guard case .flowchart(let f) = VisualExamples.flowDiagnostics.content else { return XCTFail() }
        let levels = f.levels().map { $0.map(\.id) }
        XCTAssertEqual(levels, [["start"], ["klinik"], ["verdacht"], ["gezielt", "breit"], ["befund"]])
        let bad = Flowchart(nodes: [.init(id: "a", text: "A")], edges: [.init(from: "a", to: "b")])
        XCTAssertEqual(bad.validate().count, 1)
    }

    func testRepeatRanges() {
        guard case .repeatRanges(let r) = VisualExamples.repeatsHTT.content else { return XCTFail() }
        XCTAssertEqual(r.category(for: 38), .reducedPenetrance)
        XCTAssertEqual(r.category(for: 45), .fullPenetrance)
        let gap = RepeatRanges(gene: "G", repeatUnit: "CAG", disease: "", ranges: [
            .init(min: 0, max: 10, category: .normal), .init(min: 12, max: nil, category: .fullMutation)])
        XCTAssertTrue(gap.validate().contains { $0.contains("Lücke") })
    }

    func testComparisonValidation() {
        let t = ComparisonTable(columns: ["A", "B"], rows: [.init(label: "x", cells: ["1"])])
        XCTAssertEqual(t.validate().count, 1)
    }
}

final class GenerationTests: XCTestCase {
    func testTopicGuard() {
        XCTAssertThrowsError(try VisualGeneration.checkTopic("   "))
        XCTAssertThrowsError(try VisualGeneration.checkTopic(String(repeating: "x", count: 301)))
        XCTAssertEqual(try VisualGeneration.checkTopic(" Fragiles X "), "Fragiles X")
    }

    func testRequestBodyHasSchemaAndOnlyTopic() throws {
        let body = try VisualGeneration.requestBody(model: "anthropic/claude-sonnet-4.6",
                                                    messages: VisualGeneration.messages(topic: "Marfan", kind: .pedigree))
        let obj = try XCTUnwrap(JSONSerialization.jsonObject(with: body) as? [String: Any])
        XCTAssertEqual(obj["model"] as? String, "anthropic/claude-sonnet-4.6")
        let rf = try XCTUnwrap(obj["response_format"] as? [String: Any])
        XCTAssertEqual(rf["type"] as? String, "json_schema")
        let msgs = try XCTUnwrap(obj["messages"] as? [[String: String]])
        XCTAssertEqual(msgs.count, 2)
        XCTAssertEqual(msgs[1]["content"], "Thema: Marfan\nBaustein: pedigree")
    }

    func testParseReplyAndSpec() throws {
        let content = "```json\n" + String(decoding: try VisualExamples.bayesXLR.jsonData(), as: UTF8.self) + "\n```"
        let payload: [String: Any] = ["model": "m", "choices": [["message": ["content": content]]], "usage": ["cost": 0.0123]]
        let reply = try VisualGeneration.parseReply(status: 200, data: JSONSerialization.data(withJSONObject: payload))
        XCTAssertEqual(reply.cost, 0.0123)
        let (spec, problems) = try VisualGeneration.parseSpec(reply.content, model: "m", date: Date(timeIntervalSince1970: 0))
        XCTAssertEqual(problems, [])
        XCTAssertEqual(spec.source?.kind, .ai)
        XCTAssertEqual(spec.content, VisualExamples.bayesXLR.content)
    }

    func testHTTPError() {
        let data = Data(#"{"error":{"message":"No auth credentials found"}}"#.utf8)
        XCTAssertThrowsError(try VisualGeneration.parseReply(status: 401, data: data)) { e in
            XCTAssertEqual(e as? VisualGeneration.GenerationError, .http(401, "No auth credentials found"))
        }
    }

    func testWrongModelMathIsReported() throws {
        let json = #"{"title":"B","summary":"","content":{"kind":"bayes","bayes":{"question":"?","hypotheses":[{"label":"T","prior":"1/2"},{"label":"N","prior":"1/2"}],"observations":[{"label":"Sohn gesund","likelihoods":["1/2","1"]}],"claimedPosterior":"1/2"}}}"#
        let (_, problems) = try VisualGeneration.parseSpec(json, model: "m", date: .now)
        XCTAssertTrue(problems.contains { $0.contains("1/3") })
    }

    func testSchemaIsValidJSON() throws {
        XCTAssertNoThrow(try JSONSerialization.jsonObject(with: Data(VisualGeneration.jsonSchema.utf8)))
    }

    func testLedgerResetsMonthly() {
        let cal = Calendar(identifier: .gregorian)
        let dec = cal.date(from: DateComponents(year: 2026, month: 12, day: 28))!
        let jan = cal.date(from: DateComponents(year: 2027, month: 1, day: 2))!
        let l = SpendingLedger().adding(0.5, at: dec).adding(0.25, at: dec)
        XCTAssertEqual(l.total, 0.75)
        XCTAssertEqual(l.current(at: jan).total, 0)
    }
}

final class QuizTests: XCTestCase {
    func testQuestionsForExamples() {
        let bayes = VisualQuiz.question(for: VisualExamples.bayesXLR)
        XCTAssertTrue(bayes.back.contains("1/5"))
        XCTAssertTrue(bayes.back.contains("1/10"))
        let ped = VisualQuiz.question(for: VisualExamples.adPedigree)
        XCTAssertTrue(ped.back.contains("Autosomal-dominant"))
        XCTAssertTrue(ped.back.contains("Ausgeschlossen"))
        for ex in VisualExamples.all {
            let q = VisualQuiz.question(for: ex.spec)
            XCTAssertFalse(q.front.isEmpty, ex.id)
            XCTAssertFalse(q.back.isEmpty, ex.id)
        }
    }
}

final class Phase2Tests: XCTestCase {
    func testBandLookup() {
        XCTAssertEqual(Cytobands.chromosomeNames.count, 24)
        XCTAssertEqual(Cytobands.range("q11.2", on: "22"), 17_400_000...25_500_000)
        XCTAssertEqual(Cytobands.range("22q11.21", on: "22"), 17_400_000...25_500_000, "feinere Bande fällt auf q11.2 zurück")
        XCTAssertEqual(Cytobands.range("q11", on: "15"), 19_000_000...25_500_000)
        XCTAssertEqual(Cytobands.centromere("15"), 19_000_000)
        XCTAssertNil(Cytobands.range("q99", on: "15"))
        XCTAssertEqual(Cytobands.length("1"), 248_956_422)
    }

    func testExamplesValid() {
        for ex in VisualExamples.all { XCTAssertEqual(ex.spec.validate(), [], ex.id) }
    }

    func testReciprocalDerivatives() throws {
        guard case .ideogram(let i) = VisualExamples.translocation1122.content else { return XCTFail() }
        XCTAssertEqual(i.karyotype, "46,XX,t(11;22)(q23;q11.2)")
        let d = i.derivatives()
        XCTAssertEqual(d.map(\.name), ["der(11)", "der(22)"])
        // Gesamtlänge bleibt erhalten (balanciert)
        XCTAssertEqual(d.reduce(0) { $0 + $1.length }, Cytobands.length("11") + Cytobands.length("22"))
        XCTAssertEqual(d[0].pieces.map(\.chromosome), ["11", "22"])
        XCTAssertEqual(d[0].pieces[1].start, 17_400_000)
        XCTAssertEqual(d[1].pieces.map(\.chromosome), ["22", "11"])
        XCTAssertEqual(d[1].pieces[1].start, 110_600_000)
    }

    func testPArmTranslocation() {
        let i = IdeogramSpec(chromosomes: [], translocation: .init(kind: .reciprocal, chromosomeA: "4", breakpointA: "p16", chromosomeB: "8", breakpointB: "p23"))
        XCTAssertEqual(i.validate(), [])
        let d = i.derivatives()
        XCTAssertEqual(d[0].pieces.map(\.chromosome), ["8", "4"])
        XCTAssertEqual(d.reduce(0) { $0 + $1.length }, Cytobands.length("4") + Cytobands.length("8"))
        XCTAssertGreaterThan(d[0].centromereOffset, d[0].pieces[0].length)
    }

    func testRobertsonian() {
        guard case .ideogram(let i) = VisualExamples.robertsonian1421.content else { return XCTFail() }
        XCTAssertEqual(i.karyotype, "45,XX,der(14;21)(q10;q10)")
        XCTAssertEqual(i.derivatives().count, 1)
        var bad = i
        bad.translocation?.chromosomeA = "1"
        XCTAssertTrue(bad.validate().contains { $0.contains("akrozentrisch") })
    }

    func testImprintingOutcomes() {
        guard case .imprinting(let s) = VisualExamples.imprintingPWSAS.content else { return XCTFail() }
        XCTAssertEqual(s.outcome(.normal).phenotype, "unauffällig")
        XCTAssertEqual(s.outcome(.deletion(.paternal)).phenotype, "Prader-Willi-Syndrom")
        XCTAssertEqual(s.outcome(.upd(.maternal)).phenotype, "Prader-Willi-Syndrom")
        XCTAssertEqual(s.outcome(.imprintingDefect(.maternal)).phenotype, "Prader-Willi-Syndrom")
        XCTAssertEqual(s.outcome(.upd(.paternal)).phenotype, "Angelman-Syndrom")
        let mut = s.outcome(.pointMutation(gene: "UBE3A"))
        XCTAssertEqual(mut.phenotype, "Angelman-Syndrom")
        XCTAssertEqual(mut.methylationPatterns.count, 2, "Methylierung bei UBE3A-Mutation normal")
        XCTAssertEqual(s.outcome(.upd(.maternal)).methylationResult, "nur mütterliches Muster – auffällig")
    }

    func testACMGRules() {
        XCTAssertEqual(ACMG.classify(["PVS1", "PS3"]).richards, .pathogenic)
        XCTAssertEqual(ACMG.classify(["PVS1", "PM2_Supporting", "PP4"]).richards, .pathogenic)
        let border = ACMG.classify(["PVS1", "PM2_Supporting"])
        XCTAssertEqual(border.richards, .vus)
        XCTAssertEqual(border.points, 9)
        XCTAssertEqual(border.pointsCategory, .likelyPathogenic)
        XCTAssertEqual(ACMG.classify(["PS1", "PM1"]).richards, .likelyPathogenic)
        XCTAssertEqual(ACMG.classify(["PM1", "PM2", "PM5"]).richards, .likelyPathogenic)
        XCTAssertEqual(ACMG.classify(["BA1"]).richards, .benign)
        XCTAssertEqual(ACMG.classify(["BS1", "BP4"]).richards, .likelyBenign)
        let conflict = ACMG.classify(["PVS1", "PS3", "BA1"])
        XCTAssertEqual(conflict.richards, .vus)
        XCTAssertTrue(conflict.conflicting)
        XCTAssertNil(ACMG.parse("PX9"))
        XCTAssertEqual(ACMG.parse("pp3_moderate")?.strength, .moderate)
        XCTAssertFalse(ACMGSpec(variant: "v", criteria: ["PVS1", "PS3"], claimedClass: 4).validate().isEmpty)
    }

    func testPhase2QuizAndSchema() throws {
        for id in ["example.ideogram.t1122", "example.imprinting.pws-as", "example.acmg.borderline"] {
            let q = VisualQuiz.question(for: VisualExamples.example(id: id)!.spec)
            XCTAssertFalse(q.back.isEmpty, id)
        }
        XCTAssertNoThrow(try JSONSerialization.jsonObject(with: Data(VisualGeneration.jsonSchema.utf8)))
    }
}

final class RoutingTests: XCTestCase {
    func testRoutingLevels() throws {
        let m = VisualGeneration.messages(topic: "t", kind: .automatic)
        func obj(_ r: VisualGeneration.Routing) throws -> [String: Any] {
            try JSONSerialization.jsonObject(with: VisualGeneration.requestBody(model: "x", messages: m, routing: r)) as! [String: Any]
        }
        XCTAssertNotNil(try obj(.strict)["response_format"])
        XCTAssertEqual((try obj(.strict)["provider"] as? [String: Any])?["require_parameters"] as? Bool, true)
        XCTAssertNil(try obj(.relaxed)["response_format"])
        XCTAssertEqual((try obj(.relaxed)["provider"] as? [String: Any])?["data_collection"] as? String, "deny")
        XCTAssertNil(try obj(.open)["provider"])
    }

    func testNoEndpointDetection() {
        let data = Data(#"{"error":{"message":"No endpoints found that can handle the requested parameters."}}"#.utf8)
        do {
            _ = try VisualGeneration.parseReply(status: 404, data: data)
            XCTFail()
        } catch {
            XCTAssertTrue(VisualGeneration.isNoEndpoint(error))
            XCTAssertTrue(error.localizedDescription.contains("Anbieter"))
        }
        XCTAssertFalse(VisualGeneration.isNoEndpoint(VisualGeneration.GenerationError.http(401, "x")))
    }
}
