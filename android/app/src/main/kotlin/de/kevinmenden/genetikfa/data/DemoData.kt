package de.kevinmenden.genetikfa.data

import de.kevinmenden.genetikfa.core.DemoBook
import de.kevinmenden.genetikfa.core.FSRS
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.core.InkStroke
import de.kevinmenden.genetikfa.core.MemoryState
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.StudyExport
import de.kevinmenden.genetikfa.core.TextAnchor
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import java.time.Duration
import java.time.Instant

/** Demo-Daten für Screenshots und zum Ausprobieren (nur das eingebaute Beispielbuch, keine echten Daten). */
object DemoData {
    /** Kleine handgezeichnete Stammbaumskizze für die Demo (Quadrat, Kreis, Kind, Textmarker) */
    fun demoInk(): Ink {
        fun pts(vararg xy: Pair<Float, Float>) = xy.flatMap { (x, y) -> listOf(x, y, 0.6f) }
        fun circle(cx: Float, cy: Float, r: Float) = (0..36).flatMap { k ->
            val a = k / 36.0 * 2 * Math.PI
            listOf((cx + r * Math.cos(a)).toFloat(), (cy + r * Math.sin(a)).toFloat(), 0.5f + 0.3f * (k % 6) / 6f)
        }
        val pen = "#1C1C1E"
        return Ink(strokes = listOf(
            InkStroke.of(InkStroke.HIGHLIGHTER, "#FFCC00", 0.03f, pts(0.08f to 0.34f, 0.46f to 0.34f)),
            InkStroke.of(InkStroke.PEN, pen, 0.0045f, pts(0.1f to 0.08f, 0.18f to 0.08f, 0.18f to 0.16f, 0.1f to 0.16f, 0.1f to 0.08f)),
            InkStroke.of(InkStroke.PEN, pen, 0.0045f, circle(0.32f, 0.12f, 0.04f)),
            InkStroke.of(InkStroke.PEN, pen, 0.0045f, pts(0.18f to 0.12f, 0.28f to 0.12f)),
            InkStroke.of(InkStroke.PEN, pen, 0.0045f, pts(0.23f to 0.12f, 0.23f to 0.2f)),
            InkStroke.of(InkStroke.PEN, "#C62828", 0.0045f, pts(0.19f to 0.2f, 0.27f to 0.2f, 0.27f to 0.28f, 0.19f to 0.28f, 0.19f to 0.2f)),
            InkStroke.of(InkStroke.PEN, "#0A62C9", 0.004f, pts(0.32f to 0.24f, 0.36f to 0.29f, 0.4f to 0.22f, 0.44f to 0.29f, 0.48f to 0.24f)),
        ))
    }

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
                strokesJson = if (i == 0) demoInk().toJson() else null, iosDrawing = null, createdAt = t - i * 3_600_000L, modifiedAt = t - i * 3_600_000L))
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
                id = "DEMO-CARD-$i", bookId = book.id, highlightId = if (i < 3) "DEMO-HL-$i" else null,
                visualId = if (front.startsWith("A-posteriori")) "DEMO-VIS-example.bayes.xlr-carrier" else null,
                front = front, back = back, phase = m.phase.value, stability = m.stability, difficulty = m.difficulty,
                due = m.due.toEpochMilli(), lastReview = m.lastReview?.toEpochMilli(), reps = m.reps, lapses = m.lapses,
                createdAt = t, modifiedAt = t))
        }
        for (ex in VisualExamples.all.take(4)) {
            db.visuals().upsert(VisualEntity(
                id = "DEMO-VIS-${ex.id}", title = ex.spec.title, specJson = ex.spec.toJson(),
                // Der AD-Stammbaum hängt an der ersten Markierung im Beispielbuch
                bookId = if (ex.id == "example.pedigree.ad") book.id else null, highlightId = if (ex.id == "example.pedigree.ad") "DEMO-HL-0" else null,
                exampleId = ex.id, noteText = "", favorite = ex.id.contains("bayes"), createdAt = t, modifiedAt = t))
        }
        // Falltraining: ein begonnener und ein vor 30 Tagen abgeschlossener (wieder fälliger) Durchgang
        db.cases().upsertAttempt(CaseAttemptEntity("DEMO-CASE-1", "dmd-junge", CaseSteps.encode(listOf(
            StudyExport.CaseStepRecord(0, "partial", 0.6, "Meilensteine, Familie · 3 von 5 Punkten"),
            StudyExport.CaseStepRecord(1, "right", 1.0, "Autosomal-rezessiv, X-chromosomal-rezessiv"),
        )), t - 600_000L, null, t - 300_000L))
        db.cases().upsertAttempt(CaseAttemptEntity("DEMO-CASE-2", "huntington-praediktiv", CaseSteps.encode(
            (0 until 7).map { StudyExport.CaseStepRecord(it, if (it == 5) "wrong" else "right", if (it == 5) 0.0 else 1.0) },
        ), t - 30 * 86_400_000L, t - 30 * 86_400_000L + 900_000L, t - 30 * 86_400_000L + 900_000L))
        // Lernplan: Selbsteinschätzungen zu einigen Themen (eins sitzt noch nicht)
        listOf("erbgaenge-mendel" to 4, "penetranz-expressivitaet" to 3, "hardy-weinberg" to 1, "bayes-risiko" to 2).forEachIndexed { i, (topic, rating) ->
            val at = t - (20L - 4 * i) * 86_400_000L
            db.topics().upsert(TopicCheckEntity("DEMO-TOPIC-$i", topic, rating, at, at))
        }
        // Fehlermeldungen: zwei offene, eine erledigte
        db.reports().upsert(ErrorReportEntity("DEMO-REPORT-1", "card", "DEMO-CARD-3", null,
            "A-posteriori-Risiko nach drei gesunden Söhnen (a priori 1/2)?", "A-posteriori-Risiko nach drei gesunden Söhnen (a priori 1/2)?\n→ 1/9",
            "eigene Karte", "unclear", "Nicht klar, ob die Mutter oder die Tochter gemeint ist.", t - 7_200_000L, null, t - 7_200_000L))
        db.reports().upsert(ErrorReportEntity("DEMO-REPORT-2", "note", "hardy-weinberg", "hardy-weinberg", "Hardy-Weinberg-Gleichgewicht und Populationsgenetik",
            "XLR-Erkrankung: Konduktorinnen ≈ 2q", "Knowledge/notes/hardy-weinberg.md", "unclear",
            "Hier fehlt „für seltene Allele“ wie in der Zeile darüber.", t - 3_600_000L, null, t - 3_600_000L))
        db.reports().upsert(ErrorReportEntity("DEMO-REPORT-3", "case", "dmd-junge", "dmd-bmd", "Vierjähriger mit Gangstörung",
            "Schritt 2 (Stammbaum): Welche Erbgänge sind mit dem Stammbaum vereinbar?", "Knowledge/cases/dmd-junge.json, Schritt 2", "typo", "", t - 86_400_000L,
            t - 43_200_000L, t - 43_200_000L))
    }
}
