import Foundation

/// Eingebaute Beispiele (eigene Inhalte, kein Buchtext). Werden in der Galerie angeboten
/// und für Screenshots genutzt. IDs stabil halten: gespeicherte Kopien verweisen darauf.
public enum VisualExamples {
    public struct Example: Sendable, Identifiable {
        public var id: String
        public var spec: VisualSpec
    }

    static let src = VisualSource(kind: .example)

    public static let all: [Example] = [
        Example(id: "example.pedigree.ad", spec: adPedigree),
        Example(id: "example.pedigree.xlr", spec: xlrPedigree),
        Example(id: "example.pedigree.ar", spec: arPedigree),
        Example(id: "example.bayes.xlr-carrier", spec: bayesXLR),
        Example(id: "example.punnett.xlr", spec: punnettXLR),
        Example(id: "example.punnett.ar", spec: punnettAR),
        Example(id: "example.repeats.htt", spec: repeatsHTT),
        Example(id: "example.repeats.fmr1", spec: repeatsFMR1),
        Example(id: "example.comparison.pws-as", spec: comparisonPWSAS),
        Example(id: "example.flow.diagnostics", spec: flowDiagnostics),
        Example(id: "example.imprinting.pws-as", spec: imprintingPWSAS),
        Example(id: "example.ideogram.15q", spec: ideogram15q),
        Example(id: "example.ideogram.rob1421", spec: robertsonian1421),
        Example(id: "example.ideogram.t1122", spec: translocation1122),
        Example(id: "example.acmg.frameshift", spec: acmgFrameshift),
        Example(id: "example.acmg.borderline", spec: acmgBorderline),
    ]

    public static func example(id: String) -> Example? { all.first { $0.id == id } }

    typealias P = Pedigree.Person

    public static let adPedigree = VisualSpec(
        title: "Autosomal-dominanter Erbgang",
        summary: "Betroffene in jeder Generation, Männer und Frauen gleich häufig, Vater-Sohn-Weitergabe möglich.",
        content: .pedigree(Pedigree(people: [
            P(id: "I-1", sex: .male, affected: true),
            P(id: "I-2", sex: .female),
            P(id: "II-1", sex: .male, affected: true, father: "I-1", mother: "I-2"),
            P(id: "II-2", sex: .female),
            P(id: "II-3", sex: .female, father: "I-1", mother: "I-2"),
            P(id: "II-4", sex: .female, affected: true, father: "I-1", mother: "I-2"),
            P(id: "II-5", sex: .male),
            P(id: "III-1", sex: .male, affected: true, proband: true, father: "II-1", mother: "II-2"),
            P(id: "III-2", sex: .female, father: "II-1", mother: "II-2"),
            P(id: "III-3", sex: .female, affected: true, father: "II-5", mother: "II-4"),
            P(id: "III-4", sex: .male, father: "II-5", mother: "II-4"),
        ], claimedMode: .autosomalDominant)),
        keyPoints: [
            "Wiederholungsrisiko für Kinder Betroffener: 50 %",
            "Vater-Sohn-Weitergabe schließt X-chromosomal aus",
            "Fallstricke: reduzierte Penetranz, variable Expressivität, Neumutation, Keimzellmosaik",
        ], source: src)

    public static let xlrPedigree = VisualSpec(
        title: "X-chromosomal-rezessiver Erbgang",
        summary: "Fast nur Männer betroffen, Weitergabe über gesunde Anlageträgerinnen, keine Vater-Sohn-Weitergabe.",
        content: .pedigree(Pedigree(people: [
            P(id: "I-1", sex: .male),
            P(id: "I-2", sex: .female, carrier: true),
            P(id: "II-1", sex: .male, affected: true, father: "I-1", mother: "I-2"),
            P(id: "II-2", sex: .female, carrier: true, father: "I-1", mother: "I-2"),
            P(id: "II-3", sex: .male),
            P(id: "II-4", sex: .female, father: "I-1", mother: "I-2"),
            P(id: "III-1", sex: .male, affected: true, proband: true, father: "II-3", mother: "II-2"),
            P(id: "III-2", sex: .female, father: "II-3", mother: "II-2"),
            P(id: "III-3", sex: .male, father: "II-3", mother: "II-2"),
        ], claimedMode: .xLinkedRecessive)),
        keyPoints: [
            "Söhne einer Anlageträgerin: 50 % betroffen; Töchter: 50 % Anlageträgerinnen",
            "Alle Töchter eines betroffenen Mannes sind Anlageträgerinnen, alle Söhne gesund",
            "Isolierter Fall: Mutter ist nur mit einer Wahrscheinlichkeit Anlageträgerin (Bayes, Neumutationsrate)",
        ], source: src)

    public static let arPedigree = VisualSpec(
        title: "Autosomal-rezessiver Erbgang",
        summary: "Gesunde Eltern (Anlageträger), Betroffene meist nur in einer Geschwisterschaft, Blutsverwandtschaft erhöht das Risiko.",
        content: .pedigree(Pedigree(people: [
            P(id: "I-1", sex: .male, carrier: true),
            P(id: "I-2", sex: .female, carrier: true),
            P(id: "II-1", sex: .female, affected: true, proband: true, father: "I-1", mother: "I-2"),
            P(id: "II-2", sex: .male, father: "I-1", mother: "I-2", label: "2/3 Anlageträger"),
            P(id: "II-3", sex: .male, affected: true, father: "I-1", mother: "I-2"),
            P(id: "II-4", sex: .female, father: "I-1", mother: "I-2", label: "2/3 Anlageträgerin"),
        ], claimedMode: .autosomalRecessive)),
        keyPoints: [
            "Wiederholungsrisiko für weitere Kinder: 25 %",
            "Gesunde Geschwister Betroffener sind mit 2/3 Anlageträger",
            "Risiko für Kinder eines gesunden Geschwisters: 2/3 × Trägerfrequenz × 1/4",
        ], source: src)

    public static let bayesXLR = VisualSpec(
        title: "Bayes: Anlageträgerin bei X-rezessiv?",
        summary: "Die Mutter eines betroffenen Bruders hat zwei gesunde Söhne. Wie wahrscheinlich ist ihre Schwester Anlageträgerin?",
        content: .bayes(BayesProblem(
            question: "Schwester eines betroffenen Mannes (Mutter obligate Anlageträgerin) mit zwei gesunden Söhnen",
            hypotheses: [
                .init(label: "Anlageträgerin", prior: Fraction(1, 2)),
                .init(label: "keine Anlageträgerin", prior: Fraction(1, 2)),
            ],
            observations: [
                .init(label: "1. Sohn gesund", likelihoods: [Fraction(1, 2), .one]),
                .init(label: "2. Sohn gesund", likelihoods: [Fraction(1, 2), .one]),
            ],
            followUp: .init(label: "Risiko, dass ein weiterer Sohn betroffen ist", factors: [Fraction(1, 2), .zero]))),
        keyPoints: [
            "A priori 1/2, nach zwei gesunden Söhnen 1/5",
            "Gesunde Söhne senken das Risiko, gesunde Töchter nicht",
            "Folgerisiko für einen weiteren Sohn: 1/5 × 1/2 = 1/10",
        ], source: src)

    public static let punnettXLR = VisualSpec(
        title: "Kreuzung: Anlageträgerin × gesunder Mann",
        summary: "X-chromosomal-rezessiv: die Hälfte der Söhne betroffen, die Hälfte der Töchter Anlageträgerinnen.",
        content: .punnett(PunnettSpec(mode: .xLinkedRecessive, mother: ["XA", "Xa"], father: ["XA", "Y"], mutantAllele: "Xa")),
        source: src)

    public static let punnettAR = VisualSpec(
        title: "Kreuzung: zwei Anlageträger",
        summary: "Autosomal-rezessiv: 1/4 betroffen, 1/2 Anlageträger, 1/4 gesund ohne Anlage.",
        content: .punnett(PunnettSpec(mode: .autosomalRecessive, mother: ["A", "a"], father: ["A", "a"], mutantAllele: "a")),
        source: src)

    public static let repeatsHTT = VisualSpec(
        title: "Chorea Huntington: CAG-Repeats",
        summary: "Je länger der Repeat, desto früher der Beginn. Instabil vor allem bei väterlicher Weitergabe (Antizipation).",
        content: .repeatRanges(RepeatRanges(gene: "HTT", repeatUnit: "CAG", disease: "Chorea Huntington", ranges: [
            .init(min: 0, max: 26, category: .normal),
            .init(min: 27, max: 35, category: .intermediate, note: "nicht erkrankt, Expansion bei Kindern möglich"),
            .init(min: 36, max: 39, category: .reducedPenetrance),
            .init(min: 40, max: nil, category: .fullPenetrance),
        ])),
        keyPoints: ["Prädiktive Testung nur nach Beratung und Bedenkzeit (GenDG)", "Juvenile Form meist > 60 Repeats, oft väterlich vererbt"],
        source: src)

    public static let repeatsFMR1 = VisualSpec(
        title: "Fragiles-X: CGG-Repeats in FMR1",
        summary: "Prämutationen expandieren bei Weitergabe durch die Mutter zur Vollmutation; Vollmutation führt zur Methylierung und Abschaltung.",
        content: .repeatRanges(RepeatRanges(gene: "FMR1", repeatUnit: "CGG", disease: "Fragiles-X-Syndrom", ranges: [
            .init(min: 0, max: 44, category: .normal),
            .init(min: 45, max: 54, category: .intermediate),
            .init(min: 55, max: 200, category: .premutation, note: "FXTAS, FXPOI"),
            .init(min: 201, max: nil, category: .fullMutation),
        ])),
        keyPoints: ["Expansionsrisiko steigt mit der Prämutationslänge", "AGG-Unterbrechungen stabilisieren", "Prämutation: FXPOI bei Frauen, FXTAS vor allem bei Männern"],
        source: src)

    public static let comparisonPWSAS = VisualSpec(
        title: "Prader-Willi vs. Angelman",
        summary: "Gleiche Region 15q11–q13, aber unterschiedlich geprägte Gene: entscheidend ist, welches Elternteil fehlt.",
        content: .comparison(ComparisonTable(columns: ["Prader-Willi-Syndrom", "Angelman-Syndrom"], rows: [
            .init(label: "Fehlende Expression", cells: ["väterliche Allele (u. a. SNRPN, SNORD116)", "mütterliches UBE3A"]),
            .init(label: "Deletion", cells: ["väterlich, ca. 70 %", "mütterlich, ca. 70 %"]),
            .init(label: "Uniparentale Disomie", cells: ["mütterliche UPD 15, ca. 25 %", "väterliche UPD 15, selten"]),
            .init(label: "Imprintingdefekt", cells: ["selten", "selten"]),
            .init(label: "Punktmutation", cells: ["—", "UBE3A, ca. 10 %"]),
            .init(label: "Erster Test", cells: ["Methylierungsanalyse", "Methylierungsanalyse"]),
        ])),
        keyPoints: ["Methylierungstest erkennt Deletion, UPD und Imprintingdefekt, nicht aber UBE3A-Mutationen"],
        source: src)

    public static let flowDiagnostics = VisualSpec(
        title: "Stufendiagnostik bei Entwicklungsverzögerung",
        summary: "Grobes Schema; im Detail richtet es sich nach Klinik und Leitlinie.",
        content: .flowchart(Flowchart(nodes: [
            .init(id: "start", text: "Entwicklungsverzögerung", style: .start),
            .init(id: "klinik", text: "Anamnese, Stammbaum, Untersuchung"),
            .init(id: "verdacht", text: "Konkreter Verdacht?", style: .decision),
            .init(id: "gezielt", text: "Gezielter Test (z. B. Methylierung, FMR1)"),
            .init(id: "breit", text: "Chromosomale Microarray-Analyse / Exom"),
            .init(id: "befund", text: "Befund, Beratung, Familie", style: .result),
        ], edges: [
            .init(from: "start", to: "klinik"),
            .init(from: "klinik", to: "verdacht"),
            .init(from: "verdacht", to: "gezielt", label: "ja"),
            .init(from: "verdacht", to: "breit", label: "nein"),
            .init(from: "gezielt", to: "befund"),
            .init(from: "breit", to: "befund"),
        ])),
        source: src)

    public static let imprintingPWSAS = VisualSpec(
        title: "Imprinting 15q11–q13: PWS und AS",
        summary: "Welche Gene in der Region aktiv sind, hängt davon ab, von welchem Elternteil das Chromosom stammt. Fällt die väterliche Expression aus, entsteht PWS, fällt mütterliches UBE3A aus, AS.",
        content: .imprinting(ImprintingScheme(
            region: "15q11–q13",
            genes: [.init(name: "SNRPN", expressedFrom: .paternal), .init(name: "SNORD116", expressedFrom: .paternal),
                    .init(name: "MAGEL2", expressedFrom: .paternal), .init(name: "UBE3A", expressedFrom: .maternal)],
            lossOfPaternal: "Prader-Willi-Syndrom", lossOfMaternal: "Angelman-Syndrom",
            mechanisms: [.normal, .deletion(.paternal), .upd(.maternal), .imprintingDefect(.maternal),
                         .deletion(.maternal), .upd(.paternal), .pointMutation(gene: "UBE3A")])),
        keyPoints: ["Methylierungsanalyse erfasst Deletion, UPD und Imprintingdefekt, nicht UBE3A-Mutationen",
                    "Zur Klärung des Mechanismus: Deletionsnachweis, Mikrosatelliten (UPD), Imprintingzentrum",
                    "Wiederholungsrisiko hängt vom Mechanismus ab"],
        source: src)

    public static let ideogram15q = VisualSpec(
        title: "Chromosom 15: PWS/AS-Region",
        summary: "Die geprägte Region liegt proximal auf dem langen Arm, typische Deletionen umfassen 15q11.2–q13.",
        content: .ideogram(IdeogramSpec(chromosomes: ["15"], regions: [
            .init(chromosome: "15", from: "q11.2", to: "q13", label: "PWS/AS-Region", kind: .imprinted),
        ])),
        keyPoints: ["Deletion meist zwischen wiederholten Abschnitten (segmentale Duplikationen)", "Größe ca. 5–6 Mb, im Array sichtbar"],
        source: src)

    public static let robertsonian1421 = VisualSpec(
        title: "Robertson-Translokation 14;21",
        summary: "Zwei akrozentrische Chromosomen verschmelzen an den Zentromeren; die kurzen Arme gehen ohne Folgen verloren. Träger haben 45 Chromosomen.",
        content: .ideogram(IdeogramSpec(chromosomes: ["14", "21"], translocation: .init(
            kind: .robertsonian, chromosomeA: "14", breakpointA: "q10", chromosomeB: "21", breakpointB: "q10"), sex: "XX")),
        keyPoints: ["Erhöhtes Risiko für Translokationstrisomie 21 bei Kindern",
                    "Empirisch höher bei mütterlicher Trägerschaft als bei väterlicher",
                    "Auch Risiko für UPD 14 bzw. UPD 15 bei rob(13;15) usw."],
        source: src)

    public static let translocation1122 = VisualSpec(
        title: "Reziproke Translokation t(11;22)",
        summary: "Die häufigste wiederkehrende reziproke Translokation. Balancierte Träger sind gesund; durch 3:1-Fehlverteilung kann das Emanuel-Syndrom entstehen.",
        content: .ideogram(IdeogramSpec(chromosomes: ["11", "22"], translocation: .init(
            kind: .reciprocal, chromosomeA: "11", breakpointA: "q23", chromosomeB: "22", breakpointB: "q11.2"), sex: "XX")),
        keyPoints: ["Emanuel-Syndrom: zusätzliches der(22)", "Segregation im Quadrivalent: alternierend, adjazent 1/2, 3:1"],
        source: src)

    public static let acmgFrameshift = VisualSpec(
        title: "ACMG: Frameshift-Variante",
        summary: "Erfundenes Beispiel: Leserasterverschiebung in einem Gen, bei dem Funktionsverlust die Erkrankung verursacht, in Datenbanken nicht gefunden, sehr typischer Phänotyp.",
        content: .acmg(ACMGSpec(variant: "Gen X c.1234del p.(Leu412Cysfs*8)", criteria: ["PVS1", "PM2_Supporting", "PP4"])),
        keyPoints: ["PVS1 nur, wenn Funktionsverlust der bekannte Mechanismus ist (und NMD zu erwarten)", "PM2 laut ClinGen nur noch unterstützend"],
        source: src)

    public static let acmgBorderline = VisualSpec(
        title: "ACMG: Grenzfall Regeln vs. Punkte",
        summary: "Erfundenes Beispiel: PVS1 und PM2 (unterstützend). Nach den Kombinationsregeln von 2015 VUS, nach dem Punktesystem wahrscheinlich pathogen.",
        content: .acmg(ACMGSpec(variant: "Gen Y c.567+1G>A", criteria: ["PVS1", "PM2_Supporting"])),
        keyPoints: ["Punktesystem (Tavtigian 2020) löst Lücken der Kombinationsregeln", "Im Befund begründen, welches System verwendet wurde"],
        source: src)
}
