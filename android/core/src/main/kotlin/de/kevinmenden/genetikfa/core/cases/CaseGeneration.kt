package de.kevinmenden.genetikfa.core.cases

import de.kevinmenden.genetikfa.core.Knowledge
import de.kevinmenden.genetikfa.core.newId
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration.GenerationException
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration.Message
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration.Routing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * KI-Fälle und KI-Rückmeldung zu freien Antworten (OpenRouter, wie [VisualGeneration]).
 * Gesendet werden nur das Thema, das Referenzwissen aus `Knowledge/`, der Fall selbst und ihre Antwort. Nie Buchtext.
 * Ein KI-Fall wird nur angenommen, wenn die Prüfungen der App ([CaseSpec.validate]) nichts finden.
 */
object CaseGeneration {
    /** Status eines KI-Falls (Liste und Fallspieler zeigen „KI-Fall, nicht geprüft“) */
    const val STATUS = "ki"
    /** Längere freie Antworten werden für die Rückmeldung gekürzt */
    const val MAX_ANSWER_LENGTH = 2000

    private fun resource(name: String) =
        CaseGeneration::class.java.getResourceAsStream("/genetikfa/$name")!!.bufferedReader().readText()

    /** Bausteine der Visualisierungen, aus der Systemanweisung für Visualisierungen übernommen */
    private val visualBlocks: String by lazy {
        val p = VisualGeneration.systemPrompt
        val start = p.indexOf("Bausteine")
        val end = p.indexOf("Außerdem:")
        if (start >= 0 && end > start) p.substring(start, end).trim() else ""
    }

    val systemPrompt: String by lazy {
        val catalogue = DiagnosticTest.entries.joinToString(", ") { "\"${it.id}\" (${it.label})" }
        resource("case-system-prompt.txt").trim() + "\n\n" + visualBlocks + "\n\nDiagnostik-Katalog (task tests): " + catalogue
    }

    fun userPrompt(topic: String, match: Knowledge.Topic?): String = buildString {
        append("Thema: ").append(topic)
        if (match != null) {
            append("\nThemen-ID: ").append(match.id)
            match.area?.let { append("\nBereichs-ID: ").append(it) }
        }
    }

    fun messages(topic: String, match: Knowledge.Topic?, context: String?, previous: Pair<String, List<String>>? = null): List<Message> {
        val system = if (context.isNullOrBlank()) systemPrompt else "$systemPrompt\n\n# Referenzwissen\n\n$context"
        val m = mutableListOf(Message("system", system), Message("user", userPrompt(topic, match)))
        if (previous != null) {
            m += Message("assistant", previous.first)
            m += Message("user", "Die App hat Fehler im Fall gefunden: " + previous.second.joinToString(" ") +
                " Bitte korrigiere den ganzen Fall und antworte wieder nur mit dem JSON.")
        }
        return m
    }

    /** Anfrage mit JSON-Ausgabe (ohne Schema, der Fall ist dafür zu verschachtelt; die App prüft selbst) */
    fun requestBody(model: String, messages: List<Message>, routing: Routing = Routing.STRICT, json: Boolean = true): String =
        buildJsonObject {
            put("model", model)
            put("messages", JsonArray(messages.map { buildJsonObject { put("role", it.role); put("content", it.content) } }))
            put("temperature", if (json) 0.4 else 0.2)
            when (routing) {
                Routing.STRICT -> {
                    if (json) put("response_format", buildJsonObject { put("type", "json_object") })
                    put("provider", buildJsonObject { put("require_parameters", true); put("data_collection", "deny") })
                }
                Routing.RELAXED -> put("provider", buildJsonObject { put("data_collection", "deny") })
                Routing.OPEN -> {}
            }
        }.toString()

    /**
     * Liest die Antwort als Fall und prüft ihn. Kennung, Status und Version setzt die App;
     * Thema und Bereich aus dem Treffer in `Knowledge/`, Orphanet-Codes nur, wenn es sie gibt.
     */
    fun parseCase(content: String, match: Knowledge.Topic?, knownOrpha: Set<Int>, id: String = "ki-" + newId().lowercase()): Pair<CaseSpec, List<String>> {
        var text = content.trim()
        val start = text.indexOf('{'); val end = text.lastIndexOf('}')
        if (start >= 0 && end > start) text = text.substring(start, end + 1)
        val raw = try {
            val obj = Json.parseToJsonElement(text).jsonObject
            CaseSpec.decode(JsonObject(obj + ("id" to JsonPrimitive(id))).toString())
        } catch (e: Exception) {
            throw GenerationException.InvalidJSON((e.message ?: e.toString()).take(300))
        }
        val spec = raw.copy(
            id = id, version = CaseSpec.CURRENT_VERSION, status = STATUS,
            topic = match?.id ?: raw.topic, area = match?.area ?: raw.area,
            orpha = raw.orpha.filter { it in knownOrpha },
        )
        val problems = spec.validate().toMutableList()
        if (spec.steps.size < 3) problems += "Der Fall braucht mindestens drei Schritte."
        if (spec.steps.none { it.stage == CaseStep.Stage.COUNSELLING }) problems += "Ein Beratungsschritt fehlt."
        if (spec.steps.any { it.task is CaseTask.Unsupported }) problems += "Unbekannter Aufgabentyp; erlaubt sind checklist, inheritance, choice, tests, acmg, risk, repeatCategory."
        return spec to problems
    }

    // Rückmeldung zu einer freien Antwort

    val feedbackSystemPrompt = """
        Du bist Prüferin in der deutschen Facharztprüfung Humangenetik und gibst einer Kandidatin kurze Rückmeldung auf ihre freie Antwort zu einem erfundenen Übungsfall.
        Antworte auf Deutsch in höchstens 5 kurzen Sätzen oder Stichpunkten, ohne Überschrift: was gut ist, was fehlt oder falsch ist, und ein Tipp für die mündliche Prüfung (Formulierung, Reihenfolge, was Prüfer hören wollen).
        Halte dich an die erwarteten Punkte und das Referenzwissen. Erfinde keine Fakten. Ist die Antwort leer oder ohne Bezug, sag das freundlich.
    """.trimIndent()

    fun feedbackMessages(case: CaseSpec, index: Int, answer: String, context: String?): List<Message> {
        val step = case.steps[index]
        val facts = case.steps.take(index + 1).map { it.info }.filter { it.isNotBlank() }.joinToString("\n")
        val expected = (step.task as? CaseTask.Checklist)?.points.orEmpty().joinToString("\n") { "- $it" }
        val system = if (context.isNullOrBlank()) feedbackSystemPrompt else "$feedbackSystemPrompt\n\n# Referenzwissen\n\n$context"
        val user = buildString {
            append("Fall: ").append(case.title).append("\n\nBisherige Angaben:\n").append(facts)
            append("\n\nFrage: ").append(step.question)
            if (expected.isNotEmpty()) append("\n\nErwartete Punkte:\n").append(expected)
            if (step.explanation.isNotBlank()) append("\n\nMusterlösung: ").append(step.explanation)
            append("\n\nAntwort der Kandidatin:\n").append(answer.trim().take(MAX_ANSWER_LENGTH))
        }
        return listOf(Message("system", system), Message("user", user))
    }
}

/**
 * Erzeugt einen Fall wie [de.kevinmenden.genetikfa.core.visuals.VisualGenerator]: bei „keine Anbieter“ lockern,
 * höchstens zwei Antworten, beim zweiten Mal mit den gefundenen Fehlern. Ein Fall mit Fehlern wird nicht zurückgegeben.
 */
class CaseGenerator(
    private val send: (body: String) -> VisualGeneration.Reply,
    private val onReply: (VisualGeneration.Reply) -> Unit = {},
) {
    data class Result(val case: CaseSpec, val cost: Double, val note: String?, val usedContext: Boolean)

    fun generate(rawTopic: String, model: String, knowledge: Knowledge?, useContext: Boolean = true): Result {
        val topic = VisualGeneration.checkTopic(rawTopic)
        val match = knowledge?.matchTopics(topic)?.firstOrNull()
        val context = if (useContext) knowledge?.buildContext(topic) else null
        val known = knowledge?.diseases?.diseases?.map { it.orpha }?.toSet().orEmpty()
        var messages = CaseGeneration.messages(topic, match, context)
        var total = 0.0
        var routing = Routing.STRICT
        var attempt = 0
        var problems: List<String> = emptyList()
        while (attempt < 2) {
            val reply = try {
                send(CaseGeneration.requestBody(model, messages, routing))
            } catch (e: Exception) {
                if (!VisualGeneration.isNoEndpoint(e)) throw e
                routing = routing.next ?: throw e
                continue
            }
            attempt += 1
            total += maxOf(reply.cost ?: 0.0, 0.0)
            onReply(reply)
            problems = try {
                val (case, found) = CaseGeneration.parseCase(reply.content, match, known)
                if (found.isEmpty()) return Result(case, total, routing.note, !context.isNullOrBlank())
                found
            } catch (e: GenerationException) {
                listOf(e.message ?: "Fehler")
            }
            messages = CaseGeneration.messages(topic, match, context, previous = reply.content to problems)
        }
        throw GenerationException.Invalid(problems.take(5))
    }

    /** Kurze Rückmeldung zu einer freien Antwort (Klartext) */
    fun feedback(case: CaseSpec, index: Int, answer: String, model: String, knowledge: Knowledge?): VisualGeneration.Reply {
        require(answer.isNotBlank()) { "Bitte zuerst eine Antwort schreiben." }
        val query = listOfNotNull(case.topic?.let { t -> knowledge?.topics?.topics?.firstOrNull { it.id == t }?.title }, case.title).joinToString(" ")
        val context = knowledge?.buildContext(query)
        val messages = CaseGeneration.feedbackMessages(case, index, answer, context)
        var routing = Routing.STRICT
        while (true) {
            try {
                return send(CaseGeneration.requestBody(model, messages, routing, json = false)).also(onReply)
            } catch (e: Exception) {
                if (!VisualGeneration.isNoEndpoint(e)) throw e
                routing = routing.next ?: throw e
            }
        }
    }
}
