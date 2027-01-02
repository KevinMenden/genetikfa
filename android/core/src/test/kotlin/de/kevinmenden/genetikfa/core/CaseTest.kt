package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.cases.CaseAnswer
import de.kevinmenden.genetikfa.core.cases.CaseChecker
import de.kevinmenden.genetikfa.core.cases.CaseIndex
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.cases.CaseStep
import de.kevinmenden.genetikfa.core.cases.CaseTask
import de.kevinmenden.genetikfa.core.cases.DiagnosticTest
import de.kevinmenden.genetikfa.core.cases.Grade
import de.kevinmenden.genetikfa.core.visuals.Fraction
import de.kevinmenden.genetikfa.core.visuals.InheritanceMode
import de.kevinmenden.genetikfa.core.visuals.RepeatRanges
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Eingebaute Fälle (Knowledge/cases) und die Antwortprüfung */
class CaseTest {
    private val fixtures = File(System.getProperty("fixtures") ?: "../../Tests/Fixtures")
    private val root = File(fixtures, "../../Knowledge")
    private fun read(path: String) = File(root, path).takeIf { it.isFile }?.readText()
    private val knowledge = Knowledge.load(::read)
    private val cases by lazy {
        val errors = mutableListOf<String>()
        val all = CaseIndex.loadAll(::read, errors)
        assertEquals(emptyList(), errors)
        all
    }
    private fun case(id: String) = cases.first { it.id == id }

    @Test fun builtInCasesAreValid() {
        assertTrue(cases.size >= 3)
        val topics = knowledge.topics.topics.associateBy { it.id }
        val codes = knowledge.diseases.diseases.map { it.orpha }.toSet()
        val files = File(root, "cases").listFiles()!!.map { it.name }.filter { it != "index.json" }.map { it.removeSuffix(".json") }.toSet()
        assertEquals(files, cases.map { it.id }.toSet(), "index.json und Dateien in Knowledge/cases passen nicht zusammen")
        for (c in cases) {
            assertEquals(emptyList(), c.validate(), c.id)
            val topic = c.topic?.let { topics[it] }
            assertTrue(topic != null, "${c.id}: Thema ${c.topic} fehlt in topics.json")
            assertEquals(topic.area, c.area, "${c.id}: Bereich passt nicht zum Thema")
            for (o in c.orpha) assertTrue(o in codes, "${c.id}: Orphanet $o fehlt")
            // Jede Aufgabe hat eine Lösung und lässt sich mit der richtigen Antwort als richtig bewerten
            c.steps.indices.forEach { i -> assertTrue(CaseChecker.solution(c, i).isNotBlank(), "${c.id} Schritt ${i + 1}: Lösung leer") }
        }
    }

    @Test fun roundTripKeepsEverything() {
        for (c in cases) assertEquals(c, CaseSpec.decode(c.toJson()), c.id)
    }

    @Test fun unknownTaskIsKept() {
        val json = """{"id":"x","title":"X","steps":[{"stage":"neu","question":"?","task":{"type":"zukunft","foo":1}}]}"""
        val c = CaseSpec.decode(json)
        val t = c.steps[0].task as CaseTask.Unsupported
        assertEquals("zukunft", t.typeName)
        assertEquals(CaseStep.Stage.PRESENTATION, c.steps[0].stage)
        assertTrue(c.toJson().contains("\"foo\":1"))
        assertTrue(c.validate().isNotEmpty())
    }

    @Test fun inheritanceFromPedigree() {
        val c = case("dmd-junge")
        val i = c.steps.indexOfFirst { it.task is CaseTask.Inheritance }
        assertEquals(Grade.RIGHT, CaseChecker.check(c, i, CaseAnswer.Modes(setOf(InheritanceMode.AR, InheritanceMode.XLR))).grade)
        val partial = CaseChecker.check(c, i, CaseAnswer.Modes(setOf(InheritanceMode.XLR)))
        assertEquals(Grade.PARTIAL, partial.grade)
        assertEquals(0.5, partial.score, 1e-9)
        val h = case("huntington-praediktiv")
        val j = h.steps.indexOfFirst { it.task is CaseTask.Inheritance }
        val wrong = CaseChecker.check(h, j, CaseAnswer.Modes(setOf(InheritanceMode.XLD)))
        assertEquals(Grade.WRONG, wrong.grade)
        assertTrue(wrong.feedback.any { "Vater-Sohn" in it }, wrong.feedback.toString())
    }

    @Test fun riskAcceptsFractionsAndPercent() {
        val c = case("dmd-junge")
        val i = c.steps.indexOfFirst { (it.task as? CaseTask.Risk)?.from == CaseTask.RiskSource.BAYES_POSTERIOR }
        for (a in listOf("1/5", "20 %", "0,2", "20%")) assertEquals(Grade.RIGHT, CaseChecker.check(c, i, CaseAnswer.Risk(a)).grade, a)
        assertEquals(Grade.PARTIAL, CaseChecker.check(c, i, CaseAnswer.Risk("18%")).grade)
        assertEquals(Grade.WRONG, CaseChecker.check(c, i, CaseAnswer.Risk("1/2")).grade)
        assertEquals(Grade.WRONG, CaseChecker.check(c, i, CaseAnswer.Risk("viel")).grade)
        val f = c.steps.indexOfFirst { (it.task as? CaseTask.Risk)?.from == CaseTask.RiskSource.BAYES_FOLLOW_UP }
        assertEquals(Fraction(1, 20), CaseChecker.expectedRisk(c, f, c.steps[f].task as CaseTask.Risk))
    }

    @Test fun testsChoiceAndRepeat() {
        val c = case("dmd-junge")
        val t = c.steps.indexOfFirst { it.task is CaseTask.Tests }
        assertEquals(Grade.RIGHT, CaseChecker.check(c, t, CaseAnswer.Tests(setOf("mlpa", "singleGene"))).grade)
        assertEquals(Grade.PARTIAL, CaseChecker.check(c, t, CaseAnswer.Tests(setOf("mlpa", "karyotype"))).grade)
        assertEquals(Grade.WRONG, CaseChecker.check(c, t, CaseAnswer.Tests(setOf("karyotype"))).grade)
        assertTrue(DiagnosticTest.entries.map { it.id }.toSet().size == DiagnosticTest.entries.size)

        val s = c.steps.indexOfFirst { it.stage == CaseStep.Stage.SUSPICION }
        assertEquals(Grade.RIGHT, CaseChecker.check(c, s, CaseAnswer.Choices(setOf(0))).grade)
        val wrong = CaseChecker.check(c, s, CaseAnswer.Choices(setOf(2)))
        assertEquals(Grade.WRONG, wrong.grade)
        assertTrue(wrong.feedback.single().startsWith("Spinale"))

        val h = case("huntington-praediktiv")
        val r = h.steps.indexOfFirst { it.task is CaseTask.RepeatCategory }
        assertEquals(Grade.RIGHT, CaseChecker.check(h, r, CaseAnswer.Repeat(RepeatRanges.Category.REDUCED_PENETRANCE)).grade)
        assertEquals(Grade.WRONG, CaseChecker.check(h, r, CaseAnswer.Repeat(RepeatRanges.Category.FULL_PENETRANCE)).grade)
    }

    @Test fun checklistIsSelfAssessed() {
        val c = case("pws-neugeborenes")
        val n = (c.steps[0].task as CaseTask.Checklist).points.size
        assertEquals(Grade.RIGHT, CaseChecker.check(c, 0, CaseAnswer.Text("…", (0 until n).toSet())).grade)
        assertEquals(Grade.PARTIAL, CaseChecker.check(c, 0, CaseAnswer.Text("…", setOf(0))).grade)
        assertEquals(Grade.WRONG, CaseChecker.check(c, 0, CaseAnswer.Text("…")).grade)
    }

    @Test fun wrongClaimsAreReported() {
        val c = case("huntington-praediktiv")
        val i = c.steps.indexOfFirst { it.task is CaseTask.Inheritance }
        val broken = c.copy(steps = c.steps.mapIndexed { j, s -> if (j == i) s.copy(task = CaseTask.Inheritance(listOf(InheritanceMode.AR))) else s })
        assertTrue(broken.validate().any { "stimmen nicht" in it }, broken.validate().toString())
    }
}
