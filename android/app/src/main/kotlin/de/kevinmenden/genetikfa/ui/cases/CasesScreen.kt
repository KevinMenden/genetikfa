package de.kevinmenden.genetikfa.ui.cases

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.cases.Grade
import de.kevinmenden.genetikfa.data.CaseAttemptEntity
import de.kevinmenden.genetikfa.data.CaseSteps
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle

/** Stand eines Falls für die Liste */
enum class CaseProgress(val label: String) { NEW("Neu"), STARTED("Begonnen"), DONE("Fertig"), WEAK("Wiederholen") }

data class CaseOverview(val case: CaseSpec, val progress: CaseProgress, val lastScore: Double?)

fun caseOverviews(cases: List<CaseSpec>, attempts: List<CaseAttemptEntity>): List<CaseOverview> = cases.map { c ->
    val latest = attempts.filter { it.caseId == c.id }.maxByOrNull { it.startedAt }
    val steps = latest?.let { CaseSteps.decode(it.stepsJson) }.orEmpty()
    val score = if (latest?.finishedAt != null && steps.isNotEmpty()) steps.sumOf { it.score } / steps.size else null
    val progress = when {
        latest == null -> CaseProgress.NEW
        latest.finishedAt == null -> CaseProgress.STARTED
        score != null && score < 0.7 -> CaseProgress.WEAK
        else -> CaseProgress.DONE
    }
    CaseOverview(c, progress, score)
}

/**
 * Falltraining: Liste der Fälle nach Prüfungsbereich, daneben (Tablet) oder darüber (Handy) der Fallspieler.
 * [initialCase] und [initialSteps] nur für Screenshots.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CasesScreen(container: AppContainer, initialCase: String? = null) {
    val builtIn = remember { container.knowledge.cases }
    val saved by remember { container.db.cases().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val attempts by remember { container.db.cases().observeAttempts() }.collectAsStateWithLifecycle(null as List<CaseAttemptEntity>?)
    val cases = remember(builtIn, saved) {
        val own = saved.mapNotNull { e -> runCatching { CaseSpec.decode(e.specJson) }.getOrNull() }
        builtIn + own.filter { o -> builtIn.none { it.id == o.id } }
    }
    val overviews = remember(cases, attempts) { caseOverviews(cases, attempts.orEmpty()) }
    var selected by rememberSaveable { mutableStateOf(initialCase) }
    val current = cases.firstOrNull { it.id == selected }

    @Composable
    fun player(case: CaseSpec, onBack: (() -> Unit)?) {
        val loaded = attempts ?: return
        key(case.id) {
            CasePlayer(container, case, loaded.filter { it.caseId == case.id }.maxByOrNull { it.startedAt }, onBack = onBack)
        }
    }

    @Composable
    fun list(modifier: Modifier) = Scaffold(modifier, topBar = { TopAppBar(title = { Text("Fälle") }) }) { p ->
        CaseList(container, overviews, selected, Modifier.padding(p)) { selected = it.id }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            Row(Modifier.fillMaxSize()) {
                list(Modifier.width(360.dp))
                VerticalDivider()
                if (current != null) player(current, onBack = null)
                else EmptyState(Icons.Outlined.MedicalServices, "Fall auswählen",
                    "Arbeite einen erfundenen Fall Schritt für Schritt durch: Vorstellung, Stammbaum, Verdacht, Diagnostik, Befund und Beratung.")
            }
        } else if (current != null) {
            player(current, onBack = { selected = null })
        } else {
            list(Modifier)
        }
    }
}

@Composable
private fun CaseList(container: AppContainer, overviews: List<CaseOverview>, selected: String?, modifier: Modifier, onSelect: (CaseSpec) -> Unit) {
    if (overviews.isEmpty()) {
        EmptyState(Icons.Outlined.MedicalServices, "Keine Fälle", "Die eingebauten Fälle fehlen in dieser App-Version.", modifier)
        return
    }
    val areas = remember { container.knowledge.knowledge.topics.areas }
    val grouped = remember(overviews) {
        val order = areas.map { it.id }
        overviews.groupBy { it.case.area }.toList().sortedBy { (a, _) -> order.indexOf(a).let { if (it < 0) Int.MAX_VALUE else it } }
    }
    LazyColumn(modifier.fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
        for ((area, items) in grouped) {
            item(key = "area-$area") {
                Text(areas.firstOrNull { it.id == area }?.title ?: "Weitere", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
            }
            items(items, key = { it.case.id }) { o ->
                val isSelected = o.case.id == selected
                ListItem(
                    modifier = Modifier.clickable { onSelect(o.case) },
                    headlineContent = { Text(o.case.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(o.case.teaser, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        val color = when (o.progress) {
                            CaseProgress.NEW -> MaterialTheme.colorScheme.outline
                            CaseProgress.STARTED -> VisualStyle.blue
                            CaseProgress.DONE -> VisualStyle.unaffected
                            CaseProgress.WEAK -> VisualStyle.carrier
                        }
                        val score = o.lastScore?.let { " ${(it * 100).toInt()} %" } ?: ""
                        Text(o.progress.label + score, style = MaterialTheme.typography.labelMedium, color = color)
                    },
                    colors = if (isSelected) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    else ListItemDefaults.colors(),
                )
            }
        }
    }
}

/** Farbe und Text einer Bewertung */
fun Grade.color() = when (this) {
    Grade.RIGHT -> VisualStyle.unaffected
    Grade.PARTIAL -> VisualStyle.carrier
    Grade.WRONG -> VisualStyle.affected
}
