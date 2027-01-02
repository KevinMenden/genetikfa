package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.cases.CaseGeneration
import de.kevinmenden.genetikfa.core.cases.CaseGenerator
import de.kevinmenden.genetikfa.core.cases.DiagnosticTest
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CaseGenerationTest {
    private val fixtures = File(System.getProperty("fixtures") ?: "../../Tests/Fixtures")
    private val root = File(fixtures, "../../Knowledge")
    private fun read(path: String) = File(root, path).takeIf { it.isFile }?.readText()
    private val knowledge = Knowledge.load(::read)
    /** Ein eingebauter Fall als „Antwort des Modells“, ohne Kennung und mit Zaun wie bei manchen Modellen */
    private val good = "```json\n" + read("cases/huntington-praediktiv.json")!!.replace("\"id\": \"huntington-praediktiv\",", "") + "\n```"
    /** Derselbe Fall mit falschem Erbgang zum Stammbaum */
    private val bad = good.replace("\"expected\": [\"AD\"]", "\"expected\": [\"XLR\"]")

    private fun reply(content: String) = VisualGeneration.Reply(content, 0.001, "test/model")

    @Test fun promptHasCatalogueBlocksAndNoBookText() {
        val p = CaseGeneration.systemPrompt
        for (t in DiagnosticTest.entries) assertTrue("\"${t.id}\"" in p, t.id)
        assertTrue("\"pedigree\"" in p && "\"repeatRanges\"" in p)
        val m = CaseGeneration.messages("Chorea Huntington", knowledge.matchTopics("Chorea Huntington").firstOrNull(), "WISSEN")
        assertEquals(listOf("system", "user"), m.map { it.role })
        assertTrue(m[0].content.endsWith("# Referenzwissen\n\nWISSEN"))
        assertTrue("Themen-ID: huntington" in m[1].content, m[1].content)
    }

    @Test fun acceptsValidCaseAndSetsStatusAndTopic() {
        val sent = mutableListOf<String>()
        val r = CaseGenerator(send = { sent += it; reply(good) }).generate("Chorea Huntington", "test/model", knowledge)
        assertEquals(1, sent.size)
        assertTrue("\"json_object\"" in sent[0])
        assertEquals(CaseGeneration.STATUS, r.case.status)
        assertTrue(r.case.id.startsWith("ki-"))
        assertEquals("huntington", r.case.topic)
        assertEquals("neuro", r.case.area)
        assertEquals(listOf(399), r.case.orpha)
        assertTrue(r.usedContext)
    }

    @Test fun retriesWithProblemsThenAccepts() {
        val sent = mutableListOf<String>()
        var n = 0
        val r = CaseGenerator(send = { sent += it; reply(if (n++ == 0) bad else good) }).generate("Chorea Huntington", "m", knowledge)
        assertEquals(2, sent.size)
        assertTrue("Die App hat Fehler im Fall gefunden" in sent[1])
        assertEquals(0.002, r.cost, 1e-9)
    }

    @Test fun rejectsCaseThatStaysWrong() {
        assertFailsWith<VisualGeneration.GenerationException.Invalid> {
            CaseGenerator(send = { reply(bad) }).generate("Chorea Huntington", "m", knowledge)
        }
        assertFailsWith<VisualGeneration.GenerationException.Invalid> {
            CaseGenerator(send = { reply("kein JSON") }).generate("Chorea Huntington", "m", knowledge)
        }
    }

    @Test fun relaxesRoutingWhenNoEndpoint() {
        val sent = mutableListOf<String>()
        val r = CaseGenerator(send = {
            sent += it
            if (sent.size == 1) throw VisualGeneration.GenerationException.Http(404, "No endpoints found") else reply(good)
        }).generate("Chorea Huntington", "m", knowledge)
        assertFalse("json_object" in sent[1])
        assertEquals(VisualGeneration.Routing.RELAXED.note, r.note)
    }

    @Test fun unknownOrphaCodesAreDropped() {
        val (case, problems) = CaseGeneration.parseCase(good.replace("\"orpha\": [399]", "\"orpha\": [399, 123456789]"), null, setOf(399))
        assertEquals(emptyList(), problems)
        assertEquals(listOf(399), case.orpha)
    }

    @Test fun feedbackSendsQuestionPointsAndAnswerOnly() {
        val case = CaseGeneration.parseCase(good, null, emptySet()).first
        val m = CaseGeneration.feedbackMessages(case, 0, "Motivation, Kinderwunsch", null)
        assertTrue("Was klärst du im ersten Gespräch?" in m[1].content)
        assertTrue("- Beweggründe und Erwartungen an das Ergebnis" in m[1].content)
        assertTrue(m[1].content.endsWith("Motivation, Kinderwunsch"))
        val sent = mutableListOf<String>()
        val r = CaseGenerator(send = { sent += it; reply("Gut.") }).feedback(case, 0, "Motivation", "m", knowledge)
        assertEquals("Gut.", r.content)
        assertFalse("json_object" in sent[0])
        assertFailsWith<IllegalArgumentException> { CaseGenerator(send = { reply("") }).feedback(case, 0, " ", "m", null) }
    }
}
