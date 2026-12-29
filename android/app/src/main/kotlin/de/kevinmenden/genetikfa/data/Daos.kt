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

    @Upsert suspend fun upsert(visual: VisualEntity)
    @Delete suspend fun delete(visual: VisualEntity)
}
