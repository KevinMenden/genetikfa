package de.kevinmenden.genetikfa.data

import androidx.room.withTransaction
import de.kevinmenden.genetikfa.core.FSRS
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.core.MemoryState
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.TextAnchor
import de.kevinmenden.genetikfa.core.newId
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
        db.highlights().delete(h)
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

    /** Bewertet eine Karte: neuer FSRS-Zustand plus Eintrag im Lernverlauf */
    suspend fun review(card: CardEntity, rating: Rating, now: Instant = Instant.now()): CardEntity = db.withTransaction {
        val next = card.withMemory(fsrs.schedule(card.memory, rating, now), now)
        db.cards().upsert(next)
        db.reviews().upsert(ReviewEntity(newId(), card.id, rating.value, now.toEpochMilli()))
        next
    }

    fun preview(card: CardEntity, now: Instant = Instant.now()): Map<Rating, MemoryState> = fsrs.preview(card.memory, now)
}
