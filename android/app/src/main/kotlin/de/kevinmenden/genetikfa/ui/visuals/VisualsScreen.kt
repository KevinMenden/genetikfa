package de.kevinmenden.genetikfa.ui.visuals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import de.kevinmenden.genetikfa.core.visuals.VisualQuiz
import de.kevinmenden.genetikfa.core.visuals.VisualSpec
import de.kevinmenden.genetikfa.ui.CardTitle
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.SoftCard

/** Eintrag der Sammlung: gespeicherte Visualisierung oder mitgeliefertes Beispiel */
private data class Entry(val key: String, val spec: VisualSpec?, val title: String, val favorite: Boolean, val saved: Boolean)

/** Galerie. Auf dem Tablet Liste und Detail nebeneinander. Die grafische Darstellung folgt mit #16. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualsScreen(container: AppContainer, initialSelection: String? = null) {
    val saved by remember { container.db.visuals().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val entries = remember(saved) {
        val savedEntries = saved.map { v ->
            Entry("saved:${v.id}", runCatching { VisualSpec.decode(v.specJson) }.getOrNull(), v.title, v.favorite, true)
        }
        val savedExamples = saved.mapNotNull { it.exampleId }.toSet()
        savedEntries + VisualExamples.all.filter { it.id !in savedExamples }.map { Entry("example:${it.id}", it.spec, it.spec.title, false, false) }
    }
    var selected by rememberSaveable { mutableStateOf(initialSelection) }
    val current = entries.firstOrNull { it.key == selected }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= 840.dp
        if (twoPane) {
            Row(Modifier.fillMaxSize()) {
                Scaffold(Modifier.width(380.dp), topBar = { TopAppBar(title = { Text("Visualisierungen") }) }) { p ->
                    EntryList(entries, selected, Modifier.padding(p)) { selected = it }
                }
                VerticalDivider()
                Detail(current, onBack = null)
            }
        } else if (current != null) {
            Detail(current, onBack = { selected = null })
        } else {
            Scaffold(topBar = { TopAppBar(title = { Text("Visualisierungen") }) }) { p ->
                EntryList(entries, selected, Modifier.padding(p)) { selected = it }
            }
        }
    }
}

@Composable
private fun EntryList(entries: List<Entry>, selected: String?, modifier: Modifier, onSelect: (String) -> Unit) {
    LazyColumn(modifier.fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
        val (mine, examples) = entries.partition { it.saved }
        if (mine.isNotEmpty()) item { Section("Gespeichert") }
        items(mine, key = { it.key }) { EntryRow(it, it.key == selected, onSelect) }
        item { Section("Beispiele") }
        items(examples, key = { it.key }) { EntryRow(it, it.key == selected, onSelect) }
    }
}

@Composable
private fun Section(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
private fun EntryRow(e: Entry, selected: Boolean, onSelect: (String) -> Unit) {
    ListItem(
        headlineContent = { Text(e.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(e.spec?.content?.kindLabel ?: "Nicht lesbar") },
        trailingContent = if (e.favorite) ({ Icon(Icons.Outlined.Star, "Favorit") }) else null,
        colors = if (selected) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        else ListItemDefaults.colors(),
        modifier = Modifier.clickable { onSelect(e.key) },
    )
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Detail(entry: Entry?, onBack: (() -> Unit)?) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(entry?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
        })
    }) { p ->
        val spec = entry?.spec
        if (spec == null) {
            EmptyState(Icons.Outlined.AutoGraph, "Visualisierung wählen", "Stammbäume, Bayes-Tabellen, Kreuzungsschemata, Chromosomen und mehr.",
                Modifier.padding(p))
            return@Scaffold
        }
        Column(Modifier.padding(p).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text(spec.content.kindLabel) })
                spec.source?.let { AssistChip(onClick = {}, label = { Text(it.label) }) }
            }
            Text(spec.summary, style = MaterialTheme.typography.bodyLarge)
            if (spec.keyPoints.isNotEmpty()) SoftCard(Modifier.fillMaxWidth()) {
                CardTitle("Merkpunkte", Icons.Outlined.Star)
                spec.keyPoints.forEach { Text("• $it") }
            }
            val q = remember(spec) { VisualQuiz.question(spec) }
            SoftCard(Modifier.fillMaxWidth()) {
                CardTitle("Übungsfrage", Icons.Outlined.AutoGraph)
                Text(q.front, style = MaterialTheme.typography.titleMedium)
                Text(q.back, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val problems = remember(spec) { spec.validate() }
            if (problems.isNotEmpty()) SoftCard(Modifier.fillMaxWidth()) {
                Text("Prüfung", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                problems.forEach { Text("• $it") }
            }
        }
    }
}
