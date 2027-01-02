package de.kevinmenden.genetikfa.core.reports

import de.kevinmenden.genetikfa.core.StudyExport
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * „Fehler melden“: Beim Lernen markiert die Nutzerin Karten, Themennotizen oder Fälle, die falsch, veraltet
 * oder unklar sind. Die Meldungen bleiben in der App (und im Export) und lassen sich als Text teilen.
 * Nichts davon geht automatisch irgendwohin.
 */
enum class ReportKind(val value: String, val label: String, val plural: String) {
    CARD("card", "Karte", "Karten"),
    NOTE("note", "Themennotiz", "Themennotizen"),
    CASE("case", "Fall", "Fälle");

    companion object {
        /** Unbekannte Werte (aus einer neueren App) landen bei den Karten, damit nichts verloren geht */
        fun of(value: String): ReportKind = entries.firstOrNull { it.value == value } ?: CARD
    }
}

enum class ReportReason(val value: String, val label: String) {
    WRONG("wrong", "Fachlich falsch"),
    OUTDATED("outdated", "Veraltet"),
    UNCLEAR("unclear", "Unklar"),
    TYPO("typo", "Tippfehler"),
    OTHER("other", "Sonstiges");

    companion object {
        fun of(value: String): ReportReason = entries.firstOrNull { it.value == value } ?: OTHER
    }
}

object ErrorReports {
    /** Fundstelle im Repo, damit sich der Fehler direkt in der Datei korrigieren lässt */
    fun starterCardSource(topicId: String, cardId: String) = "Knowledge/cards/$topicId.json, Karte $cardId"
    fun noteSource(notePath: String) = "Knowledge/$notePath"
    fun caseSource(caseId: String, builtIn: Boolean, step: Int?) =
        (if (builtIn) "Knowledge/cases/$caseId.json" else "eigener oder KI-Fall (nur in der App)") +
            (step?.let { ", Schritt ${it + 1}" } ?: "")

    private val date = DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMANY)
    private val shortDate = DateTimeFormatter.ofPattern("d.M.yyyy", Locale.GERMANY)

    /** „3 Meldungen“ */
    fun countLabel(n: Int) = if (n == 1) "1 Meldung" else "$n Meldungen"

    /**
     * Die Meldungen als Text zum Teilen (Mail, Messenger, Notizen). Gruppiert nach Art, jeweils mit
     * Grund, Fundstelle, dem gemeldeten Inhalt und ihrer Anmerkung.
     */
    fun shareText(
        reports: List<StudyExport.ErrorReportRecord>,
        topicTitles: Map<String, String>,
        appVersion: String,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = buildString {
        append("GenetikFA: ${countLabel(reports.size)} (${date.format(now.atZone(zone))}, App $appVersion)\n")
        var n = 0
        for (kind in ReportKind.entries) {
            val group = reports.filter { ReportKind.of(it.kind) == kind }.sortedBy { it.createdAt }
            if (group.isEmpty()) continue
            append("\n## ${kind.plural} (${group.size})\n")
            for (r in group) {
                n += 1
                val topic = r.topicID?.let { topicTitles[it] ?: it }
                append("\n$n. ${ReportReason.of(r.reason).label}: ${r.title.oneLine()}")
                if (topic != null && topic != r.title) append(" (Thema: $topic)")
                append("\n")
                r.source?.let { append("   Fundstelle: $it\n") }
                if (r.excerpt.isNotBlank()) append(indent("Inhalt: " + r.excerpt.trim()))
                if (r.comment.isNotBlank()) append(indent("Anmerkung: " + r.comment.trim()))
                append("   Gemeldet am ${shortDate.format(r.createdAt.atZone(zone))}")
                if (r.resolvedAt != null) append(", erledigt")
                append("\n")
            }
        }
    }.trimEnd() + "\n"

    private fun String.oneLine() = replace(Regex("\\s+"), " ").trim().let { if (it.length > 90) it.take(89).trimEnd() + "…" else it }

    private fun indent(text: String) = text.lines().joinToString("\n", postfix = "\n") { "   $it" }
}
