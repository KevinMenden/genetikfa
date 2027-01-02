package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.plan.StudyPlan
import de.kevinmenden.genetikfa.core.plan.StudyPlan.Evidence
import de.kevinmenden.genetikfa.core.plan.StudyPlan.FocusReason
import de.kevinmenden.genetikfa.core.plan.StudyPlan.Phase
import de.kevinmenden.genetikfa.core.plan.StudyPlan.Source
import de.kevinmenden.genetikfa.core.plan.StudyPlan.TopicInfo
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StudyPlanTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2027, 1, 4)
    private val exam = LocalDate.of(2028, 6, 15)
    private fun at(day: LocalDate, hour: Int = 10) = day.atTime(hour, 0).atZone(zone).toInstant()
    private val topics = (1..6).map { TopicInfo("t$it", if (it <= 3) "a" else "b", "Thema $it") }

    private fun input(evidence: List<Evidence> = emptyList(), exam: LocalDate = this.exam, readingStart: Double? = null,
                      readingNow: Double? = readingStart, newCases: Int = 0, dueCases: Int = 0, finished: Int = 0) =
        StudyPlan.Input(today, zone, exam, topics, evidence, StudyPlan.CardGoal(5, 10), dueCases, newCases, finished, readingStart, readingNow)

    @Test fun phasesCountBackFromExam() {
        val p = StudyPlan.phases(exam)
        assertEquals(exam.minusDays(56), p.finalFrom)
        assertEquals(exam.minusDays(176), p.deepenFrom)
        assertEquals(Phase.LEARN, p.at(today))
        assertEquals(Phase.DEEPEN, p.at(p.deepenFrom))
        assertEquals(Phase.FINAL, p.at(exam))
        assertEquals(Phase.DONE, p.at(exam.plusDays(1)))
    }

    @Test fun closeExamStartsLater() {
        val p = StudyPlan.phases(today.plusDays(30))
        assertEquals(Phase.FINAL, p.at(today))
        assertEquals(Phase.DEEPEN, StudyPlan.phases(today.plusDays(100)).at(today))
    }

    @Test fun masteryWeighsRecentEvidenceMore() {
        val old = Evidence("t1", at(today.minusDays(120)), 0.0, Source.SELF)
        val recent = Evidence("t1", at(today.minusDays(1)), 1.0, Source.SELF)
        val s = StudyPlan.topicStates(topics, listOf(old, recent), at(today)).first()
        assertTrue(s.mastery!! > 0.75, "${s.mastery}")
        assertNull(StudyPlan.topicStates(topics, listOf(old), at(today))[1].mastery)
        // Karten zählen halb so viel wie Fälle
        val mixed = StudyPlan.topicStates(topics, listOf(
            Evidence("t2", at(today), 0.0, Source.CARD), Evidence("t2", at(today), 1.0, Source.CASE)), at(today))[1]
        assertEquals(2.0 / 3, mixed.mastery!!, 1e-9)
    }

    @Test fun learningPhaseGoesThroughNewTopicsInOrder() {
        val ev = listOf(Evidence("t1", at(today.minusDays(3)), 0.2, Source.SELF))
        val day = StudyPlan.day(input(ev))
        assertEquals(listOf("t2"), day.topics.map { it.focus.state.topic.id })
        assertEquals(FocusReason.NEW, day.topics.single().focus.reason)
    }

    @Test fun deepeningPrefersWeakAndStaleTopics() {
        val ev = topics.map { t ->
            val score = if (t.id == "t4") 0.3 else 0.9
            Evidence(t.id, at(today.minusDays(if (t.id == "t6") 25 else 2)), score, Source.SELF)
        }
        val day = StudyPlan.day(input(ev, exam = today.plusDays(100)))
        assertEquals(Phase.DEEPEN, day.phase)
        val ids = day.topics.map { it.focus.state.topic.id }
        assertEquals(listOf("t4", "t6"), ids)
        assertEquals(FocusReason.WEAK, day.topics[0].focus.reason)
        assertEquals(FocusReason.REFRESH, day.topics[1].focus.reason)
    }

    @Test fun topicOfTheDayStaysAndIsTickedOff() {
        val before = StudyPlan.day(input())
        val first = before.topics.single().focus.state.topic.id
        assertFalse(before.topics.single().done)
        // Heute bearbeitet: dasselbe Thema bleibt und ist erledigt
        val after = StudyPlan.day(input(listOf(Evidence(first, at(today, 15), 0.8, Source.SELF))))
        assertEquals(first, after.topics.single().focus.state.topic.id)
        assertTrue(after.topics.single().done)
    }

    @Test fun moreTopicsPerDayWhenTimeIsShort() {
        val many = (1..70).map { TopicInfo("x$it", "a", "T$it") }
        val p = StudyPlan.phases(exam)
        val states = StudyPlan.topicStates(many, emptyList(), at(today))
        assertEquals(1, StudyPlan.focusCount(states, p, today))
        val soon = StudyPlan.phases(today.plusDays(200))
        assertEquals(3, StudyPlan.focusCount(states, soon, today))
    }

    @Test fun casePaceSpreadsNewCasesUntilFinalPhase() {
        val p = StudyPlan.phases(exam)
        assertEquals(1, StudyPlan.newCasePace(34, p, today))
        assertEquals(0, StudyPlan.newCasePace(0, p, today))
        val short = StudyPlan.phases(today.plusDays(30))
        assertEquals(2, StudyPlan.newCasePace(34, short, today))
        val day = StudyPlan.day(input(newCases = 34, dueCases = 2, finished = 1))
        assertEquals(3, day.cases!!.target)
        assertFalse(day.cases!!.done)
    }

    @Test fun readingFinishesBookBeforeDeepening() {
        val p = StudyPlan.phases(exam)
        val g = StudyPlan.readingGoal(0.2, 0.2, p, today)!!
        assertEquals(p.deepenFrom, g.deadline)
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, p.deepenFrom)
        assertEquals(0.2 + 0.8 / days, g.targetProgress, 1e-9)
        assertFalse(g.done)
        assertTrue(StudyPlan.readingGoal(0.2, 0.3, p, today)!!.done)
        assertNull(StudyPlan.readingGoal(1.0, 1.0, p, today))
        assertNull(StudyPlan.readingGoal(0.5, 0.5, p, p.finalFrom))
    }

    @Test fun dayCountsGoals() {
        val day = StudyPlan.day(input(readingStart = 0.1, newCases = 3))
        assertEquals(4, day.goals)
        assertEquals(0, day.goalsDone)
        assertNotNull(day.reading)
        val after = StudyPlan.day(input(exam = today.minusDays(1)))
        assertEquals(Phase.DONE, after.phase)
        assertEquals(0, after.goals)
    }

    @Test fun streakCountsConsecutiveDays() {
        val days = setOf(today, today.minusDays(1), today.minusDays(2), today.minusDays(5))
        assertEquals(3, StudyPlan.streak(days, today))
        assertEquals(2, StudyPlan.streak(setOf(today.minusDays(1), today.minusDays(2)), today))
        assertEquals(0, StudyPlan.streak(emptySet(), today))
    }
}
