package de.kevinmenden.genetikfa.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.Quote
import de.kevinmenden.genetikfa.ui.SoftCard
import de.kevinmenden.genetikfa.ui.ink.InkThumbnail
import de.kevinmenden.genetikfa.ui.reader.ReaderTarget
import de.kevinmenden.genetikfa.ui.theme.HighlightColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(container: AppContainer, onOpenReader: (ReaderTarget) -> Unit) {
    val highlights by remember { container.db.highlights().observeAll() }.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf<String?>(null) }
    Scaffold(topBar = { TopAppBar(title = { Text("Notizen") }) }) { padding ->
        if (highlights.isEmpty()) {
            EmptyState(Icons.Outlined.EditNote, "Noch keine Markierungen", "Markierte Stellen und Notizen aus dem Buch erscheinen hier.",
                Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            items(highlights, key = { it.id }) { h ->
                SoftCard(Modifier.widthIn(max = 820.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { editing = h.id }) {
                    Text(h.chapterTitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Quote(h.quote, HighlightColors.of(h.color), maxLines = 6)
                    if (h.noteText.isNotBlank()) Text(h.noteText, style = MaterialTheme.typography.bodyMedium)
                    Ink.fromJson(h.strokesJson)?.takeUnless { it.isEmpty }?.let { InkThumbnail(it, Modifier.widthIn(max = 360.dp).fillMaxWidth()) }
                }
            }
        }
    }
    editing?.let { id ->
        val h = highlights.firstOrNull { it.id == id }
        HighlightEditor(container, id, onDismiss = { editing = null },
            onShowInBook = h?.let { { editing = null; onOpenReader(ReaderTarget(it.bookId, it.id)) } })
    }
}
