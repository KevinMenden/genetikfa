package de.kevinmenden.genetikfa.core

import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * Austauschformat für Notizen, Markierungen, Karteikarten und Lernstand, identisch mit
 * `StudyExport.swift`. Das Buch selbst ist nie enthalten. Nur abwärtskompatibel erweitern:
 * neue Felder optional, bei inkompatiblen Änderungen [CURRENT_VERSION] erhöhen.
 */
@Serializable
data class StudyExport(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    @Serializable(with = InstantIso8601::class) val exportedAt: Instant,
    val appVersion: String,
    val books: List<BookRef>,
    val highlights: List<HighlightRecord>,
    val cards: List<CardRecord>,
    val reviews: List<ReviewRecord>,
    /** Seit App 0.3; fehlt in älteren Exporten */
    val visuals: List<VisualRecord>? = null,
    /** Seit Android-App mit Falltraining: eigene und KI-Fälle (eingebaute stecken in der App); fehlt in älteren Exporten */
    val cases: List<CaseRecord>? = null,
    /** Seit Android-App mit Falltraining: bearbeitete Fälle */
    val caseAttempts: List<CaseAttemptRecord>? = null,
    /** Seit Android-App mit Lernplan: Selbsteinschätzungen zu Themen */
    val topicChecks: List<TopicCheckRecord>? = null,
    /** Seit Android-App mit „Fehler melden“: gemeldete Karten, Themennotizen und Fälle */
    val errorReports: List<ErrorReportRecord>? = null,
) {
    @Serializable
    data class BookRef(
        val id: String,
        val title: String,
        val author: String? = null,
        /** dc:identifier aus dem EPUB, um das Buch nach Neuimport wiederzufinden */
        val epubIdentifier: String? = null,
    )

    @Serializable
    data class HighlightRecord(
        val id: String,
        val bookID: String,
        val anchor: TextAnchor,
        val chapterTitle: String,
        val color: String,
        val noteText: String,
        /** PencilKit-Zeichnung aus iOS (Base64), auf Android nicht darstellbar, wird aber erhalten */
        val drawing: String? = null,
        @Serializable(with = InstantIso8601::class) val createdAt: Instant,
        @Serializable(with = InstantIso8601::class) val modifiedAt: Instant,
        /** Handschrift von Android (S Pen), optional. Ältere Versionen ignorieren das Feld. */
        val strokes: Ink? = null,
    )

    @Serializable
    data class CardRecord(
        val id: String,
        val bookID: String? = null,
        val highlightID: String? = null,
        val front: String,
        val back: String,
        val memory: MemoryState,
        @Serializable(with = InstantIso8601::class) val createdAt: Instant,
        @Serializable(with = InstantIso8601::class) val modifiedAt: Instant,
        /** Seit App 0.3 */
        val visualID: String? = null,
    )

    @Serializable
    data class VisualRecord(
        val id: String,
        val title: String,
        /** Die Beschreibung als JSON-Text, unverändert (bleibt so auch für unbekannte Bausteine erhalten) */
        val spec: String,
        val bookID: String? = null,
        val highlightID: String? = null,
        val exampleID: String? = null,
        val noteText: String,
        val favorite: Boolean,
        @Serializable(with = InstantIso8601::class) val createdAt: Instant,
        @Serializable(with = InstantIso8601::class) val modifiedAt: Instant,
    )

    @Serializable
    data class CaseRecord(
        val id: String,
        val title: String,
        /** Der Fall als JSON-Text (`CaseSpec`), unverändert */
        val spec: String,
        @Serializable(with = InstantIso8601::class) val createdAt: Instant,
        @Serializable(with = InstantIso8601::class) val modifiedAt: Instant,
    )

    @Serializable
    data class CaseAttemptRecord(
        val id: String,
        /** Kennung des Falls (eingebaut: Dateiname in Knowledge/cases) */
        val caseID: String,
        val steps: List<CaseStepRecord>,
        @Serializable(with = InstantIso8601::class) val startedAt: Instant,
        @Serializable(with = InstantIso8601::class) val finishedAt: Instant? = null,
        @Serializable(with = InstantIso8601::class) val modifiedAt: Instant,
    )

    @Serializable
    data class CaseStepRecord(
        /** Schrittnummer ab 0 */
        val index: Int,
        /** right, partial, wrong */
        val grade: String,
        val score: Double,
        /** Ihre Antwort als Text (zum Nachlesen) */
        val answer: String = "",
    )

    @Serializable
    data class TopicCheckRecord(
        val id: String,
        /** Kennung aus Knowledge/topics.json */
        val topicID: String,
        val rating: Rating,
        @Serializable(with = InstantIso8601::class) val checkedAt: Instant,
        @Serializable(with = InstantIso8601::class) val modifiedAt: Instant,
    )

    /** Eine Fehlermeldung (siehe `reports/ErrorReports.kt`) */
    @Serializable
    data class ErrorReportRecord(
        val id: String,
        /** card, note, case */
        val kind: String,
        /** Kartenkennung, Themen-ID oder Fall-ID */
        val targetID: String,
        val topicID: String? = null,
        /** Kurzer Titel: Kartenfrage, Thema oder Fallname */
        val title: String,
        /** Der gemeldete Inhalt zum Zeitpunkt der Meldung (Karte, Fallschritt) */
        val excerpt: String = "",
        /** Fundstelle im Repo, z. B. „Knowledge/cards/acmg.json, Karte 3“ */
        val source: String? = null,
        /** wrong, outdated, unclear, typo, other */
        val reason: String,
        val comment: String = "",
        @Serializable(with = InstantIso8601::class) val createdAt: Instant,
        @Serializable(with = InstantIso8601::class) val resolvedAt: Instant? = null,
        @Serializable(with = InstantIso8601::class) val modifiedAt: Instant,
    )

    @Serializable
    data class ReviewRecord(
        val id: String,
        val cardID: String,
        val rating: Rating,
        @Serializable(with = InstantIso8601::class) val reviewedAt: Instant,
    )

    fun toJson(): String = GenetikJson.encodeToString(serializer(), this)

    companion object {
        const val FORMAT = "genetikfa-export"
        const val CURRENT_VERSION = 1

        fun fromJson(text: String): StudyExport {
            val export = try {
                GenetikJson.decodeFromString(serializer(), text)
            } catch (e: kotlinx.serialization.SerializationException) {
                throw ImportException.WrongFormat()
            } catch (e: IllegalArgumentException) {
                throw ImportException.WrongFormat()
            }
            if (export.format != FORMAT) throw ImportException.WrongFormat()
            if (export.version > CURRENT_VERSION) throw ImportException.NewerVersion(export.version)
            return export
        }
    }
}

sealed class ImportException(message: String) : Exception(message) {
    class WrongFormat : ImportException("Die Datei ist kein GenetikFA-Export.")
    class NewerVersion(val version: Int) :
        ImportException("Die Datei stammt aus einer neueren App-Version (Format $version). Bitte die App aktualisieren.")
}

/** Import: unbekannte Einträge hinzufügen, bekannte nur überschreiben, wenn der importierte Stand neuer ist. */
enum class MergeDecision {
    INSERT, UPDATE, SKIP;

    companion object {
        fun decide(existingModifiedAt: Instant?, incomingModifiedAt: Instant): MergeDecision = when {
            existingModifiedAt == null -> INSERT
            // Auf Sekunden vergleichen: der Export speichert nur Sekunden, die Datenbank Millisekunden
            incomingModifiedAt.truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
                .isAfter(existingModifiedAt.truncatedTo(java.time.temporal.ChronoUnit.SECONDS)) -> UPDATE
            else -> SKIP
        }
    }
}
