package de.kevinmenden.genetikfa.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.data.BookEntity
import de.kevinmenden.genetikfa.ui.EmptyState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(container: AppContainer) {
    val books by remember { container.db.books().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val msg = runCatching { withContext(Dispatchers.IO) { container.books.import(uri) } }
                .fold({ "„${it.title}“ importiert." }, { it.message ?: "Import fehlgeschlagen." })
            snackbar.showSnackbar(msg)
        }
    }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Bibliothek") }) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { picker.launch(arrayOf("application/epub+zip", "application/octet-stream")) },
                icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("EPUB importieren") })
        },
    ) { padding ->
        if (books.isEmpty()) {
            EmptyState(Icons.Outlined.MenuBook, "Noch keine Bücher", "Importiere ein DRM-freies EPUB. Es bleibt nur auf diesem Gerät.",
                Modifier.padding(padding))
        } else {
            LazyVerticalGrid(GridCells.Adaptive(180.dp), Modifier.padding(padding), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                items(books, key = { it.id }) { book ->
                    BookTile(book) { scope.launch { snackbar.showSnackbar("Der Reader kommt mit dem nächsten Update.") } }
                }
            }
        }
    }
}

@Composable
private fun BookTile(book: BookEntity, onClick: () -> Unit) {
    // Einfarbiger Umschlag mit Titel; Farbton aus dem Titel, damit jedes Buch gleich bleibt
    val hue = ((book.title.hashCode() and 0x7FFFFFFF) % 360).toFloat()
    val cover = Brush.verticalGradient(listOf(Color.hsv(hue, 0.35f, 0.75f), Color.hsv(hue, 0.55f, 0.42f)))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().aspectRatio(0.7f)) {
            Box(Modifier.fillMaxSize().background(cover), contentAlignment = Alignment.BottomStart) {
                Text(book.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 4,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(14.dp))
            }
        }
        Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        book.author?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
