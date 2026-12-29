package de.kevinmenden.genetikfa.core.visuals

import de.kevinmenden.genetikfa.core.GenetikJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * Beschreibung einer Visualisierung, wie `VisualSpec.swift`. Eine KI (oder ein Beispiel, oder die Nutzerin)
 * füllt dieses Format aus, die App zeichnet es nativ. Neue Bausteine nur hinzufügen, nie umbenennen.
 */
@Serializable(with = VisualSpec.Serializer::class)
data class VisualSpec(
    val title: String,
    /** Kurze Erklärung in 1–3 Sätzen */
    val summary: String = "",
    val content: VisualContent,
    /** Merkpunkte für die mündliche Prüfung */
    val keyPoints: List<String> = emptyList(),
    /** Herkunft (Beispiel, KI, selbst erstellt) */
    val source: VisualSource? = null,
    val version: Int = CURRENT_VERSION,
) {
    companion object {
        const val CURRENT_VERSION = 1

        /** Kompakt wie Swifts JSONEncoder (für gespeicherte Beschreibungen) */
        private val compact = Json(GenetikJson) { prettyPrint = false; prettyPrintIndent = "    " }

        fun decode(text: String): VisualSpec = GenetikJson.decodeFromString(Serializer, text)
    }

    fun toJson(): String = compact.encodeToString(Serializer, this)

    /** Prüft die Beschreibung; leere Liste = in Ordnung. */
    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (title.isBlank()) p += "Titel fehlt."
        return p + content.validate()
    }

    object Serializer : KSerializer<VisualSpec> {
        override val descriptor = buildClassSerialDescriptor("VisualSpec")

        override fun serialize(encoder: Encoder, value: VisualSpec) {
            val json = (encoder as JsonEncoder).json
            val obj = buildJsonObject {
                put("version", value.version)
                put("title", value.title)
                put("summary", value.summary)
                put("content", VisualContent.toJson(json, value.content))
                put("keyPoints", JsonArray(value.keyPoints.map { JsonPrimitive(it) }))
                value.source?.let { put("source", json.encodeToJsonElement(VisualSource.serializer(), it)) }
            }
            encoder.encodeJsonElement(obj)
        }

        override fun deserialize(decoder: Decoder): VisualSpec {
            val json = (decoder as JsonDecoder).json
            val obj = decoder.decodeJsonElement() as? JsonObject ?: throw SerializationException("Beschreibung muss ein Objekt sein")
            fun str(k: String) = (obj[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val title = str("title") ?: throw SerializationException("title fehlt")
            val content = obj["content"] ?: throw SerializationException("content fehlt")
            return VisualSpec(
                title = title,
                summary = str("summary") ?: "",
                content = VisualContent.fromJson(json, content),
                keyPoints = (obj["keyPoints"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
                // Wie Swift `try?`: eine kaputte Quellenangabe macht die Beschreibung nicht unlesbar
                source = obj["source"]?.let { runCatching { json.decodeFromJsonElement(VisualSource.serializer(), it) }.getOrNull() },
                version = (obj["version"] as? JsonPrimitive)?.intOrNull ?: 1,
            )
        }
    }
}

/** Baustein. JSON: {"kind": "pedigree", "pedigree": {...}} */
sealed class VisualContent {
    data class PedigreeContent(val value: Pedigree) : VisualContent()
    data class BayesContent(val value: BayesProblem) : VisualContent()
    data class PunnettContent(val value: PunnettSpec) : VisualContent()
    data class FlowchartContent(val value: Flowchart) : VisualContent()
    data class ComparisonContent(val value: ComparisonTable) : VisualContent()
    data class RepeatRangesContent(val value: RepeatRanges) : VisualContent()
    data class IdeogramContent(val value: IdeogramSpec) : VisualContent()
    data class ImprintingContent(val value: ImprintingScheme) : VisualContent()
    data class AcmgContent(val value: ACMGSpec) : VisualContent()
    /** Unbekannter Baustein aus einer neueren App-Version: bleibt erhalten, wird als „nicht unterstützt“ angezeigt. */
    data class Unsupported(val kindName: String, val raw: JsonObject = JsonObject(emptyMap())) : VisualContent()

    val kind: String
        get() = when (this) {
            is PedigreeContent -> "pedigree"
            is BayesContent -> "bayes"
            is PunnettContent -> "punnett"
            is FlowchartContent -> "flowchart"
            is ComparisonContent -> "comparison"
            is RepeatRangesContent -> "repeatRanges"
            is IdeogramContent -> "ideogram"
            is ImprintingContent -> "imprinting"
            is AcmgContent -> "acmg"
            is Unsupported -> kindName
        }

    val kindLabel: String
        get() = when (this) {
            is PedigreeContent -> "Stammbaum"
            is BayesContent -> "Bayes-Risiko"
            is PunnettContent -> "Erbgang"
            is FlowchartContent -> "Ablauf"
            is ComparisonContent -> "Vergleich"
            is RepeatRangesContent -> "Repeat-Bereiche"
            is IdeogramContent -> "Chromosomen"
            is ImprintingContent -> "Imprinting/UPD"
            is AcmgContent -> "ACMG-Klassifikation"
            is Unsupported -> "Unbekannt"
        }

    fun validate(): List<String> = when (this) {
        is PedigreeContent -> value.validate()
        is BayesContent -> value.validate()
        is PunnettContent -> value.validate()
        is FlowchartContent -> value.validate()
        is ComparisonContent -> value.validate()
        is RepeatRangesContent -> value.validate()
        is IdeogramContent -> value.validate()
        is ImprintingContent -> value.validate()
        is AcmgContent -> value.validate()
        is Unsupported -> listOf("Baustein „$kindName“ wird von dieser App-Version nicht unterstützt.")
    }

    companion object {
        fun fromJson(json: Json, element: JsonElement): VisualContent {
            val obj = element as? JsonObject ?: throw SerializationException("content muss ein Objekt sein")
            val kind = obj["kind"]?.jsonPrimitive?.contentOrNull ?: throw SerializationException("content.kind fehlt")
            fun part() = obj[kind] ?: throw SerializationException("content.$kind fehlt")
            return when (kind) {
                "pedigree" -> PedigreeContent(json.decodeFromJsonElement(Pedigree.serializer(), part()))
                "bayes" -> BayesContent(json.decodeFromJsonElement(BayesProblem.serializer(), part()))
                "punnett" -> PunnettContent(json.decodeFromJsonElement(PunnettSpec.serializer(), part()))
                "flowchart" -> FlowchartContent(json.decodeFromJsonElement(Flowchart.serializer(), part()))
                "comparison" -> ComparisonContent(json.decodeFromJsonElement(ComparisonTable.serializer(), part()))
                "repeatRanges" -> RepeatRangesContent(json.decodeFromJsonElement(RepeatRanges.serializer(), part()))
                "ideogram" -> IdeogramContent(json.decodeFromJsonElement(IdeogramSpec.serializer(), part()))
                "imprinting" -> ImprintingContent(json.decodeFromJsonElement(ImprintingScheme.serializer(), part()))
                "acmg" -> AcmgContent(json.decodeFromJsonElement(ACMGSpec.serializer(), part()))
                else -> Unsupported(kind, obj)
            }
        }

        fun toJson(json: Json, c: VisualContent): JsonElement {
            if (c is Unsupported) return JsonObject(c.raw + ("kind" to JsonPrimitive(c.kindName)))
            val inner: JsonElement = when (c) {
                is PedigreeContent -> json.encodeToJsonElement(Pedigree.serializer(), c.value)
                is BayesContent -> json.encodeToJsonElement(BayesProblem.serializer(), c.value)
                is PunnettContent -> json.encodeToJsonElement(PunnettSpec.serializer(), c.value)
                is FlowchartContent -> json.encodeToJsonElement(Flowchart.serializer(), c.value)
                is ComparisonContent -> json.encodeToJsonElement(ComparisonTable.serializer(), c.value)
                is RepeatRangesContent -> json.encodeToJsonElement(RepeatRanges.serializer(), c.value)
                is IdeogramContent -> json.encodeToJsonElement(IdeogramSpec.serializer(), c.value)
                is ImprintingContent -> json.encodeToJsonElement(ImprintingScheme.serializer(), c.value)
                is AcmgContent -> json.encodeToJsonElement(ACMGSpec.serializer(), c.value)
                is Unsupported -> error("unreachable")
            }
            return JsonObject(mapOf("kind" to JsonPrimitive(c.kind), c.kind to inner))
        }
    }
}

@Serializable
data class VisualSource(
    val kind: Kind,
    /** z. B. Modellname bei KI */
    val detail: String? = null,
    @Serializable(with = SwiftReferenceDate::class) val createdAt: Instant? = null,
) {
    @Serializable(with = Kind.Serializer::class)
    enum class Kind(override val json: String) : JsonName {
        EXAMPLE("example"), AI("ai"), USER("user");
        object Serializer : StrictEnumSerializer<Kind>("SourceKind", entries.toTypedArray())
    }

    val label: String
        get() = when (kind) {
            Kind.EXAMPLE -> "Beispiel aus der App"
            Kind.AI -> "KI" + (detail?.let { " ($it)" } ?: "") + " – bitte prüfen"
            Kind.USER -> "Selbst erstellt"
        }
}

/**
 * Swifts JSONEncoder schreibt Datumswerte ohne Strategie als Sekunden seit 1.1.2001.
 * So stehen sie in gespeicherten Beschreibungen; ISO-Text wird beim Lesen ebenfalls akzeptiert.
 */
object SwiftReferenceDate : KSerializer<Instant?> {
    private const val OFFSET = 978_307_200.0
    override val descriptor = PrimitiveSerialDescriptor("SwiftDate", PrimitiveKind.DOUBLE)
    override fun serialize(encoder: Encoder, value: Instant?) {
        if (value == null) encoder.encodeNull()
        else encoder.encodeDouble(value.epochSecond - OFFSET + value.nano / 1e9)
    }
    override fun deserialize(decoder: Decoder): Instant? {
        val el = (decoder as JsonDecoder).decodeJsonElement() as? JsonPrimitive ?: return null
        if (!el.isString) el.doubleOrNull?.let { val s = it + OFFSET; return Instant.ofEpochSecond(s.toLong(), ((s % 1) * 1e9).toLong()) }
        return runCatching { Instant.parse(el.content) }.getOrNull()
    }
}
