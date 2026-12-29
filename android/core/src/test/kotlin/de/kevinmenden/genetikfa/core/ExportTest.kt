package de.kevinmenden.genetikfa.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ExportTest {
    private val now = Instant.ofEpochSecond(1_800_000_000)

    @Test fun roundTrip() {
        val book = newId(); val hl = newId(); val card = newId()
        val anchor = TextAnchor("OEBPS/kap1.xhtml", "50 Prozent", "Wiederholungsrisiko von ", ", unabhängig", 0.3)
        val export = StudyExport(
            exportedAt = now, appVersion = "0.5.0 (1)",
            books = listOf(StudyExport.BookRef(book, "Buch", null, "isbn")),
            highlights = listOf(StudyExport.HighlightRecord(hl, book, anchor, "1", "yellow", "Merken!", "AQID", now, now)),
            cards = listOf(StudyExport.CardRecord(card, book, hl, "Risiko AD?", "50 %", MemoryState.new(now), now, now)),
            reviews = listOf(StudyExport.ReviewRecord(newId(), card, Rating.GOOD, now)),
        )
        assertEquals(export, StudyExport.fromJson(export.toJson()))
    }

    @Test fun rejectsForeignJSON() {
        assertFailsWith<ImportException.WrongFormat> {
            StudyExport.fromJson("""{"format":"x","version":1,"exportedAt":"2026-01-01T00:00:00Z","appVersion":"","books":[],"highlights":[],"cards":[],"reviews":[]}""")
        }
        assertFailsWith<ImportException.WrongFormat> { StudyExport.fromJson("kein json") }
    }

    @Test fun rejectsNewerVersion() {
        assertFailsWith<ImportException.NewerVersion> {
            StudyExport.fromJson("""{"format":"genetikfa-export","version":99,"exportedAt":"2026-01-01T00:00:00Z","appVersion":"","books":[],"highlights":[],"cards":[],"reviews":[]}""")
        }
    }

    @Test fun merge() {
        val a = Instant.ofEpochSecond(100); val b = Instant.ofEpochSecond(200)
        assertEquals(MergeDecision.INSERT, MergeDecision.decide(null, a))
        assertEquals(MergeDecision.UPDATE, MergeDecision.decide(a, b))
        assertEquals(MergeDecision.SKIP, MergeDecision.decide(b, a))
        // Datenbank hat Millisekunden, Export nur Sekunden: gleicher Stand wird nicht als neuer gewertet
        assertEquals(MergeDecision.SKIP, MergeDecision.decide(a, a.plusMillis(250)))
    }

    @Test fun anchorPicksOccurrenceByContext() {
        val text = "Risiko 50 Prozent bei AD. Später: Wiederholungsrisiko von 50 Prozent, unabhängig vom Geschlecht."
        val anchor = TextAnchor("", "50 Prozent", "risiko von ", ", unab", 0.0)
        assertEquals(text.indexOf("von 50") + 4, anchor.locate(text))
    }

    @Test fun versionOneExportWithoutVisualsStillReads() {
        val json = """
        {"format":"genetikfa-export","version":1,"exportedAt":"2026-12-27T10:00:00Z","appVersion":"0.2.0 (1)",
         "books":[],"highlights":[],"reviews":[],
         "cards":[{"id":"6F0A4D1E-0000-4000-8000-000000000001","front":"F","back":"B",
                   "memory":{"phase":0,"stability":0,"difficulty":0,"due":"2026-12-27T10:00:00Z","reps":0,"lapses":0},
                   "createdAt":"2026-12-27T10:00:00Z","modifiedAt":"2026-12-27T10:00:00Z"}]}
        """
        val export = StudyExport.fromJson(json)
        assertNull(export.visuals)
        assertNull(export.cards.first().visualID)
    }
}
