package de.kevinmenden.genetikfa.core.cases

import de.kevinmenden.genetikfa.core.FSRS
import de.kevinmenden.genetikfa.core.MemoryState
import de.kevinmenden.genetikfa.core.Rating
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Wiederholung von Fällen über FSRS, Fortschritt je Prüfungsbereich und „Fall des Tages“.
 *
 * Der Lernzustand eines Falls wird nicht gespeichert, sondern aus den abgeschlossenen Durchgängen
 * nachgerechnet (jeder Durchgang ist eine Wiederholung, die Punktzahl ergibt die Bewertung).
 * So braucht es keine neue Tabelle, und der Zustand steckt schon vollständig im Export.
 */
object CaseReview {
    /** Ein Durchgang, auf das Nötige reduziert */
    data class Attempt(val caseId: String, val startedAt: Instant, val finishedAt: Instant?, val score: Double?)

    /** Kürzester Abstand bis zur nächsten Wiederholung: ein Fall am selben Tag noch einmal bringt wenig */
    val MIN_INTERVAL: Duration = Duration.ofDays(1)

    /** Punktzahl → Bewertung wie bei einer Karteikarte */
    fun rating(score: Double): Rating = when {
        score >= 0.9 -> Rating.EASY
        score >= 0.7 -> Rating.GOOD
        score >= 0.4 -> Rating.HARD
        else -> Rating.AGAIN
    }

    /** Lernzustand aus den abgeschlossenen Durchgängen; null, solange keiner abgeschlossen ist */
    fun memory(attempts: List<Attempt>, fsrs: FSRS = FSRS()): MemoryState? {
        val done = attempts.filter { it.finishedAt != null && it.score != null }.sortedBy { it.finishedAt }
        if (done.isEmpty()) return null
        var state = MemoryState.new(done.first().finishedAt!!)
        for (a in done) {
            val at = a.finishedAt!!
            val next = fsrs.review(state, rating(a.score!!), at)
            val earliest = at.plus(MIN_INTERVAL)
            state = if (next.due.isBefore(earliest)) next.copy(due = earliest) else next
        }
        return state
    }

    enum class Kind { NEW, STARTED, DUE, LATER }

    /** Stand eines Falls */
    data class Status(
        val case: CaseSpec,
        val kind: Kind,
        /** Punktzahl des letzten abgeschlossenen Durchgangs */
        val lastScore: Double?,
        val finishedCount: Int,
        val memory: MemoryState?,
    ) {
        val due: Instant? get() = memory?.due
        val weak: Boolean get() = lastScore != null && lastScore < 0.7
    }

    fun status(case: CaseSpec, attempts: List<Attempt>, now: Instant, fsrs: FSRS = FSRS()): Status {
        val own = attempts.filter { it.caseId == case.id }
        val latest = own.maxByOrNull { it.startedAt }
        val done = own.filter { it.finishedAt != null && it.score != null }
        val last = done.maxByOrNull { it.finishedAt!! }
        val memory = memory(done, fsrs)
        val kind = when {
            latest == null -> Kind.NEW
            latest.finishedAt == null -> Kind.STARTED
            memory != null && !memory.due.isAfter(now) -> Kind.DUE
            else -> Kind.LATER
        }
        return Status(case, kind, last?.score, done.size, memory)
    }

    fun statuses(cases: List<CaseSpec>, attempts: List<Attempt>, now: Instant, fsrs: FSRS = FSRS()): List<Status> =
        cases.map { status(it, attempts, now, fsrs) }

    /** SplitMix64: verteilt Datum und Kennung gleichmäßig, damit die Wahl täglich wechselt */
    private fun mix(x: Long): Long {
        var z = x + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** Fortschritt eines Prüfungsbereichs */
    data class AreaProgress(
        val area: String,
        val total: Int,
        /** Fälle mit mindestens einem abgeschlossenen Durchgang */
        val done: Int,
        /** Mittel der letzten Punktzahlen der bearbeiteten Fälle */
        val averageScore: Double?,
        val due: Int,
    )

    fun areaProgress(statuses: List<Status>): List<AreaProgress> =
        statuses.groupBy { it.case.area ?: "" }.map { (area, list) ->
            val scores = list.mapNotNull { it.lastScore }
            AreaProgress(area, list.size, scores.size, scores.takeIf { it.isNotEmpty() }?.average(), list.count { it.kind == Kind.DUE })
        }

    /** Warum ein Fall heute dran ist */
    enum class Reason(val label: String) {
        DUE("Zur Wiederholung fällig"),
        STARTED("Angefangen, noch nicht fertig"),
        WEAK_AREA("Neu, aus einem Bereich mit Lücken"),
        NEW("Neu"),
        NEXT("Als Nächstes fällig"),
    }

    data class Pick(val status: Status, val reason: Reason)

    /**
     * Fall des Tages:
     * 1. ein fälliger Fall (der am längsten überfällige, schwache zuerst),
     * 2. sonst ein angefangener,
     * 3. sonst ein neuer aus dem Bereich mit der niedrigsten Punktzahl (unbearbeitete Bereiche zählen als 50 %),
     * 4. sonst der Fall, der als Nächstes fällig wird.
     * Bei Gleichstand entscheidet das Datum, damit die Wahl über den Tag stabil bleibt und täglich wechselt.
     */
    fun caseOfTheDay(statuses: List<Status>, today: LocalDate): Pick? {
        if (statuses.isEmpty()) return null
        fun tiebreak(s: Status) = mix(today.toEpochDay() * 31 + s.case.id.hashCode())

        statuses.filter { it.kind == Kind.DUE }
            .minWithOrNull(compareBy<Status>({ !it.weak }, { it.due }, { tiebreak(it) }))
            ?.let { return Pick(it, Reason.DUE) }
        statuses.filter { it.kind == Kind.STARTED }.minByOrNull { tiebreak(it) }?.let { return Pick(it, Reason.STARTED) }

        val fresh = statuses.filter { it.kind == Kind.NEW }
        if (fresh.isNotEmpty()) {
            val areaScore = areaProgress(statuses).associate { it.area to (it.averageScore ?: 0.5) }
            val lowest = fresh.minOf { areaScore[it.case.area ?: ""] ?: 0.5 }
            val candidates = fresh.filter { (areaScore[it.case.area ?: ""] ?: 0.5) == lowest }
            val pick = candidates.minBy { tiebreak(it) }
            val weakArea = lowest < 0.5 && statuses.any { it.case.area == pick.case.area && it.lastScore != null }
            return Pick(pick, if (weakArea) Reason.WEAK_AREA else Reason.NEW)
        }
        return statuses.filter { it.due != null }.minWithOrNull(compareBy<Status>({ it.due }, { tiebreak(it) }))
            ?.let { Pick(it, Reason.NEXT) }
    }
}
