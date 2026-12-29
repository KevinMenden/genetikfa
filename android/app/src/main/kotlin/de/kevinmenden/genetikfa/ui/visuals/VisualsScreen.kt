package de.kevinmenden.genetikfa.ui.visuals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.Knowledge
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import de.kevinmenden.genetikfa.core.visuals.VisualSource
import de.kevinmenden.genetikfa.core.visuals.VisualSpec
import de.kevinmenden.genetikfa.data.HighlightEntity
import de.kevinmenden.genetikfa.data.VisualEntity
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle

/** Eintrag der Sammlung: gespeicherte Visualisierung oder mitgeliefertes Beispiel */
data class VisualEntry(val item: VisualItem, val spec: VisualSpec?, val title: String, val favorite: Boolean, val linked: Boolean) {
    val saved get() = item is VisualItem.Saved
    val sourceKind: VisualSource.Kind? get() = if (!saved) VisualSource.Kind.EXAMPLE else spec?.source?.kind
}

fun visualEntries(saved: List<VisualEntity>, includeExamples: Boolean = true): List<VisualEntry> {
    val mine = saved.map { v ->
        VisualEntry(VisualItem.Saved(v.id), v.decodedSpec(), v.title, v.favorite, v.highlightId != null)
    }
    if (!includeExamples) return mine
    val savedExamples = saved.mapNotNull { it.exampleId }.toSet()
    return mine + VisualExamples.all.filter { it.id !in savedExamples }
        .map { VisualEntry(VisualItem.Example(it.id), it.spec, it.spec.title, false, false) }
}

private enum class Source(val label: String) { ALL("Alle"), FAVORITES("Favoriten"), EXAMPLES("Beispiele"), OWN("Eigene"), AI("KI") }

/** Galerie mit Suche und Filtern. Auf dem Tablet Liste und Detail nebeneinander. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualsScreen(
    container: AppContainer,
    initialSelection: String? = null,
    initiallyCreating: Boolean = false,
    onOpenPassage: (HighlightEntity) -> Unit = {},
) {
    val saved by remember { container.db.visuals().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val entries = remember(saved) { visualEntries(saved) }
    var selected by rememberSaveable { mutableStateOf(initialSelection) }
    var creating by rememberSaveable { mutableStateOf(initiallyCreating) }
    val current = VisualItem.of(selected)

    @Composable
    fun list(modifier: Modifier) = Scaffold(modifier, topBar = {
        TopAppBar(title = { Text("Visualisierungen") }, actions = {
            IconButton(onClick = { creating = true }) { Icon(Icons.Outlined.AutoAwesome, "Mit KI erstellen") }
        })
    }) { p ->
        Gallery(entries, selected, Modifier.padding(p)) { selected = it.item.key }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            Row(Modifier.fillMaxSize()) {
                list(Modifier.width(400.dp))
                VerticalDivider()
                VisualDetail(container, current, onSelect = { selected = it?.key }, onOpenPassage = onOpenPassage)
            }
        } else if (current != null) {
            VisualDetail(container, current, onBack = { selected = null }, onSelect = { selected = it?.key }, onOpenPassage = onOpenPassage)
        } else {
            list(Modifier)
        }
    }
    if (creating) VisualCreateDialog(container, onDismiss = { creating = false }) { created ->
        creating = false
        selected = VisualItem.Saved(created.id).key
    }
}

@Composable
fun Gallery(entries: List<VisualEntry>, selected: String?, modifier: Modifier = Modifier, onSelect: (VisualEntry) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf(Source.ALL) }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    val kinds = remember(entries) { entries.mapNotNull { e -> e.spec?.content?.let { it.kind to it.kindLabel } }.distinct().sortedBy { it.second } }
    val shown = remember(entries, query, source, kind) {
        val words = Knowledge.norm(query).trim().split(' ').filter { it.isNotEmpty() }
        entries.filter { e ->
            val text = Knowledge.norm(listOfNotNull(e.title, e.spec?.summary, e.spec?.content?.kindLabel).joinToString(" ") +
                " " + e.spec?.keyPoints.orEmpty().joinToString(" "))
            words.all { it in text } &&
                (kind == null || e.spec?.content?.kind == kind) &&
                when (source) {
                    Source.ALL -> true
                    Source.FAVORITES -> e.favorite
                    Source.EXAMPLES -> e.sourceKind == VisualSource.Kind.EXAMPLE
                    Source.OWN -> e.saved && e.sourceKind != VisualSource.Kind.AI
                    Source.AI -> e.sourceKind == VisualSource.Kind.AI
                }
        }
    }
    Column(modifier.fillMaxHeight()) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            placeholder = { Text("Suchen") }, singleLine = true, leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Leeren") } })
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Source.entries.forEach { s -> FilterChip(source == s, { source = s }, label = { Text(s.label) }) }
            var open by remember { mutableStateOf(false) }
            androidx.compose.foundation.layout.Box {
                FilterChip(kind != null, { open = true }, label = { Text(kinds.firstOrNull { it.first == kind }?.second ?: "Baustein") })
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem(text = { Text("Alle Bausteine") }, onClick = { kind = null; open = false })
                    kinds.forEach { (k, label) ->
                        DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(VisualStyle.icon(k), null) },
                            onClick = { kind = k; open = false })
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            EmptyState(Icons.Outlined.Search, "Nichts gefunden", "Suche oder Filter ändern.")
            return@Column
        }
        LazyColumn(Modifier.fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
            val (mine, examples) = shown.partition { it.saved }
            if (mine.isNotEmpty()) item { Section("Gespeichert") }
            items(mine, key = { it.item.key }) { EntryRow(it, it.item.key == selected, onSelect) }
            if (examples.isNotEmpty()) item { Section("Beispiele") }
            items(examples, key = { it.item.key }) { EntryRow(it, it.item.key == selected, onSelect) }
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
private fun EntryRow(e: VisualEntry, selected: Boolean, onSelect: (VisualEntry) -> Unit) {
    val ai = e.sourceKind == VisualSource.Kind.AI
    ListItem(
        leadingContent = { Icon(VisualStyle.icon(e.spec?.content?.kind ?: ""), null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(e.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val src = when (e.sourceKind) {
                VisualSource.Kind.EXAMPLE -> "Beispiel"
                VisualSource.Kind.AI -> "KI" + (e.spec?.source?.detail?.substringAfter('/')?.let { " · $it" } ?: "")
                VisualSource.Kind.USER -> "Selbst erstellt"
                null -> null
            }
            Text(listOfNotNull(e.spec?.content?.kindLabel ?: "Nicht lesbar", src).joinToString(" · "),
                color = if (ai) VisualStyle.carrier else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Row {
                if (e.linked) Icon(Icons.Outlined.Link, "Mit Markierung verknüpft")
                if (e.favorite) Icon(Icons.Outlined.Star, "Favorit")
            }
        },
        colors = if (selected) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else ListItemDefaults.colors(),
        modifier = Modifier.clickable { onSelect(e) },
    )
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh)
}

