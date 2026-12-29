package de.kevinmenden.genetikfa.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.ui.CardTitle
import de.kevinmenden.genetikfa.ui.SoftCard
import de.kevinmenden.genetikfa.ui.Tab
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val german = Locale.GERMANY

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(container: AppContainer, onOpenData: () -> Unit, onOpenTab: (Tab) -> Unit, onStartReview: () -> Unit,
                onOpenBook: (String) -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val startOfDay = remember { LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val db = container.db
    val dueCount by remember { db.cards().observeDueCount(now) }.collectAsStateWithLifecycle(0)
    val cards by remember { db.cards().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val highlights by remember { db.highlights().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val reviewedToday by remember { db.reviews().observeCountSince(startOfDay) }.collectAsStateWithLifecycle(0)
    val books by remember { db.books().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val exam = container.settings.examDate
    val daysLeft = maxOf(0, ChronoUnit.DAYS.between(LocalDate.now(), exam))

    Scaffold(topBar = {
        TopAppBar(title = { Text("Heute") }, actions = {
            IconButton(onClick = onOpenData) { Icon(Icons.Outlined.Settings, "Daten und Einstellungen") }
        })
    }) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(320.dp),
            modifier = Modifier.padding(padding).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", german)),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                SoftCard {
                    CardTitle("Facharztprüfung", Icons.Outlined.School)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$daysLeft", style = MaterialTheme.typography.displayMedium)
                        Spacer(Modifier.width(8.dp))
                        Text(if (daysLeft == 1L) "Tag" else "Tage", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Text("bis ${exam.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(german))}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                SoftCard {
                    CardTitle("Wiederholen", Icons.Outlined.Style)
                    if (cards.isEmpty()) {
                        Text("Noch keine Karteikarten. Markiere im Buch eine Stelle und mache eine Karte daraus.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(if (dueCount == 0) "Alles erledigt" else "$dueCount fällig", style = MaterialTheme.typography.headlineMedium)
                        Button(onClick = onStartReview) { Text(if (dueCount > 0) "Jetzt lernen" else "Lernen") }
                    }
                }
            }
            item {
                SoftCard {
                    CardTitle("Weiterlesen", Icons.Outlined.AutoStories)
                    val book = books.firstOrNull()
                    if (book == null) Text("Importiere ein EPUB in der Bibliothek.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        Text(book.title, style = MaterialTheme.typography.titleLarge)
                        book.author?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        FilledTonalButton(onClick = { onOpenBook(book.id) }) { Text("Weiterlesen") }
                    }
                }
            }
            item {
                SoftCard {
                    CardTitle("Lernstand", Icons.Outlined.BarChart)
                    Stat("Karteikarten", cards.size)
                    Stat("Markierungen", highlights.size)
                    Stat("Heute wiederholt", reviewedToday)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$value", style = MaterialTheme.typography.titleMedium)
    }
}
