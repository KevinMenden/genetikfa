package de.kevinmenden.genetikfa.ui.reports

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.reports.ErrorReports
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.core.reports.ReportReason
import de.kevinmenden.genetikfa.data.ErrorReportEntity
import de.kevinmenden.genetikfa.data.toRecord
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.SoftCard
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Was gemeldet wird: eine Karte, eine Themennotiz oder ein Fall(schritt) */
data class ReportTarget(
    val kind: ReportKind,
    val targetId: String,
    val topicId: String?,
    val title: String,
    /** Der gemeldete Inhalt (Karte, Fallschritt). Bei Notizen trägt sie die Stelle selbst ein. */
    val excerpt: String,
    val source: String?,
)

/**
 * Fähnchen für die obere Leiste: öffnet „Fehler melden“. Gefüllt, solange eine offene Meldung
 * zu diesem Inhalt besteht.
 */
@Composable
fun ReportButton(container: AppContainer, target: ReportTarget?) {
    val reports by remember { container.db.reports().observeAll() }.collectAsStateWithLifecycle(emptyList())
    var open by remember { mutableStateOf<ReportTarget?>(null) }
    if (target == null) return
    val reported = reports.any { it.targetId == target.targetId && it.resolvedAt == null }
    IconButton(onClick = { open = target }) {
        if (reported) Icon(Icons.Filled.Flag, "Fehler melden (schon gemeldet)", tint = MaterialTheme.colorScheme.error)
        else Icon(Icons.Outlined.Flag, "Fehler melden")
    }
    open?.let { ReportDialog(container, it) { open = null } }
}

/** Grund, Anmerkung und (bei Notizen) die betroffene Stelle */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportDialog(container: AppContainer, target: ReportTarget, initialReason: ReportReason = ReportReason.WRONG, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reason by rememberSaveable { mutableStateOf(initialReason) }
    var comment by rememberSaveable { mutableStateOf("") }
    var passage by rememberSaveable { mutableStateOf("") }
    val isNote = target.kind == ReportKind.NOTE

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Flag, null) },
        title = { Text("Fehler melden") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${target.kind.label}: ${target.title}", style = MaterialTheme.typography.titleSmall, maxLines = 3,
                    overflow = TextOverflow.Ellipsis)
                val shownExcerpt = excerptWithoutTitle(target.excerpt, target.title)
                if (shownExcerpt.isNotBlank()) {
                    Text(shownExcerpt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportReason.entries.forEach { r ->
                        FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r.label) })
                    }
                }
                if (isNote) OutlinedTextField(passage, { passage = it }, Modifier.fillMaxWidth(),
                    label = { Text("Betroffene Stelle (optional)") }, placeholder = { Text("Satz oder Stichwort aus der Notiz") }, maxLines = 4)
                OutlinedTextField(comment, { comment = it }, Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    label = { Text("Was stimmt nicht?") }, placeholder = { Text("Richtig wäre … (gern mit Quelle)") }, maxLines = 8)
                Text("Die Meldung bleibt auf dem Gerät. Unter Daten › Fehlermeldungen lässt sich die Liste teilen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val excerpt = if (isNote) passage else target.excerpt
                scope.launch {
                    container.actions.report(target.kind, target.targetId, target.topicId, target.title, excerpt, target.source, reason, comment)
                    Toast.makeText(context, "Gemeldet. Danke!", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            }) { Text("Melden") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private enum class Filter(val label: String) { OPEN("Offen"), DONE("Erledigt"), ALL("Alle") }

private val dateFormat = DateTimeFormatter.ofPattern("d. MMM yyyy", Locale.GERMANY)

/** Liste aller Meldungen: teilen, abhaken, löschen */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(container: AppContainer, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reports by remember { container.db.reports().observeAll() }.collectAsStateWithLifecycle(emptyList())
    var filter by rememberSaveable { mutableStateOf(Filter.OPEN) }
    var confirmDelete by remember { mutableStateOf<ErrorReportEntity?>(null) }
    val topicTitles = remember { container.knowledge.knowledge.topics.topics.associate { it.id to it.title } }
    val open = reports.count { it.resolvedAt == null }
    val shown = reports.filter {
        when (filter) { Filter.OPEN -> it.resolvedAt == null; Filter.DONE -> it.resolvedAt != null; Filter.ALL -> true }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(title = { Text("Fehlermeldungen") },
                navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Schließen") } },
                actions = {
                    if (shown.isNotEmpty()) TextButton(onClick = { shareReports(context, container, shown, topicTitles) }) {
                        Icon(Icons.Outlined.Share, null, Modifier.padding(end = 8.dp))
                        Text(if (filter == Filter.OPEN) "Offene teilen" else "Teilen")
                    }
                })
        }) { p ->
            Column(Modifier.padding(p).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Gemeldet über das Fähnchen beim Lernen, in Themennotizen und in Fällen. „Teilen“ schickt die Liste als Text, " +
                        "zum Beispiel per Mail, mit Fundstelle, damit sich der Fehler korrigieren lässt.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Filter.entries.forEach { f ->
                            val n = when (f) { Filter.OPEN -> open; Filter.DONE -> reports.size - open; Filter.ALL -> reports.size }
                            FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text("${f.label} ($n)") })
                        }
                    }
                    if (shown.isEmpty()) EmptyState(Icons.Outlined.TaskAlt,
                        if (filter == Filter.DONE) "Noch nichts erledigt" else "Keine offenen Meldungen",
                        "Stimmt etwas auf einer Karte, in einer Notiz oder in einem Fall nicht, tippe oben auf das Fähnchen.",
                        Modifier.heightIn(min = 280.dp))
                    shown.forEach { r -> ReportRow(r, topicTitles,
                        onToggle = { scope.launch { container.actions.setReportResolved(r.id, r.resolvedAt == null) } },
                        onDelete = { confirmDelete = r }) }
                }
            }
        }
    }
    confirmDelete?.let { r ->
        AlertDialog(onDismissRequest = { confirmDelete = null },
            title = { Text("Meldung löschen?") },
            text = { Text("„${r.title}“ verschwindet aus der Liste. Zum Abhaken besser „Erledigt“ nehmen.") },
            confirmButton = { TextButton(onClick = { confirmDelete = null; scope.launch { container.actions.deleteReport(r.id) } }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Abbrechen") } })
    }
}

@Composable
private fun ReportRow(r: ErrorReportEntity, topicTitles: Map<String, String>, onToggle: () -> Unit, onDelete: () -> Unit) {
    val done = r.resolvedAt != null
    SoftCard(Modifier.fillMaxWidth()) {
        Text(listOf(ReportReason.of(r.reason).label, ReportKind.of(r.kind).label,
            dateFormat.format(Instant.ofEpochMilli(r.createdAt).atZone(ZoneId.systemDefault()))).joinToString(" · ").uppercase(),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            color = if (done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error)
        Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        r.topicId?.let { topicTitles[it] }?.takeIf { it != r.title }?.let {
            Text("Thema: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val shownExcerpt = excerptWithoutTitle(r.excerpt, r.title)
        if (shownExcerpt.isNotBlank()) Text(shownExcerpt, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 5, overflow = TextOverflow.Ellipsis)
        if (r.comment.isNotBlank()) Text(r.comment, style = MaterialTheme.typography.bodyLarge)
        r.source?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onToggle) {
                Icon(Icons.Outlined.TaskAlt, null, Modifier.padding(end = 8.dp))
                Text(if (done) "Wieder öffnen" else "Erledigt")
            }
            Column(Modifier.weight(1f)) {}
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Meldung löschen") }
        }
    }
}

/** Bei Karten beginnt der Inhalt mit der Frage, die schon als Titel dasteht: dann nur den Rest zeigen */
private fun excerptWithoutTitle(excerpt: String, title: String): String =
    if (title.isNotBlank() && excerpt.startsWith(title)) excerpt.removePrefix(title).trim() else excerpt.trim()

/** Android-Teilen: die Meldungen als Text (Mail, Messenger, Notizen …) */
fun shareReports(context: Context, container: AppContainer, reports: List<ErrorReportEntity>, topicTitles: Map<String, String>) {
    val text = ErrorReports.shareText(reports.map { it.toRecord() }, topicTitles, container.appVersion, Instant.now())
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "GenetikFA: ${ErrorReports.countLabel(reports.size)}")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Fehlermeldungen teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
