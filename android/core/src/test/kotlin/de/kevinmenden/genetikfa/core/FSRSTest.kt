package de.kevinmenden.genetikfa.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FSRSTest {
    private val fsrs = FSRS()
    private val t0 = Instant.ofEpochSecond(1_800_000_000)
    private fun days(a: Instant, b: Instant) = a.secondsSince(b) / 86_400

    @Test fun newCardGoodGetsDaysInterval() {
        val s = fsrs.schedule(MemoryState.new(t0), Rating.GOOD, t0)
        assertEquals(CardPhase.REVIEW, s.phase)
        assertEquals(1, s.reps)
        assertTrue(days(s.due, t0) in 2.0..5.0)
    }

    @Test fun againComesBackInMinutes() {
        val s = fsrs.schedule(MemoryState.new(t0), Rating.AGAIN, t0)
        assertEquals(CardPhase.LEARNING, s.phase)
        assertEquals(600.0, s.due.secondsSince(t0), 1.0)
    }

    @Test fun intervalsAreOrdered() {
        val state = fsrs.schedule(MemoryState.new(t0), Rating.GOOD, t0)
        val p = fsrs.preview(state, state.due)
        assertTrue(p.getValue(Rating.AGAIN).due < p.getValue(Rating.HARD).due)
        assertTrue(p.getValue(Rating.HARD).due <= p.getValue(Rating.GOOD).due)
        assertTrue(p.getValue(Rating.GOOD).due < p.getValue(Rating.EASY).due)
        assertTrue(p.getValue(Rating.GOOD).stability > fsrs.initialStability(Rating.GOOD))
    }

    @Test fun lapseCountsAndReducesStability() {
        val s1 = fsrs.schedule(MemoryState.new(t0), Rating.GOOD, t0)
        val s2 = fsrs.schedule(s1, Rating.AGAIN, s1.due)
        assertEquals(1, s2.lapses)
        assertEquals(CardPhase.RELEARNING, s2.phase)
        assertTrue(s2.stability < s1.stability)
    }

    @Test fun goodStreakGrowsIntervals() {
        var s = fsrs.schedule(MemoryState.new(t0), Rating.GOOD, t0)
        var last = s.due.secondsSince(t0)
        repeat(5) {
            val now = s.due
            s = fsrs.schedule(s, Rating.GOOD, now)
            val interval = s.due.secondsSince(now)
            assertTrue(interval > last)
            last = interval
        }
        assertTrue(last / 86_400 <= fsrs.maximumInterval)
    }

    @Test fun retrievabilityAtStabilityIsNinetyPercent() {
        assertEquals(0.9, FSRS.retrievability(10.0, 10.0), 0.001)
    }

    @Test fun difficultyStaysInRange() {
        var s = fsrs.schedule(MemoryState.new(t0), Rating.AGAIN, t0)
        for (i in 0 until 20) s = fsrs.schedule(s, Rating.AGAIN, t0.plusSeconds((i + 1) * 86_400L))
        assertTrue(s.difficulty in 1.0..10.0)
    }

    @Test fun intervalFormatter() {
        assertEquals("10 Min", IntervalFormatter.short(t0, t0.plusSeconds(600)))
        assertEquals("4 T", IntervalFormatter.short(t0, t0.plusSeconds(4 * 86_400)))
    }
}
