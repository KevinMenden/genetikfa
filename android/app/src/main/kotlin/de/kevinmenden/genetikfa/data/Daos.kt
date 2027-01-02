package de.kevinmenden.genetikfa.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY COALESCE(lastOpenedAt, addedAt) DESC")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books")
    suspend fun all(): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun get(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE epubIdentifier = :identifier LIMIT 1")
    suspend fun byIdentifier(identifier: String): BookEntity?

    @Query("SELECT * FROM books WHERE id = :id")
    fun observe(id: String): Flow<BookEntity?>

    @Query("UPDATE books SET lastHref = :href, lastProgression = :progression, lastOpenedAt = :now WHERE id = :id")
    suspend fun updateProgress(id: String, href: String, progression: Double, now: Long)

    @Query("UPDATE books SET lastOpenedAt = :now WHERE id = :id")
    suspend fun markOpened(id: String, now: Long)

    @Upsert suspend fun upsert(book: BookEntity)
    @Delete suspend fun delete(book: BookEntity)
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights ORDER BY modifiedAt DESC")
    fun observeAll(): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights")
    suspend fun all(): List<HighlightEntity>

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY href, progression")
    fun observeForBook(bookId: String): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights WHERE id = :id")
    suspend fun get(id: String): HighlightEntity?

    @Query("SELECT * FROM highlights WHERE id = :id")
    fun observe(id: String): Flow<HighlightEntity?>

    @Upsert suspend fun upsert(highlight: HighlightEntity)
    @Delete suspend fun delete(highlight: HighlightEntity)
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards")
    suspend fun all(): List<CardEntity>

    @Query("SELECT COUNT(*) FROM cards WHERE due <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT * FROM cards WHERE due <= :now ORDER BY due")
    suspend fun due(now: Long): List<CardEntity>

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun get(id: String): CardEntity?

    @Query("SELECT * FROM cards WHERE highlightId = :highlightId ORDER BY createdAt")
    fun observeForHighlight(highlightId: String): Flow<List<CardEntity>>

    @Upsert suspend fun upsert(card: CardEntity)
    @Delete suspend fun delete(card: CardEntity)
}

@Dao
interface ReviewDao {
    @Query("SELECT * FROM reviews")
    suspend fun all(): List<ReviewEntity>

    @Query("SELECT COUNT(*) FROM reviews WHERE reviewedAt >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    @Query("SELECT * FROM reviews WHERE id = :id")
    suspend fun get(id: String): ReviewEntity?

    @Query("SELECT * FROM reviews")
    fun observeAll(): Flow<List<ReviewEntity>>

    /** Erste Wiederholung je Karte (für das Tageslimit neuer Karten) */
    @Query("SELECT cardId, MIN(reviewedAt) AS firstReviewedAt FROM reviews GROUP BY cardId")
    fun observeFirstReviews(): Flow<List<FirstReview>>

    @Upsert suspend fun upsert(review: ReviewEntity)
}

@Dao
interface VisualDao {
    @Query("SELECT * FROM visuals ORDER BY favorite DESC, modifiedAt DESC")
    fun observeAll(): Flow<List<VisualEntity>>

    @Query("SELECT * FROM visuals")
    suspend fun all(): List<VisualEntity>

    @Query("SELECT * FROM visuals WHERE id = :id")
    suspend fun get(id: String): VisualEntity?

    @Query("SELECT * FROM visuals WHERE id = :id")
    fun observe(id: String): Flow<VisualEntity?>

    /** Zum Buch gehörend: direkt oder über eine Markierung im Buch */
    @Query("SELECT * FROM visuals WHERE bookId = :bookId OR highlightId IN (SELECT id FROM highlights WHERE bookId = :bookId) ORDER BY favorite DESC, modifiedAt DESC")
    fun observeForBook(bookId: String): Flow<List<VisualEntity>>

    @Upsert suspend fun upsert(visual: VisualEntity)
    @Delete suspend fun delete(visual: VisualEntity)
}

@Dao
interface CaseDao {
    @Query("SELECT * FROM cases ORDER BY modifiedAt DESC")
    fun observeAll(): Flow<List<CaseEntity>>

    @Query("SELECT * FROM cases")
    suspend fun all(): List<CaseEntity>

    @Query("SELECT * FROM cases WHERE id = :id")
    suspend fun get(id: String): CaseEntity?

    @Upsert suspend fun upsert(case: CaseEntity)

    /** Nur eigene Fälle (z. B. KI-Fälle); die Durchgänge bleiben erhalten */
    @Query("DELETE FROM cases WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM case_attempts ORDER BY startedAt DESC")
    fun observeAttempts(): Flow<List<CaseAttemptEntity>>

    @Query("SELECT * FROM case_attempts")
    suspend fun allAttempts(): List<CaseAttemptEntity>

    @Query("SELECT * FROM case_attempts WHERE id = :id")
    suspend fun attempt(id: String): CaseAttemptEntity?

    @Upsert suspend fun upsertAttempt(attempt: CaseAttemptEntity)
}

@Dao
interface TopicCheckDao {
    @Query("SELECT * FROM topic_checks ORDER BY checkedAt")
    fun observeAll(): Flow<List<TopicCheckEntity>>

    @Query("SELECT * FROM topic_checks")
    suspend fun all(): List<TopicCheckEntity>

    @Query("SELECT * FROM topic_checks WHERE id = :id")
    suspend fun get(id: String): TopicCheckEntity?

    @Upsert suspend fun upsert(check: TopicCheckEntity)
}

@Dao
interface ErrorReportDao {
    @Query("SELECT * FROM error_reports ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ErrorReportEntity>>

    @Query("SELECT * FROM error_reports")
    suspend fun all(): List<ErrorReportEntity>

    @Query("SELECT * FROM error_reports WHERE id = :id")
    suspend fun get(id: String): ErrorReportEntity?

    @Upsert suspend fun upsert(report: ErrorReportEntity)

    @Query("DELETE FROM error_reports WHERE id = :id")
    suspend fun delete(id: String)
}

data class FirstReview(val cardId: String, val firstReviewedAt: Long)
