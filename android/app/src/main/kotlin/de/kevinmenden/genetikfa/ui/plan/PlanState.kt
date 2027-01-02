package de.kevinmenden.genetikfa.ui.plan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.cases.CaseReview
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.plan.StudyPlan
import de.kevinmenden.genetikfa.data.BookEntity
import de.kevinmenden.genetikfa.data.ReviewQueue
import de.kevinmenden.genetikfa.data.toReview
import de.kevinmenden.genetikfa.ui.cases.rememberAllCases
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Alles, was Lernplan-Karte und Planansicht brauchen */
data class PlanState(
    val day: StudyPlan.Day,
    /** Stand jedes Themas jetzt (mit dem heute Erledigten) */
    val topics: List<StudyPlan.TopicState>,
    val areas: List<StudyPlan.AreaState>,
    val areaTitles: Map<String, String>,
    val streak: Int,
    /** Fälle je Thema */
    val casesByTopic: Map<String, List<CaseSpec>>,
    val caseStatuses: List<CaseReview.Status>,
    val book: BookEntity?,
) {
    fun topic(id: String): StudyPlan.TopicState? = topics.firstOrNull { it.topic.id == id }
}

/** Lesefortschritt im ganzen Buch (0–1), wie die Leiste im Reader */
fun BookEntity.progressIn(spine: List<String>): Double {
    if (spine.isEmpty()) return 0.0
    val index = spine.indexOf(lastHref).coerceAtLeast(0)
    return ((index + lastProgression.coerceIn(0.0, 1.0)) / spine.size).coerceIn(0.0, 1.0)
}

@Composable
fun rememberPlan(container: AppContainer, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): PlanState {
    val db = container.db
    val knowledge = container.knowledge.knowledge
    val startOfDay = remember(today) { today.atStartOfDay(zone).toInstant() }
    val now = remember(today) { Instant.now() }
    val cards by remember { db.cards().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val reviews by remember { db.reviews().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val firstReviews by remember { db.reviews().observeFirstReviews() }.collectAsStateWithLifecycle(emptyList())
    val attempts by remember { db.cases().observeAttempts() }.collectAsStateWithLifecycle(emptyList())
    val checks by remember { db.topics().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val books by remember { db.books().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val cases = rememberAllCases(container)

    val topicInfos = remember { knowledge.topics.topics.map { StudyPlan.TopicInfo(it.id, it.area, it.title) } }
    val areaTitles = remember { knowledge.topics.areas.associate { it.id to it.title } }

    // Karte → Themen: fertige Karten gehören zu ihrem Stapel, sonst über die Stichwörter der Themenliste
    // (wie bei der Auswahl des Referenzwissens)
    val starter = container.knowledge.starterCards
    val cardTopics = remember(cards) {
        cards.associate { c ->
            c.id to (starter.topicOf(c.id)?.let { listOf(it) } ?: knowledge.matchTopics(c.front + "\n" + c.back).take(2).map { it.id })
        }
    }
    val caseById = remember(cases) { cases.associateBy { it.id } }
    val evidence = remember(reviews, attempts, checks, cardTopics, caseById) {
        val list = mutableListOf<StudyPlan.Evidence>()
        for (r in reviews) {
            val score = StudyPlan.score(Rating.of(r.rating))
            for (t in cardTopics[r.cardId].orEmpty()) list += StudyPlan.Evidence(t, Instant.ofEpochMilli(r.reviewedAt), score, StudyPlan.Source.CARD)
        }
        for (a in attempts) {
            val review = a.toReview()
            val topic = caseById[a.caseId]?.topic ?: continue
            val at = review.finishedAt ?: continue
            val score = review.score ?: continue
            list += StudyPlan.Evidence(topic, at, score, StudyPlan.Source.CASE)
        }
        for (c in checks) list += StudyPlan.Evidence(c.topicId, Instant.ofEpochMilli(c.checkedAt), StudyPlan.score(Rating.of(c.rating)), StudyPlan.Source.SELF)
        list
    }

    val book = books.firstOrNull()
    val bookProgress = remember(book) {
        book?.let { b -> runCatching { b.progressIn(container.books.pkg(b).spine.map { it.href }) }.getOrNull() }
    }
    val readingStart = remember(book?.id, bookProgress, today) {
        if (book != null && bookProgress != null) container.settings.readingStart(book.id, today, bookProgress) else null
    }

    val exam = container.settings.examDate
    return remember(evidence, cards, firstReviews, attempts, cases, bookProgress, readingStart, exam, today) {
        val t0 = startOfDay.toEpochMilli()
        val queue = ReviewQueue(cards, firstReviews.associate { it.cardId to it.firstReviewedAt },
            container.settings.newCardsPerDay, System.currentTimeMillis(), t0)
        val cardGoal = if (cards.isEmpty()) null else StudyPlan.CardGoal(reviews.count { it.reviewedAt >= t0 }, queue.remaining)
        val reviewAttempts = attempts.map { it.toReview() }
        val atStart = CaseReview.statuses(cases, reviewAttempts.filter { it.startedAt.isBefore(startOfDay) }, startOfDay)
        val finishedToday = reviewAttempts.count { it.finishedAt != null && !it.finishedAt!!.isBefore(startOfDay) }
        val day = StudyPlan.day(StudyPlan.Input(
            today = today, zone = zone, exam = exam, topics = topicInfos, evidence = evidence, cards = cardGoal,
            casesDueAtStart = atStart.count { it.kind == CaseReview.Kind.DUE },
            casesNewAtStart = atStart.count { it.kind == CaseReview.Kind.NEW },
            casesFinishedToday = finishedToday, readingStart = readingStart, readingNow = bookProgress,
        ))
        val statesNow = StudyPlan.topicStates(topicInfos, evidence, maxOf(now, Instant.now()))
        val activeDays = evidence.map { it.at.atZone(zone).toLocalDate() }.toSet() +
            reviews.map { Instant.ofEpochMilli(it.reviewedAt).atZone(zone).toLocalDate() }
        PlanState(
            day = day, topics = statesNow, areas = StudyPlan.areaStates(statesNow), areaTitles = areaTitles,
            streak = StudyPlan.streak(activeDays, today),
            casesByTopic = cases.filter { it.topic != null }.groupBy { it.topic!! },
            caseStatuses = CaseReview.statuses(cases, reviewAttempts, Instant.now()),
            book = book,
        )
    }
}
