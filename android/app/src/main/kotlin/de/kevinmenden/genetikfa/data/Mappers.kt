package de.kevinmenden.genetikfa.data

import de.kevinmenden.genetikfa.core.CardPhase
import de.kevinmenden.genetikfa.core.GenetikJson
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.core.MemoryState
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.StudyExport
import de.kevinmenden.genetikfa.core.TextAnchor
import java.time.Instant

internal fun Long.instant(): Instant = Instant.ofEpochMilli(this)

val HighlightEntity.anchor get() = TextAnchor(href, quote, prefix, suffix, progression)

val CardEntity.memory: MemoryState
    get() = MemoryState(CardPhase.of(phase), stability, difficulty, due.instant(), lastReview?.instant(), reps, lapses)

fun CardEntity.withMemory(m: MemoryState, now: Instant) = copy(
    phase = m.phase.value, stability = m.stability, difficulty = m.difficulty, due = m.due.toEpochMilli(),
    lastReview = m.lastReview?.toEpochMilli(), reps = m.reps, lapses = m.lapses, modifiedAt = now.toEpochMilli(),
)

// Export

fun BookEntity.toRecord() = StudyExport.BookRef(id, title, author, epubIdentifier)

fun HighlightEntity.toRecord() = StudyExport.HighlightRecord(
    id, bookId, anchor, chapterTitle, color, noteText, iosDrawing, createdAt.instant(), modifiedAt.instant(),
    strokes = Ink.fromJson(strokesJson)?.takeUnless { it.isEmpty },
)

fun CardEntity.toRecord() = StudyExport.CardRecord(
    id, bookId, highlightId, front, back, memory, createdAt.instant(), modifiedAt.instant(), visualId,
)

fun ReviewEntity.toRecord() = StudyExport.ReviewRecord(id, cardId, Rating.of(rating), reviewedAt.instant())

fun VisualEntity.toRecord() = StudyExport.VisualRecord(
    id, title, specJson, bookId, highlightId, exampleId, noteText, favorite, createdAt.instant(), modifiedAt.instant(),
)

fun TopicCheckEntity.toRecord() = StudyExport.TopicCheckRecord(id, topicId, Rating.of(rating), checkedAt.instant(), modifiedAt.instant())

fun CaseEntity.toRecord() = StudyExport.CaseRecord(id, title, specJson, createdAt.instant(), modifiedAt.instant())

fun CaseAttemptEntity.toRecord() = StudyExport.CaseAttemptRecord(
    id, caseId, CaseSteps.decode(stepsJson), startedAt.instant(), finishedAt?.instant(), modifiedAt.instant(),
)

/** Durchgang für die Wiederholungsplanung; die Punktzahl ist das Mittel der Schritte */
fun CaseAttemptEntity.toReview(): de.kevinmenden.genetikfa.core.cases.CaseReview.Attempt {
    val steps = CaseSteps.decode(stepsJson)
    val score = if (finishedAt != null && steps.isNotEmpty()) steps.sumOf { it.score } / steps.size else null
    return de.kevinmenden.genetikfa.core.cases.CaseReview.Attempt(caseId, startedAt.instant(), finishedAt?.instant(), score)
}

/** Schrittergebnisse eines Durchgangs als JSON (in der Datenbank) */
object CaseSteps {
    private val serializer = kotlinx.serialization.builtins.ListSerializer(StudyExport.CaseStepRecord.serializer())
    fun decode(json: String): List<StudyExport.CaseStepRecord> =
        runCatching { GenetikJson.decodeFromString(serializer, json) }.getOrDefault(emptyList())
    fun encode(steps: List<StudyExport.CaseStepRecord>): String = GenetikJson.encodeToString(serializer, steps)
}

fun ErrorReportEntity.toRecord() = StudyExport.ErrorReportRecord(
    id, kind, targetId, topicId, title, excerpt, source, reason, comment, createdAt.instant(), resolvedAt?.instant(), modifiedAt.instant(),
)

// Import

/** Handschrift aus dem Export hat Vorrang; fehlt sie (z. B. Export von iOS), bleibt die vorhandene erhalten. */
fun StudyExport.HighlightRecord.toEntity(bookId: String, keepStrokes: String?) = HighlightEntity(
    id = id, bookId = bookId, href = anchor.href, quote = anchor.quote, prefix = anchor.prefix, suffix = anchor.suffix,
    progression = anchor.progression, chapterTitle = chapterTitle, color = color, noteText = noteText,
    strokesJson = strokes?.toJson() ?: keepStrokes, iosDrawing = drawing, createdAt = createdAt.toEpochMilli(), modifiedAt = modifiedAt.toEpochMilli(),
)

fun StudyExport.CardRecord.toEntity(bookId: String?) = CardEntity(
    id = id, bookId = bookId, highlightId = highlightID, visualId = visualID, front = front, back = back,
    phase = memory.phase.value, stability = memory.stability, difficulty = memory.difficulty, due = memory.due.toEpochMilli(),
    lastReview = memory.lastReview?.toEpochMilli(), reps = memory.reps, lapses = memory.lapses,
    createdAt = createdAt.toEpochMilli(), modifiedAt = modifiedAt.toEpochMilli(),
)

fun StudyExport.ReviewRecord.toEntity() = ReviewEntity(id, cardID, rating.value, reviewedAt.toEpochMilli())

fun StudyExport.VisualRecord.toEntity(bookId: String?) = VisualEntity(
    id, title, spec, bookId, highlightID, exampleID, noteText, favorite, createdAt.toEpochMilli(), modifiedAt.toEpochMilli(),
)

fun StudyExport.TopicCheckRecord.toEntity() = TopicCheckEntity(id, topicID, rating.value, checkedAt.toEpochMilli(), modifiedAt.toEpochMilli())

fun StudyExport.CaseRecord.toEntity() = CaseEntity(id, title, spec, createdAt.toEpochMilli(), modifiedAt.toEpochMilli())

fun StudyExport.CaseAttemptRecord.toEntity() = CaseAttemptEntity(
    id, caseID, CaseSteps.encode(steps), startedAt.toEpochMilli(), finishedAt?.toEpochMilli(), modifiedAt.toEpochMilli(),
)

fun StudyExport.ErrorReportRecord.toEntity() = ErrorReportEntity(
    id, kind, targetID, topicID, title, excerpt, source, reason, comment, createdAt.toEpochMilli(), resolvedAt?.toEpochMilli(),
    modifiedAt.toEpochMilli(),
)
