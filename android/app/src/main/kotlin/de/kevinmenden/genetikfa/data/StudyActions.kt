package de.kevinmenden.genetikfa.data

import androidx.room.withTransaction
import de.kevinmenden.genetikfa.core.FSRS
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.core.MemoryState
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.TextAnchor
import de.kevinmenden.genetikfa.core.cards.StarterCatalogue
import de.kevinmenden.genetikfa.core.newId
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.core.reports.ReportReason
import de.kevinmenden.genetikfa.core.visuals.VisualQuiz
import de.kevinmenden.genetikfa.core.visuals.VisualSpec
import java.time.Instant

/** Alles, was die Oberfläche am Lernstand ändert. Löscht nie mehr als ausdrücklich verlangt. */
class StudyActions(private val db: AppDatabase, private val fsrs: FSRS = FSRS()) {

    suspend fun createHighlight(bookId: String, anchor: TextAnchor, chapterTitle: String, color: String,
                                now: Instant = Instant.now()): HighlightEntity {
        val t = now.toEpochMilli()
        val h = HighlightEntity(
            id = newId(), bookId = bookId, href = anchor.href, quote = anchor.quote, prefix = anchor.prefix,
            suffix = anchor.suffix, progression = anchor.progression, chapterTitle = chapterTitle, color = color,
            noteText = "", strokesJson = null, iosDrawing = null, createdAt = t, modifiedAt = t)
        db.highlights().upsert(h)
        return h
    }

    suspend fun updateHighlight(id: String, now: Instant = Instant.now(), change: (HighlightEntity) -> HighlightEntity) {
        db.withTransaction {
            val old = db.highlights().get(id) ?: return@withTransaction
            val new = change(old)
            if (new != old) db.highlights().upsert(new.copy(modifiedAt = now.toEpochMilli()))
        }
    }

    /** Selbsteinschätzung zu einem Thema festhalten (jede Einschätzung bleibt als eigener Eintrag) */
    suspend fun checkTopic(topicId: String, rating: Rating, now: Instant = Instant.now()) {
        val t = now.toEpochMilli()
        db.topics().upsert(TopicCheckEntity(newId(), topicId, rating.value, t, t))
    }

    suspend fun setColor(id: String, color: String) = updateHighlight(id) { it.copy(color = color) }
    suspend fun setNote(id: String, text: String) = updateHighlight(id) { it.copy(noteText = text) }
    suspend fun setInk(id: String, ink: Ink) =
        updateHighlight(id) { it.copy(strokesJson = if (ink.isEmpty) null else ink.toJson()) }

    /** Löscht die Markierung; Karten daraus bleiben als eigene Karten erhalten */
    suspend fun deleteHighlight(id: String, now: Instant = Instant.now()) = db.withTransaction {
        val h = db.highlights().get(id) ?: return@withTransaction
        for (c in db.cards().all().filter { it.highlightId == id }) {
            db.cards().upsert(c.copy(highlightId = null, modifiedAt = now.toEpochMilli()))
        }
        for (v in db.visuals().all().filter { it.highlightId == id }) {
            db.visuals().upsert(v.copy(highlightId = null, modifiedAt = now.toEpochMilli()))
        }
        db.highlights().delete(h)
    }

    // Visualisierungen

    /** Speichert eine neue Visualisierung (Beispiel, KI-Ergebnis oder eigene Eingabe) */
    suspend fun saveVisual(spec: VisualSpec, bookId: String? = null, highlightId: String? = null, exampleId: String? = null,
                           now: Instant = Instant.now()): VisualEntity {
        val t = now.toEpochMilli()
        val v = VisualEntity(id = newId(), title = spec.title, specJson = spec.toJson(), bookId = bookId, highlightId = highlightId,
            exampleId = exampleId, noteText = "", favorite = false, createdAt = t, modifiedAt = t)
        db.visuals().upsert(v)
        return v
    }

    suspend fun updateVisual(id: String, now: Instant = Instant.now(), change: (VisualEntity) -> VisualEntity) {
        val v = db.visuals().get(id) ?: return
        val next = change(v)
        if (next != v) db.visuals().upsert(next.copy(modifiedAt = now.toEpochMilli()))
    }

    suspend fun setVisualFavorite(id: String, favorite: Boolean) = updateVisual(id) { it.copy(favorite = favorite) }
    suspend fun setVisualNote(id: String, text: String) = updateVisual(id) { it.copy(noteText = text) }

    /** Verknüpft mit einer Markierung (null löst); das Buch folgt der Markierung */
    suspend fun linkVisual(id: String, highlight: HighlightEntity?) =
        updateVisual(id) { it.copy(highlightId = highlight?.id, bookId = highlight?.bookId ?: it.bookId) }

    /** Löscht nur die Visualisierung; Karteikarten bleiben und verlieren den Verweis */
    suspend fun deleteVisual(id: String, now: Instant = Instant.now()) = db.withTransaction {
        val v = db.visuals().get(id) ?: return@withTransaction
        for (c in db.cards().all().filter { it.visualId == id }) {
            db.cards().upsert(c.copy(visualId = null, modifiedAt = now.toEpochMilli()))
        }
        db.visuals().delete(v)
    }

    /** Karteikarte aus einer Visualisierung: Frage und Antwort berechnet die App */
    suspend fun cardFromVisual(visual: VisualEntity, now: Instant = Instant.now()): CardEntity? {
        val spec = runCatching { VisualSpec.decode(visual.specJson) }.getOrNull() ?: return null
        val q = VisualQuiz.question(spec)
        val card = saveCard(null, q.front, q.back, visual.bookId, visual.highlightId, now).copy(visualId = visual.id)
        db.cards().upsert(card)
        return card
    }

    suspend fun saveCard(existing: CardEntity?, front: String, back: String, bookId: String?, highlightId: String?,
                         now: Instant = Instant.now()): CardEntity {
        val t = now.toEpochMilli()
        val card = existing?.copy(front = front.trim(), back = back.trim(), modifiedAt = t)
            ?: CardEntity(id = newId(), bookId = bookId, highlightId = highlightId, visualId = null, front = front.trim(),
                back = back.trim(), phase = 0, stability = 0.0, difficulty = 0.0, due = t, lastReview = null, reps = 0,
                lapses = 0, createdAt = t, modifiedAt = t).withMemory(MemoryState.new(now), now)
        db.cards().upsert(card)
        return card
    }

    suspend fun deleteCard(card: CardEntity) = db.cards().delete(card)

    /**
     * Fügt fertige Karten als neue Karten hinzu. Vorhandene Karten (auch bearbeitete) bleiben unberührt,
     * gelöschte kommen nur zurück, wenn man sie erneut hinzufügt. Die Reihenfolge bleibt erhalten,
     * damit die Karten in Themenreihenfolge als neue Karten drankommen.
     */
    suspend fun addStarterCards(entries: List<StarterCatalogue.Entry>, now: Instant = Instant.now()): Int = db.withTransaction {
        val existing = db.cards().all().map { it.id }.toSet()
        val t = now.toEpochMilli()
        var added = 0
        for (e in entries) {
            if (e.cardId in existing) continue
            val created = t + added
            val card = CardEntity(id = e.cardId, bookId = null, highlightId = null, visualId = null, front = e.card.front.trim(),
                back = e.card.back.trim(), phase = 0, stability = 0.0, difficulty = 0.0, due = created, lastReview = null, reps = 0,
                lapses = 0, createdAt = created, modifiedAt = created).withMemory(MemoryState.new(now), now)
            db.cards().upsert(card)
            added += 1
        }
        added
    }

    /** Nimmt hinzugefügte fertige Karten wieder heraus, aber nur solche, die noch nie gelernt wurden */
    suspend fun removeUnlearnedCards(ids: Collection<String>): Int = db.withTransaction {
        var removed = 0
        for (id in ids) {
            val c = db.cards().get(id) ?: continue
            if (c.reps > 0 || c.lastReview != null) continue
            db.cards().delete(c)
            removed += 1
        }
        removed
    }

    /** Bewertet eine Karte: neuer FSRS-Zustand plus Eintrag im Lernverlauf */
    suspend fun review(card: CardEntity, rating: Rating, now: Instant = Instant.now()): CardEntity = db.withTransaction {
        val next = card.withMemory(fsrs.schedule(card.memory, rating, now), now)
        db.cards().upsert(next)
        db.reviews().upsert(ReviewEntity(newId(), card.id, rating.value, now.toEpochMilli()))
        next
    }

    // Fehler melden

    /** Neue Fehlermeldung (zu Karte, Themennotiz oder Fall) */
    suspend fun report(kind: ReportKind, targetId: String, topicId: String?, title: String, excerpt: String, source: String?,
                       reason: ReportReason, comment: String, now: Instant = Instant.now()): ErrorReportEntity {
        val t = now.toEpochMilli()
        val r = ErrorReportEntity(newId(), kind.value, targetId, topicId, title.trim(), excerpt.trim(), source, reason.value,
            comment.trim(), t, null, t)
        db.reports().upsert(r)
        return r
    }

    /** Als erledigt markieren oder wieder öffnen */
    suspend fun setReportResolved(id: String, resolved: Boolean, now: Instant = Instant.now()) {
        val r = db.reports().get(id) ?: return
        if ((r.resolvedAt != null) == resolved) return
        db.reports().upsert(r.copy(resolvedAt = if (resolved) now.toEpochMilli() else null, modifiedAt = now.toEpochMilli()))
    }

    suspend fun deleteReport(id: String) = db.reports().delete(id)

    fun preview(card: CardEntity, now: Instant = Instant.now()): Map<Rating, MemoryState> = fsrs.preview(card.memory, now)
}
