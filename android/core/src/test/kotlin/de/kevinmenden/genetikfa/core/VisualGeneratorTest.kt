package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import de.kevinmenden.genetikfa.core.visuals.VisualGenerator
import de.kevinmenden.genetikfa.core.visuals.VisualSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VisualGeneratorTest {
    private val good = VisualExamples.all.first().spec.copy(source = null).toJson()

    @Test
    fun relaxesRoutingThenCorrectsInvalidReply() {
        val bodies = mutableListOf<String>()
        val replies = ArrayDeque(listOf<() -> VisualGeneration.Reply>(
            { throw VisualGeneration.GenerationException.Http(404, "No endpoints found that can handle the requested parameters") },
            { VisualGeneration.Reply("kein JSON", 0.001, "mistralai/mistral-5-flash") },
            { VisualGeneration.Reply("```json\n$good\n```", 0.002, "mistralai/mistral-5-flash") },
        ))
        var booked = 0
        val gen = VisualGenerator(send = { bodies += it; replies.removeFirst()() }, onReply = { booked++ })
        val r = gen.generate("Marfan-Syndrom", VisualGeneration.Kind.AUTOMATIC, "mistralai/mistral-5-flash", context = "Notiz")
        assertEquals(3, bodies.size)
        assertTrue("json_schema" in bodies[0])
        assertTrue("json_schema" !in bodies[1], "zweite Anfrage gelockert")
        assertTrue("Referenzwissen" in bodies[1])
        assertTrue("kein JSON" in bodies[2], "Korrekturrunde enthält die vorige Antwort")
        assertEquals(2, booked)
        assertEquals(0.003, r.cost, 1e-9)
        assertEquals(VisualSource.Kind.AI, r.spec.source?.kind)
        assertEquals("mistralai/mistral-5-flash", r.spec.source?.detail)
        assertEquals(VisualGeneration.Routing.RELAXED.note, r.note)
        assertTrue(r.usedContext)
    }

    @Test
    fun otherHttpErrorsAreNotRetried() {
        var calls = 0
        val gen = VisualGenerator(send = { calls++; throw VisualGeneration.GenerationException.Http(401, "bad key") })
        val e = runCatching { gen.generate("Marfan", VisualGeneration.Kind.AUTOMATIC, "m") }.exceptionOrNull()
        assertTrue(e is VisualGeneration.GenerationException.Http)
        assertEquals(1, calls)
    }
}
