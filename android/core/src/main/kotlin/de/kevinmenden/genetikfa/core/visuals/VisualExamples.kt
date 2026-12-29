package de.kevinmenden.genetikfa.core.visuals

import de.kevinmenden.genetikfa.core.visuals.Pedigree.Person
import de.kevinmenden.genetikfa.core.visuals.Pedigree.Sex.FEMALE
import de.kevinmenden.genetikfa.core.visuals.Pedigree.Sex.MALE

/**
 * Eingebaute Beispiele (eigene Inhalte, kein Buchtext), identisch mit `VisualExamples.swift`.
 * IDs stabil halten: gespeicherte Kopien verweisen darauf.
 */
object VisualExamples {
    data class Example(val id: String, val spec: VisualSpec)

    private val src = VisualSource(VisualSource.Kind.EXAMPLE)
    private fun f(n: Int, d: Int = 1) = Fraction(n, d)

    val adPedigree = VisualSpec(
        title = "Autosomal-dominanter Erbgang",
        summary = "Betroffene in jeder Generation, Männer und Frauen gleich häufig, Vater-Sohn-Weitergabe möglich.",
        content = VisualContent.PedigreeContent(Pedigree(listOf(
            Person("I-1", MALE, affected = true),
            Person("I-2", FEMALE),
            Person("II-1", MALE, affected = true, father = "I-1", mother = "I-2"),
            Person("II-2", FEMALE),
            Person("II-3", FEMALE, father = "I-1", mother = "I-2"),
            Person("II-4", FEMALE, affected = true, father = "I-1", mother = "I-2"),
            Person("II-5", MALE),
            Person("III-1", MALE, affected = true, proband = true, father = "II-1", mother = "II-2"),
            Person("III-2", FEMALE, father = "II-1", mother = "II-2"),
            Person("III-3", FEMALE, affected = true, father = "II-5", mother = "II-4"),
            Person("III-4", MALE, father = "II-5", mother = "II-4"),
        ), claimedMode = InheritanceMode.AD)),
        keyPoints = listOf(
            "Wiederholungsrisiko für Kinder Betroffener: 50 %",
            "Vater-Sohn-Weitergabe schließt X-chromosomal aus",
            "Fallstricke: reduzierte Penetranz, variable Expressivität, Neumutation, Keimzellmosaik",
        ), source = src)

    val xlrPedigree = VisualSpec(
        title = "X-chromosomal-rezessiver Erbgang",
        summary = "Fast nur Männer betroffen, Weitergabe über gesunde Anlageträgerinnen, keine Vater-Sohn-Weitergabe.",
        content = VisualContent.PedigreeContent(Pedigree(listOf(
            Person("I-1", MALE),
            Person("I-2", FEMALE, carrier = true),
            Person("II-1", MALE, affected = true, father = "I-1", mother = "I-2"),
            Person("II-2", FEMALE, carrier = true, father = "I-1", mother = "I-2"),
            Person("II-3", MALE),
            Person("II-4", FEMALE, father = "I-1", mother = "I-2"),
            Person("III-1", MALE, affected = true, proband = true, father = "II-3", mother = "II-2"),
            Person("III-2", FEMALE, father = "II-3", mother = "II-2"),
            Person("III-3", MALE, father = "II-3", mother = "II-2"),
        ), claimedMode = InheritanceMode.XLR)),
        keyPoints = listOf(
            "Söhne einer Anlageträgerin: 50 % betroffen; Töchter: 50 % Anlageträgerinnen",
            "Alle Töchter eines betroffenen Mannes sind Anlageträgerinnen, alle Söhne gesund",
            "Isolierter Fall: Mutter ist nur mit einer Wahrscheinlichkeit Anlageträgerin (Bayes, Neumutationsrate)",
        ), source = src)

    val arPedigree = VisualSpec(
        title = "Autosomal-rezessiver Erbgang",
        summary = "Gesunde Eltern (Anlageträger), Betroffene meist nur in einer Geschwisterschaft, Blutsverwandtschaft erhöht das Risiko.",
        content = VisualContent.PedigreeContent(Pedigree(listOf(
            Person("I-1", MALE, carrier = true),
            Person("I-2", FEMALE, carrier = true),
            Person("II-1", FEMALE, affected = true, proband = true, father = "I-1", mother = "I-2"),
            Person("II-2", MALE, father = "I-1", mother = "I-2", label = "2/3 Anlageträger"),
            Person("II-3", MALE, affected = true, father = "I-1", mother = "I-2"),
            Person("II-4", FEMALE, father = "I-1", mother = "I-2", label = "2/3 Anlageträgerin"),
        ), claimedMode = InheritanceMode.AR)),
        keyPoints = listOf(
            "Wiederholungsrisiko für weitere Kinder: 25 %",
            "Gesunde Geschwister Betroffener sind mit 2/3 Anlageträger",
            "Risiko für Kinder eines gesunden Geschwisters: 2/3 × Trägerfrequenz × 1/4",
        ), source = src)

    val bayesXLR = VisualSpec(
        title = "Bayes: Anlageträgerin bei X-rezessiv?",
        summary = "Die Mutter eines betroffenen Bruders hat zwei gesunde Söhne. Wie wahrscheinlich ist ihre Schwester Anlageträgerin?",
        content = VisualContent.BayesContent(BayesProblem(
            question = "Schwester eines betroffenen Mannes (Mutter obligate Anlageträgerin) mit zwei gesunden Söhnen",
            hypotheses = listOf(BayesProblem.Hypothesis("Anlageträgerin", f(1, 2)), BayesProblem.Hypothesis("keine Anlageträgerin", f(1, 2))),
            observations = listOf(
                BayesProblem.Observation("1. Sohn gesund", listOf(f(1, 2), Fraction.ONE)),
                BayesProblem.Observation("2. Sohn gesund", listOf(f(1, 2), Fraction.ONE)),
            ),
            followUp = BayesProblem.FollowUp("Risiko, dass ein weiterer Sohn betroffen ist", listOf(f(1, 2), Fraction.ZERO)))),
        keyPoints = listOf(
            "A priori 1/2, nach zwei gesunden Söhnen 1/5",
            "Gesunde Söhne senken das Risiko, gesunde Töchter nicht",
            "Folgerisiko für einen weiteren Sohn: 1/5 × 1/2 = 1/10",
        ), source = src)

    val punnettXLR = VisualSpec(
        title = "Kreuzung: Anlageträgerin × gesunder Mann",
        summary = "X-chromosomal-rezessiv: die Hälfte der Söhne betroffen, die Hälfte der Töchter Anlageträgerinnen.",
        content = VisualContent.PunnettContent(PunnettSpec(InheritanceMode.XLR, listOf("XA", "Xa"), listOf("XA", "Y"), "Xa")),
        source = src)

    val punnettAR = VisualSpec(
        title = "Kreuzung: zwei Anlageträger",
        summary = "Autosomal-rezessiv: 1/4 betroffen, 1/2 Anlageträger, 1/4 gesund ohne Anlage.",
        content = VisualContent.PunnettContent(PunnettSpec(InheritanceMode.AR, listOf("A", "a"), listOf("A", "a"), "a")),
        source = src)

    private fun range(min: Int, max: Int?, c: RepeatRanges.Category, note: String? = null) = RepeatRanges.Range(min, max, c, note)

    val repeatsHTT = VisualSpec(
        title = "Chorea Huntington: CAG-Repeats",
        summary = "Je länger der Repeat, desto früher der Beginn. Instabil vor allem bei väterlicher Weitergabe (Antizipation).",
        content = VisualContent.RepeatRangesContent(RepeatRanges("HTT", "CAG", "Chorea Huntington", listOf(
            range(0, 26, RepeatRanges.Category.NORMAL),
            range(27, 35, RepeatRanges.Category.INTERMEDIATE, "nicht erkrankt, Expansion bei Kindern möglich"),
            range(36, 39, RepeatRanges.Category.REDUCED_PENETRANCE),
            range(40, null, RepeatRanges.Category.FULL_PENETRANCE),
        ))),
        keyPoints = listOf("Prädiktive Testung nur nach Beratung und Bedenkzeit (GenDG)", "Juvenile Form meist > 60 Repeats, oft väterlich vererbt"),
        source = src)

    val repeatsFMR1 = VisualSpec(
        title = "Fragiles-X: CGG-Repeats in FMR1",
        summary = "Prämutationen expandieren bei Weitergabe durch die Mutter zur Vollmutation; Vollmutation führt zur Methylierung und Abschaltung.",
        content = VisualContent.RepeatRangesContent(RepeatRanges("FMR1", "CGG", "Fragiles-X-Syndrom", listOf(
            range(0, 44, RepeatRanges.Category.NORMAL),
            range(45, 54, RepeatRanges.Category.INTERMEDIATE),
            range(55, 200, RepeatRanges.Category.PREMUTATION, "FXTAS, FXPOI"),
            range(201, null, RepeatRanges.Category.FULL_MUTATION),
        ))),
        keyPoints = listOf("Expansionsrisiko steigt mit der Prämutationslänge", "AGG-Unterbrechungen stabilisieren", "Prämutation: FXPOI bei Frauen, FXTAS vor allem bei Männern"),
        source = src)

    val comparisonPWSAS = VisualSpec(
        title = "Prader-Willi vs. Angelman",
        summary = "Gleiche Region 15q11–q13, aber unterschiedlich geprägte Gene: entscheidend ist, welches Elternteil fehlt.",
        content = VisualContent.ComparisonContent(ComparisonTable(listOf("Prader-Willi-Syndrom", "Angelman-Syndrom"), listOf(
            ComparisonTable.Row("Fehlende Expression", listOf("väterliche Allele (u. a. SNRPN, SNORD116)", "mütterliches UBE3A")),
            ComparisonTable.Row("Deletion", listOf("väterlich, ca. 70 %", "mütterlich, ca. 70 %")),
            ComparisonTable.Row("Uniparentale Disomie", listOf("mütterliche UPD 15, ca. 25 %", "väterliche UPD 15, selten")),
            ComparisonTable.Row("Imprintingdefekt", listOf("selten", "selten")),
            ComparisonTable.Row("Punktmutation", listOf("—", "UBE3A, ca. 10 %")),
            ComparisonTable.Row("Erster Test", listOf("Methylierungsanalyse", "Methylierungsanalyse")),
        ))),
        keyPoints = listOf("Methylierungstest erkennt Deletion, UPD und Imprintingdefekt, nicht aber UBE3A-Mutationen"),
        source = src)

    val flowDiagnostics = VisualSpec(
        title = "Stufendiagnostik bei Entwicklungsverzögerung",
        summary = "Grobes Schema; im Detail richtet es sich nach Klinik und Leitlinie.",
        content = VisualContent.FlowchartContent(Flowchart(listOf(
            Flowchart.Node("start", "Entwicklungsverzögerung", Flowchart.Style.START),
            Flowchart.Node("klinik", "Anamnese, Stammbaum, Untersuchung"),
            Flowchart.Node("verdacht", "Konkreter Verdacht?", Flowchart.Style.DECISION),
            Flowchart.Node("gezielt", "Gezielter Test (z. B. Methylierung, FMR1)"),
            Flowchart.Node("breit", "Chromosomale Microarray-Analyse / Exom"),
            Flowchart.Node("befund", "Befund, Beratung, Familie", Flowchart.Style.RESULT),
        ), listOf(
            Flowchart.Edge("start", "klinik"),
            Flowchart.Edge("klinik", "verdacht"),
            Flowchart.Edge("verdacht", "gezielt", "ja"),
            Flowchart.Edge("verdacht", "breit", "nein"),
            Flowchart.Edge("gezielt", "befund"),
            Flowchart.Edge("breit", "befund"),
        ))),
        source = src)

    val imprintingPWSAS = VisualSpec(
        title = "Imprinting 15q11–q13: PWS und AS",
        summary = "Welche Gene in der Region aktiv sind, hängt davon ab, von welchem Elternteil das Chromosom stammt. Fällt die väterliche Expression aus, entsteht PWS, fällt mütterliches UBE3A aus, AS.",
        content = VisualContent.ImprintingContent(ImprintingScheme(
            region = "15q11–q13",
            genes = listOf(
                ImprintingScheme.Gene("SNRPN", ImprintingScheme.Parent.PATERNAL), ImprintingScheme.Gene("SNORD116", ImprintingScheme.Parent.PATERNAL),
                ImprintingScheme.Gene("MAGEL2", ImprintingScheme.Parent.PATERNAL), ImprintingScheme.Gene("UBE3A", ImprintingScheme.Parent.MATERNAL)),
            lossOfPaternal = "Prader-Willi-Syndrom", lossOfMaternal = "Angelman-Syndrom",
            mechanisms = listOf(
                ImprintingScheme.Mechanism.Normal,
                ImprintingScheme.Mechanism.Deletion(ImprintingScheme.Parent.PATERNAL),
                ImprintingScheme.Mechanism.Upd(ImprintingScheme.Parent.MATERNAL),
                ImprintingScheme.Mechanism.ImprintingDefect(ImprintingScheme.Parent.MATERNAL),
                ImprintingScheme.Mechanism.Deletion(ImprintingScheme.Parent.MATERNAL),
                ImprintingScheme.Mechanism.Upd(ImprintingScheme.Parent.PATERNAL),
                ImprintingScheme.Mechanism.PointMutation("UBE3A"),
            ))),
        keyPoints = listOf("Methylierungsanalyse erfasst Deletion, UPD und Imprintingdefekt, nicht UBE3A-Mutationen",
            "Zur Klärung des Mechanismus: Deletionsnachweis, Mikrosatelliten (UPD), Imprintingzentrum",
            "Wiederholungsrisiko hängt vom Mechanismus ab"),
        source = src)

    val ideogram15q = VisualSpec(
        title = "Chromosom 15: PWS/AS-Region",
        summary = "Die geprägte Region liegt proximal auf dem langen Arm, typische Deletionen umfassen 15q11.2–q13.",
        content = VisualContent.IdeogramContent(IdeogramSpec(listOf("15"), listOf(
            IdeogramSpec.Region("15", "q11.2", "q13", "PWS/AS-Region", IdeogramSpec.RegionKind.IMPRINTED)))),
        keyPoints = listOf("Deletion meist zwischen wiederholten Abschnitten (segmentale Duplikationen)", "Größe ca. 5–6 Mb, im Array sichtbar"),
        source = src)

    val robertsonian1421 = VisualSpec(
        title = "Robertson-Translokation 14;21",
        summary = "Zwei akrozentrische Chromosomen verschmelzen an den Zentromeren; die kurzen Arme gehen ohne Folgen verloren. Träger haben 45 Chromosomen.",
        content = VisualContent.IdeogramContent(IdeogramSpec(listOf("14", "21"), translocation = IdeogramSpec.Translocation(
            IdeogramSpec.Translocation.Kind.ROBERTSONIAN, "14", "q10", "21", "q10"), sex = "XX")),
        keyPoints = listOf("Erhöhtes Risiko für Translokationstrisomie 21 bei Kindern",
            "Empirisch höher bei mütterlicher Trägerschaft als bei väterlicher",
            "Auch Risiko für UPD 14 bzw. UPD 15 bei rob(13;15) usw."),
        source = src)

    val translocation1122 = VisualSpec(
        title = "Reziproke Translokation t(11;22)",
        summary = "Die häufigste wiederkehrende reziproke Translokation. Balancierte Träger sind gesund; durch 3:1-Fehlverteilung kann das Emanuel-Syndrom entstehen.",
        content = VisualContent.IdeogramContent(IdeogramSpec(listOf("11", "22"), translocation = IdeogramSpec.Translocation(
            IdeogramSpec.Translocation.Kind.RECIPROCAL, "11", "q23", "22", "q11.2"), sex = "XX")),
        keyPoints = listOf("Emanuel-Syndrom: zusätzliches der(22)", "Segregation im Quadrivalent: alternierend, adjazent 1/2, 3:1"),
        source = src)

    val acmgFrameshift = VisualSpec(
        title = "ACMG: Frameshift-Variante",
        summary = "Erfundenes Beispiel: Leserasterverschiebung in einem Gen, bei dem Funktionsverlust die Erkrankung verursacht, in Datenbanken nicht gefunden, sehr typischer Phänotyp.",
        content = VisualContent.AcmgContent(ACMGSpec("Gen X c.1234del p.(Leu412Cysfs*8)", listOf("PVS1", "PM2_Supporting", "PP4"))),
        keyPoints = listOf("PVS1 nur, wenn Funktionsverlust der bekannte Mechanismus ist (und NMD zu erwarten)", "PM2 laut ClinGen nur noch unterstützend"),
        source = src)

    val acmgBorderline = VisualSpec(
        title = "ACMG: Grenzfall Regeln vs. Punkte",
        summary = "Erfundenes Beispiel: PVS1 und PM2 (unterstützend). Nach den Kombinationsregeln von 2015 VUS, nach dem Punktesystem wahrscheinlich pathogen.",
        content = VisualContent.AcmgContent(ACMGSpec("Gen Y c.567+1G>A", listOf("PVS1", "PM2_Supporting"))),
        keyPoints = listOf("Punktesystem (Tavtigian 2020) löst Lücken der Kombinationsregeln", "Im Befund begründen, welches System verwendet wurde"),
        source = src)

    val all: List<Example> = listOf(
        Example("example.pedigree.ad", adPedigree),
        Example("example.pedigree.xlr", xlrPedigree),
        Example("example.pedigree.ar", arPedigree),
        Example("example.bayes.xlr-carrier", bayesXLR),
        Example("example.punnett.xlr", punnettXLR),
        Example("example.punnett.ar", punnettAR),
        Example("example.repeats.htt", repeatsHTT),
        Example("example.repeats.fmr1", repeatsFMR1),
        Example("example.comparison.pws-as", comparisonPWSAS),
        Example("example.flow.diagnostics", flowDiagnostics),
        Example("example.imprinting.pws-as", imprintingPWSAS),
        Example("example.ideogram.15q", ideogram15q),
        Example("example.ideogram.rob1421", robertsonian1421),
        Example("example.ideogram.t1122", translocation1122),
        Example("example.acmg.frameshift", acmgFrameshift),
        Example("example.acmg.borderline", acmgBorderline),
    )

    fun example(id: String) = all.firstOrNull { it.id == id }
}
