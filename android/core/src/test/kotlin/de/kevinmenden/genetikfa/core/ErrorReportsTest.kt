package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.reports.ErrorReports
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.core.reports.ReportReason
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ErrorReportsTest {
    private val t = Instant.parse("2027-01-02T10:00:00Z")

    private fun report(id: String, kind: ReportKind, reason: ReportReason, title: String, topic: String? = null,
                       excerpt: String = "", source: String? = null, comment: String = "", at: Instant = t) =
        StudyExport.ErrorReportRecord(id, kind.value, "X-$id", topic, title, excerpt, source, reason.value, comment, at, null, at)

    @Test fun shareTextGroupsByKindWithSourceAndComment() {
        val reports = listOf(
            report("3", ReportKind.CASE, ReportReason.UNCLEAR, "Junge mit Gangstörung", "dmd",
                excerpt = "Schritt 2: Welcher Erbgang?", source = ErrorReports.caseSource("dmd-junge", true, 1)),
            report("1", ReportKind.CARD, ReportReason.WRONG, "Häufigkeit von PKU?", "pku",
                excerpt = "Häufigkeit von PKU?\n→ 1 : 100", source = ErrorReports.starterCardSource("pku", "4"),
                comment = "Eher 1 : 8000", at = t.minusSeconds(60)),
            report("2", ReportKind.NOTE, ReportReason.OUTDATED, "Hardy-Weinberg", "hardy-weinberg",
                source = ErrorReports.noteSource("notes/hardy-weinberg.md")),
        )
        val text = ErrorReports.shareText(reports, mapOf("pku" to "Phenylketonurie", "dmd" to "Muskeldystrophien", "hardy-weinberg" to "Hardy-Weinberg"),
            "1.0 (5)", t, ZoneOffset.UTC)
        assertTrue(text.startsWith("GenetikFA: 3 Meldungen (2. Januar 2027, App 1.0 (5))\n"), text)
        // Reihenfolge: Karten, Themennotizen, Fälle
        assertTrue(text.indexOf("## Karten (1)") < text.indexOf("## Themennotizen (1)"))
        assertTrue(text.indexOf("## Themennotizen (1)") < text.indexOf("## Fälle (1)"))
        assertTrue("1. Fachlich falsch: Häufigkeit von PKU? (Thema: Phenylketonurie)" in text, text)
        assertTrue("   Fundstelle: Knowledge/cards/pku.json, Karte 4" in text)
        assertTrue("   Inhalt: Häufigkeit von PKU?\n   → 1 : 100" in text, text)
        assertTrue("   Anmerkung: Eher 1 : 8000" in text)
        // Titel gleich Thema: kein doppeltes „(Thema: …)“
        assertTrue("2. Veraltet: Hardy-Weinberg\n   Fundstelle: Knowledge/notes/hardy-weinberg.md" in text, text)
        assertTrue("Knowledge/cases/dmd-junge.json, Schritt 2" in text)
        assertTrue(text.endsWith("Gemeldet am 2.1.2027\n"))
    }

    @Test fun ownCaseHasNoRepoPath() {
        assertEquals("eigener oder KI-Fall (nur in der App)", ErrorReports.caseSource("abc", false, null))
    }

    @Test fun unknownValuesStayReadable() {
        assertEquals(ReportReason.OTHER, ReportReason.of("neu-in-spaeterer-version"))
        assertEquals(ReportKind.CARD, ReportKind.of("visual"))
    }

    @Test fun exportRoundTripAndOlderExportsWithoutReports() {
        val r = report("1", ReportKind.CARD, ReportReason.TYPO, "Frage", comment = "Tippfehler im Wort „Allel“")
        val export = StudyExport(exportedAt = t, appVersion = "test", books = emptyList(), highlights = emptyList(), cards = emptyList(),
            reviews = emptyList(), errorReports = listOf(r.copy(resolvedAt = t)))
        val back = StudyExport.fromJson(export.toJson())
        assertEquals(listOf(r.copy(resolvedAt = t)), back.errorReports)
        val old = StudyExport(exportedAt = t, appVersion = "test", books = emptyList(), highlights = emptyList(), cards = emptyList(), reviews = emptyList())
        assertTrue("errorReports" !in old.toJson())
        assertNull(StudyExport.fromJson(old.toJson()).errorReports)
    }
}
