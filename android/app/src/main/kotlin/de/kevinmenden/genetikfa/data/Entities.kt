package de.kevinmenden.genetikfa.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Datenbank der App. OBERSTE REGEL: Lernstand darf nie verloren gehen.
 * Jede Änderung hier (neue Spalte, neue Tabelle) braucht eine neue Datenbankversion,
 * eine Migration in AppDatabase und einen Test in MigrationTest. Siehe CLAUDE.md.
 * Kennungen sind UUID-Texte in Großbuchstaben (wie in der iOS-App und im Exportformat).
 */

@Entity(tableName = "books", indices = [Index("epubIdentifier")])
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String?,
    /** dc:identifier aus dem EPUB */
    val epubIdentifier: String?,
    /** Ordnername unter files/books */
    val folderName: String,
    /** JSON von EPUBPackage */
    val packageJson: String,
    val addedAt: Long,
    val lastOpenedAt: Long?,
    val lastHref: String?,
    val lastProgression: Double,
)

@Entity(tableName = "highlights", indices = [Index("bookId")])
data class HighlightEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val href: String,
    val quote: String,
    val prefix: String,
    val suffix: String,
    val progression: Double,
    val chapterTitle: String,
    /** yellow, green, blue, pink */
    val color: String,
    val noteText: String,
    /** Handschrift als plattformneutrale Striche (JSON), siehe #15 */
    val strokesJson: String?,
    /** PencilKit-Zeichnung aus einem iOS-Export (Base64), wird nur aufbewahrt */
    val iosDrawing: String?,
    val createdAt: Long,
    val modifiedAt: Long,
)

@Entity(tableName = "cards", indices = [Index("due"), Index("highlightId"), Index("visualId")])
data class CardEntity(
    @PrimaryKey val id: String,
    val bookId: String?,
    val highlightId: String?,
    val visualId: String?,
    val front: String,
    val back: String,
    /** CardPhase.value */
    val phase: Int,
    val stability: Double,
    val difficulty: Double,
    val due: Long,
    val lastReview: Long?,
    val reps: Int,
    val lapses: Int,
    val createdAt: Long,
    val modifiedAt: Long,
)

@Entity(tableName = "reviews", indices = [Index("cardId"), Index("reviewedAt")])
data class ReviewEntity(
    @PrimaryKey val id: String,
    val cardId: String,
    /** Rating.value (1–4) */
    val rating: Int,
    val reviewedAt: Long,
)

@Entity(tableName = "visuals", indices = [Index("highlightId")])
data class VisualEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** VisualSpec als JSON-Text, unverändert gespeichert (auch für unbekannte Bausteine) */
    val specJson: String,
    val bookId: String?,
    val highlightId: String?,
    val exampleId: String?,
    val noteText: String,
    val favorite: Boolean,
    val createdAt: Long,
    val modifiedAt: Long,
)

/** Eigener oder KI-Fall (eingebaute Fälle kommen aus den Assets, Knowledge/cases) */
@Entity(tableName = "cases")
data class CaseEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** CaseSpec als JSON-Text, unverändert gespeichert */
    val specJson: String,
    val createdAt: Long,
    val modifiedAt: Long,
)

/** Ein Durchgang durch einen Fall (eingebaut oder eigener) */
@Entity(tableName = "case_attempts", indices = [Index("caseId")])
data class CaseAttemptEntity(
    @PrimaryKey val id: String,
    val caseId: String,
    /** Ergebnisse je Schritt: JSON-Liste von StudyExport.CaseStepRecord */
    val stepsJson: String,
    val startedAt: Long,
    /** null = noch nicht fertig */
    val finishedAt: Long?,
    val modifiedAt: Long,
)

/** Selbsteinschätzung zu einem Thema (aus dem Lernplan, nach dem Lesen der Themennotiz) */
@Entity(tableName = "topic_checks", indices = [Index("topicId")])
data class TopicCheckEntity(
    @PrimaryKey val id: String,
    /** Kennung aus Knowledge/topics.json */
    val topicId: String,
    /** Rating.value (1–4): unsicher, lückenhaft, sitzt, sicher */
    val rating: Int,
    val checkedAt: Long,
    val modifiedAt: Long,
)

/**
 * „Fehler melden“: eine gemeldete Karte, Themennotiz oder ein Fall (siehe core/reports/ErrorReports.kt).
 * Der gemeldete Inhalt wird als Text mitgespeichert, damit die Meldung auch nach einer Korrektur verständlich bleibt.
 */
@Entity(tableName = "error_reports", indices = [Index("targetId")])
data class ErrorReportEntity(
    @PrimaryKey val id: String,
    /** ReportKind.value: card, note, case */
    val kind: String,
    /** Kartenkennung, Themen-ID oder Fall-ID */
    val targetId: String,
    val topicId: String?,
    val title: String,
    val excerpt: String,
    /** Fundstelle im Repo (Knowledge/…), null bei eigenen Karten */
    val source: String?,
    /** ReportReason.value */
    val reason: String,
    val comment: String,
    val createdAt: Long,
    /** null = offen */
    val resolvedAt: Long?,
    val modifiedAt: Long,
)
