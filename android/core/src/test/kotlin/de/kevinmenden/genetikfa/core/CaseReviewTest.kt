package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.cases.CaseReview
import de.kevinmenden.genetikfa.core.cases.CaseReview.Attempt
import de.kevinmenden.genetikfa.core.cases.CaseReview.Kind
import de.kevinmenden.genetikfa.core.cases.CaseReview.Reason
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.cases.CaseStep
import de.kevinmenden.genetikfa.core.cases.CaseTask
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaseReviewTest {
    private val t0 = Instant.parse("2027-01-01T08:00:00Z")
    private fun days(n: Long) = t0.plus(Duration.ofDays(n))
    private fun case(id: String, area: String) = CaseSpec(id = id, title = id, area = area, teaser = "",
        steps = listOf(CaseStep(stage = CaseStep.Stage.PRESENTATION, question = "?", task = CaseTask.Checklist(listOf("a")))))
    private fun done(id: String, at: Instant, score: Double) = Attempt(id, at.minusSeconds(600), at, score)

    @Test fun ratingFollowsScore() {
        assertEquals(Rating.EASY, CaseReview.rating(1.0))
        assertEquals(Rating.GOOD, CaseReview.rating(0.75))
        assertEquals(Rating.HARD, CaseReview.rating(0.5))
        assertEquals(Rating.AGAIN, CaseReview.rating(0.2))
    }

    @Test fun memoryReplaysFinishedAttempts() {
        assertNull(CaseReview.memory(listOf(Attempt("a", t0, null, null))))
        val once = CaseReview.memory(listOf(done("a", t0, 0.8)))!!
        assertEquals(1, once.reps)
        assertTrue(once.due.isAfter(t0.plus(CaseReview.MIN_INTERVAL).minusSeconds(1)))
        // Ein guter zweiter Durchgang schiebt die Wiederholung weiter hinaus
        val twice = CaseReview.memory(listOf(done("a", once.due, 0.95), done("a", t0, 0.8)))!!
        assertEquals(2, twice.reps)
        assertTrue(Duration.between(once.due, twice.due) > Duration.between(t0, once.due))
    }

    @Test fun badAttemptComesBackTomorrowNotInMinutes() {
        val m = CaseReview.memory(listOf(done("a", t0, 0.1)))!!
        assertEquals(t0.plus(CaseReview.MIN_INTERVAL), m.due)
    }

    @Test fun statusKinds() {
        val a = case("a", "x")
        assertEquals(Kind.NEW, CaseReview.status(a, emptyList(), t0).kind)
        assertEquals(Kind.STARTED, CaseReview.status(a, listOf(done("a", t0, 0.9), Attempt("a", days(1), null, null)), days(1)).kind)
        val s = CaseReview.status(a, listOf(done("a", t0, 0.5)), t0)
        assertEquals(Kind.LATER, s.kind)
        assertTrue(s.weak)
        assertEquals(Kind.DUE, CaseReview.status(a, listOf(done("a", t0, 0.5)), days(30)).kind)
    }

    @Test fun areaProgressAveragesLastScores() {
        val cases = listOf(case("a", "x"), case("b", "x"), case("c", "y"))
        val attempts = listOf(done("a", t0, 0.2), done("a", days(2), 0.6), done("b", t0, 1.0))
        val p = CaseReview.areaProgress(CaseReview.statuses(cases, attempts, days(3))).associateBy { it.area }
        assertEquals(3, p.values.sumOf { it.total })
        assertEquals(2, p.getValue("x").done)
        assertEquals(0.8, p.getValue("x").averageScore!!, 1e-9)
        assertNull(p.getValue("y").averageScore)
    }

    @Test fun caseOfTheDayPrefersDueThenStartedThenWeakArea() {
        val cases = listOf(case("a", "x"), case("b", "x"), case("c", "y"), case("d", "z"))
        val today = LocalDate.of(2027, 1, 20)
        val now = days(19)
        val late = days(18).plusSeconds(6 * 3600)

        // Fällig schlägt alles
        var pick = CaseReview.caseOfTheDay(CaseReview.statuses(cases, listOf(done("a", t0, 0.3), Attempt("c", days(18), null, null)), now), today)!!
        assertEquals("a" to Reason.DUE, pick.status.case.id to pick.reason)

        // Dann der angefangene
        pick = CaseReview.caseOfTheDay(CaseReview.statuses(cases, listOf(done("a", late, 0.3), Attempt("c", days(18), null, null)), now), today)!!
        assertEquals("c" to Reason.STARTED, pick.status.case.id to pick.reason)

        // Dann ein neuer aus dem schwächsten Bereich: x (30 %) vor z (unbearbeitet, zählt als 50 %) und y (90 %)
        pick = CaseReview.caseOfTheDay(CaseReview.statuses(cases, listOf(done("a", late, 0.3), done("c", late, 0.9)), now), today)!!
        assertEquals("b" to Reason.WEAK_AREA, pick.status.case.id to pick.reason)

        // Alles bearbeitet und nichts fällig: der nächste Termin
        val all = listOf(done("a", days(18), 1.0), done("b", days(17), 1.0), done("c", days(18), 1.0), done("d", days(18), 1.0))
        pick = CaseReview.caseOfTheDay(CaseReview.statuses(cases, all, now), today)!!
        assertEquals("b" to Reason.NEXT, pick.status.case.id to pick.reason)
    }

    @Test fun caseOfTheDayIsStableWithinADay() {
        val cases = (1..10).map { case("c$it", "x") }
        val s = CaseReview.statuses(cases, emptyList(), t0)
        val day = LocalDate.of(2027, 1, 5)
        val first = CaseReview.caseOfTheDay(s, day)
        assertNotNull(first)
        assertEquals(first, CaseReview.caseOfTheDay(s.shuffled(), day))
        val picks = (0L..13L).map { CaseReview.caseOfTheDay(s, day.plusDays(it))!!.status.case.id }.toSet()
        assertTrue(picks.size > 1, "Fall des Tages sollte wechseln")
    }
}
