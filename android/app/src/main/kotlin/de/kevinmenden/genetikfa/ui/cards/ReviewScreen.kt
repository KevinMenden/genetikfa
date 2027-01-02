package de.kevinmenden.genetikfa.ui.cards

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.ui.visuals.decodedSpec
import de.kevinmenden.genetikfa.ui.visuals.render.VisualRenderer
import kotlinx.coroutines.flow.flowOf
import de.kevinmenden.genetikfa.core.CardPhase
import de.kevinmenden.genetikfa.core.IntervalFormatter
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.data.CardEntity
import de.kevinmenden.genetikfa.data.ReviewQueue
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.core.reports.ErrorReports
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.ui.reports.ReportButton
import de.kevinmenden.genetikfa.ui.reports.ReportTarget
import de.kevinmenden.genetikfa.ui.Quote
import de.kevinmenden.genetikfa.ui.theme.HighlightColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val ratingColors = mapOf(
    Rating.AGAIN to Color(0xFFC62828), Rating.HARD to Color(0xFFEF6C00),
    Rating.GOOD to Color(0xFF2E7D32), Rating.EASY to Color(0xFF0A62C9),
)

/** Lernsitzung: Frage zeigen, aufdecken, selbst bewerten. Planung per FSRS (wie `ReviewView.swift`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(container: AppContainer, onClose: () -> Unit, startRevealed: Boolean = false) {
    BackHandler(onBack = onClose)
    val cards by remember { container.db.cards().observeAll() }.collectAsStateWithLifecycle(null)
    val firsts by remember { container.db.reviews().observeFirstReviews() }.collectAsStateWithLifecycle(null)
    val highlights by remember { container.db.highlights().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var revealed by remember { mutableStateOf(startRevealed) }
    var done by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<CardDraft?>(null) }
    var busy by remember { mutableStateOf(false) }
    val topicTitles = remember { container.knowledge.knowledge.topics.topics.associate { it.id to it.title } }

    val list = cards
    val first = firsts
    val startOfDay = remember { LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val queue = if (list == null || first == null) null else
        ReviewQueue(list, first.associate { it.cardId to it.firstReviewedAt }, container.settings.newCardsPerDay, now, startOfDay)
    val card = queue?.next
    val visualFlow = remember(card?.visualId) { card?.visualId?.let { container.db.visuals().observe(it) } ?: flowOf(null) }
    val visualEntity by visualFlow.collectAsStateWithLifecycle(null)
    val visualSpec = remember(visualEntity?.specJson) { visualEntity?.decodedSpec() }

    // Neue Karte: Rückseite wieder verdecken
    LaunchedEffect(card?.id) { if (!startRevealed) revealed = false }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (done == 0) "Lernen" else "$done geschafft") },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Beenden") } },
            actions = {
                ReportButton(container, card?.let { c ->
                    val starter = container.knowledge.starterCards.entry(c.id)
                    ReportTarget(ReportKind.CARD, c.id, starter?.deck?.topic, c.front, "${c.front}\n→ ${c.back}",
                        starter?.let { ErrorReports.starterCardSource(it.deck.topic, it.card.id) } ?: "eigene Karte")
                })
                if (card != null) IconButton(onClick = {
                    editing = CardDraft(card = card, highlight = highlights.firstOrNull { it.id == card.highlightId })
                }) { Icon(Icons.Outlined.Edit, "Karte bearbeiten") }
            },
        )
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when {
                queue == null -> Unit
                card == null -> Finished(queue, now) { now = System.currentTimeMillis() }
                else -> Column(Modifier.widthIn(max = 860.dp).fillMaxSize().padding(horizontal = 24.dp)) {
                    LinearProgressIndicator(progress = { done.toFloat() / maxOf(1, done + queue.remaining) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        val starter = container.knowledge.starterCards.entry(card.id)
                        val tags = listOfNotNull("NEU".takeIf { card.phase == CardPhase.NEW.value },
                            starter?.let { topicTitles[it.deck.topic]?.uppercase() }, "ENTWURF".takeIf { starter?.isDraft == true })
                        if (tags.isNotEmpty()) {
                            Text(tags.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.Bold)
                        }
                        Text(card.front, style = MaterialTheme.typography.headlineSmall)
                        // Karte aus einer Visualisierung: Zeichnung mit verdeckten Lösungen, beim Aufdecken vollständig
                        visualSpec?.let { VisualRenderer(it.content, hideAnswers = !revealed) }
                        if (revealed) {
                            HorizontalDivider()
                            Text(card.back, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal))
                            highlights.firstOrNull { it.id == card.highlightId }?.let { h ->
                                Text(h.chapterTitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                if (h.quote != card.back) Quote(h.quote, HighlightColors.of(h.color), maxLines = 6)
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        if (!revealed) {
                            Button(onClick = { revealed = true }, modifier = Modifier.widthIn(min = 280.dp).height(56.dp)) {
                                Text("Antwort zeigen", style = MaterialTheme.typography.titleMedium)
                            }
                        } else {
                            RatingButtons(container, card, enabled = !busy) { rating ->
                                busy = true
                                scope.launch {
                                    container.actions.review(card, rating)
                                    done += 1
                                    now = System.currentTimeMillis()
                                    busy = false
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { CardEditor(container, it) { editing = null } }
}

@Composable
private fun RatingButtons(container: AppContainer, card: CardEntity, enabled: Boolean, onRate: (Rating) -> Unit) {
    val now = remember(card.id) { Instant.now() }
    val preview = remember(card) { container.actions.preview(card, now) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        for (r in Rating.entries) {
            val color = ratingColors.getValue(r)
            FilledTonalButton(
                onClick = { onRate(r) }, enabled = enabled, modifier = Modifier.weight(1f).height(64.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = color.copy(alpha = 0.16f), contentColor = color),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(r.label, fontWeight = FontWeight.SemiBold)
                    Text(IntervalFormatter.short(now, preview.getValue(r).due), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun Finished(queue: ReviewQueue, now: Long, onRefresh: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(Icons.Outlined.TaskAlt, "Für jetzt geschafft",
            if (queue.learningSoon.isEmpty()) "Keine weiteren Karten fällig. Neue Karten entstehen aus Markierungen im Buch oder kommen aus „Fertige Karten“."
            else "Heute kommen noch ${queue.learningSoon.size} Karten aus der Lernphase wieder, die nächste in " +
                IntervalFormatter.short(Instant.ofEpochMilli(now), Instant.ofEpochMilli(queue.learningSoon.first().due)) + ".",
            Modifier.height(360.dp))
        if (queue.learningSoon.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onClick = onRefresh) { Text("Erneut prüfen") }
        }
    }
}
