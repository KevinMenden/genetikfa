package de.kevinmenden.genetikfa.core.research

import de.kevinmenden.genetikfa.core.GenetikJson
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration.GenerationException
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration.Routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URI
import java.time.Instant

/**
 * „Tiefer gehen“: Websuche nur auf vertrauenswürdigen Seiten (`Knowledge/trusted-sites.json`), über das
 * Server-Tool `openrouter:web_search` der OpenRouter-Responses-API (Beta, Stand 2027-01).
 *
 * Gesendet werden nur das Thema bzw. die Frage und, falls eingeschaltet, das eingebaute Referenzwissen. Nie Buchtext.
 * Die App prüft jede Quelle selbst nach: Links auf andere Seiten werden verworfen, und ohne mindestens eine Quelle
 * von einer erlaubten Seite gibt es keine Antwort.
 */
object WebResearch {
    const val ENDPOINT = "https://openrouter.ai/api/v1/responses"
    /** Exa kann erlaubte Domains sicher filtern und ist auch für Modelle ohne eigene Suche (Mistral) da */
    const val ENGINE = "exa"
    const val MAX_RESULTS = 5
    /** Höchstens so viele Werkzeugaufrufe (Suchen) je Anfrage, damit die Kosten klein bleiben */
    const val MAX_TOOL_CALLS = 3
    /** Exa je Suche (bis 10 Treffer), Stand 2027-01; nur zur Schätzung, wenn OpenRouter keine Kosten meldet */
    const val EXA_COST_PER_SEARCH = 0.007

    @Serializable data class Site(val domain: String, val name: String, val language: String? = null)
    @Serializable data class TrustedSites(val version: Int = 1, val sites: List<Site> = emptyList()) {
        /** Seite, zu der die Adresse gehört (gleiche Domain oder Subdomain), sonst null */
        fun siteFor(url: String): Site? {
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
            if (uri.scheme?.lowercase() !in setOf("https", "http")) return null
            val host = uri.host?.lowercase()?.trimEnd('.')?.removePrefix("www.") ?: return null
            return sites.filter { host == it.domain || host.endsWith("." + it.domain) }.maxByOrNull { it.domain.length }
        }

        companion object {
            fun decode(json: String): TrustedSites = GenetikJson.decodeFromString(serializer(), json)
        }
    }

    @Serializable data class Source(val url: String, val title: String, val site: String)

    /** Ergebnis einer Suche. [summary] ist Markdown ohne Links; die Quellen stehen in [sources]. */
    @Serializable data class Answer(
        val question: String,
        val summary: String,
        val sources: List<Source>,
        /** Verworfene Links auf nicht erlaubte Seiten */
        val rejected: Int,
        val searches: Int,
        val cost: Double,
        /** true, wenn OpenRouter keine Kosten gemeldet hat und die App geschätzt hat */
        val costEstimated: Boolean,
        val model: String?,
        val date: String,
    ) {
        /** Als Text für Karteikarte oder Notiz */
        fun asText(): String = buildString {
            append(summary.trim())
            append("\n\nQuellen (aus dem Netz, nicht geprüft, Stand ").append(date.take(10)).append("):")
            sources.forEach { append("\n- ").append(it.title).append(" (").append(it.site).append("): ").append(it.url) }
        }
    }

    sealed class ResearchException(message: String) : Exception(message) {
        class NoTrustedSources(val rejected: Int) : ResearchException(
            "Die Suche hat keine Quelle von den erlaubten Seiten geliefert" +
                (if (rejected > 0) " ($rejected Links auf andere Seiten verworfen)" else "") +
                ". Bitte die Frage anders formulieren.")
    }

    val systemPrompt: String = """
        Du hilfst einer Ärztin in der Weiterbildung Humangenetik bei der Vorbereitung auf die Facharztprüfung in Deutschland.
        Recherchiere mit der Websuche zur Frage der Nutzerin. Verwende nur Treffer der Suche, kein Wissen ohne Beleg.
        Antworte auf Deutsch, sachlich und knapp: höchstens 250 Wörter, als kurze Absätze oder Stichpunkte mit "- ", Fachbegriffe wie in deutschen Lehrbüchern.
        Setze direkt nach jeder Aussage die Quelle als Markdown-Link [Kurztitel](URL). Nenne nur URLs, die die Suche geliefert hat.
        Wenn die Treffer die Frage nicht beantworten, sage das in einem Satz.
        Keine Therapie- oder Diagnoseempfehlung für echte Patienten. Neue Leitlinien oder Zahlen mit Jahr nennen.
    """.trimIndent()

    /** Frage aus Thema und optionaler eigener Frage; gleiche Längengrenze wie bei Visualisierungen (kein Buchtext) */
    fun question(topic: String, own: String? = null): String {
        val t = topic.trim()
        val o = own?.trim().orEmpty()
        return VisualGeneration.checkTopic(if (o.isEmpty()) t else if (t.isEmpty()) o else "$t: $o")
    }

    fun userPrompt(question: String, context: String?): String = buildString {
        append("Frage: ").append(question)
        if (!context.isNullOrBlank()) {
            append("\n\nDas weiß die Nutzerin schon aus der App (nicht wiederholen, nur ergänzen, berichtigen oder vertiefen):\n\n")
            append(context)
        }
    }

    fun requestBody(model: String, question: String, context: String?, sites: TrustedSites, routing: Routing = Routing.STRICT): String =
        buildJsonObject {
            put("model", model)
            put("input", buildJsonArray {
                add(message("system", systemPrompt))
                add(message("user", userPrompt(question, context)))
            })
            put("tools", buildJsonArray {
                add(buildJsonObject {
                    put("type", "openrouter:web_search")
                    put("parameters", buildJsonObject {
                        put("engine", ENGINE)
                        put("max_results", MAX_RESULTS)
                        put("search_context_size", "low")
                        put("allowed_domains", JsonArray(sites.sites.map { JsonPrimitive(it.domain) }))
                    })
                })
            })
            put("max_tool_calls", MAX_TOOL_CALLS)
            put("temperature", 0.2)
            when (routing) {
                Routing.STRICT, Routing.RELAXED -> put("provider", buildJsonObject { put("data_collection", "deny") })
                Routing.OPEN -> {}
            }
        }.toString()

    private fun message(role: String, text: String) = buildJsonObject {
        put("type", "message"); put("role", role); put("content", text)
    }

    /** Rohe Antwort: Text, gefundene Links (Anmerkungen), Kosten, Zahl der Suchen */
    data class Reply(val text: String, val citations: List<Pair<String, String?>>, val cost: Double?, val searches: Int?, val model: String?)

    private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.arr(): JsonArray? = this as? JsonArray
    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull

    /**
     * Liest die Antwort der Responses-API (`output[].content[].annotations[]` mit `url_citation`).
     * Nimmt zur Sicherheit auch das Chat-Completions-Format (`choices[0].message`), falls OpenRouter es so liefert.
     */
    fun parseReply(status: Int, body: String): Reply {
        val root = runCatching { GenetikJson.parseToJsonElement(body).jsonObject }.getOrNull()
        val error = root?.get("error")
        val errorMessage = error.obj()?.get("message").str() ?: error.str()
        if (status !in 200..299 || (error != null && error !is kotlinx.serialization.json.JsonNull)) {
            throw GenerationException.Http(status, errorMessage ?: body.take(300))
        }
        root ?: throw GenerationException.NoContent()
        val texts = mutableListOf<String>()
        val citations = mutableListOf<Pair<String, String?>>()
        fun annotations(list: JsonElement?) = list.arr()?.forEach { a ->
            val o = a.obj() ?: return@forEach
            val c = o["url_citation"].obj() ?: o
            c["url"].str()?.let { citations += it to c["title"].str() }
        }
        root["output"].arr()?.forEach { item ->
            val o = item.obj() ?: return@forEach
            if (o["type"].str() != "message") return@forEach
            o["content"].arr()?.forEach { part ->
                val p = part.obj() ?: return@forEach
                if (p["type"].str() == "output_text" || p["type"].str() == "text") {
                    p["text"].str()?.let { texts += it }
                    annotations(p["annotations"])
                }
            }
        }
        if (texts.isEmpty()) {
            root["choices"].arr()?.firstOrNull().obj()?.get("message").obj()?.let { m ->
                m["content"].str()?.let { texts += it }
                annotations(m["annotations"])
            }
        }
        val text = texts.joinToString("\n\n").trim()
        if (text.isEmpty()) throw GenerationException.NoContent()
        val usage = root["usage"].obj()
        val cost = usage?.get("cost")?.jsonPrimitive?.doubleOrNull
        val searches = usage?.get("server_tool_use_details").obj()?.get("web_search_requests")?.jsonPrimitive?.intOrNull
            ?: usage?.get("server_tool_use").obj()?.get("web_search_requests")?.jsonPrimitive?.intOrNull
        return Reply(text, citations, cost, searches, root["model"].str())
    }

    private val markdownLink = Regex("""\[([^\]\n]{1,200})]\((https?://[^\s)]+)\)""")
    private val bareUrl = Regex("""https?://[^\s)\]>]+""")

    /**
     * Prüft die Quellen: nur Links auf erlaubte Seiten bleiben. Im Text werden Links zu ihrem Kurztitel
     * (die Quellen stehen darunter), Links auf andere Seiten und nackte Adressen fallen weg.
     */
    fun answer(question: String, reply: Reply, sites: TrustedSites, model: String, now: Instant): Answer {
        val found = LinkedHashMap<String, Source>()
        var rejected = 0
        val seenRejected = mutableSetOf<String>()
        fun consider(url: String, title: String?) {
            val clean = url.trim().trimEnd('.', ',', ';')
            val key = clean.removeSuffix("/")
            val site = sites.siteFor(clean)
            if (site == null) { if (seenRejected.add(key)) rejected += 1; return }
            val existing = found[key]
            val t = title?.trim()?.takeIf { it.isNotEmpty() }
            if (existing == null) found[key] = Source(clean, t ?: site.name, site.name)
            else if (t != null && existing.title == site.name) found[key] = existing.copy(title = t)
        }
        reply.citations.forEach { (u, t) -> consider(u, t) }
        markdownLink.findAll(reply.text).forEach { consider(it.groupValues[2], null) }
        var summary = markdownLink.replace(reply.text) { m ->
            if (sites.siteFor(m.groupValues[2]) != null) m.groupValues[1] else ""
        }
        summary = bareUrl.replace(summary) { m -> consider(m.value, null); "" }
        summary = summary.lines().joinToString("\n") { it.replace(Regex("""\(\s*\)"""), "").trimEnd() }
            .replace(Regex("""\n{3,}"""), "\n\n").trim()
        if (found.isEmpty()) throw ResearchException.NoTrustedSources(rejected)
        val searches = reply.searches ?: 1
        return Answer(
            question = question, summary = summary, sources = found.values.toList(), rejected = rejected,
            searches = searches, cost = reply.cost ?: (searches * EXA_COST_PER_SEARCH), costEstimated = reply.cost == null,
            model = reply.model ?: model, date = now.toString(),
        )
    }
}

/**
 * Ablauf einer Suche: bei „keine Anbieter“ ohne Datenschutz-Vorgabe erneut versuchen.
 * [send] schickt den Anfragetext ab (blockierend) und wirft bei HTTP-Fehlern; [onCost] verbucht die Kosten,
 * auch wenn die Antwort danach verworfen wird.
 */
class WebResearcher(
    private val send: (body: String) -> WebResearch.Reply,
    private val onCost: (Double) -> Unit = {},
    private val now: () -> Instant = Instant::now,
) {
    data class Result(val answer: WebResearch.Answer, val note: String?)

    fun research(question: String, model: String, sites: WebResearch.TrustedSites, context: String? = null): Result {
        var routing = Routing.RELAXED
        while (true) {
            val reply = try {
                send(WebResearch.requestBody(model, question, context, sites, routing))
            } catch (e: Exception) {
                if (!VisualGeneration.isNoEndpoint(e)) throw e
                routing = routing.next ?: throw e
                continue
            }
            onCost(reply.cost ?: ((reply.searches ?: 1) * WebResearch.EXA_COST_PER_SEARCH))
            return Result(WebResearch.answer(question, reply, sites, model, now()), if (routing == Routing.OPEN) routing.note else null)
        }
    }
}
