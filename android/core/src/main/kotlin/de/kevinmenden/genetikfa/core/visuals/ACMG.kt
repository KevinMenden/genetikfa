package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.Serializable

/** ACMG/AMP-Variantenklassifikation (Richards et al. 2015) mit Punkte-Variante (Tavtigian et al. 2020). Wie `ACMG.swift`. */
object ACMG {
    enum class Direction { PATHOGENIC, BENIGN }

    enum class Strength(val raw: String, val label: String, val rank: Int, val points: Int) {
        STAND_ALONE("Stand-alone", "eigenständig", 4, 8),
        VERY_STRONG("Very strong", "sehr stark", 3, 8),
        STRONG("Strong", "stark", 2, 4),
        MODERATE("Moderate", "mittel", 1, 2),
        SUPPORTING("Supporting", "unterstützend", 0, 1);

        companion object {
            fun fromSuffix(s: String): Strength? = when (s.lowercase().replace(" ", "")) {
                "verystrong", "vs" -> VERY_STRONG
                "strong", "s" -> STRONG
                "moderate", "m" -> MODERATE
                "supporting", "p", "sup" -> SUPPORTING
                else -> null
            }
        }
    }

    enum class Category(val raw: String, val classNumber: Int) {
        PATHOGENIC("Pathogen", 5),
        LIKELY_PATHOGENIC("Wahrscheinlich pathogen", 4),
        VUS("Unklare Signifikanz (VUS)", 3),
        LIKELY_BENIGN("Wahrscheinlich benigne", 2),
        BENIGN("Benigne", 1),
    }

    data class Criterion(val code: String, val direction: Direction, val defaultStrength: Strength, val summary: String)

    /** Kurzbeschreibungen (eigene Formulierung, vereinfacht) */
    val criteria: List<Criterion> = listOf(
        Criterion("PVS1", Direction.PATHOGENIC, Strength.VERY_STRONG, "Nullvariante (Nonsense, Frameshift, kanonische Spleißstelle, Startcodon, Deletion) in einem Gen, bei dem Funktionsverlust die Erkrankung verursacht"),
        Criterion("PS1", Direction.PATHOGENIC, Strength.STRONG, "Gleicher Aminosäureaustausch wie eine bekannte pathogene Variante (andere Nukleotidänderung)"),
        Criterion("PS2", Direction.PATHOGENIC, Strength.STRONG, "De novo, Elternschaft bestätigt, passender Phänotyp"),
        Criterion("PS3", Direction.PATHOGENIC, Strength.STRONG, "Gut etablierte funktionelle Studien zeigen schädlichen Effekt"),
        Criterion("PS4", Direction.PATHOGENIC, Strength.STRONG, "Bei Betroffenen deutlich häufiger als bei Kontrollen"),
        Criterion("PM1", Direction.PATHOGENIC, Strength.MODERATE, "In einem Mutations-Hotspot oder einer kritischen funktionellen Domäne ohne benigne Varianten"),
        Criterion("PM2", Direction.PATHOGENIC, Strength.MODERATE, "In Populationsdatenbanken fehlend oder extrem selten (ClinGen: meist nur unterstützend)"),
        Criterion("PM3", Direction.PATHOGENIC, Strength.MODERATE, "Rezessiv: in trans mit einer pathogenen Variante gefunden"),
        Criterion("PM4", Direction.PATHOGENIC, Strength.MODERATE, "Proteinlängenänderung (In-frame-Indel außerhalb von Repeats, Stoppverlust)"),
        Criterion("PM5", Direction.PATHOGENIC, Strength.MODERATE, "Neuer Missense-Austausch an einer Position, an der ein anderer Austausch pathogen ist"),
        Criterion("PM6", Direction.PATHOGENIC, Strength.MODERATE, "Angenommen de novo, Elternschaft nicht bestätigt"),
        Criterion("PP1", Direction.PATHOGENIC, Strength.SUPPORTING, "Kosegregation mit der Erkrankung in mehreren Betroffenen der Familie"),
        Criterion("PP2", Direction.PATHOGENIC, Strength.SUPPORTING, "Missense in einem Gen mit wenig benignen Missense-Varianten, in dem Missense häufig pathogen ist"),
        Criterion("PP3", Direction.PATHOGENIC, Strength.SUPPORTING, "Mehrere Vorhersageprogramme sprechen für einen schädlichen Effekt"),
        Criterion("PP4", Direction.PATHOGENIC, Strength.SUPPORTING, "Phänotyp oder Familienanamnese sehr spezifisch für eine Erkrankung mit einer Ursache"),
        Criterion("PP5", Direction.PATHOGENIC, Strength.SUPPORTING, "Seriöse Quelle meldet pathogen (von ClinGen nicht mehr empfohlen)"),
        Criterion("BA1", Direction.BENIGN, Strength.STAND_ALONE, "Allelfrequenz > 5 % in großen Populationsdatenbanken"),
        Criterion("BS1", Direction.BENIGN, Strength.STRONG, "Allelfrequenz höher als für die Erkrankung zu erwarten"),
        Criterion("BS2", Direction.BENIGN, Strength.STRONG, "Bei gesunden Erwachsenen gefunden, obwohl volle Penetranz im frühen Alter zu erwarten wäre"),
        Criterion("BS3", Direction.BENIGN, Strength.STRONG, "Gut etablierte funktionelle Studien zeigen keinen schädlichen Effekt"),
        Criterion("BS4", Direction.BENIGN, Strength.STRONG, "Fehlende Kosegregation bei Betroffenen der Familie"),
        Criterion("BP1", Direction.BENIGN, Strength.SUPPORTING, "Missense in einem Gen, in dem fast nur trunkierende Varianten pathogen sind"),
        Criterion("BP2", Direction.BENIGN, Strength.SUPPORTING, "In trans mit pathogener Variante bei dominanter Erkrankung, oder in cis mit pathogener Variante"),
        Criterion("BP3", Direction.BENIGN, Strength.SUPPORTING, "In-frame-Indel in einer Repeat-Region ohne bekannte Funktion"),
        Criterion("BP4", Direction.BENIGN, Strength.SUPPORTING, "Mehrere Vorhersageprogramme sprechen gegen einen Effekt"),
        Criterion("BP5", Direction.BENIGN, Strength.SUPPORTING, "Gefunden in einem Fall mit anderer molekularer Erklärung"),
        Criterion("BP6", Direction.BENIGN, Strength.SUPPORTING, "Seriöse Quelle meldet benigne (von ClinGen nicht mehr empfohlen)"),
        Criterion("BP7", Direction.BENIGN, Strength.SUPPORTING, "Synonym ohne vorhergesagten Spleißeffekt, Position nicht hoch konserviert"),
    )

    fun criterion(code: String): Criterion? = criteria.firstOrNull { it.code.equals(code, ignoreCase = true) }

    /** Ein angewendetes Kriterium, z. B. „PM2_Supporting“ */
    data class Applied(val criterion: Criterion, val strength: Strength) {
        val code: String
            get() = if (strength == criterion.defaultStrength) criterion.code else "${criterion.code}_${strength.raw.replace(" ", "")}"
    }

    fun parse(raw: String): Applied? {
        val parts = raw.trim().split("_", limit = 2)
        val c = criterion(parts.firstOrNull() ?: "") ?: return null
        var s = c.defaultStrength
        if (parts.size == 2) s = Strength.fromSuffix(parts[1]) ?: return null
        return Applied(c, s)
    }

    data class Result(
        val richards: Category,
        /** Welche Kombinationsregel gegriffen hat */
        val rule: String,
        val points: Int,
        val pointsCategory: Category,
        val conflicting: Boolean,
    )

    fun classify(codes: List<String>): Result {
        val applied = codes.mapNotNull(::parse)
        fun count(d: Direction, s: Strength) = applied.count { it.criterion.direction == d && it.strength == s }
        val pvs = count(Direction.PATHOGENIC, Strength.VERY_STRONG); val ps = count(Direction.PATHOGENIC, Strength.STRONG)
        val pm = count(Direction.PATHOGENIC, Strength.MODERATE); val pp = count(Direction.PATHOGENIC, Strength.SUPPORTING)
        val ba = count(Direction.BENIGN, Strength.STAND_ALONE) + count(Direction.BENIGN, Strength.VERY_STRONG)
        val bs = count(Direction.BENIGN, Strength.STRONG) + count(Direction.BENIGN, Strength.MODERATE)
        val bp = count(Direction.BENIGN, Strength.SUPPORTING)

        val path: Pair<Category, String>? = when {
            pvs >= 1 && (ps >= 1 || pm >= 2 || (pm == 1 && pp == 1) || pp >= 2) -> Category.PATHOGENIC to "PVS + (≥1 PS oder ≥2 PM oder PM+PP oder ≥2 PP)"
            ps >= 2 -> Category.PATHOGENIC to "≥2 PS"
            ps == 1 && (pm >= 3 || (pm == 2 && pp >= 2) || (pm == 1 && pp >= 4)) -> Category.PATHOGENIC to "PS + (≥3 PM oder 2 PM+≥2 PP oder PM+≥4 PP)"
            pvs >= 1 && pm == 1 -> Category.LIKELY_PATHOGENIC to "PVS + PM"
            ps == 1 && pm in 1..2 -> Category.LIKELY_PATHOGENIC to "PS + 1–2 PM"
            ps == 1 && pp >= 2 -> Category.LIKELY_PATHOGENIC to "PS + ≥2 PP"
            pm >= 3 -> Category.LIKELY_PATHOGENIC to "≥3 PM"
            pm == 2 && pp >= 2 -> Category.LIKELY_PATHOGENIC to "2 PM + ≥2 PP"
            pm == 1 && pp >= 4 -> Category.LIKELY_PATHOGENIC to "PM + ≥4 PP"
            else -> null
        }
        val benign: Pair<Category, String>? = when {
            ba >= 1 -> Category.BENIGN to "BA1"
            bs >= 2 -> Category.BENIGN to "≥2 BS"
            bs == 1 && bp >= 1 -> Category.LIKELY_BENIGN to "BS + BP"
            bp >= 2 -> Category.LIKELY_BENIGN to "≥2 BP"
            else -> null
        }
        val anyPath = applied.any { it.criterion.direction == Direction.PATHOGENIC }
        val anyBenign = applied.any { it.criterion.direction == Direction.BENIGN }
        var category = Category.VUS
        var rule = "keine Kombinationsregel erfüllt"
        var conflicting = false
        if (path != null && benign != null) {
            conflicting = true
            rule = "widersprüchlich (${path.second} und ${benign.second})"
        } else if (path != null) {
            category = path.first; rule = path.second
            if (anyBenign) conflicting = true
        } else if (benign != null) {
            category = benign.first; rule = benign.second
            if (anyPath) conflicting = true
        }
        val points = applied.sumOf { (if (it.criterion.direction == Direction.PATHOGENIC) 1 else -1) * it.strength.points }
        val pc = when {
            points >= 10 -> Category.PATHOGENIC
            points >= 6 -> Category.LIKELY_PATHOGENIC
            points >= 0 -> Category.VUS
            points >= -6 -> Category.LIKELY_BENIGN
            else -> Category.BENIGN
        }
        return Result(category, rule, points, pc, conflicting)
    }
}

/** Visualisierung: eine Variante mit angewendeten Kriterien */
@Serializable
data class ACMGSpec(
    val variant: String,
    val criteria: List<String>,
    /** Optional: Klasse, die die KI angibt; die App rechnet selbst */
    val claimedClass: Int? = null,
) {
    fun validate(): List<String> {
        val p = mutableListOf<String>()
        for (c in criteria) if (ACMG.parse(c) == null) p += "Kriterium „$c“ unbekannt."
        val codes = criteria.mapNotNull(ACMG::parse).map { it.criterion.code }
        if (codes.toSet().size != codes.size) p += "Ein Kriterium ist doppelt angegeben."
        val actual = ACMG.classify(criteria).richards.classNumber
        if (claimedClass != null && p.isEmpty() && claimedClass != actual)
            p += "Angegebene Klasse $claimedClass stimmt nicht; nach den Regeln ist es Klasse $actual."
        return p
    }
}
