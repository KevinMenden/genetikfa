package de.kevinmenden.genetikfa.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.core.plan.StudyPlan
import de.kevinmenden.genetikfa.ui.CardTitle
import de.kevinmenden.genetikfa.ui.SoftCard
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle
import java.util.Locale

fun percent(p: Double): String = String.format(Locale.GERMANY, "%.0f %%", p * 100)
private fun percentFine(p: Double): String = String.format(Locale.GERMANY, "%.1f %%", p * 100)

/** Lernplan für heute auf „Heute“: Phase, abhakbare Ziele, Themen des Tages */
@Composable
fun PlanCard(
    plan: PlanState,
    onStartReview: () -> Unit,
    onOpenCases: () -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenTopic: (String) -> Unit,
    onOpenPlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val day = plan.day
    SoftCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { CardTitle("Lernplan heute", Icons.AutoMirrored.Outlined.EventNote) }
            if (plan.streak > 1) {
                Icon(Icons.Outlined.LocalFireDepartment, null, tint = VisualStyle.orange, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("${plan.streak} Tage in Folge", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Phase ${day.phase.label}: ${day.phase.hint}", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (day.goals > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(progress = { day.goalsDone.toFloat() / day.goals }, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text("${day.goalsDone} von ${day.goals} erledigt", style = MaterialTheme.typography.labelLarge)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            day.topics.forEach { g ->
                val s = g.focus.state
                Goal(g.done, "Thema: ${s.topic.title}",
                    listOfNotNull(s.topic.area?.let { plan.areaTitles[it] }, g.focus.reason.label).joinToString(" · "),
                    "Öffnen") { onOpenTopic(s.topic.id) }
            }
            day.cards?.let { c ->
                Goal(c.done, "Karteikarten wiederholen",
                    if (c.done) "${c.reviewedToday} heute wiederholt" else "Noch ${c.remaining} (heute ${c.reviewedToday} geschafft)",
                    "Lernen", onStartReview)
            }
            day.cases?.let { c ->
                val parts = listOfNotNull(
                    c.dueAtStart.takeIf { it > 0 }?.let { "$it zur Wiederholung" },
                    c.newPace.takeIf { it > 0 }?.let { if (it == 1) "1 neuer" else "$it neue" },
                ).joinToString(", ")
                Goal(c.done, if (c.target == 1) "1 Fall bearbeiten" else "${c.target} Fälle bearbeiten",
                    "${c.finishedToday} von ${c.target} · $parts", "Fälle", onOpenCases)
            }
            day.reading?.let { r ->
                val book = plan.book
                Goal(r.done, "Im Buch lesen bis ${percentFine(r.targetProgress)}",
                    "Jetzt bei ${percentFine(r.currentProgress)} · heute +${percentFine(r.targetProgress - r.startProgress)}",
                    "Lesen") { book?.let { onOpenBook(it.id) } }
            }
        }
        TextButton(onClick = onOpenPlan) { Text("Ganzer Plan bis zur Prüfung") }
    }
}

@Composable
private fun Goal(done: Boolean, title: String, detail: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        GoalIcon(if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, done)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!done) Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun GoalIcon(icon: ImageVector, done: Boolean) {
    Icon(icon, contentDescription = if (done) "Erledigt" else "Offen",
        tint = if (done) VisualStyle.unaffected else MaterialTheme.colorScheme.outline, modifier = Modifier.size(24.dp))
}

/** Kurztext für eine Phase mit Zeitraum */
fun StudyPlan.Phases.range(phase: StudyPlan.Phase): Pair<java.time.LocalDate?, java.time.LocalDate?> = when (phase) {
    StudyPlan.Phase.LEARN -> null to deepenFrom.minusDays(1)
    StudyPlan.Phase.DEEPEN -> deepenFrom to finalFrom.minusDays(1)
    StudyPlan.Phase.FINAL -> finalFrom to exam
    StudyPlan.Phase.DONE -> exam.plusDays(1) to null
}
