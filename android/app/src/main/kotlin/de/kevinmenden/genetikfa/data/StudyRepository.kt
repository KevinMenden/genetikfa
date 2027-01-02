package de.kevinmenden.genetikfa.data

import androidx.room.withTransaction
import de.kevinmenden.genetikfa.core.MergeDecision
import de.kevinmenden.genetikfa.core.StudyExport
import java.time.Instant

/** Export und Import des Lernstands (Format wie iOS, `StudyExport`). */
class StudyRepository(private val db: AppDatabase, private val appVersion: String) {

    suspend fun export(now: Instant = Instant.now()): StudyExport = db.withTransaction {
        StudyExport(
            exportedAt = now,
            appVersion = appVersion,
            books = db.books().all().map { it.toRecord() },
            highlights = db.highlights().all().map { it.toRecord() },
            cards = db.cards().all().map { it.toRecord() },
            reviews = db.reviews().all().map { it.toRecord() },
            visuals = db.visuals().all().map { it.toRecord() },
            cases = db.cases().all().map { it.toRecord() },
            caseAttempts = db.cases().allAttempts().map { it.toRecord() },
            topicChecks = db.topics().all().map { it.toRecord() },
            errorReports = db.reports().all().map { it.toRecord() },
        )
    }

    data class ImportSummary(val inserted: Int, val updated: Int, val skipped: Int, val unknownBooks: Int) {
        val text: String
            get() = buildString {
                append("$inserted neu, $updated aktualisiert, $skipped unverändert.")
                if (unknownBooks > 0) append(" $unknownBooks Buch/Bücher fehlen noch: Markierungen erscheinen, sobald das EPUB importiert ist.")
            }
    }

    /**
     * Führt einen Export zusammen: Unbekanntes wird hinzugefügt, Bekanntes nur ersetzt, wenn der
     * importierte Stand neuer ist. Nichts wird gelöscht. Bücher werden über die EPUB-Kennung zugeordnet.
     */
    suspend fun import(export: StudyExport): ImportSummary = db.withTransaction {
        var inserted = 0; var updated = 0; var skipped = 0
        fun count(d: MergeDecision) = when (d) {
            MergeDecision.INSERT -> inserted++
            MergeDecision.UPDATE -> updated++
            MergeDecision.SKIP -> skipped++
        }
        // Buch-IDs aus dem Export auf lokale Bücher abbilden
        val bookMap = HashMap<String, String>()
        var unknown = 0
        for (b in export.books) {
            val local = db.books().get(b.id) ?: b.epubIdentifier?.let { db.books().byIdentifier(it) }
            if (local != null) bookMap[b.id] = local.id else unknown++
        }
        fun book(id: String?) = id?.let { bookMap[it] ?: it }

        for (h in export.highlights) {
            val existing = db.highlights().get(h.id)
            val d = MergeDecision.decide(existing?.modifiedAt?.instant(), h.modifiedAt)
            count(d)
            if (d != MergeDecision.SKIP) db.highlights().upsert(h.toEntity(book(h.bookID)!!, existing?.strokesJson))
        }
        for (c in export.cards) {
            val existing = db.cards().get(c.id)
            val d = MergeDecision.decide(existing?.modifiedAt?.instant(), c.modifiedAt)
            count(d)
            if (d != MergeDecision.SKIP) db.cards().upsert(c.toEntity(book(c.bookID)))
        }
        for (r in export.reviews) {
            if (db.reviews().get(r.id) == null) { db.reviews().upsert(r.toEntity()); inserted++ } else skipped++
        }
        for (v in export.visuals.orEmpty()) {
            val existing = db.visuals().get(v.id)
            val d = MergeDecision.decide(existing?.modifiedAt?.instant(), v.modifiedAt)
            count(d)
            if (d != MergeDecision.SKIP) db.visuals().upsert(v.toEntity(book(v.bookID)))
        }
        for (c in export.cases.orEmpty()) {
            val existing = db.cases().get(c.id)
            val d = MergeDecision.decide(existing?.modifiedAt?.instant(), c.modifiedAt)
            count(d)
            if (d != MergeDecision.SKIP) db.cases().upsert(c.toEntity())
        }
        for (a in export.caseAttempts.orEmpty()) {
            val existing = db.cases().attempt(a.id)
            val d = MergeDecision.decide(existing?.modifiedAt?.instant(), a.modifiedAt)
            count(d)
            if (d != MergeDecision.SKIP) db.cases().upsertAttempt(a.toEntity())
        }
        for (t in export.topicChecks.orEmpty()) {
            val existing = db.topics().get(t.id)
            val d = MergeDecision.decide(existing?.modifiedAt?.instant(), t.modifiedAt)
            count(d)
            if (d != MergeDecision.SKIP) db.topics().upsert(t.toEntity())
        }
        for (r in export.errorReports.orEmpty()) {
            val existing = db.reports().get(r.id)
            val d = MergeDecision.decide(existing?.modifiedAt?.instant(), r.modifiedAt)
            count(d)
            if (d != MergeDecision.SKIP) db.reports().upsert(r.toEntity())
        }
        ImportSummary(inserted, updated, skipped, unknown)
    }
}
