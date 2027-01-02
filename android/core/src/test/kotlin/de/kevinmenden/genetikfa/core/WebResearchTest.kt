package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.research.WebResearch
import de.kevinmenden.genetikfa.core.research.WebResearcher
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebResearchTest {
    private val fixtures = File(System.getProperty("fixtures") ?: "../../Tests/Fixtures")
    private val root = File(fixtures, "../../Knowledge")
    private val sites = WebResearch.TrustedSites.decode(File(root, "trusted-sites.json").readText())
    private val now = Instant.parse("2027-01-02T12:00:00Z")

    /** Antwort im Format der Responses-API mit zwei erlaubten und einer fremden Quelle */
    private val responsesReply = """
        {"id":"resp_1","model":"mistralai/mistral-5-flash","output":[
          {"type":"web_search_call","id":"ws_1","status":"completed"},
          {"type":"message","role":"assistant","content":[{"type":"output_text",
            "text":"- Die CAG-Repeatlänge ab 40 ist voll penetrant ([GeneReviews](https://www.ncbi.nlm.nih.gov/books/NBK1305/)).\n- Prädiktive Testung nur nach Beratung ([Blog](https://example.com/hd)), siehe https://www.orpha.net/de/disease/detail/399 .",
            "annotations":[
              {"type":"url_citation","url":"https://www.ncbi.nlm.nih.gov/books/NBK1305/","title":"Huntington Disease - GeneReviews","start_index":0,"end_index":10},
              {"type":"url_citation","url":"https://example.com/hd","title":"Blog"},
              {"type":"url_citation","url":"https://evil-orpha.net.example.org/x","title":"Falsch"}
            ]}]}],
         "usage":{"input_tokens":900,"output_tokens":200,"cost":0.0123,"server_tool_use_details":{"web_search_requests":2}}}
    """.trimIndent()

    @Test fun trustedSitesMatchDomainsAndSubdomainsOnly() {
        assertEquals("Orphanet", sites.siteFor("https://www.orpha.net/de/disease/detail/399")?.name)
        assertEquals("PubMed", sites.siteFor("https://pubmed.ncbi.nlm.nih.gov/123/")?.name)
        assertEquals("NCBI (GeneReviews, MedGen, ClinVar)", sites.siteFor("https://www.ncbi.nlm.nih.gov/books/NBK1116/")?.name)
        assertNull(sites.siteFor("https://notorpha.net/x"))
        assertNull(sites.siteFor("https://orpha.net.example.org/x"))
        assertNull(sites.siteFor("ftp://orpha.net/x"))
        assertNull(sites.siteFor("kein Link"))
    }

    @Test fun requestUsesWebSearchToolWithAllowedDomainsAndNoBookText() {
        val body = GenetikJson.parseToJsonElement(
            WebResearch.requestBody("mistralai/mistral-5-flash", "Chorea Huntington", "NOTIZ", sites)).jsonObject
        assertEquals("mistralai/mistral-5-flash", body["model"]!!.jsonPrimitive.content)
        val tool = body["tools"]!!.jsonArray.single().jsonObject
        assertEquals("openrouter:web_search", tool["type"]!!.jsonPrimitive.content)
        val params = tool["parameters"]!!.jsonObject
        assertEquals("exa", params["engine"]!!.jsonPrimitive.content)
        val domains = params["allowed_domains"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(sites.sites.map { it.domain }, domains)
        assertTrue("orpha.net" in domains)
        val input = body["input"]!!.jsonArray
        assertEquals(listOf("system", "user"), input.map { it.jsonObject["role"]!!.jsonPrimitive.content })
        val user = input[1].jsonObject["content"]!!.jsonPrimitive.content
        assertTrue(user.startsWith("Frage: Chorea Huntington") && "NOTIZ" in user)
        assertEquals(WebResearch.MAX_TOOL_CALLS, body["max_tool_calls"]!!.jsonPrimitive.content.toInt())
    }

    @Test fun questionLimitsLengthLikeVisuals() {
        assertEquals("Fragiles-X: Prämutation", WebResearch.question("Fragiles-X", "Prämutation"))
        assertEquals("Fragiles-X", WebResearch.question("Fragiles-X", "  "))
        assertFailsWith<VisualGeneration.GenerationException.TopicTooLong> { WebResearch.question("x".repeat(400)) }
        assertFailsWith<VisualGeneration.GenerationException.EmptyTopic> { WebResearch.question(" ", null) }
    }

    @Test fun keepsOnlyTrustedSourcesAndCleansText() {
        val reply = WebResearch.parseReply(200, responsesReply)
        assertEquals(0.0123, reply.cost)
        assertEquals(2, reply.searches)
        val a = WebResearch.answer("Chorea Huntington", reply, sites, "fallback", now)
        assertEquals(listOf("https://www.ncbi.nlm.nih.gov/books/NBK1305/", "https://www.orpha.net/de/disease/detail/399"), a.sources.map { it.url })
        assertEquals("Huntington Disease - GeneReviews", a.sources[0].title)
        assertEquals("Orphanet", a.sources[1].title)
        assertEquals(2, a.rejected)
        assertFalse("http" in a.summary, a.summary)
        assertFalse("Blog" in a.summary, a.summary)
        assertTrue("(GeneReviews)" in a.summary, a.summary)
        assertEquals("mistralai/mistral-5-flash", a.model)
        assertFalse(a.costEstimated)
        assertTrue(a.asText().contains("Quellen (aus dem Netz, nicht geprüft, Stand 2027-01-02)"))
    }

    @Test fun rejectsAnswerWithoutTrustedSource() {
        val body = """{"output":[{"type":"message","content":[{"type":"output_text","text":"Laut [Blog](https://example.com/a) ist das so.",
            "annotations":[{"type":"url_citation","url":"https://example.com/a"}]}]}]}"""
        val e = assertFailsWith<WebResearch.ResearchException.NoTrustedSources> {
            WebResearch.answer("Frage", WebResearch.parseReply(200, body), sites, "m", now)
        }
        assertEquals(1, e.rejected)
    }

    @Test fun readsChatCompletionsShapeAndEstimatesCost() {
        val body = """{"model":"m","choices":[{"message":{"content":"Text [Orphanet](https://www.orpha.net/x).",
            "annotations":[{"type":"url_citation","url_citation":{"url":"https://www.orpha.net/x","title":"Orphanet: X"}}]}}]}"""
        val a = WebResearch.answer("Frage", WebResearch.parseReply(200, body), sites, "m", now)
        assertEquals("Orphanet: X", a.sources.single().title)
        assertTrue(a.costEstimated)
        assertEquals(WebResearch.EXA_COST_PER_SEARCH, a.cost)
    }

    @Test fun httpErrorsAndEmptyRepliesThrow() {
        assertFailsWith<VisualGeneration.GenerationException.Http> {
            WebResearch.parseReply(400, """{"error":{"message":"bad"}}""")
        }
        assertFailsWith<VisualGeneration.GenerationException.NoContent> { WebResearch.parseReply(200, """{"output":[]}""") }
    }

    @Test fun researcherRetriesWithoutProviderFilterAndBooksCost() {
        val bodies = mutableListOf<String>()
        var booked = 0.0
        val r = WebResearcher(send = { body ->
            bodies += body
            if (bodies.size == 1) throw VisualGeneration.GenerationException.Http(404, "No endpoints found")
            WebResearch.parseReply(200, responsesReply)
        }, onCost = { booked += it }, now = { now }).research("Chorea Huntington", "mistralai/mistral-5-flash", sites)
        assertEquals(2, bodies.size)
        assertTrue("data_collection" in bodies[0])
        assertFalse("data_collection" in bodies[1])
        assertEquals(0.0123, booked)
        assertEquals(2, r.answer.sources.size)
        assertTrue(r.note != null)
    }
}
