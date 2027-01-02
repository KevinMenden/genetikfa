package de.kevinmenden.genetikfa.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.kevinmenden.genetikfa.ui.research.DeeperButton
import de.kevinmenden.genetikfa.ui.research.DeeperDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.selection.SelectionContainer
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.reports.ErrorReports
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.ui.reports.ReportButton
import de.kevinmenden.genetikfa.ui.reports.ReportTarget
import de.kevinmenden.genetikfa.core.Rating
import de.kevinmenden.genetikfa.core.plan.StudyPlan
import de.kevinmenden.genetikfa.ui.cards.addWithUndo
import de.kevinmenden.genetikfa.ui.cards.cardsLabel
import de.kevinmenden.genetikfa.ui.cases.label
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle
import kotlinx.coroutines.launch

/** „Sitzt zu 80 %“, „Noch nicht bearbeitet“ */
fun StudyPlan.TopicState.label(): String = mastery?.let { "Sitzt zu ${(it * 100).toInt()} %" } ?: "Noch nicht bearbeitet"

@Composable
fun masteryColor(mastery: Double?): Color = when {
    mastery == null -> MaterialTheme.colorScheme.outline
    mastery < 0.4 -> VisualStyle.affected
    mastery < 0.7 -> VisualStyle.carrier
    else -> VisualStyle.unaffected
}

/** Selbsteinschätzung nach dem Lesen: dieselben vier Stufen wie bei den Karten */
private val checkOptions = listOf(
    Rating.AGAIN to "Unsicher",
    Rating.HARD to "Lückenhaft",
    Rating.GOOD to "Sitzt",
    Rating.EASY to "Sicher",
)

/** Ein Thema: Themennotiz, Selbsteinschätzung und Fälle dazu */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TopicSheet(container: AppContainer, plan: PlanState, topicId: String, onDismiss: () -> Unit, onOpenCase: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val state = plan.topic(topicId) ?: return
    val note = remember(topicId) { container.knowledge.knowledge.note(topicId) }
    val cases = plan.casesByTopic[topicId].orEmpty()
    val focus = plan.day.topics.firstOrNull { it.focus.state.topic.id == topicId }
    val starter = container.knowledge.starterCards
    val deck = remember(topicId) { starter.deck(topicId) }
    val cards by remember { container.db.cards().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val existing = remember(cards) { cards.map { it.id }.toSet() }
    val snackbar = remember { SnackbarHostState() }
    var deeper by remember(topicId) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(title = { Text(state.topic.title) },
                navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Schließen") } },
                actions = {
                    val path = container.knowledge.knowledge.topics.topics.firstOrNull { it.id == topicId }?.note
                    if (note != null) ReportButton(container, ReportTarget(ReportKind.NOTE, topicId, topicId, state.topic.title, "",
                        path?.let(ErrorReports::noteSource)))
                })
        }, snackbarHost = { SnackbarHost(snackbar) }) { p ->
            Column(Modifier.padding(p).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(listOfNotNull(state.topic.area?.let { plan.areaTitles[it] }, state.label()).joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge, color = masteryColor(state.mastery))
                    if (focus != null) Text(
                        if (focus.done) "Thema des Tages, heute erledigt" else "Thema des Tages: ${focus.focus.reason.label.lowercase()}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (note != null) {
                        SelectionContainer { NoteBody(note) }
                        Text("Eigene Notiz (Entwurf, noch nicht fachlich geprüft), ersetzt keine Leitlinie.",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    } else {
                        Text("Zu diesem Thema gibt es noch keine Notiz. Lies das passende Kapitel im Buch.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DeeperButton(onClick = { deeper = true })
                    HorizontalDivider()
                    Text("Wie sicher sitzt das Thema?", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        checkOptions.forEach { (rating, text) ->
                            FilledTonalButton(onClick = { scope.launch { container.actions.checkTopic(topicId, rating); onDismiss() } }) { Text(text) }
                        }
                    }
                    Text("Die Einschätzung fließt in den Plan ein: was nicht sitzt, kommt bald wieder dran.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (deck != null) {
                        val missing = starter.missing(deck, existing)
                        HorizontalDivider()
                        Text("Karteikarten zum Thema", style = MaterialTheme.typography.titleMedium)
                        Text(if (missing.isEmpty()) "Alle ${cardsLabel(deck.cards.size)} sind bei deinen Karten und kommen beim Lernen dran."
                            else "${cardsLabel(deck.cards.size)} aus der Themennotiz, Entwurf. Einmal hinzugefügt, kommen sie als neue Karten beim Lernen dran.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (missing.isNotEmpty()) FilledTonalButton(onClick = {
                            addWithUndo(container, scope, snackbar, missing, state.topic.title)
                        }) {
                            Icon(Icons.Outlined.LibraryAdd, null, Modifier.padding(end = 8.dp))
                            Text(if (missing.size == deck.cards.size) "${cardsLabel(missing.size)} hinzufügen" else "${missing.size} weitere hinzufügen")
                        }
                    }
                    if (cases.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Fälle zum Thema", style = MaterialTheme.typography.titleMedium)
                        cases.forEach { c ->
                            val status = plan.caseStatuses.firstOrNull { it.case.id == c.id }
                            OutlinedButton(onClick = { onOpenCase(c.id) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Outlined.MedicalServices, null, Modifier.padding(end = 8.dp))
                                Text(listOfNotNull(c.title, status?.label()).joinToString(" · "), Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
    if (deeper) DeeperDialog(container, state.topic.title, onDismiss = { deeper = false })
}

/** Themennotiz: Überschriften, Aufzählungen und **fett** aus dem Markdown der Notizen */
@Composable
fun NoteBody(note: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        note.lines().filter { it.isNotBlank() }.forEach { line ->
            val t = line.trim()
            when {
                t.startsWith("#") -> Text(bold(t.trimStart('#', ' ')), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp))
                t.startsWith("- ") || t.startsWith("* ") -> Text(bold("• " + t.substring(2)), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = if (line.startsWith("  ")) 20.dp else 0.dp))
                else -> Text(bold(t), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private fun bold(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { i, part ->
        if (i % 2 == 1 && i < parts.size - 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part)
    }
}
