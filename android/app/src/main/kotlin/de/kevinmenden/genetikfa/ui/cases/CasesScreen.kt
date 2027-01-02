package de.kevinmenden.genetikfa.ui.cases

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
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
import de.kevinmenden.genetikfa.core.IntervalFormatter
import de.kevinmenden.genetikfa.core.cases.CaseGeneration
import de.kevinmenden.genetikfa.core.cases.CaseReview
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.cases.Grade
import de.kevinmenden.genetikfa.data.CaseAttemptEntity
import de.kevinmenden.genetikfa.data.toReview
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle
import java.time.Instant

/** Eingebaute und eigene Fälle (eigene mit gleicher Kennung wie ein eingebauter werden ignoriert) */
@Composable
fun rememberAllCases(container: AppContainer): List<CaseSpec> {
    val builtIn = remember { container.knowledge.cases }
    val saved by remember { container.db.cases().observeAll() }.collectAsStateWithLifecycle(emptyList())
    return remember(builtIn, saved) {
        val own = saved.mapNotNull { e -> runCatching { CaseSpec.decode(e.specJson) }.getOrNull() }
        builtIn + own.filter { o -> builtIn.none { it.id == o.id } }
    }
}

/** Stand aller Fälle (Wiederholung über FSRS, aus den Durchgängen nachgerechnet) */
fun caseStatuses(cases: List<CaseSpec>, attempts: List<CaseAttemptEntity>, now: Instant = Instant.now()): List<CaseReview.Status> =
    CaseReview.statuses(cases, attempts.map { it.toReview() }, now)

/** Kurztext für die Liste: „Neu“, „Begonnen“, „Fällig · 60 %“, „85 % · in 12 T“ */
fun CaseReview.Status.label(now: Instant = Instant.now()): String {
    val score = lastScore?.let { "${(it * 100).toInt()} %" }
    return when (kind) {
        CaseReview.Kind.NEW -> "Neu"
        CaseReview.Kind.STARTED -> listOfNotNull("Begonnen", score?.let { "zuletzt $it" }).joinToString(" · ")
        CaseReview.Kind.DUE -> listOfNotNull("Fällig", score).joinToString(" · ")
        CaseReview.Kind.LATER -> listOfNotNull(score, due?.let { "in " + IntervalFormatter.short(now, it) }).joinToString(" · ")
    }
}

@Composable
fun CaseReview.Status.color() = when {
    kind == CaseReview.Kind.NEW -> MaterialTheme.colorScheme.outline
    kind == CaseReview.Kind.STARTED -> VisualStyle.blue
    weak -> VisualStyle.carrier
    kind == CaseReview.Kind.DUE -> VisualStyle.blue
    else -> VisualStyle.unaffected
}

/** „2 von 3 bearbeitet · Ø 75 % · 1 fällig“ */
fun CaseReview.AreaProgress.label(): String = listOfNotNull(
    "$done von $total bearbeitet",
    averageScore?.let { "Ø ${(it * 100).toInt()} %" },
    due.takeIf { it > 0 }?.let { "$it fällig" },
).joinToString(" · ")

/**
 * Falltraining: Liste der Fälle nach Prüfungsbereich, daneben (Tablet) oder darüber (Handy) der Fallspieler.
 * [initialCase] nur für Screenshots; [openCase] öffnet einen Fall, danach wird [onOpened] aufgerufen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CasesScreen(container: AppContainer, initialCase: String? = null, openCase: String? = null, onOpened: () -> Unit = {},
                initialExam: Boolean = false) {
    val cases = rememberAllCases(container)
    val attempts by remember { container.db.cases().observeAttempts() }.collectAsStateWithLifecycle(null as List<CaseAttemptEntity>?)
    val statuses = remember(cases, attempts) { caseStatuses(cases, attempts.orEmpty()) }
    var selected by rememberSaveable { mutableStateOf(initialCase) }
    // Aufruf von außen (z. B. „Fall des Tages“ auf Heute)
    LaunchedEffect(openCase) { if (openCase != null) { selected = openCase; onOpened() } }
    val current = cases.firstOrNull { it.id == selected }
    var creating by remember { mutableStateOf(false) }
    val caseAi = remember { container.aiSettings.caseAi }

    @Composable
    fun player(case: CaseSpec, onBack: (() -> Unit)?) {
        val loaded = attempts ?: return
        key(case.id) {
            CasePlayer(container, case, loaded.filter { it.caseId == case.id }.maxByOrNull { it.startedAt }, onBack = onBack,
                initialExam = initialExam, onDeleted = { selected = null })
        }
    }

    @Composable
    fun list(modifier: Modifier) = Scaffold(modifier, topBar = {
        TopAppBar(title = { Text("Fälle") }, actions = {
            if (caseAi) IconButton(onClick = { creating = true }) { Icon(Icons.Outlined.AutoAwesome, "Neuer Fall mit KI") }
        })
    }) { p ->
        CaseList(container, statuses, selected, Modifier.padding(p)) { selected = it.id }
    }

    if (creating) CaseCreateDialog(container, onDismiss = { creating = false }) { c -> creating = false; selected = c.id }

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
private fun CaseList(container: AppContainer, overviews: List<CaseReview.Status>, selected: String?, modifier: Modifier, onSelect: (CaseSpec) -> Unit) {
    if (overviews.isEmpty()) {
        EmptyState(Icons.Outlined.MedicalServices, "Keine Fälle", "Die eingebauten Fälle fehlen in dieser App-Version.", modifier)
        return
    }
    val areas = remember { container.knowledge.knowledge.topics.areas }
    val progress = remember(overviews) { CaseReview.areaProgress(overviews).associateBy { it.area } }
    val grouped = remember(overviews) {
        val order = areas.map { it.id }
        overviews.groupBy { it.case.area }.toList().sortedBy { (a, _) -> order.indexOf(a).let { if (it < 0) Int.MAX_VALUE else it } }
    }
    LazyColumn(modifier.fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
        for ((area, items) in grouped) {
            item(key = "area-$area") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
                    Text(areas.firstOrNull { it.id == area }?.title ?: "Weitere", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    progress[area ?: ""]?.let { Text(it.label(), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            items(items, key = { it.case.id }) { o ->
                val isSelected = o.case.id == selected
                ListItem(
                    modifier = Modifier.clickable { onSelect(o.case) },
                    headlineContent = { Text(o.case.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text((if (o.case.status == CaseGeneration.STATUS) "KI-Fall · " else "") + o.case.teaser,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    },
                    trailingContent = { Text(o.label(), style = MaterialTheme.typography.labelMedium, color = o.color()) },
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
