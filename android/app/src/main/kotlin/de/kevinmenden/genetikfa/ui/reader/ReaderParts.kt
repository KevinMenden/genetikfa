package de.kevinmenden.genetikfa.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.core.BookSearch
import de.kevinmenden.genetikfa.core.EPUBPackage
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.core.TOCEntry
import de.kevinmenden.genetikfa.data.HighlightEntity
import de.kevinmenden.genetikfa.ui.Quote
import de.kevinmenden.genetikfa.ui.notes.highlightColorNames
import de.kevinmenden.genetikfa.ui.theme.HighlightColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Leiste, die bei Textauswahl erscheint */
@Composable
fun SelectionBar(onColor: (String) -> Unit, onNote: () -> Unit, onInk: () -> Unit, onCard: () -> Unit, onCancel: () -> Unit) {
    Surface(shape = CircleShape, tonalElevation = 3.dp, shadowElevation = 8.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((key, label) in highlightColorNames) {
                Box(Modifier.size(32.dp).border(BorderStroke(2.dp, MaterialTheme.colorScheme.surface), CircleShape)
                    .background(HighlightColors.of(key), CircleShape).clickable(onClickLabel = "Markieren $label") { onColor(key) })
            }
            VerticalDivider(Modifier.height(28.dp))
            TextButton(onClick = onNote) { Icon(Icons.Outlined.EditNote, null); Text(" Notiz") }
            TextButton(onClick = onInk) { Icon(Icons.Outlined.Draw, null); Text(" Stift") }
            TextButton(onClick = onCard) { Icon(Icons.Outlined.Style, null); Text(" Karte") }
            IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, "Abbrechen") }
        }
    }
}

@Composable
fun ChapterBarView(label: String, progress: Float, canBack: Boolean, canForward: Boolean, onBack: () -> Unit,
                   onForward: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier, shape = CircleShape, tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = canBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Vorheriger Abschnitt") }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onForward, enabled = canForward) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Nächster Abschnitt") }
        }
    }
}

/** Schriftgröße und Schriftart */
@Composable
fun DisplayMenu(zoom: Int, font: ReaderFont, onZoom: (Int) -> Unit, onFont: (ReaderFont) -> Unit, icon: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { icon() }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("Schriftgröße: $zoom %", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
            DropdownMenuItem(text = { Text("Größer") }, onClick = { onZoom(minOf(200, zoom + 10)) })
            DropdownMenuItem(text = { Text("Kleiner") }, onClick = { onZoom(maxOf(70, zoom - 10)) })
            DropdownMenuItem(text = { Text("Standard") }, onClick = { onZoom(100) })
            HorizontalDivider()
            Text("Schrift", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
            for (f in ReaderFont.entries) {
                DropdownMenuItem(text = { Text(f.label) }, onClick = { onFont(f) },
                    leadingIcon = { RadioButton(selected = f == font, onClick = null) })
            }
        }
    }
}

@Composable
private fun PanelTitle(text: String) =
    Text(text, Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)

@Composable
fun HighlightsPanel(highlights: List<HighlightEntity>, currentHref: String?, onGo: (HighlightEntity) -> Unit,
                    onEdit: (HighlightEntity) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PanelTitle("Markierungen (${highlights.size})")
        if (highlights.isEmpty()) {
            Text("Text auswählen und eine Farbe tippen.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(highlights, key = { it.id }) { h ->
                val hasInk = Ink.fromJson(h.strokesJson)?.isEmpty == false
                ListItem(
                    modifier = Modifier.clickable { onGo(h) },
                    overlineContent = {
                        Text(h.chapterTitle + if (h.href == currentHref) "  ·  dieses Kapitel" else "", maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    },
                    headlineContent = { Quote(h.quote, HighlightColors.of(h.color), maxLines = 3) },
                    supportingContent = if (h.noteText.isNotBlank() || hasInk) {
                        { Text(listOfNotNull(h.noteText.takeIf { it.isNotBlank() }, if (hasInk) "✎ Handschrift" else null).joinToString("  ·  "),
                            maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    } else null,
                    trailingContent = { IconButton(onClick = { onEdit(h) }) { Icon(Icons.Outlined.EditNote, "Bearbeiten") } },
                )
            }
        }
    }
}

@Composable
fun TocPanel(pkg: EPUBPackage, currentHref: String?, onSelect: (String) -> Unit) {
    val rows = remember(pkg) {
        fun walk(list: List<TOCEntry>, depth: Int): List<Pair<TOCEntry, Int>> =
            list.flatMap { listOf(it to depth) + if (depth < 3) walk(it.children, depth + 1) else emptyList() }
        walk(pkg.toc, 0).ifEmpty { pkg.spine.map { TOCEntry(pkg.chapterTitle(it.href), it.href) to 0 } }
    }
    Column(Modifier.fillMaxSize()) {
        PanelTitle("Inhalt")
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(rows) { (entry, depth) ->
                val current = entry.file == currentHref && entry.fragment == null
                ListItem(
                    modifier = Modifier.clickable { onSelect(entry.href) }.padding(start = (depth * 16).dp),
                    headlineContent = {
                        Text(entry.title, fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    },
                )
            }
        }
    }
}

/** Volltextsuche im ganzen Buch */
@Composable
fun SearchPanel(root: File, pkg: EPUBPackage, onSelect: (BookSearch.Hit, String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<BookSearch.Hit>?>(null) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { hits = null; return@LaunchedEffect }
        delay(300)
        hits = withContext(Dispatchers.IO) { BookSearch.search(root, pkg, query) }
    }
    Column(Modifier.fillMaxSize()) {
        PanelTitle("Suchen")
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("Begriff im Buch") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions())
        val list = hits
        when {
            list == null -> Unit
            list.isEmpty() -> Text("Keine Treffer.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                Text(if (list.size >= 200) "Mehr als 200 Treffer" else "${list.size} Treffer",
                    Modifier.padding(start = 20.dp, top = 12.dp), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(list) { hit ->
                        ListItem(
                            modifier = Modifier.clickable { onSelect(hit, query.trim()) },
                            overlineContent = { Text(hit.chapterTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            headlineContent = {
                                Text(buildAnnotatedString {
                                    append(hit.snippet.substring(0, hit.matchStart))
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = HighlightColors.yellow.copy(alpha = 0.4f))) {
                                        append(hit.snippet.substring(hit.matchStart, hit.matchStart + hit.matchLength))
                                    }
                                    append(hit.snippet.substring(hit.matchStart + hit.matchLength))
                                }, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            },
                        )
                    }
                }
            }
        }
    }
}

