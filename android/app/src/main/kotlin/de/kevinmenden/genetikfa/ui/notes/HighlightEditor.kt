package de.kevinmenden.genetikfa.ui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.ui.Quote
import de.kevinmenden.genetikfa.ui.cards.CardDraft
import de.kevinmenden.genetikfa.ui.cards.CardEditor
import de.kevinmenden.genetikfa.ui.ink.InkEditor
import de.kevinmenden.genetikfa.ui.ink.InkThumbnail
import de.kevinmenden.genetikfa.ui.theme.HighlightColors
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val highlightColorNames = listOf("yellow" to "Gelb", "green" to "Grün", "blue" to "Blau", "pink" to "Rosa")

/** Markierung bearbeiten: Farbe, Notiz, Handschrift, Karten, Löschen. Änderungen werden sofort gesichert. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HighlightEditor(
    container: AppContainer,
    highlightId: String,
    onDismiss: () -> Unit,
    onShowInBook: (() -> Unit)? = null,
    startWithInk: Boolean = false,
) {
    val h by remember(highlightId) { container.db.highlights().observe(highlightId) }.collectAsStateWithLifecycle(null)
    val cards by remember(highlightId) { container.db.cards().observeForHighlight(highlightId) }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var note by remember(highlightId) { mutableStateOf<String?>(null) }
    var showInk by remember { mutableStateOf(startWithInk) }
    var cardDraft by remember { mutableStateOf<CardDraft?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val current = h ?: return
    if (note == null) note = current.noteText

    // Notiz kurz nach dem Tippen sichern, und beim Schließen sicher
    LaunchedEffect(note) {
        val text = note ?: return@LaunchedEffect
        if (text == current.noteText) return@LaunchedEffect
        delay(600)
        container.actions.setNote(highlightId, text)
    }
    DisposableEffect(highlightId) {
        onDispose {
            val text = note
            if (text != null) scope.launch { withContext(NonCancellable) { container.actions.setNote(highlightId, text) } }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(current.chapterTitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Quote(current.quote, HighlightColors.of(current.color), maxLines = 8)

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((key, label) in highlightColorNames) {
                    val selected = current.color == key
                    Box(
                        Modifier.size(40.dp).border(
                            if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            CircleShape,
                        ).padding(5.dp).background(HighlightColors.of(key), CircleShape)
                            .clickable(onClickLabel = label) { scope.launch { container.actions.setColor(highlightId, key) } },
                    )
                }
            }

            OutlinedTextField(
                value = note ?: "", onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                label = { Text("Notiz") }, placeholder = { Text("Eigene Gedanken, Merksätze, Querverweise …") },
            )

            val ink = Ink.fromJson(current.strokesJson)
            if (ink != null && !ink.isEmpty) {
                InkThumbnail(ink, Modifier.widthIn(max = 420.dp).fillMaxWidth().clickable { showInk = true })
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { showInk = true }) {
                    Icon(Icons.Outlined.Draw, null); Text(if (ink == null) "  Handschrift" else "  Handschrift bearbeiten")
                }
                FilledTonalButton(onClick = { cardDraft = CardDraft(highlight = current) }) {
                    Icon(Icons.Outlined.Style, null); Text("  Karte erstellen")
                }
                onShowInBook?.let { show ->
                    OutlinedButton(onClick = show) { Icon(Icons.Outlined.MenuBook, null); Text("  Im Buch zeigen") }
                }
                OutlinedButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Text("  Löschen", color = MaterialTheme.colorScheme.error)
                }
            }

            if (cards.isNotEmpty()) {
                Text("Karten aus dieser Stelle", style = MaterialTheme.typography.titleSmall)
                for (c in cards) {
                    AssistChip(onClick = { cardDraft = CardDraft(card = c, highlight = current) }, label = { Text(c.front, maxLines = 1) })
                }
            }
        }
    }

    if (showInk) {
        InkEditor(
            initial = Ink.fromJson(current.strokesJson) ?: Ink(),
            quote = current.quote,
            quoteColor = HighlightColors.of(current.color),
            withFinger = container.settings.inkWithFinger,
            onWithFingerChange = { container.settings.inkWithFinger = it },
            onDone = { result ->
                showInk = false
                scope.launch { withContext(NonCancellable) { container.actions.setInk(highlightId, result) } }
            },
        )
    }

    cardDraft?.let { CardEditor(container, it) { cardDraft = null } }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Markierung löschen?") },
            text = { Text("Notiz und Handschrift dieser Stelle werden gelöscht. Karten daraus bleiben erhalten.") },
            confirmButton = {
                TextButton(onClick = {
                    note = null
                    confirmDelete = false
                    scope.launch { container.actions.deleteHighlight(highlightId); onDismiss() }
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}
