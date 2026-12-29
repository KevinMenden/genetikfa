package de.kevinmenden.genetikfa.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.EPUBPackage
import de.kevinmenden.genetikfa.core.TextAnchor
import de.kevinmenden.genetikfa.data.BookEntity
import de.kevinmenden.genetikfa.data.HighlightEntity
import de.kevinmenden.genetikfa.ui.cards.CardDraft
import de.kevinmenden.genetikfa.ui.cards.CardEditor
import de.kevinmenden.genetikfa.ui.notes.HighlightEditor
import de.kevinmenden.genetikfa.ui.visuals.VisualsPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Was im Reader geöffnet werden soll */
/** [visual]: Visualisierung gleich im Seitenfenster öffnen (Schlüssel wie in der Galerie) */
data class ReaderTarget(val bookId: String, val highlightId: String? = null, val visual: String? = null)

/** Seitenleiste des Readers (Tablet rechts, Handy als Blatt von unten) */
private enum class Panel { NONE, HIGHLIGHTS, TOC, SEARCH, VISUALS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(container: AppContainer, target: ReaderTarget, onClose: () -> Unit) {
    val book by produceState<BookEntity?>(null, target.bookId) {
        value = withContext(Dispatchers.IO) { container.db.books().get(target.bookId) }
    }
    BackHandler(onBack = onClose)
    val b = book
    if (b == null) {
        Scaffold(topBar = { TopAppBar(title = {}, navigationIcon = { BackButton(onClose) }) }) { Box(Modifier.padding(it)) }
        return
    }
    ReaderContent(container, b, target.highlightId, onClose, target.visual)
}

@Composable
private fun BackButton(onClick: () -> Unit) =
    IconButton(onClick = onClick) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderContent(container: AppContainer, book: BookEntity, initialHighlightId: String?, onClose: () -> Unit,
                          initialVisual: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pkg = remember(book.id) { container.books.pkg(book) }
    val root = remember(book.id) { container.books.folder(book) }
    val controller = remember(book.id) { ReaderController(context, root) }
    val highlights by remember(book.id) { container.db.highlights().observeForBook(book.id) }.collectAsStateWithLifecycle(null)
    var panel by rememberSaveable { mutableStateOf(if (initialVisual != null) Panel.VISUALS else Panel.NONE) }
    var panelVisual by rememberSaveable { mutableStateOf(initialVisual) }
    var editing by remember { mutableStateOf<String?>(null) }
    var editingWithInk by remember { mutableStateOf(false) }
    var cardDraft by remember { mutableStateOf<CardDraft?>(null) }
    var zoom by remember { mutableIntStateOf(container.settings.readerTextZoom) }
    var font by remember { mutableStateOf(ReaderFont.of(container.settings.readerFont)) }
    var started by remember { mutableStateOf(false) }

    DisposableEffect(controller) { onDispose { controller.destroy() } }

    // Einmal starten, sobald die Markierungen geladen sind (für den Sprung zu einer Markierung)
    LaunchedEffect(highlights) {
        val list = highlights ?: return@LaunchedEffect
        controller.setHighlights(list)
        if (started) return@LaunchedEffect
        started = true
        controller.setTextZoom(zoom)
        controller.setFont(font)
        controller.onTapHighlight = { id -> editingWithInk = false; editing = id }
        controller.onProgression = { href, p ->
            scope.launch(Dispatchers.IO) { container.db.books().updateProgress(book.id, href, p, System.currentTimeMillis()) }
        }
        controller.onHighlightsPlaced = { _, _ ->
            if (container.ciSignals) File(context.filesDir, "reader-ready").writeText(System.currentTimeMillis().toString())
        }
        scope.launch(Dispatchers.IO) { container.db.books().markOpened(book.id, System.currentTimeMillis()) }
        val start = initialHighlightId?.let { id -> list.firstOrNull { it.id == id } }
        when {
            start != null -> controller.load(start.href, ReaderController.PendingScroll.Highlight(start.id))
            book.lastHref != null && pkg.spine.any { it.href == book.lastHref } ->
                controller.load(book.lastHref, ReaderController.PendingScroll.Progression(book.lastProgression))
            pkg.spine.isNotEmpty() -> controller.load(pkg.spine.first().href)
        }
    }

    fun createHighlight(color: String, then: (HighlightEntity) -> Unit = {}) {
        val sel = controller.selection ?: return
        val href = controller.currentHref ?: return
        scope.launch {
            val h = container.actions.createHighlight(book.id, TextAnchor(href, sel.quote, sel.prefix, sel.suffix, sel.progression),
                pkg.chapterTitle(href), color)
            controller.clearSelection()
            then(h)
        }
    }

    val chapterTitle = controller.currentHref?.let { pkg.chapterTitle(it) } ?: book.title

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(chapterTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    navigationIcon = { BackButton(onClose) },
                    actions = {
                        PanelToggle(panel, Panel.SEARCH, { panel = it }) { Icon(Icons.Outlined.Search, "Suchen") }
                        PanelToggle(panel, Panel.TOC, { panel = it }) { Icon(Icons.AutoMirrored.Outlined.ListAlt, "Inhalt") }
                        PanelToggle(panel, Panel.HIGHLIGHTS, { panel = it }) { Icon(Icons.Outlined.Bookmarks, "Markierungen") }
                        PanelToggle(panel, Panel.VISUALS, { panel = it }) { Icon(Icons.Outlined.AutoGraph, "Visualisierungen") }
                        DisplayMenu(zoom, font,
                            onZoom = { zoom = it; container.settings.readerTextZoom = it; controller.setTextZoom(it) },
                            onFont = { font = it; container.settings.readerFont = it.key; controller.setFont(it) }) {
                            Icon(Icons.Outlined.TextFields, "Darstellung")
                        }
                    },
                )
            },
        ) { padding ->
            Row(Modifier.padding(padding).fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    AndroidView(factory = { controller.webView }, modifier = Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
                        SlideIn(controller.selection != null) {
                            SelectionBar(
                                onColor = { createHighlight(it) },
                                onNote = { createHighlight("yellow") { h -> editingWithInk = false; editing = h.id } },
                                onInk = { createHighlight("yellow") { h -> editingWithInk = true; editing = h.id } },
                                onCard = { createHighlight("blue") { h -> cardDraft = CardDraft(highlight = h) } },
                                onCancel = { controller.clearSelection() },
                            )
                        }
                        if (controller.selection == null) ChapterBar(controller, pkg)
                    }
                }
                if (wide && panel != Panel.NONE) {
                    VerticalDivider()
                    Surface(Modifier.width(if (panel == Panel.VISUALS) 560.dp else 400.dp).fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        PanelContent(panel, container, controller, pkg, root, highlights.orEmpty(),
                            onOpenHighlight = { editingWithInk = false; editing = it.id }, onClose = { panel = Panel.NONE },
                            book = book, visual = panelVisual, onVisual = { panelVisual = it })
                    }
                }
            }
        }
        if (!wide && panel != Panel.NONE) {
            ModalBottomSheet(onDismissRequest = { panel = Panel.NONE }) {
                Box(Modifier.fillMaxHeight(0.85f)) {
                    PanelContent(panel, container, controller, pkg, root, highlights.orEmpty(),
                        onOpenHighlight = { editingWithInk = false; editing = it.id }, onClose = { panel = Panel.NONE },
                        closeOnNavigate = true, book = book, visual = panelVisual, onVisual = { panelVisual = it })
                }
            }
        }
    }

    editing?.let { id ->
        HighlightEditor(container, id, onDismiss = { editing = null }, startWithInk = editingWithInk,
            onShowInBook = { editing = null; controller.scrollToHighlight(id) })
    }
    cardDraft?.let { CardEditor(container, it) { cardDraft = null } }
}

@Composable
private fun PanelToggle(current: Panel, mine: Panel, set: (Panel) -> Unit, icon: @Composable () -> Unit) =
    IconToggleButton(checked = current == mine, onCheckedChange = { set(if (it) mine else Panel.NONE) }) { icon() }

@Composable
private fun PanelContent(
    panel: Panel,
    container: AppContainer,
    controller: ReaderController,
    pkg: EPUBPackage,
    root: File,
    highlights: List<HighlightEntity>,
    onOpenHighlight: (HighlightEntity) -> Unit,
    onClose: () -> Unit,
    closeOnNavigate: Boolean = false,
    book: BookEntity,
    visual: String?,
    onVisual: (String?) -> Unit,
) {
    fun navigated() { if (closeOnNavigate) onClose() }
    when (panel) {
        Panel.HIGHLIGHTS -> HighlightsPanel(highlights, controller.currentHref,
            onGo = { controller.load(it.href, ReaderController.PendingScroll.Highlight(it.id)); navigated() },
            onEdit = onOpenHighlight)
        Panel.TOC -> TocPanel(pkg, controller.currentHref) { controller.load(it); navigated() }
        Panel.SEARCH -> SearchPanel(root, pkg) { hit, query ->
            controller.load(hit.href, ReaderController.PendingScroll.Find(query)); navigated()
        }
        Panel.VISUALS -> VisualsPanel(container, book.id, visual, onVisual) { h ->
            controller.load(h.href, ReaderController.PendingScroll.Highlight(h.id)); navigated()
        }
        Panel.NONE -> Unit
    }
}

/** Kapitel vor/zurück und Fortschritt */
@Composable
private fun ChapterBar(controller: ReaderController, pkg: EPUBPackage) {
    val index = pkg.spine.indexOfFirst { it.href == controller.currentHref }.coerceAtLeast(0)
    val progress = if (pkg.spine.isEmpty()) 0f else ((index + controller.progression) / pkg.spine.size).toFloat()
    ChapterBarView(
        label = "Abschnitt ${index + 1} von ${pkg.spine.size}",
        progress = progress,
        canBack = index > 0,
        canForward = index < pkg.spine.size - 1,
        onBack = { controller.load(pkg.spine[index - 1].href, ReaderController.PendingScroll.Progression(1.0)) },
        onForward = { controller.load(pkg.spine[index + 1].href) },
        modifier = Modifier.widthIn(max = 480.dp),
    )
}


/** Von unten einblenden (eigene Funktion, damit nicht die Row-Variante von AnimatedVisibility greift) */
@Composable
private fun SlideIn(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        content()
    }
}
