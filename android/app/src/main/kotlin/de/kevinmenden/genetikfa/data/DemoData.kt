package de.kevinmenden.genetikfa.data

import de.kevinmenden.genetikfa.core.DemoBook
import de.kevinmenden.genetikfa.core.FSRS
import de.kevinmenden.genetikfa.core.MemoryState
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.TextAnchor
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import java.time.Duration
import java.time.Instant

/** Demo-Daten für Screenshots und zum Ausprobieren (nur das eingebaute Beispielbuch, keine echten Daten). */
object DemoData {
    suspend fun seed(db: AppDatabase, books: BookStore, now: Instant = Instant.now()) {
        val book = books.ensureDemoBook()
        if (db.cards().all().isNotEmpty()) return
        val t = now.toEpochMilli()
        val anchors = listOf(
            Triple("OEBPS/kap1.xhtml", "Wiederholungsrisiko von 50 Prozent", "1.1 Autosomal-dominanter Erbgang"),
            Triple("OEBPS/kap1.xhtml", "Eine Vater-zu-Sohn-Vererbung kommt nicht vor.", "1.3 X-chromosomaler Erbgang"),
            Triple("OEBPS/kap2.xhtml", "Methylierungsanalyse am Anfang", "2.1 Prader-Willi- und Angelman-Syndrom"),
        )
        anchors.forEachIndexed { i, (href, quote, chapter) ->
            val a = TextAnchor(href, quote, "", "", 0.3 + i * 0.2)
            db.highlights().upsert(HighlightEntity(
                id = "DEMO-HL-$i", bookId = book.id, href = a.href, quote = a.quote, prefix = a.prefix, suffix = a.suffix,
                progression = a.progression, chapterTitle = DemoBook.TITLE.let { chapter },
                color = listOf("yellow", "green", "blue")[i], noteText = if (i == 0) "Gilt unabhängig vom Geschlecht." else "",
                strokesJson = null, iosDrawing = null, createdAt = t - i * 3_600_000L, modifiedAt = t - i * 3_600_000L))
        }
        val fsrs = FSRS()
        val cards = listOf(
            "Wiederholungsrisiko bei autosomal-dominantem Erbgang?" to "50 % für jedes Kind",
            "Welcher Test steht bei Verdacht auf PWS/AS am Anfang?" to "Methylierungsanalyse",
            "Schließt Vater-Sohn-Weitergabe X-chromosomal aus?" to "Ja",
            "A-posteriori-Risiko nach drei gesunden Söhnen (a priori 1/2)?" to "1/9",
        )
        cards.forEachIndexed { i, (front, back) ->
            var m = MemoryState.new(now)
            if (i % 2 == 1) m = fsrs.schedule(m, Rating.GOOD, now.minus(Duration.ofDays(4)))
            db.cards().upsert(CardEntity(
                id = "DEMO-CARD-$i", bookId = book.id, highlightId = if (i < 3) "DEMO-HL-$i" else null, visualId = null,
                front = front, back = back, phase = m.phase.value, stability = m.stability, difficulty = m.difficulty,
                due = m.due.toEpochMilli(), lastReview = m.lastReview?.toEpochMilli(), reps = m.reps, lapses = m.lapses,
                createdAt = t, modifiedAt = t))
        }
        for (ex in VisualExamples.all.take(4)) {
            db.visuals().upsert(VisualEntity(
                id = "DEMO-VIS-${ex.id}", title = ex.spec.title, specJson = ex.spec.toJson(), bookId = null, highlightId = null,
                exampleId = ex.id, noteText = "", favorite = ex.id.contains("bayes"), createdAt = t, modifiedAt = t))
        }
    }
}
