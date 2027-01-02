package de.kevinmenden.genetikfa

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.kevinmenden.genetikfa.core.CardPhase
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.core.InkStroke
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.StudyExport
import de.kevinmenden.genetikfa.core.TextAnchor
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.core.reports.ReportReason
import de.kevinmenden.genetikfa.core.cards.StarterCard
import de.kevinmenden.genetikfa.core.cards.StarterCatalogue
import de.kevinmenden.genetikfa.core.cards.StarterDeck
import de.kevinmenden.genetikfa.data.AppDatabase
import de.kevinmenden.genetikfa.data.BookStore
import de.kevinmenden.genetikfa.data.CardEntity
import de.kevinmenden.genetikfa.data.ReviewQueue
import de.kevinmenden.genetikfa.data.StudyActions
import de.kevinmenden.genetikfa.data.StudyRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class) // ohne Startarbeit der App
class StudyActionsTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var db: AppDatabase
    private lateinit var actions: StudyActions
    private lateinit var bookId: String

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        actions = StudyActions(db)
        bookId = BookStore(context, db).ensureDemoBook().id
    }

    @After fun tearDown() = db.close()

    private val anchor = TextAnchor("OEBPS/kap1.xhtml", "Wiederholungsrisiko von 50 Prozent", "ein ", " für", 0.3)

    @Test fun highlightLifecycleKeepsCards() = runTest {
        val t0 = Instant.parse("2020-01-10T10:00:00Z") // in der Vergangenheit, Änderungen danach sind neuer
        val h = actions.createHighlight(bookId, anchor, "1.1 Autosomal-dominanter Erbgang", "yellow", t0)
        actions.setNote(h.id, "Merksatz")
        actions.setColor(h.id, "green")
        val ink = Ink(strokes = listOf(InkStroke.of(InkStroke.PEN, "#000000", 0.004f, listOf(0.1f, 0.1f, 0.5f, 0.2f, 0.2f, 0.6f))))
        actions.setInk(h.id, ink)
        val saved = db.highlights().get(h.id)!!
        assertEquals("Merksatz", saved.noteText)
        assertEquals("green", saved.color)
        assertEquals(ink, Ink.fromJson(saved.strokesJson))
        assertTrue(saved.modifiedAt > t0.toEpochMilli())

        // leere Handschrift wird entfernt
        actions.setInk(h.id, Ink())
        assertNull(db.highlights().get(h.id)!!.strokesJson)

        val card = actions.saveCard(null, " Risiko AD? ", "50 %", bookId, h.id)
        assertEquals("Risiko AD?", card.front)
        assertEquals(CardPhase.NEW.value, card.phase)
        assertEquals(listOf(card.id), db.cards().observeForHighlight(h.id).first().map { it.id })

        actions.deleteHighlight(h.id)
        assertNull(db.highlights().get(h.id))
        val kept = db.cards().get(card.id)
        assertNotNull("Karte bleibt erhalten", kept)
        assertNull(kept!!.highlightId)
    }

    @Test fun reviewSchedulesAndLogs() = runTest {
        val now = Instant.parse("2027-01-10T10:00:00Z")
        val card = actions.saveCard(null, "F", "A", null, null, now)
        val after = actions.review(card, Rating.GOOD, now)
        assertTrue(after.due > now.toEpochMilli())
        assertEquals(1, after.reps)
        val reviews = db.reviews().all()
        assertEquals(1, reviews.size)
        assertEquals(Rating.GOOD.value, reviews.single().rating)
        assertEquals(card.id, db.reviews().observeFirstReviews().first().single().cardId)
    }

    @Test fun starterCardsAddOnceAndKeepEdits() = runTest {
        val now = Instant.parse("2027-01-10T10:00:00Z")
        val deck = StarterDeck(topic = "hardy-weinberg", cards = listOf(StarterCard("1", "F1", "A1"), StarterCard("2", "F2", "A2"),
            StarterCard("3", "F3", "A3")))
        val catalogue = StarterCatalogue(listOf(deck))
        assertEquals(3, actions.addStarterCards(catalogue.entries(deck), now))
        val cards = db.cards().all().sortedBy { it.createdAt }
        assertEquals(listOf("F1", "F2", "F3"), cards.map { it.front })
        assertEquals(catalogue.entries(deck).map { it.cardId }, cards.map { it.id })
        assertTrue(cards.all { it.phase == CardPhase.NEW.value && it.highlightId == null })

        // Bearbeiten und Lernen bleiben erhalten, erneutes Hinzufügen ändert nichts
        val edited = actions.saveCard(cards[0], "Eigene Frage", "A1", null, null, now)
        actions.review(cards[1], Rating.GOOD, now)
        assertEquals(0, actions.addStarterCards(catalogue.entries(deck), now))
        assertEquals("Eigene Frage", db.cards().get(edited.id)!!.front)
        assertEquals(1, db.cards().get(cards[1].id)!!.reps)

        // Rückgängig entfernt nur ungelernte Karten
        assertEquals(2, actions.removeUnlearnedCards(cards.map { it.id }))
        assertEquals(listOf(cards[1].id), db.cards().all().map { it.id })
        // Gelöschte kommen beim erneuten Hinzufügen zurück
        assertEquals(2, catalogue.missing(deck, db.cards().all().map { it.id }.toSet()).size)
    }

    @Test fun queueLimitsNewCardsPerDay() {
        val day = Instant.parse("2027-01-10T00:00:00Z").toEpochMilli()
        val now = day + 10 * 3_600_000L
        fun card(id: String, phase: CardPhase, due: Long, created: Long = day) = CardEntity(id, null, null, null, id, id,
            phase.value, 1.0, 5.0, due, null, 0, 0, created, created)
        val cards = listOf(
            card("due", CardPhase.REVIEW, now - 1000),
            card("later", CardPhase.LEARNING, now + 600_000),
            card("tomorrow", CardPhase.REVIEW, day + 30 * 3_600_000L),
            card("n1", CardPhase.NEW, now, created = day - 2),
            card("n2", CardPhase.NEW, now, created = day - 1),
            card("n3", CardPhase.NEW, now, created = day),
            card("introduced", CardPhase.LEARNING, now + 60_000),
        )
        val q = ReviewQueue(cards, mapOf("introduced" to day + 3_600_000L), newPerDay = 2, now = now, startOfDay = day)
        assertEquals(listOf("due"), q.dueReviews.map { it.id })
        assertEquals("Limit 2, eine schon heute eingeführt", listOf("n1"), q.newToday.map { it.id })
        assertEquals(listOf("introduced", "later"), q.learningSoon.map { it.id })
        assertEquals("due", q.next!!.id)
        assertEquals(2, q.remaining)
    }

    @Test fun exportCarriesHandwriting() = runTest {
        val h = actions.createHighlight(bookId, anchor, "K", "yellow")
        val ink = Ink(strokes = listOf(InkStroke.of(InkStroke.HIGHLIGHTER, "#FFCC00", 0.03f, listOf(0.1f, 0.1f, 1f))))
        actions.setInk(h.id, ink)
        val json = StudyRepository(db, "test").export().toJson()
        assertTrue(json.contains("\"strokes\""))

        val other = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        BookStore(context, other).ensureDemoBook()
        StudyRepository(other, "test").import(StudyExport.fromJson(json))
        assertEquals(ink, Ink.fromJson(other.highlights().get(h.id)!!.strokesJson))
        other.close()
    }

    @Test fun visualLifecycleKeepsCardsAndHighlights() = runTest {
        val example = VisualExamples.all.first { it.id == "example.bayes.xlr-carrier" }
        val v = actions.saveVisual(example.spec, exampleId = example.id)
        val h = actions.createHighlight(bookId, anchor, "1.1", "yellow")
        actions.linkVisual(v.id, h)
        actions.setVisualFavorite(v.id, true)
        actions.setVisualNote(v.id, "Bayes immer mit Tabelle")
        val linked = db.visuals().get(v.id)!!
        assertEquals(h.id, linked.highlightId)
        assertEquals(bookId, linked.bookId)
        assertTrue(linked.favorite)
        assertEquals("Bayes immer mit Tabelle", linked.noteText)
        assertEquals(1, db.visuals().observeForBook(bookId).first().size)

        val card = actions.cardFromVisual(linked)!!
        assertEquals(v.id, db.cards().get(card.id)!!.visualId)
        assertTrue("Antwort von der App berechnet: ${card.back}", card.back.contains("/"))

        // Markierung löschen: Visualisierung bleibt, Verweis weg
        actions.deleteHighlight(h.id)
        assertNull(db.visuals().get(v.id)!!.highlightId)
        // Visualisierung löschen: Karte bleibt, Verweis weg
        actions.deleteVisual(v.id)
        assertNull(db.visuals().get(v.id))
        assertNull(db.cards().get(card.id)!!.visualId)

        // Export enthält gespeicherte Visualisierungen unverändert
        val again = actions.saveVisual(example.spec)
        val export = StudyRepository(db, "test").export()
        assertEquals(again.specJson, export.visuals!!.single { it.id == again.id }.spec)
    }

    @Test fun errorReportsCanBeResolvedReopenedAndExported() = runTest {
        val t0 = Instant.parse("2020-01-10T10:00:00Z")
        val r = actions.report(ReportKind.CARD, "C1", "pku", " Häufigkeit? ", "Häufigkeit?\n→ 1 : 100", "Knowledge/cards/pku.json, Karte 4",
            ReportReason.WRONG, " Eher 1 : 8000 ", t0)
        assertEquals("Häufigkeit?", r.title)
        assertEquals("Eher 1 : 8000", r.comment)
        assertNull(r.resolvedAt)
        actions.setReportResolved(r.id, true)
        val done = db.reports().get(r.id)!!
        assertNotNull(done.resolvedAt)
        assertTrue(done.modifiedAt > t0.toEpochMilli())
        // Erneut „erledigt“ ändert nichts
        actions.setReportResolved(r.id, true)
        assertEquals(done, db.reports().get(r.id))
        actions.setReportResolved(r.id, false)
        assertNull(db.reports().get(r.id)!!.resolvedAt)

        val export = StudyRepository(db, "test").export()
        assertEquals("wrong", export.errorReports!!.single().reason)
        assertEquals("Knowledge/cards/pku.json, Karte 4", export.errorReports!!.single().source)

        actions.deleteReport(r.id)
        assertTrue(db.reports().all().isEmpty())
    }
}
