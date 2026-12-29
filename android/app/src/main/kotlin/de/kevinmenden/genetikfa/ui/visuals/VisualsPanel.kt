package de.kevinmenden.genetikfa.ui.visuals

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.data.HighlightEntity

/** Seitenfenster im Reader: Visualisierungen neben dem Buch. Zum Buch gehörende stehen oben. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualsPanel(
    container: AppContainer,
    bookId: String,
    selected: String?,
    onSelect: (String?) -> Unit,
    onOpenPassage: (HighlightEntity) -> Unit,
) {
    val all by remember { container.db.visuals().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val forBook by remember(bookId) { container.db.visuals().observeForBook(bookId) }.collectAsStateWithLifecycle(emptyList())
    val entries = remember(all, forBook) {
        val ids = forBook.map { it.id }.toSet()
        visualEntries(forBook + all.filter { it.id !in ids })
    }
    var creating by rememberSaveable { mutableStateOf(false) }
    val item = VisualItem.of(selected)
    if (item != null) {
        VisualDetail(container, item, bookId = bookId, onBack = { onSelect(null) }, onSelect = { onSelect(it?.key) },
            onOpenPassage = onOpenPassage)
    } else {
        Scaffold(containerColor = Color.Transparent, topBar = {
            TopAppBar(title = { Text("Visualisierungen") }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                actions = { IconButton(onClick = { creating = true }) { Icon(Icons.Outlined.AutoAwesome, "Mit KI erstellen") } })
        }) { p ->
            Gallery(entries, selected, Modifier.padding(p)) { onSelect(it.item.key) }
        }
    }
    if (creating) VisualCreateDialog(container, bookId = bookId, onDismiss = { creating = false }) {
        creating = false
        onSelect(VisualItem.Saved(it.id).key)
    }
}
