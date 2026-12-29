package de.kevinmenden.genetikfa.ui.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.CardPhase
import de.kevinmenden.genetikfa.core.IntervalFormatter
import de.kevinmenden.genetikfa.data.memory
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.SoftCard
import java.time.Instant

/** Karten nach Herkunft filtern (statt eigener Stapel) */
private enum class Filter(val label: String) { ALL("Alle"), DUE("Fällig"), BOOK("Aus dem Buch"), OWN("Eigene"), VISUAL("Visualisierungen") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(container: AppContainer, onStartReview: () -> Unit) {
    val cards by remember { container.db.cards().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val highlights by remember { container.db.highlights().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val now = remember { Instant.now() }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var editing by remember { mutableStateOf<CardDraft?>(null) }
    val dueCount = cards.count { it.due <= now.toEpochMilli() }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Karten") }, actions = {
                Button(onClick = onStartReview, enabled = cards.isNotEmpty(), modifier = Modifier.padding(end = 12.dp)) {
                    Icon(Icons.Outlined.PlayArrow, null); Text(" Lernen" + if (dueCount > 0) " ($dueCount)" else "")
                }
            })
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { editing = CardDraft() }, icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("Neue Karte") })
        },
    ) { padding ->
        if (cards.isEmpty()) {
            EmptyState(Icons.Outlined.Style, "Noch keine Karten",
                "Markiere im Buch eine Stelle und tippe „Karte“, oder lege hier eine eigene Karte an.", Modifier.padding(padding))
            return@Scaffold
        }
        val shown = cards.filter {
            when (filter) {
                Filter.ALL -> true
                Filter.DUE -> it.due <= now.toEpochMilli()
                Filter.BOOK -> it.highlightId != null
                Filter.OWN -> it.highlightId == null && it.visualId == null
                Filter.VISUAL -> it.visualId != null
            }
        }
        LazyColumn(Modifier.padding(padding).fillMaxWidth(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                Row(Modifier.widthIn(max = 820.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in Filter.entries) FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }
            items(shown, key = { it.id }) { card ->
                val m = card.memory
                SoftCard(Modifier.widthIn(max = 820.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable {
                    editing = CardDraft(card = card, highlight = highlights.firstOrNull { it.id == card.highlightId })
                }) {
                    Text(card.front, style = MaterialTheme.typography.titleMedium)
                    Text(card.back, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val due = if (!m.due.isAfter(now)) "fällig" else "in " + IntervalFormatter.short(now, m.due)
                        AssistChip(onClick = {}, label = { Text(due) })
                        AssistChip(onClick = {}, label = { Text(phaseLabel(m.phase)) })
                    }
                }
            }
        }
    }
    editing?.let { CardEditor(container, it) { editing = null } }
}

private fun phaseLabel(p: CardPhase) = when (p) {
    CardPhase.NEW -> "neu"
    CardPhase.LEARNING -> "in Lernphase"
    CardPhase.REVIEW -> "Wiederholung"
    CardPhase.RELEARNING -> "neu lernen"
}
