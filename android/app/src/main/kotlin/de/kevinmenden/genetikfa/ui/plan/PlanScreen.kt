package de.kevinmenden.genetikfa.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.kevinmenden.genetikfa.core.plan.StudyPlan
import de.kevinmenden.genetikfa.ui.CardTitle
import de.kevinmenden.genetikfa.ui.SoftCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val shortDate = DateTimeFormatter.ofPattern("d. MMM yyyy", Locale.GERMANY)

/** Der ganze Plan: Phasen bis zur Prüfung, Stand je Prüfungsbereich und Thema, schwache Themen */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(plan: PlanState, onDismiss: () -> Unit, onOpenTopic: (String) -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(title = { Text("Lernplan") },
                navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Schließen") } })
        }) { p ->
            PlanContent(plan, onOpenTopic, Modifier.padding(p))
        }
    }
}

@Composable
fun PlanContent(plan: PlanState, onOpenTopic: (String) -> Unit, modifier: Modifier = Modifier) {
    val day = plan.day
    val weak = remember(plan.topics) { plan.topics.filter { it.weak }.sortedBy { it.mastery }.take(6) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(380.dp),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            SoftCard(Modifier.fillMaxWidth()) {
                CardTitle("Bis zur Prüfung", Icons.Outlined.Timeline)
                Text("Noch ${day.daysLeft} Tage bis zum ${day.phases.exam.format(shortDate)}", style = MaterialTheme.typography.titleLarge)
                PhaseBar(day.phases, day.date)
                Text("Den Prüfungstermin stellst du unter Daten und Einstellungen (Zahnrad auf „Heute“) ein. Die Phasen richten sich danach.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SoftCard(Modifier.fillMaxWidth()) {
                CardTitle("Stand", Icons.Outlined.Insights)
                val covered = plan.topics.count { it.mastery != null }
                Progress("Themen bearbeitet", covered, plan.topics.size)
                val casesDone = plan.caseStatuses.count { it.lastScore != null }
                if (plan.caseStatuses.isNotEmpty()) Progress("Fälle bearbeitet", casesDone, plan.caseStatuses.size)
                day.reading?.let { Progress("Buch gelesen", (it.currentProgress * 100).toInt(), 100, suffix = " %") }
                val sure = plan.topics.count { (it.mastery ?: 0.0) >= 0.7 }
                Progress("Themen, die sitzen (ab 70 %)", sure, plan.topics.size)
            }
        }
        item {
            SoftCard(Modifier.fillMaxWidth()) {
                CardTitle("Sitzt noch nicht", Icons.AutoMirrored.Outlined.TrendingDown)
                if (weak.isEmpty()) Text("Noch keine schwachen Themen. Sie erscheinen hier, sobald Karten, Fälle oder deine Einschätzung Lücken zeigen.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                weak.forEach { TopicRow(it, onOpenTopic) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Prüfungsbereiche", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        }
        val byArea = plan.topics.groupBy { it.topic.area ?: "" }
        plan.areas.forEach { area ->
            item(key = "area-${area.area}") {
                AreaCard(plan.areaTitles[area.area] ?: "Weitere Themen", area, byArea[area.area].orEmpty(), onOpenTopic)
            }
        }
    }
}

@Composable
private fun PhaseBar(phases: StudyPlan.Phases, today: LocalDate) {
    val current = phases.at(today)
    val shown = listOf(StudyPlan.Phase.LEARN, StudyPlan.Phase.DEEPEN, StudyPlan.Phase.FINAL)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEach { phase ->
            val (from, to) = phases.range(phase)
            val start = maxOf(from ?: today, today)
            val days = if (to == null || to.isBefore(start)) 0 else ChronoUnit.DAYS.between(start, to) + 1
            if (days <= 0 && phase != current) return@forEach
            val active = phase == current
            Column(Modifier.weight(maxOf(days, 14).toFloat())) {
                Box(Modifier.fillMaxWidth().height(10.dp).background(
                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp)))
                Spacer(Modifier.height(6.dp))
                Text(phase.label, style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                val dates = if (from != null && from.isAfter(today)) "ab ${from.format(shortDate)}" else to?.let { "bis ${it.format(shortDate)}" } ?: ""
                Text(dates,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                if (active) Text(phase.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Progress(label: String, value: Int, of: Int, suffix: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (suffix != null) "$value$suffix" else "$value von $of", style = MaterialTheme.typography.titleSmall)
        }
        LinearProgressIndicator(progress = { if (of == 0) 0f else value.toFloat() / of }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun AreaCard(title: String, area: StudyPlan.AreaState, topics: List<StudyPlan.TopicState>, onOpenTopic: (String) -> Unit) {
    var open by rememberSaveable(area.area) { mutableStateOf(false) }
    SoftCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull("${area.covered} von ${area.topics} Themen bearbeitet",
                    area.averageMastery?.let { "Ø ${percent(it)}" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = masteryColor(area.averageMastery))
            }
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (open) "Zuklappen" else "Aufklappen")
        }
        Row(Modifier.fillMaxWidth().height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            topics.forEach { t -> Box(Modifier.weight(1f).height(6.dp).background(masteryColor(t.mastery), RoundedCornerShape(3.dp))) }
        }
        if (open) topics.forEach { TopicRow(it, onOpenTopic) }
    }
}

@Composable
private fun TopicRow(state: StudyPlan.TopicState, onOpenTopic: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onOpenTopic(state.topic.id) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(masteryColor(state.mastery), CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(state.topic.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Text(state.mastery?.let { percent(it) } ?: "neu", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
