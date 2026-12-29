package de.kevinmenden.genetikfa.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Prüft die Themenauswahl gegen die Python-Referenz in Knowledge/ */
class KnowledgeTest {
    private val fixtures = File(System.getProperty("fixtures") ?: "../../Tests/Fixtures")
    private val root = File(fixtures, "../../Knowledge")
    private val knowledge = Knowledge.load { path -> File(root, path).takeIf { it.isFile }?.readText() }

    private fun cases(file: File) = GenetikJson.parseToJsonElement(file.readText()).jsonObject["cases"]!!.jsonArray.map { it.jsonObject }

    @Test fun sharedContextCases() {
        for (c in cases(File(root, "context-cases.json"))) {
            val q = c["query"]!!.jsonPrimitive.content
            val m = knowledge.match(q)
            assertEquals(c["topics"]!!.jsonArray.map { it.jsonPrimitive.content }, m.topics.map { it.id }, q)
            val first = c["firstOrpha"]
            if (first != null && first !is JsonNull) assertEquals(first.jsonPrimitive.int, m.diseases.firstOrNull()?.orpha, q)
            if (c.isTrue("noContext")) assertNull(knowledge.buildContext(q), q)
        }
    }

    @Test fun sameTextAsPythonReference() {
        val all = cases(File(fixtures, "knowledge-contexts.json"))
        assertTrue(all.size >= 10)
        for (c in all) {
            val q = c["query"]!!.jsonPrimitive.content
            val m = knowledge.match(q)
            assertEquals(c["topics"]!!.jsonArray.map { it.jsonPrimitive.content }, m.topics.map { it.id }, "Themen: $q")
            assertEquals(c["orpha"]!!.jsonArray.map { it.jsonPrimitive.int }, m.diseases.map { it.orpha }, "Orphanet: $q")
            val expected = c["context"]!!.let { if (it is JsonNull) null else it.jsonPrimitive.content }
            assertEquals(expected, knowledge.buildContext(q), "Baustein: $q")
        }
    }

    @Test fun attributionIsPresent() {
        assertTrue(knowledge.diseases.license?.attribution.orEmpty().contains("Orphanet"))
        assertEquals(" mukoviszidose stammbaum ", Knowledge.norm("Mukoviszidose-Stammbaum!"))
        assertEquals(" strasse ", Knowledge.norm("Straße"))
    }

    private fun JsonObject.isTrue(key: String) = this[key]?.jsonPrimitive?.content == "true"
}
