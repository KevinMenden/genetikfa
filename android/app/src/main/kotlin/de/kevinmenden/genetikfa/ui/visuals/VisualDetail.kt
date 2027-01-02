package de.kevinmenden.genetikfa.ui.visuals

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import de.kevinmenden.genetikfa.core.visuals.VisualSource
import de.kevinmenden.genetikfa.core.visuals.VisualSpec
import de.kevinmenden.genetikfa.data.HighlightEntity
import de.kevinmenden.genetikfa.data.VisualEntity
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.Quote
import de.kevinmenden.genetikfa.ui.theme.HighlightColors
import de.kevinmenden.genetikfa.ui.visuals.render.VisualRenderer
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Was angezeigt wird: gespeicherte Visualisierung („saved:<id>“) oder eingebautes Beispiel („example:<id>“) */
sealed class VisualItem {
    data class Saved(val id: String) : VisualItem()
    data class Example(val id: String) : VisualItem()

    val key get() = when (this) { is Saved -> "saved:$id"; is Example -> "example:$id" }

    companion object {
        fun of(key: String?): VisualItem? = when {
            key == null -> null
            key.startsWith("saved:") -> Saved(key.removePrefix("saved:"))
            key.startsWith("example:") -> Example(key.removePrefix("example:"))
            else -> null
        }
    }
}

fun VisualEntity.decodedSpec(): VisualSpec? = runCatching { VisualSpec.decode(specJson) }.getOrNull()

/** Kopf, Zeichnung, Merkpunkte, Herkunft und Prüfergebnis einer Visualisierung */
@Composable
fun VisualSheet(spec: VisualSpec, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(VisualStyle.icon(spec.content.kind), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(spec.content.kindLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Text(spec.title, style = MaterialTheme.typography.headlineSmall)
            if (spec.summary.isNotEmpty() && !hideAnswers)
                Text(spec.summary, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val problems = remember(spec) { spec.validate() }
        if (problems.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(VisualStyle.affected.copy(alpha = 0.1f)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = VisualStyle.affected, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bei der Prüfung aufgefallen", color = VisualStyle.affected, style = MaterialTheme.typography.titleSmall)
                }
                problems.forEach { Text(it, color = VisualStyle.affected, style = MaterialTheme.typography.bodySmall) }
            }
        }
        VisualRenderer(spec.content, hideAnswers)
        if (spec.keyPoints.isNotEmpty() && !hideAnswers) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Merkpunkte", style = MaterialTheme.typography.titleMedium)
            spec.keyPoints.forEach { p ->
                Row {
                    Icon(Icons.Outlined.Verified, null, Modifier.size(18.dp).padding(top = 2.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(p, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        SourceLine(spec.source)
    }
}

/** Herkunft immer sichtbar: Beispiel, eigene Eingabe oder KI mit Modellname */
@Composable
fun SourceLine(source: VisualSource?) {
    val ai = source?.kind == VisualSource.Kind.AI
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ai) Icons.Outlined.AutoAwesome else Icons.Outlined.Info, null, Modifier.size(16.dp),
            tint = if (ai) VisualStyle.carrier else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(source?.label ?: "Herkunft unbekannt", style = MaterialTheme.typography.labelMedium,
            color = if (ai) VisualStyle.carrier else MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (ai) Text("KI-Antworten können fachlich falsch sein. Die Rechnungen (Bayes, Kreuzung, Erbgang, ACMG) prüft die App selbst.",
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
}

/**
 * Detailansicht. In der Galerie mit eigener Kopfzeile; im Reader-Seitenfenster mit [onClose] (Übersicht)
 * und [onOpenPassage] (zur Buchstelle springen, ohne den Reader zu verlassen).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualDetail(
    container: AppContainer,
    item: VisualItem?,
    bookId: String? = null,
    onBack: (() -> Unit)? = null,
    onSelect: (VisualItem?) -> Unit = {},
    onOpenPassage: (HighlightEntity) -> Unit = {},
    initiallyHidden: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val savedFlow = remember(item) { (item as? VisualItem.Saved)?.let { container.db.visuals().observe(it.id) } ?: flowOf(null) }
    val visual by savedFlow.collectAsStateWithLifecycle(null)
    val spec: VisualSpec? = remember(item, visual?.specJson) {
        when (item) {
            is VisualItem.Saved -> visual?.decodedSpec()
            is VisualItem.Example -> VisualExamples.all.firstOrNull { it.id == item.id }?.spec
            null -> null
        }
    }
    var hide by rememberSaveable(item?.key) { mutableStateOf(initiallyHidden) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    var deeper by remember(item?.key) { mutableStateOf(false) }
    val layer = rememberGraphicsLayer()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(spec?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
                },
                actions = {
                    if (spec == null) return@TopAppBar
                    IconToggleButton(checked = hide, onCheckedChange = { hide = it }) {
                        Icon(if (hide) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            if (hide) "Lösungen zeigen" else "Üben: Lösungen ausblenden")
                    }
                    IconButton(onClick = { deeper = true }) { Icon(Icons.Outlined.TravelExplore, "Tiefer gehen (Websuche)") }
                    IconButton(onClick = { scope.launch { sharePng(context, layer, spec.title) } }) { Icon(Icons.Outlined.Share, "Als Bild teilen") }
                    if (item is VisualItem.Example) {
                        IconButton(onClick = {
                            scope.launch {
                                val v = container.actions.saveVisual(spec, bookId = bookId, exampleId = item.id)
                                onSelect(VisualItem.Saved(v.id))
                            }
                        }) { Icon(Icons.Outlined.Download, "Speichern") }
                    }
                    val v = visual
                    if (v != null) {
                        IconButton(onClick = { scope.launch { container.actions.setVisualFavorite(v.id, !v.favorite) } }) {
                            Icon(if (v.favorite) Icons.Outlined.Star else Icons.Outlined.StarBorder, if (v.favorite) "Kein Favorit" else "Favorit")
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Mehr") }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Mit Markierung verknüpfen") }, leadingIcon = { Icon(Icons.Outlined.Link, null) },
                                    onClick = { menu = false; linking = true })
                                DropdownMenuItem(text = { Text("Karteikarte daraus") }, leadingIcon = { Icon(Icons.Outlined.Style, null) },
                                    onClick = {
                                        menu = false
                                        scope.launch {
                                            container.actions.cardFromVisual(v)
                                            snackbar.showSnackbar("Karteikarte erstellt. Beim Lernen erscheint die Visualisierung mit ausgeblendeten Lösungen.")
                                        }
                                    })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Löschen") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                    onClick = { menu = false; confirmDelete = true })
                            }
                        }
                    }
                },
            )
        },
    ) { p ->
        if (spec == null) {
            EmptyState(Icons.Outlined.AutoAwesome,
                if (item == null) "Visualisierung wählen" else "Nicht lesbar",
                if (item == null) "Stammbäume, Bayes-Tabellen, Kreuzungsschemata, Chromosomen und mehr."
                else "Diese Visualisierung stammt vermutlich aus einer neueren App-Version. Sie bleibt gespeichert.",
                Modifier.padding(p))
            return@Scaffold
        }
        val surface = MaterialTheme.colorScheme.surface
        Box(Modifier.padding(p).fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 960.dp).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                VisualSheet(spec, hide, Modifier.capture(layer).background(surface).padding(4.dp))
                visual?.let { SavedExtras(container, it, onOpenPassage) }
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Visualisierung löschen?") },
        text = { Text("Markierungen und Karteikarten bleiben erhalten.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                val id = (item as? VisualItem.Saved)?.id ?: return@TextButton
                scope.launch { container.actions.deleteVisual(id); onSelect(null) }
            }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
    )
    val v = visual
    if (linking && v != null) HighlightPicker(container, v, onDismiss = { linking = false })
    if (deeper && spec != null) de.kevinmenden.genetikfa.ui.research.DeeperDialog(container, spec.title, onDismiss = { deeper = false })
}

private fun Modifier.capture(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

@Composable
private fun SavedExtras(container: AppContainer, visual: VisualEntity, onOpenPassage: (HighlightEntity) -> Unit) {
    val highlightFlow = remember(visual.highlightId) {
        visual.highlightId?.let { id -> container.db.highlights().observe(id) } ?: flowOf(null)
    }
    val highlight by highlightFlow.collectAsStateWithLifecycle(null)
    HorizontalDivider()
    highlight?.let { h ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Buchstelle", style = MaterialTheme.typography.titleMedium)
            Quote(h.quote, HighlightColors.of(h.color), maxLines = 4)
            FilledTonalButton(onClick = { onOpenPassage(h) }) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, null); Spacer(Modifier.width(8.dp)); Text("Im Buch ansehen")
            }
        }
    }
    var note by remember(visual.id) { mutableStateOf(visual.noteText) }
    LaunchedEffect(note) {
        if (note != visual.noteText) { kotlinx.coroutines.delay(600); container.actions.setVisualNote(visual.id, note) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Eigene Notiz", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().heightIn(min = 100.dp),
            placeholder = { Text("Was ist mir wichtig, was verwechsle ich?") })
    }
}

/** Markierung wählen, mit der eine Visualisierung verknüpft wird */
@Composable
fun HighlightPicker(container: AppContainer, visual: VisualEntity, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val highlights by remember { container.db.highlights().observeAll() }.collectAsStateWithLifecycle(emptyList())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mit Markierung verknüpfen") },
        text = {
            if (highlights.isEmpty()) Text("Noch keine Markierungen. Im Reader Text auswählen und markieren.")
            else LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(highlights, key = { it.id }) { h ->
                    ListItem(
                        headlineContent = { Quote(h.quote, HighlightColors.of(h.color), maxLines = 3) },
                        supportingContent = { Text(h.chapterTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = if (h.id == visual.highlightId) ({ Icon(Icons.Outlined.Link, "Verknüpft") }) else null,
                        modifier = Modifier.clickable { scope.launch { container.actions.linkVisual(visual.id, h); onDismiss() } },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
        dismissButton = {
            if (visual.highlightId != null) TextButton(onClick = { scope.launch { container.actions.linkVisual(visual.id, null); onDismiss() } }) {
                Icon(Icons.Outlined.Close, null); Spacer(Modifier.width(4.dp)); Text("Verknüpfung lösen")
            }
        },
    )
}

/** Speichert die aufgenommene Ansicht als PNG im Cache und öffnet das Teilen-Menü */
private suspend fun sharePng(context: Context, layer: GraphicsLayer, title: String) {
    if (layer.size.width <= 0 || layer.size.height <= 0) return
    val bitmap = layer.toImageBitmap().asAndroidBitmap()
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val name = title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "Visualisierung" }.take(60)
        File(dir, "$name.png").also { f -> f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, title))
}
