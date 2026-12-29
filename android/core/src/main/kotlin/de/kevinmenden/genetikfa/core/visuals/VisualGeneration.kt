package de.kevinmenden.genetikfa.core.visuals

import de.kevinmenden.genetikfa.core.GenetikJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId

/**
 * Erstellt Visualisierungen über ein Sprachmodell (OpenRouter, OpenAI-kompatibel), wie `VisualGeneration.swift`.
 * Gesendet wird nur das Thema, das die Nutzerin selbst eintippt. Nie Buchtext.
 * Das Modell füllt [VisualSpec] als JSON aus; die App prüft und rechnet selbst nach.
 * Netzwerk macht die App; hier stehen nur Anfrage, Antwortprüfung und Fehlertexte.
 */
object VisualGeneration {
    /** Längeres Thema wird abgelehnt, damit nicht versehentlich Buchpassagen eingefügt werden */
    const val MAX_TOPIC_LENGTH = 300
    const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"

    enum class Kind(val raw: String, val label: String) {
        AUTOMATIC("automatic", "Passend wählen"),
        PEDIGREE("pedigree", "Stammbaum"),
        BAYES("bayes", "Bayes-Risiko"),
        PUNNETT("punnett", "Kreuzungsschema"),
        REPEAT_RANGES("repeatRanges", "Repeat-Bereiche"),
        COMPARISON("comparison", "Vergleichstabelle"),
        FLOWCHART("flowchart", "Ablaufdiagramm"),
        IDEOGRAM("ideogram", "Chromosomen-Ideogramm"),
        IMPRINTING("imprinting", "Imprinting/UPD"),
        ACMG("acmg", "ACMG-Klassifikation"),
    }

    sealed class GenerationException(message: String) : Exception(message) {
        class EmptyTopic : GenerationException("Bitte ein Thema eingeben.")
        class TopicTooLong : GenerationException(
            "Das Thema ist zu lang (höchstens $MAX_TOPIC_LENGTH Zeichen). Bitte nur ein Stichwort oder eine kurze Frage, keine Buchzitate.")
        class NoKey : GenerationException("Kein OpenRouter-Schlüssel hinterlegt (Heute › Zahnrad › KI).")
        class Http(val code: Int, val detail: String) : GenerationException(
            if (code == 404 && detail.contains("endpoint", ignoreCase = true))
                "Für dieses Modell gibt es bei OpenRouter gerade keinen passenden Anbieter. Bitte die Schreibweise prüfen (z. B. „mistralai/…“), die Datenschutz-Einstellungen im OpenRouter-Konto (openrouter.ai/settings/privacy) ansehen oder ein anderes Modell wählen. ($detail)"
            else "OpenRouter meldet Fehler $code: $detail")
        class NoContent : GenerationException("Das Modell hat keine Antwort geliefert.")
        class InvalidJSON(detail: String) : GenerationException("Die Antwort war kein gültiges Format: $detail")
        class Invalid(val problems: List<String>) : GenerationException("Die Visualisierung ist fehlerhaft: " + problems.joinToString(" "))
        class BudgetExceeded : GenerationException("Das Monatslimit für KI-Kosten ist erreicht (Heute › Zahnrad › KI).")
    }

    fun checkTopic(topic: String): String {
        val t = topic.trim()
        if (t.isEmpty()) throw GenerationException.EmptyTopic()
        if (t.codePointCount(0, t.length) > MAX_TOPIC_LENGTH) throw GenerationException.TopicTooLong()
        return t
    }

    private fun resource(name: String) =
        VisualGeneration::class.java.getResourceAsStream("/genetikfa/$name")!!.bufferedReader().readText()

    /** Systemanweisung, identisch mit iOS (Datei `resources/genetikfa/visual-system-prompt.txt`) */
    val systemPrompt: String by lazy { resource("visual-system-prompt.txt") }

    /** JSON-Schema für `response_format`. Bewusst locker (strict = false), die App prüft selbst. */
    val jsonSchema: String by lazy { resource("visual-schema.json") }

    fun userPrompt(topic: String, kind: Kind): String =
        "Thema: $topic" + if (kind != Kind.AUTOMATIC) "\nBaustein: ${kind.raw}" else ""

    @Serializable data class Message(val role: String, val content: String)

    /**
     * Nachrichten für einen ersten Versuch; bei einer Korrektur werden Antwort und Fehler angehängt.
     * [context] ist das Referenzwissen aus `Knowledge/` (siehe [de.kevinmenden.genetikfa.core.Knowledge]).
     * Es steht als eigener Abschnitt nach dem System-Prompt in derselben Systemnachricht, weil nicht
     * jeder Anbieter mehrere Systemnachrichten annimmt. Buchtext wird nie gesendet.
     */
    fun messages(topic: String, kind: Kind, previous: Pair<String, List<String>>? = null, context: String? = null): List<Message> {
        val system = if (context.isNullOrBlank()) systemPrompt else "$systemPrompt\n\n# Referenzwissen\n\n$context"
        val m = mutableListOf(Message("system", system), Message("user", userPrompt(topic, kind)))
        if (previous != null) {
            m += Message("assistant", previous.first)
            m += Message("user", "Die App hat Fehler gefunden: " + previous.second.joinToString(" ") +
                " Bitte korrigiere und antworte wieder nur mit dem JSON.")
        }
        return m
    }

    /**
     * Wie streng OpenRouter Anbieter auswählt. Nicht jedes Modell hat Anbieter, die strukturierte
     * Ausgabe und „keine Datenspeicherung“ zugleich können; dann wird schrittweise gelockert.
     */
    enum class Routing(val note: String?) {
        /** JSON-Schema erzwungen, nur Anbieter ohne Datenspeicherung */
        STRICT(null),
        /** JSON ohne Schema, nur Anbieter ohne Datenspeicherung */
        RELAXED("Modell ohne Schema-Unterstützung: Format nur per Anweisung."),
        /** Keine Vorgaben (Anbieter darf Anfragen speichern; gesendet wird nur das Thema) */
        OPEN("Für dieses Modell gab es keinen Anbieter ohne Datenspeicherung; gesendet wurde nur das Thema.");

        val next: Routing? get() = entries.getOrNull(ordinal + 1)
    }

    fun requestBody(model: String, messages: List<Message>, routing: Routing = Routing.STRICT): String {
        val body = buildJsonObject {
            put("model", model)
            put("messages", JsonArray(messages.map { buildJsonObject { put("role", it.role); put("content", it.content) } }))
            put("temperature", 0.2)
            when (routing) {
                Routing.STRICT -> {
                    put("response_format", buildJsonObject {
                        put("type", "json_schema")
                        put("json_schema", buildJsonObject {
                            put("name", "visual_spec"); put("strict", false)
                            put("schema", Json.parseToJsonElement(jsonSchema))
                        })
                    })
                    put("provider", buildJsonObject { put("require_parameters", true); put("data_collection", "deny") })
                }
                Routing.RELAXED -> put("provider", buildJsonObject { put("data_collection", "deny") })
                Routing.OPEN -> {}
            }
        }
        return body.toString()
    }

    /** Kopfzeilen für die Anfrage (Schlüssel nur hier, nie im Log) */
    fun headers(apiKey: String) = mapOf(
        "Authorization" to "Bearer $apiKey",
        "Content-Type" to "application/json",
        "X-Title" to "GenetikFA",
    )

    /** OpenRouter fand keinen Anbieter für die gewünschten Parameter → nächste Stufe versuchen */
    fun isNoEndpoint(e: Throwable) = e is GenerationException.Http && e.code == 404 && e.detail.contains("endpoint", ignoreCase = true)

    data class Reply(
        val content: String,
        /** Kosten in OpenRouter-Credits (US-Dollar) */
        val cost: Double?,
        val model: String?,
    )

    @Serializable private data class RawResponse(
        val choices: List<Choice>? = null, val usage: Usage? = null, val model: String? = null, val error: Err? = null,
    ) {
        @Serializable data class Choice(val message: Msg? = null)
        @Serializable data class Msg(val content: String? = null)
        @Serializable data class Usage(val cost: Double? = null)
        @Serializable data class Err(val message: String? = null)
    }

    fun parseReply(status: Int, body: String): Reply {
        val raw = runCatching { GenetikJson.decodeFromString(RawResponse.serializer(), body) }.getOrNull()
        if (status !in 200..299 || raw?.error != null) {
            throw GenerationException.Http(status, raw?.error?.message ?: body.take(300))
        }
        val content = raw?.choices?.firstOrNull()?.message?.content
        if (content.isNullOrEmpty()) throw GenerationException.NoContent()
        return Reply(content, raw.usage?.cost, raw.model)
    }

    /**
     * Liest die Antwort als [VisualSpec] (auch mit ```json-Zaun) und prüft sie.
     * Gibt Spec und Prüfprobleme zurück; Problemliste leer = in Ordnung.
     */
    fun parseSpec(content: String, model: String, date: Instant): Pair<VisualSpec, List<String>> {
        var text = content.trim()
        val start = text.indexOf('{'); val end = text.lastIndexOf('}')
        if (start >= 0 && end > start) text = text.substring(start, end + 1)
        val spec = try {
            VisualSpec.decode(text)
        } catch (e: Exception) {
            throw GenerationException.InvalidJSON((e.message ?: e.toString()).take(300))
        }.copy(source = VisualSource(VisualSource.Kind.AI, model, date), version = VisualSpec.CURRENT_VERSION)
        return spec to spec.validate()
    }
}

/**
 * Ablauf einer Erzeugung wie in der iOS-App: bei „keine Anbieter“ schrittweise lockern (zählt nicht als Versuch),
 * höchstens zwei Antworten, beim zweiten Mal mit den gefundenen Fehlern als Korrekturauftrag.
 * [send] schickt den Anfragetext ab (blockierend) und wirft bei HTTP-Fehlern; [onReply] verbucht die Kosten.
 */
class VisualGenerator(
    private val send: (body: String) -> VisualGeneration.Reply,
    private val onReply: (VisualGeneration.Reply) -> Unit = {},
    private val now: () -> Instant = Instant::now,
) {
    data class Result(val spec: VisualSpec, val problems: List<String>, val cost: Double, val note: String?, val usedContext: Boolean)

    fun generate(rawTopic: String, kind: VisualGeneration.Kind, model: String, context: String? = null): Result {
        val topic = VisualGeneration.checkTopic(rawTopic)
        var messages = VisualGeneration.messages(topic, kind, context = context)
        var total = 0.0
        var last: Pair<VisualSpec, List<String>>? = null
        var routing = VisualGeneration.Routing.STRICT
        var attempt = 0
        while (attempt < 2) {
            val reply = try {
                send(VisualGeneration.requestBody(model, messages, routing))
            } catch (e: Exception) {
                if (!VisualGeneration.isNoEndpoint(e)) throw e
                routing = routing.next ?: throw e
                continue
            }
            attempt += 1
            total += maxOf(reply.cost ?: 0.0, 0.0)
            onReply(reply)
            try {
                val parsed = VisualGeneration.parseSpec(reply.content, reply.model ?: model, now())
                last = parsed
                if (parsed.second.isEmpty() || attempt == 2) break
                messages = VisualGeneration.messages(topic, kind, previous = reply.content to parsed.second, context = context)
            } catch (e: VisualGeneration.GenerationException) {
                if (attempt == 2) throw e
                messages = VisualGeneration.messages(topic, kind, previous = reply.content to listOf(e.message ?: "Fehler"), context = context)
            }
        }
        val (spec, problems) = last ?: throw VisualGeneration.GenerationException.NoContent()
        return Result(spec, problems, total, routing.note, !context.isNullOrBlank())
    }
}

/** Monatliche Kosten zählen, damit ein Limit greifen kann */
@Serializable
data class SpendingLedger(val month: String = "", val total: Double = 0.0, val requests: Int = 0) {
    companion object {
        fun monthKey(date: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
            val d = date.atZone(zone)
            return String.format(java.util.Locale.ROOT, "%04d-%02d", d.year, d.monthValue)
        }
    }

    fun current(date: Instant, zone: ZoneId = ZoneId.systemDefault()): SpendingLedger {
        val key = monthKey(date, zone)
        return if (key == month) this else SpendingLedger(key)
    }

    fun adding(cost: Double?, date: Instant, zone: ZoneId = ZoneId.systemDefault()): SpendingLedger {
        val l = current(date, zone)
        return l.copy(total = l.total + maxOf(cost ?: 0.0, 0.0), requests = l.requests + 1)
    }
}

