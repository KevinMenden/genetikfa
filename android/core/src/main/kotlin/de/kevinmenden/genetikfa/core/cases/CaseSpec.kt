package de.kevinmenden.genetikfa.core.cases

import de.kevinmenden.genetikfa.core.GenetikJson
import de.kevinmenden.genetikfa.core.visuals.Fraction
import de.kevinmenden.genetikfa.core.visuals.InheritanceMode
import de.kevinmenden.genetikfa.core.visuals.JsonName
import de.kevinmenden.genetikfa.core.visuals.LenientEnumSerializer
import de.kevinmenden.genetikfa.core.visuals.VisualSpec
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Ein erfundener Patientenfall zum Durcharbeiten, Schritt für Schritt wie in der mündlichen Prüfung:
 * Vorstellung, Stammbaum, Verdacht, Diagnostik, Befund, Beratung. Nur Android (iOS bekommt keine neuen Funktionen).
 *
 * Wo es geht, berechnet die App die richtige Antwort selbst (Erbgang aus dem Stammbaum, Bayes, ACMG,
 * Repeat-Bereiche). Neue Aufgabentypen nur hinzufügen, nie umbenennen; unbekannte bleiben erhalten.
 */
@Serializable
data class CaseSpec(
    val version: Int = CURRENT_VERSION,
    /** Stabile Kennung (Dateiname bei eingebauten Fällen), auf sie verweisen die Versuche */
    val id: String,
    val title: String,
    /** Thema aus `Knowledge/topics.json` (für Link zur Themennotiz und Fortschritt je Bereich) */
    val topic: String? = null,
    /** Prüfungsbereich aus `Knowledge/topics.json` */
    val area: String? = null,
    /** Orphanet-Codes der Diagnose(n) */
    val orpha: List<Int> = emptyList(),
    /** entwurf = von Claude geschrieben, geprueft = von der Nutzerin bestätigt, ki = von der KI erzeugt */
    val status: String = "entwurf",
    /** Ein Satz für die Liste, ohne die Diagnose zu verraten */
    val teaser: String = "",
    val steps: List<CaseStep>,
    /** Merkpunkte am Ende */
    val keyPoints: List<String> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION = 1
        private val compact = Json(GenetikJson) { prettyPrint = false; prettyPrintIndent = "    " }
        fun decode(text: String): CaseSpec = GenetikJson.decodeFromString(serializer(), text)
    }

    fun toJson(): String = compact.encodeToString(serializer(), this)

    /** Prüft den Fall samt aller berechneten Antworten; leere Liste = in Ordnung. */
    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (id.isBlank()) p += "Kennung fehlt."
        if (title.isBlank()) p += "Titel fehlt."
        if (steps.isEmpty()) p += "Der Fall hat keine Schritte."
        steps.forEachIndexed { i, s -> p += s.validate(this, i).map { "Schritt ${i + 1} (${s.stage.label}): $it" } }
        return p
    }

    /** Die Visualisierung, auf die sich Schritt [index] bezieht: die eigene oder die letzte passende davor */
    fun <T> visualFor(index: Int, pick: (VisualSpec) -> T?): T? {
        for (i in index downTo 0) steps.getOrNull(i)?.visual?.let { v -> pick(v)?.let { return it } }
        return null
    }
}

@Serializable
data class CaseStep(
    val stage: Stage,
    /** Neue Angaben, die vor der Frage in die Fallakte kommen */
    val info: String = "",
    /** Stammbaum, Befund, Bayes-Tabelle … (wird in der Fallakte gezeigt) */
    val visual: VisualSpec? = null,
    val question: String,
    val task: CaseTask,
    /** Erklärung nach dem Auflösen */
    val explanation: String = "",
) {
    @Serializable(with = Stage.Serializer::class)
    enum class Stage(override val json: String, val label: String) : JsonName {
        PRESENTATION("presentation", "Vorstellung"),
        PEDIGREE("pedigree", "Stammbaum"),
        SUSPICION("suspicion", "Verdacht"),
        DIAGNOSTICS("diagnostics", "Diagnostik"),
        FINDING("finding", "Befund"),
        COUNSELLING("counselling", "Beratung");
        object Serializer : LenientEnumSerializer<Stage>("Stage", entries.toTypedArray(), PRESENTATION)
    }

    fun validate(case: CaseSpec, index: Int): List<String> {
        val p = mutableListOf<String>()
        if (question.isBlank()) p += "Frage fehlt."
        visual?.let { v -> p += v.validate().map { "Visualisierung: $it" } }
        if (p.isEmpty()) p += CaseChecker.validateTask(case, index)
        return p
    }
}

/** Aufgabe eines Schritts. JSON: {"type": "choice", ...} */
@Serializable(with = CaseTask.Serializer::class)
sealed class CaseTask {
    /** Freie Antwort, danach Selbstkontrolle: Welche der erwarteten Punkte wurden genannt? */
    @Serializable data class Checklist(val points: List<String>) : CaseTask()

    /** Passende Erbgänge zum Stammbaum; berechnet die App. [expected] ist nur zur Prüfung des Falls. */
    @Serializable data class Inheritance(val expected: List<InheritanceMode>? = null) : CaseTask()

    /** Auswahl aus vorgegebenen Antworten, eine oder mehrere richtig */
    @Serializable data class Choice(val options: List<Option>) : CaseTask() {
        @Serializable data class Option(val text: String, val correct: Boolean = false, val note: String? = null)
        val multiple: Boolean get() = options.count { it.correct } > 1
    }

    /** Diagnostik aus dem festen Katalog [DiagnosticTest]: [required] muss dabei sein, [acceptable] ist vertretbar */
    @Serializable data class Tests(val required: List<String>, val acceptable: List<String> = emptyList()) : CaseTask()

    /** ACMG-Klasse der Variante aus der Visualisierung; berechnet die App */
    @Serializable data class Acmg(val expectedClass: Int? = null) : CaseTask()

    /** Risiko als Bruch oder Prozent. Aus der Bayes-Tabelle berechnet oder als [value] angegeben. */
    @Serializable data class Risk(
        val label: String,
        val from: RiskSource = RiskSource.VALUE,
        val value: Fraction? = null,
        /** Hypothese der Bayes-Tabelle (bei bayesPosterior) */
        val hypothesis: Int = 0,
    ) : CaseTask()

    /** Einordnung einer Repeat-Zahl in die Bereiche der Visualisierung */
    @Serializable data class RepeatCategory(val count: Int) : CaseTask()

    /** Unbekannte Aufgabe aus einer neueren Version: bleibt erhalten, wird als „nicht unterstützt“ gezeigt */
    data class Unsupported(val typeName: String, val raw: JsonObject) : CaseTask()

    @Serializable(with = RiskSource.Serializer::class)
    enum class RiskSource(override val json: String) : JsonName {
        VALUE("value"), BAYES_POSTERIOR("bayesPosterior"), BAYES_FOLLOW_UP("bayesFollowUp");
        object Serializer : LenientEnumSerializer<RiskSource>("RiskSource", entries.toTypedArray(), VALUE)
    }

    val type: String
        get() = when (this) {
            is Checklist -> "checklist"
            is Inheritance -> "inheritance"
            is Choice -> "choice"
            is Tests -> "tests"
            is Acmg -> "acmg"
            is Risk -> "risk"
            is RepeatCategory -> "repeatCategory"
            is Unsupported -> typeName
        }

    object Serializer : KSerializer<CaseTask> {
        override val descriptor = buildClassSerialDescriptor("CaseTask")

        override fun serialize(encoder: Encoder, value: CaseTask) {
            val json = (encoder as JsonEncoder).json
            val body = when (value) {
                is Checklist -> json.encodeToJsonElement(Checklist.serializer(), value)
                is Inheritance -> json.encodeToJsonElement(Inheritance.serializer(), value)
                is Choice -> json.encodeToJsonElement(Choice.serializer(), value)
                is Tests -> json.encodeToJsonElement(Tests.serializer(), value)
                is Acmg -> json.encodeToJsonElement(Acmg.serializer(), value)
                is Risk -> json.encodeToJsonElement(Risk.serializer(), value)
                is RepeatCategory -> json.encodeToJsonElement(RepeatCategory.serializer(), value)
                is Unsupported -> value.raw
            }.jsonObject
            encoder.encodeJsonElement(buildJsonObject {
                put("type", JsonPrimitive(value.type))
                for ((k, v) in body) if (k != "type") put(k, v)
            })
        }

        override fun deserialize(decoder: Decoder): CaseTask {
            val json = (decoder as JsonDecoder).json
            val obj = decoder.decodeJsonElement() as? JsonObject ?: throw SerializationException("Aufgabe muss ein Objekt sein")
            val type = (obj["type"] as? JsonPrimitive)?.contentOrNull ?: throw SerializationException("type fehlt")
            return when (type) {
                "checklist" -> json.decodeFromJsonElement(Checklist.serializer(), obj)
                "inheritance" -> json.decodeFromJsonElement(Inheritance.serializer(), obj)
                "choice" -> json.decodeFromJsonElement(Choice.serializer(), obj)
                "tests" -> json.decodeFromJsonElement(Tests.serializer(), obj)
                "acmg" -> json.decodeFromJsonElement(Acmg.serializer(), obj)
                "risk" -> json.decodeFromJsonElement(Risk.serializer(), obj)
                "repeatCategory" -> json.decodeFromJsonElement(RepeatCategory.serializer(), obj)
                else -> Unsupported(type, obj)
            }
        }
    }
}

/** Fester Katalog für den Diagnostik-Schritt (Kennungen nie umbenennen) */
enum class DiagnosticTest(val id: String, val label: String) {
    KARYOTYPE("karyotype", "Chromosomenanalyse (Karyotyp)"),
    FISH("fish", "FISH"),
    ARRAY("array", "Array-CGH / Mikroarray"),
    MLPA("mlpa", "MLPA (Deletionen/Duplikationen)"),
    SINGLE_GENE("singleGene", "Einzelgen-Sequenzierung"),
    PANEL("panel", "Multigen-Panel"),
    EXOME("exome", "Exom-Sequenzierung"),
    GENOME("genome", "Genom-Sequenzierung"),
    METHYLATION("methylation", "Methylierungsanalyse (z. B. MS-MLPA)"),
    UPD("upd", "UPD-Analyse (Mikrosatelliten)"),
    REPEAT("repeat", "Repeat-Analyse (PCR, TP-PCR, Southern-Blot)"),
    MTDNA("mtdna", "mtDNA-Analyse"),
    TARGETED("targeted", "Gezielte Testung der familiären Variante"),
    SEGREGATION("segregation", "Segregationsanalyse in der Familie"),
    TUMOR("tumor", "Tumorgewebe (MSI, Immunhistochemie)"),
    BIOCHEMICAL("biochemical", "Biochemische Diagnostik (z. B. CK, Schweißtest, Enzyme)"),
    NIPT("nipt", "NIPT (zellfreie DNA)"),
    INVASIVE("invasive", "Invasive Pränataldiagnostik (Chorionzotten, Fruchtwasser)");

    companion object {
        fun of(id: String): DiagnosticTest? = entries.firstOrNull { it.id == id }
    }
}

/** Liste der eingebauten Fälle: `Knowledge/cases/index.json` */
@Serializable
data class CaseIndex(val version: Int = 1, val cases: List<String> = emptyList()) {
    companion object {
        /** Lädt alle eingebauten Fälle; unlesbare werden übersprungen und in [errors] gemeldet */
        fun loadAll(read: (String) -> String?, errors: MutableList<String>? = null): List<CaseSpec> {
            val index = read("cases/index.json")?.let { runCatching { GenetikJson.decodeFromString(serializer(), it) }.getOrNull() }
                ?: return emptyList()
            return index.cases.mapNotNull { id ->
                val text = read("cases/$id.json")
                if (text == null) { errors?.add("$id: Datei fehlt"); return@mapNotNull null }
                runCatching { CaseSpec.decode(text) }.onFailure { errors?.add("$id: ${it.message}") }.getOrNull()
            }
        }
    }
}
