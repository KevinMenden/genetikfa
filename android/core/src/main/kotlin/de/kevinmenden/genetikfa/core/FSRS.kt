package de.kevinmenden.genetikfa.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.Duration
import java.time.Instant
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** Bewertung einer Wiederholung (wie in Anki/FSRS). Im JSON als Zahl 1…4. */
@Serializable(with = Rating.Serializer::class)
enum class Rating(val value: Int, val label: String) {
    AGAIN(1, "Nochmal"), HARD(2, "Schwer"), GOOD(3, "Gut"), EASY(4, "Leicht");

    companion object { fun of(v: Int) = entries.first { it.value == v } }

    object Serializer : KSerializer<Rating> {
        override val descriptor = PrimitiveSerialDescriptor("Rating", PrimitiveKind.INT)
        override fun serialize(encoder: Encoder, value: Rating) = encoder.encodeInt(value.value)
        override fun deserialize(decoder: Decoder) = of(decoder.decodeInt())
    }
}

/** Lernzustand einer Karte. Im JSON als Zahl 0…3. */
@Serializable(with = CardPhase.Serializer::class)
enum class CardPhase(val value: Int) {
    NEW(0), LEARNING(1), REVIEW(2), RELEARNING(3);

    companion object { fun of(v: Int) = entries.first { it.value == v } }

    object Serializer : KSerializer<CardPhase> {
        override val descriptor = PrimitiveSerialDescriptor("CardPhase", PrimitiveKind.INT)
        override fun serialize(encoder: Encoder, value: CardPhase) = encoder.encodeInt(value.value)
        override fun deserialize(decoder: Decoder) = of(decoder.decodeInt())
    }
}

/** Der für die Planung relevante Zustand einer Karte. */
@Serializable
data class MemoryState(
    val phase: CardPhase = CardPhase.NEW,
    /** Tage, bis die Abrufwahrscheinlichkeit auf 90 % fällt */
    val stability: Double = 0.0,
    /** 1 (leicht) … 10 (schwer) */
    val difficulty: Double = 0.0,
    @Serializable(with = InstantIso8601::class) val due: Instant,
    @Serializable(with = InstantIso8601::class) val lastReview: Instant? = null,
    val reps: Int = 0,
    val lapses: Int = 0,
) {
    companion object { fun new(at: Instant) = MemoryState(due = at) }
}

private const val DAY = 86_400.0

private fun Instant.plusSeconds(s: Double): Instant = plusMillis((s * 1000).roundToLong())

/** Sekunden zwischen zwei Zeitpunkten (wie `timeIntervalSince`). */
fun Instant.secondsSince(other: Instant): Double = Duration.between(other, this).toMillis() / 1000.0

/**
 * FSRS-5, vereinfacht: keine konfigurierbaren Lernschritte, „Nochmal“ und „Schwer“ bei neuen Karten
 * kommen nach Minuten wieder, sonst Intervalle in Tagen. Identisch mit `FSRS.swift`.
 * Formeln: https://github.com/open-spaced-repetition/fsrs4anki/wiki/The-Algorithm
 */
class FSRS(
    val w: List<Double> = DEFAULT_WEIGHTS,
    /** Gewünschte Abrufwahrscheinlichkeit beim Fälligwerden */
    val desiredRetention: Double = 0.9,
    val maximumInterval: Double = 365.0,
) {
    init { require(w.size == 19) }

    companion object {
        val DEFAULT_WEIGHTS = listOf(
            0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
            1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621,
        )
        const val DECAY = -0.5
        const val FACTOR = 19.0 / 81.0

        fun retrievability(elapsedDays: Double, stability: Double): Double =
            if (stability <= 0) 0.0 else (1 + FACTOR * elapsedDays / stability).pow(DECAY)
    }

    /** Swift `.rounded()` rundet halbe Werte von der Null weg. */
    private fun roundSwift(x: Double) = if (x >= 0) kotlin.math.floor(x + 0.5) else -kotlin.math.floor(-x + 0.5)

    fun interval(stability: Double): Double {
        val raw = stability / FACTOR * (desiredRetention.pow(1 / DECAY) - 1)
        return min(max(roundSwift(raw), 1.0), maximumInterval)
    }

    fun initialStability(g: Rating) = max(w[g.value - 1], 0.1)

    fun initialDifficulty(g: Rating) = clampD(w[4] - exp(w[5] * (g.value - 1)) + 1)

    fun nextDifficulty(d: Double, g: Rating): Double {
        val delta = -w[6] * (g.value - 3)
        val damped = d + delta * (10 - d) / 9
        val reverted = w[7] * initialDifficulty(Rating.EASY) + (1 - w[7]) * damped
        return clampD(reverted)
    }

    fun stabilityAfterRecall(d: Double, s: Double, r: Double, g: Rating): Double {
        val hardPenalty = if (g == Rating.HARD) w[15] else 1.0
        val easyBonus = if (g == Rating.EASY) w[16] else 1.0
        return s * (exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp(w[10] * (1 - r)) - 1) * hardPenalty * easyBonus + 1)
    }

    fun stabilityAfterForgetting(d: Double, s: Double, r: Double): Double {
        val sf = w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp(w[14] * (1 - r))
        return min(sf, s)
    }

    fun shortTermStability(s: Double, g: Rating) = s * exp(w[17] * (g.value - 3 + w[18]))

    private fun clampD(d: Double) = min(max(d, 1.0), 10.0)

    /** Berechnet den neuen Zustand nach einer Wiederholung. */
    fun review(state: MemoryState, rating g: Rating, now: Instant): MemoryState {
        var stability: Double
        val difficulty: Double
        if (state.phase == CardPhase.NEW) {
            stability = initialStability(g)
            difficulty = initialDifficulty(g)
        } else {
            val elapsed = max(0.0, now.secondsSince(state.lastReview ?: now) / DAY)
            val s = max(state.stability, 0.1)
            stability = if (elapsed < 1) shortTermStability(s, g) else {
                val r = retrievability(elapsed, s)
                if (g == Rating.AGAIN) stabilityAfterForgetting(state.difficulty, s, r)
                else stabilityAfterRecall(state.difficulty, s, r, g)
            }
            difficulty = nextDifficulty(state.difficulty, g)
        }
        stability = max(stability, 0.1)

        var lapses = state.lapses
        val early = state.phase == CardPhase.NEW || state.phase == CardPhase.LEARNING
        val (phase, due) = when {
            g == Rating.AGAIN -> {
                if (state.phase == CardPhase.REVIEW) lapses += 1
                (if (early) CardPhase.LEARNING else CardPhase.RELEARNING) to now.plusSeconds(10 * 60.0)
            }
            g == Rating.HARD && (early || state.phase == CardPhase.RELEARNING) ->
                (if (state.phase == CardPhase.RELEARNING) CardPhase.RELEARNING else CardPhase.LEARNING) to now.plusSeconds(30 * 60.0)
            else -> CardPhase.REVIEW to now.plusSeconds(interval(stability) * DAY)
        }
        return state.copy(phase = phase, stability = stability, difficulty = difficulty, due = due,
            lastReview = now, reps = state.reps + 1, lapses = lapses)
    }

    /** Vorschau aller vier Bewertungen, z. B. für die Beschriftung der Knöpfe. */
    fun preview(state: MemoryState, now: Instant): Map<Rating, MemoryState> {
        val out = Rating.entries.associateWith { review(state, it, now) }.toMutableMap()
        val good = out.getValue(Rating.GOOD)
        // Reihenfolge der Intervalle garantieren: Schwer ≤ Gut ≤ Leicht
        if (!out.getValue(Rating.EASY).due.isAfter(good.due)) {
            out[Rating.EASY] = out.getValue(Rating.EASY).copy(due = good.due.plusSeconds(DAY))
        }
        if (out.getValue(Rating.HARD).due.isAfter(good.due)) {
            out[Rating.HARD] = out.getValue(Rating.HARD).copy(due = good.due)
        }
        return out
    }

    /** Wie [review], hält aber dieselbe Reihenfolge ein wie [preview]. */
    fun schedule(state: MemoryState, rating: Rating, now: Instant): MemoryState = preview(state, now).getValue(rating)
}

object IntervalFormatter {
    /** „10 Min“, „3 Std“, „4 T“, „2 Mon“, „1,2 J“ */
    fun short(from: Instant, to: Instant): String {
        val s = max(0.0, to.secondsSince(from))
        val m = s / 60; val h = m / 60; val d = h / 24
        fun r(x: Double) = kotlin.math.floor(x + 0.5).toLong()
        return when {
            m < 60 -> "${r(m)} Min"
            h < 24 -> "${r(h)} Std"
            d < 31 -> "${r(d)} T"
            d < 365 -> "${r(d / 30)} Mon"
            else -> String.format(java.util.Locale.ROOT, "%.1f J", r(d / 365 * 10) / 10.0).replace('.', ',')
        }
    }
}

