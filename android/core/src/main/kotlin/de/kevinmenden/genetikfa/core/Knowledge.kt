package de.kevinmenden.genetikfa.core

import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.util.regex.Pattern

/**
 * Eingebautes Referenzwissen (`Knowledge/` im Repo): wählt zu einem Thema passende Themennotizen und
 * Orphanet-Einträge und baut daraus den Baustein für die KI. Kotlin-Fassung von
 * `Knowledge/scripts/build_context.py`; beide müssen `Knowledge/context-cases.json` bestehen und
 * liefern denselben Text (geprüft über `Tests/Fixtures/knowledge-contexts.json`).
 */
class Knowledge(
    val topics: Topics,
    val diseases: Diseases,
    /** Liest eine Datei relativ zu `Knowledge/` (Notizen), null wenn sie fehlt */
    private val readFile: (String) -> String?,
) {
    @Serializable data class Topics(val version: Int = 1, val areas: List<Area> = emptyList(), val topics: List<Topic> = emptyList())

    @Serializable data class Area(val id: String, val title: String)

    @Serializable
    data class Topic(
        val id: String,
        val area: String? = null,
        val title: String,
        val keywords: List<String> = emptyList(),
        val orpha: List<Int> = emptyList(),
        val note: String? = null,
    )

    @Serializable
    data class Diseases(
        val version: Int = 1,
        val license: License? = null,
        val labels: Labels = Labels(),
        val diseases: List<Disease> = emptyList(),
    )

    @Serializable data class License(val id: String? = null, val url: String? = null, val attribution: String? = null)

    @Serializable
    data class Labels(
        val inheritance: Map<String, String> = emptyMap(),
        val onset: Map<String, String> = emptyMap(),
        val geneAssociation: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class Disease(
        val orpha: Int,
        val nameDe: String,
        val nameEn: String = "",
        val synonymsDe: List<String> = emptyList(),
        val synonymsEn: List<String> = emptyList(),
        val type: String? = null,
        val definitionDe: String? = null,
        val definitionEn: String? = null,
        val inheritance: List<String> = emptyList(),
        val onset: List<String> = emptyList(),
        val prevalence: Prevalence? = null,
        val genes: List<Gene> = emptyList(),
    )

    @Serializable data class Prevalence(val type: String, val region: String, @kotlinx.serialization.SerialName("class") val klass: String)

    @Serializable data class Gene(val symbol: String, val association: String = "", val locus: String? = null)

    /** Ergebnis der Auswahl (für Tests und Anzeige) */
    data class Match(val topics: List<Topic>, val diseases: List<Disease>)

    private val byCode by lazy { diseases.diseases.associateBy { it.orpha } }

    // Normalisierte Namen einmal vorberechnen (8 000+ Einträge)
    private val normalizedNames by lazy {
        diseases.diseases.associateWith { d ->
            val names = listOf(d.nameDe, d.nameEn) + d.synonymsDe + d.synonymsEn
            // Auch ohne angehängtes „-Syndrom“/„-Krankheit“ (wie Python)
            (names + names.map(::stripGenericSuffix).filterIndexed { i, short -> short != names[i] })
                .filter { it.length >= 5 }.map { it.length to norm(it).trim() }
        }
    }
    private val firstWords by lazy {
        diseases.diseases.associateWith { d -> listOf(d.nameDe, d.nameEn).mapNotNull { norm(it).trim().split(' ').firstOrNull() } }
    }

    fun matchTopics(query: String): List<Topic> {
        val q = norm(query)
        return topics.topics.mapNotNull { t ->
            var score = 0
            for (kw in t.keywords) if (contains(q, kw)) score += if (kw.length > 4) 3 else 2
            val titleWords = norm(t.title).trim().split(' ').filter { it.length > 4 && it !in GENERIC }
            score += 2 * titleWords.count { " $it " in q }
            if (score >= MIN_TOPIC_SCORE) score to t else null
        }.sortedByDescending { it.first }.take(MAX_TOPICS).map { it.second }
    }

    fun matchDiseases(query: String, topicHits: List<Topic>): List<Disease> {
        val picked = mutableListOf<Disease>()
        val q = norm(query)
        val rawTokens = GENE_TOKEN.findAll(query).map { it.value }.toSet()
        val direct = mutableListOf<Pair<Int, Disease>>()
        for (d in diseases.diseases) {
            val hit = normalizedNames.getValue(d).filter { (_, n) -> n.isNotEmpty() && " $n " in q }.maxOfOrNull { it.first } ?: 0
            if (hit > 0) direct += hit to d
            else if (rawTokens.isNotEmpty() && d.type == "Disease" &&
                d.genes.any { it.symbol in rawTokens && it.association.startsWith("causal") }) direct += 0 to d
        }
        // Gensymbole nur, wenn keine Erkrankung beim Namen genannt wurde (TP53 gehört zu vielen Tumoren)
        val named = if (direct.any { it.first > 0 }) direct.filter { it.first > 0 } else direct
        picked += named.sortedByDescending { it.first }.take(MAX_DISEASES).map { it.second }
        val words = q.trim().split(' ').filter { it.length >= 5 && it !in GENERIC }
        for (w in words) {
            if (picked.size >= MAX_DISEASES) break
            val cands = diseases.diseases.filter { d ->
                d !in picked && d.type in LEADING_TYPES && firstWords.getValue(d).any { it == w }
            }
            cands.minByOrNull { it.nameDe.length }?.let { picked += it }
        }
        for (t in topicHits) for (c in t.orpha) byCode[c]?.let { if (it !in picked) picked += it }
        return picked.take(MAX_DISEASES)
    }

    fun match(query: String): Match {
        val t = matchTopics(query)
        return Match(t, matchDiseases(query, t))
    }

    /** Text der Themennotiz ohne Kopf, null wenn es keine gibt */
    fun note(topicId: String): String? = topics.topics.firstOrNull { it.id == topicId }?.let(::noteBody)

    private fun noteBody(topic: Topic): String? {
        val path = topic.note ?: return null
        val text = readFile(path) ?: return null
        val end = text.indexOf("\n---\n", 4)
        return if (text.startsWith("---\n") && end > 0) text.substring(end + 5).trim() else text.trim()
    }

    private fun diseaseBlock(d: Disease): String {
        val l = diseases.labels
        val lines = mutableListOf("### Orphanet: ${d.nameDe} (ORPHA:${d.orpha})")
        if (d.inheritance.isNotEmpty()) lines += "Erbgang: " + d.inheritance.joinToString(", ") { l.inheritance[it] ?: it }
        if (d.onset.isNotEmpty()) lines += "Beginn: " + d.onset.joinToString(", ") { l.onset[it] ?: it }
        d.prevalence?.let { p ->
            val region = if (p.region == "europe") "Europa" else "weltweit"
            val kind = mapOf("point" to "Prävalenz", "birth" to "Geburtsprävalenz", "incidence" to "jährliche Inzidenz",
                "lifetime" to "Lebenszeitprävalenz")[p.type] ?: p.type
            lines += "$kind ($region): ${p.klass}"
        }
        val genes = d.genes.filter { it.association.startsWith("causal") || it.association == "susceptibility" }
        if (genes.isNotEmpty()) {
            val shown = genes.take(MAX_GENES)
            val more = if (genes.size > shown.size) " und ${genes.size - shown.size} weitere" else ""
            lines += "Gene: " + shown.joinToString(", ") {
                "${it.symbol} (${it.locus ?: "?"}, ${l.geneAssociation[it.association] ?: it.association})"
            } + more
        }
        when {
            !d.definitionDe.isNullOrEmpty() -> lines += "Definition: " + d.definitionDe
            !d.definitionEn.isNullOrEmpty() -> lines += "Definition (englisch): " + d.definitionEn
        }
        return lines.joinToString("\n")
    }

    /** Baustein für die KI, oder null, wenn nichts passt (dann wird nichts mitgeschickt) */
    fun buildContext(query: String): String? {
        val (hits, dis) = match(query)
        if (hits.isEmpty() && dis.isEmpty()) return null
        val parts = mutableListOf(INSTRUCTION)
        for (t in hits) noteBody(t)?.takeIf { it.isNotEmpty() }?.let { parts += "### Themennotiz: ${t.title}\n$it" }
        for (d in dis) parts += diseaseBlock(d)
        parts += "Quellen: eigene Themennotizen (GenetikFA); Orphanet/Orphadata, CC BY 4.0."
        var out = parts.joinToString("\n\n")
        if (out.length > MAX_CONTEXT_CHARS) out = out.substring(0, MAX_CONTEXT_CHARS).substringBeforeLast("\n") + "\n[gekürzt]"
        return out
    }

    companion object {
        const val MAX_TOPICS = 2
        const val MAX_DISEASES = 4
        const val MAX_GENES = 8
        const val MAX_CONTEXT_CHARS = 9000
        const val MIN_TOPIC_SCORE = 2

        val GENERIC = setOf("syndrom", "syndrome", "erkrankung", "erkrankungen", "krankheit", "disease", "erbliche", "erblicher",
            "genetische", "genetik", "angeborene", "familiäre", "hereditäre", "störung", "störungen", "mangel",
            "stammbaum", "risiko", "kreuzungsschema", "alpha", "beta", "gamma", "delta", "kongenitale",
            "kongenitales", "primäre", "isolierte", "isoliertes", "hydrops")

        private val SUFFIXES = setOf("syndrom", "syndrome", "krankheit", "disease", "erkrankung")

        /** Wie `strip_generic_suffix` in Python: „Li-Fraumeni-Syndrom“ → „li fraumeni“ */
        fun stripGenericSuffix(name: String): String {
            val words = norm(name).trim().split(' ').filter { it.isNotEmpty() }
            return if (words.size > 1 && words.last() in SUFFIXES) words.dropLast(1).joinToString(" ") else name
        }

        private val LEADING_TYPES = setOf("Disease", "Clinical group", "Malformation syndrome")

        const val INSTRUCTION = "Unten steht Referenzwissen aus geprüften Quellen (eigene Themennotizen und Orphanet). " +
            "Stütze dich darauf. Wenn dein eigenes Wissen davon abweicht, folge dem Referenzwissen und erwähne die Abweichung in summary. " +
            "Nenne Zahlen und Grenzwerte nur, wenn sie im Referenzwissen stehen oder sehr gut belegt sind."

        // Wie Pythons Unicode-\w, ohne UNICODE_CHARACTER_CLASS (gibt es unter Android nicht)
        private const val WORD = "\\p{L}\\p{N}_"
        private val NON_WORD = Pattern.compile("[^$WORD*]+")
        private val GENE_TOKEN = Regex("(?<![$WORD])[A-Z][A-Z0-9]{2,9}(?![$WORD])")

        /** Wie `norm` in Python: Kleinbuchstaben, ß → ss, Satzzeichen zu Leerzeichen, mit Leerzeichen am Rand */
        fun norm(s: String): String {
            val lower = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase().replace("ß", "ss")
            return " " + NON_WORD.matcher(lower).replaceAll(" ").trim() + " "
        }

        fun contains(haystack: String, needle: String): Boolean {
            val n = norm(needle).trim()
            return n.isNotEmpty() && " $n " in haystack
        }

        /** Lädt aus einer Lesefunktion (Assets in der App, Dateien in Tests) */
        fun load(read: (String) -> String?): Knowledge {
            val topics = GenetikJson.decodeFromString(Topics.serializer(), read("topics.json") ?: """{"topics":[]}""")
            val diseases = GenetikJson.decodeFromString(Diseases.serializer(), read("orphanet/diseases.json") ?: """{"diseases":[]}""")
            return Knowledge(topics, diseases, read)
        }
    }
}
