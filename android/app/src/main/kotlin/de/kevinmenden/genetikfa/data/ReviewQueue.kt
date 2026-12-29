package de.kevinmenden.genetikfa.data

import de.kevinmenden.genetikfa.core.CardPhase

/**
 * Welche Karten jetzt dran sind: fällige Wiederholungen plus begrenzt viele neue Karten pro Tag
 * (wie `ReviewQueue.swift`).
 */
class ReviewQueue(
    cards: List<CardEntity>,
    firstReviewedAt: Map<String, Long>,
    newPerDay: Int,
    now: Long,
    startOfDay: Long,
) {
    private val endOfDay = startOfDay + 24 * 3_600_000L
    private val introducedToday = cards.count { (firstReviewedAt[it.id] ?: Long.MIN_VALUE) >= startOfDay }
    private val remainingNew = maxOf(0, newPerDay - introducedToday)

    val dueReviews: List<CardEntity> = cards.filter { it.phase != CardPhase.NEW.value && it.due <= now }.sortedBy { it.due }
    val newToday: List<CardEntity> = cards.filter { it.phase == CardPhase.NEW.value }.sortedBy { it.createdAt }.take(remainingNew)
    val learningSoon: List<CardEntity> =
        cards.filter { it.phase != CardPhase.NEW.value && it.due in (now + 1) until endOfDay }.sortedBy { it.due }

    val isEmpty: Boolean get() = dueReviews.isEmpty() && newToday.isEmpty()

    /** Nächste Karte: erst fällige, dann neue */
    val next: CardEntity? get() = dueReviews.firstOrNull() ?: newToday.firstOrNull()

    val remaining: Int get() = dueReviews.size + newToday.size
}
