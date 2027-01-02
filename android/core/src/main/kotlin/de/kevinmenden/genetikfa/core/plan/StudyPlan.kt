package de.kevinmenden.genetikfa.core.plan

import de.kevinmenden.genetikfa.core.Rating
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.pow

/**
 * Lernplan bis zur Prüfung: Phasen, Stand je Thema und die Ziele für heute.
 *
 * Alles wird aus dem vorhandenen Lernstand berechnet (Wiederholungen der Karteikarten, Falldurchgänge,
 * Selbsteinschätzungen zu Themen, Lesefortschritt). Gespeichert wird nur die Selbsteinschätzung.
 * Der Plan für einen Tag hängt nur vom Stand zu Tagesbeginn ab und bleibt so über den Tag gleich;
 * was heute erledigt wurde, hakt die Ziele ab.
 */
object StudyPlan {

    // ---------- Phasen ----------

    enum class Phase(val label: String, val hint: String) {
        LEARN("Erarbeiten", "Alle Themen einmal durcharbeiten und das Buch lesen"),
        DEEPEN("Vertiefen", "Lücken schließen, schwache Themen kommen öfter dran"),
        FINAL("Endspurt", "Wiederholen und Prüfungsfälle, mehrere Themen am Tag"),
        DONE("Prüfung vorbei", "Der Plan ist abgeschlossen"),
    }

    /** Endspurt: die letzten 8 Wochen */
    const val FINAL_DAYS = 56L
    /** Vertiefen: die 4 Monate davor */
    const val DEEPEN_DAYS = 120L

    data class Phases(val exam: LocalDate, val deepenFrom: LocalDate, val finalFrom: LocalDate) {
        fun at(day: LocalDate): Phase = when {
            day.isAfter(exam) -> Phase.DONE
            !day.isBefore(finalFrom) -> Phase.FINAL
            !day.isBefore(deepenFrom) -> Phase.DEEPEN
            else -> Phase.LEARN
        }
    }

    /**
     * Phasen vor dem Prüfungstag, fest am Prüfungsdatum (nicht am heutigen Tag), damit sie sich nicht verschieben.
     * Liegt die Prüfung näher, beginnt der Plan gleich im Vertiefen oder im Endspurt.
     */
    fun phases(exam: LocalDate): Phases {
        val finalFrom = exam.minusDays(FINAL_DAYS)
        return Phases(exam, finalFrom.minusDays(DEEPEN_DAYS), finalFrom)
    }

    // ---------- Stand je Thema ----------

    enum class Source(val weight: Double) { SELF(1.0), CASE(1.0), CARD(0.5) }

    /** Ein Hinweis darauf, wie gut ein Thema sitzt (0 = gar nicht, 1 = sicher) */
    data class Evidence(val topicId: String, val at: Instant, val score: Double, val source: Source)

    /** Bewertung einer Karte oder Selbsteinschätzung als Punktzahl */
    fun score(rating: Rating): Double = when (rating) {
        Rating.AGAIN -> 0.0
        Rating.HARD -> 0.5
        Rating.GOOD -> 0.8
        Rating.EASY -> 1.0
    }

    /** Ältere Hinweise zählen weniger: nach 60 Tagen halb so viel */
    const val HALF_LIFE_DAYS = 60.0

    data class TopicInfo(val id: String, val area: String?, val title: String)

    data class TopicState(
        val topic: TopicInfo,
        /** null = noch nicht bearbeitet */
        val mastery: Double?,
        val lastActivity: Instant?,
        val evidenceCount: Int,
    ) {
        val weak: Boolean get() = mastery != null && mastery < 0.6
    }

    fun topicStates(topics: List<TopicInfo>, evidence: List<Evidence>, now: Instant): List<TopicState> {
        val byTopic = evidence.filter { !it.at.isAfter(now) }.groupBy { it.topicId }
        return topics.map { t ->
            val list = byTopic[t.id].orEmpty()
            if (list.isEmpty()) return@map TopicState(t, null, null, 0)
            var sum = 0.0
            var weights = 0.0
            for (e in list) {
                val ageDays = ChronoUnit.SECONDS.between(e.at, now) / 86_400.0
                val w = e.source.weight * 0.5.pow(ageDays / HALF_LIFE_DAYS)
                sum += w * e.score.coerceIn(0.0, 1.0)
                weights += w
            }
            TopicState(t, if (weights > 0) sum / weights else null, list.maxOf { it.at }, list.size)
        }
    }

    data class AreaState(val area: String, val topics: Int, val covered: Int, val averageMastery: Double?)

    fun areaStates(states: List<TopicState>): List<AreaState> =
        states.groupBy { it.topic.area ?: "" }.map { (area, list) ->
            val m = list.mapNotNull { it.mastery }
            AreaState(area, list.size, m.size, m.takeIf { it.isNotEmpty() }?.average())
        }

    // ---------- Themen des Tages ----------

    enum class FocusReason(val label: String) {
        NEW("Noch nicht bearbeitet"),
        WEAK("Sitzt noch nicht"),
        REFRESH("Länger nicht wiederholt"),
    }

    data class Focus(val state: TopicState, val reason: FocusReason, val priority: Double)

    /**
     * Dringlichkeit eines Themas: Bedarf (1 − Beherrschung, unbearbeitet 0,8) mal Zeit seit der letzten Beschäftigung
     * (bis 4 Wochen, unbearbeitet zählt wie 4 Wochen). Beim Erarbeiten haben unbearbeitete Themen Vorrang.
     */
    fun priority(state: TopicState, today: LocalDate, zone: ZoneId, phase: Phase): Double {
        val need = state.mastery?.let { 1 - it } ?: 0.8
        val days = state.lastActivity?.let { ChronoUnit.DAYS.between(it.atZone(zone).toLocalDate(), today).coerceAtLeast(0) } ?: 28
        val stale = minOf(days, 28) / 14.0
        val base = need * (0.25 + stale)
        return if (phase == Phase.LEARN && state.mastery == null) base + 10 else base
    }

    /** Wie viele Themen heute: beim Erarbeiten so viele, dass bis zum Vertiefen jedes einmal dran war */
    fun focusCount(states: List<TopicState>, phases: Phases, today: LocalDate): Int = when (phases.at(today)) {
        Phase.LEARN -> {
            val open = states.count { it.mastery == null }
            val days = ChronoUnit.DAYS.between(today, phases.deepenFrom).coerceAtLeast(1)
            ceil(open.toDouble() / days).toInt().coerceIn(1, 3)
        }
        Phase.DEEPEN -> 2
        Phase.FINAL -> 3
        Phase.DONE -> 0
    }

    /**
     * Themen des Tages aus dem Stand zu Tagesbeginn. Bei gleicher Dringlichkeit in der Reihenfolge der
     * Themenliste (die vom Einfachen zum Speziellen geht).
     */
    fun focusTopics(states: List<TopicState>, phases: Phases, today: LocalDate, zone: ZoneId): List<Focus> {
        val phase = phases.at(today)
        val count = focusCount(states, phases, today)
        if (count == 0) return emptyList()
        return states.withIndex()
            .map { (i, s) -> Triple(i, s, priority(s, today, zone, phase)) }
            .sortedWith(compareByDescending<Triple<Int, TopicState, Double>> { it.third }.thenBy { it.first })
            .take(count)
            .map { (_, s, p) ->
                val reason = when {
                    s.mastery == null -> FocusReason.NEW
                    s.weak -> FocusReason.WEAK
                    else -> FocusReason.REFRESH
                }
                Focus(s, reason, p)
            }
    }

    // ---------- Ziele für heute ----------

    data class CardGoal(val reviewedToday: Int, val remaining: Int) {
        val target: Int get() = reviewedToday + remaining
        val done: Boolean get() = remaining == 0
    }

    data class CaseGoal(val target: Int, val finishedToday: Int, val dueAtStart: Int, val newPace: Int) {
        val done: Boolean get() = finishedToday >= target
    }

    data class ReadingGoal(val startProgress: Double, val targetProgress: Double, val currentProgress: Double, val deadline: LocalDate) {
        val done: Boolean get() = currentProgress >= targetProgress - 1e-6
    }

    data class TopicGoal(val focus: Focus, val done: Boolean)

    data class Day(
        val date: LocalDate,
        val phases: Phases,
        val phase: Phase,
        val daysLeft: Long,
        val cards: CardGoal?,
        val cases: CaseGoal?,
        val reading: ReadingGoal?,
        val topics: List<TopicGoal>,
    ) {
        val goals: Int get() = listOfNotNull(cards, cases, reading).size + topics.size
        val goalsDone: Int get() = listOfNotNull(cards?.done, cases?.done, reading?.done).count { it } + topics.count { it.done }
    }

    /**
     * Fälle für heute: die zu Tagesbeginn fälligen plus so viele neue, dass bis zum Endspurt jeder Fall einmal
     * bearbeitet ist (im Endspurt bis zur Prüfung).
     */
    fun newCasePace(newCases: Int, phases: Phases, today: LocalDate): Int {
        if (newCases <= 0) return 0
        val until = if (phases.at(today) == Phase.FINAL) phases.exam else phases.finalFrom
        val days = ChronoUnit.DAYS.between(today, until).coerceAtLeast(1)
        return ceil(newCases.toDouble() / days).toInt().coerceAtLeast(1)
    }

    /**
     * Lesen: vom Stand zu Tagesbeginn gleichmäßig bis zum Ende des Buchs zum Beginn des Vertiefens
     * (ist das schon vorbei, bis zum Endspurt, danach kein Leseziel mehr).
     */
    fun readingGoal(startProgress: Double, currentProgress: Double, phases: Phases, today: LocalDate): ReadingGoal? {
        if (startProgress >= 0.999) return null
        val deadline = when (phases.at(today)) {
            Phase.LEARN -> phases.deepenFrom
            Phase.DEEPEN -> phases.finalFrom
            else -> return null
        }
        val days = ChronoUnit.DAYS.between(today, deadline).coerceAtLeast(1)
        val target = minOf(1.0, startProgress + (1 - startProgress) / days)
        return ReadingGoal(startProgress, target, currentProgress, deadline)
    }

    data class Input(
        val today: LocalDate,
        val zone: ZoneId,
        val exam: LocalDate,
        val topics: List<TopicInfo>,
        val evidence: List<Evidence>,
        /** null = keine Karteikarten */
        val cards: CardGoal?,
        /** Fälle, die zu Tagesbeginn fällig waren */
        val casesDueAtStart: Int,
        /** Noch nie bearbeitete Fälle zu Tagesbeginn */
        val casesNewAtStart: Int,
        val casesFinishedToday: Int,
        /** Lesefortschritt (0–1) zu Tagesbeginn und jetzt, null = kein Buch */
        val readingStart: Double?,
        val readingNow: Double?,
    )

    fun day(input: Input): Day {
        val startOfDay = input.today.atStartOfDay(input.zone).toInstant()
        val phases = phases(input.exam)
        val phase = phases.at(input.today)
        val before = topicStates(input.topics, input.evidence.filter { it.at.isBefore(startOfDay) }, startOfDay)
        val focus = focusTopics(before, phases, input.today, input.zone)
        val touchedToday = input.evidence.filter { !it.at.isBefore(startOfDay) }.map { it.topicId }.toSet()
        val pace = newCasePace(input.casesNewAtStart, phases, input.today)
        val caseTarget = input.casesDueAtStart + pace
        val reading = if (input.readingStart != null && input.readingNow != null)
            readingGoal(input.readingStart, input.readingNow, phases, input.today) else null
        val active = phase != Phase.DONE
        return Day(
            date = input.today,
            phases = phases,
            phase = phase,
            daysLeft = ChronoUnit.DAYS.between(input.today, input.exam).coerceAtLeast(0),
            cards = input.cards.takeIf { active },
            cases = if (active && caseTarget > 0) CaseGoal(caseTarget, input.casesFinishedToday, input.casesDueAtStart, pace) else null,
            reading = reading.takeIf { active },
            topics = focus.map { TopicGoal(it, it.state.topic.id in touchedToday) },
        )
    }

    // ---------- Rückblick ----------

    /** Tage in Folge mit Lernaktivität, bis heute (oder bis gestern, wenn heute noch nichts war) */
    fun streak(activeDays: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in activeDays) today else today.minusDays(1)
        var n = 0
        while (day in activeDays) { n++; day = day.minusDays(1) }
        return n
    }
}
