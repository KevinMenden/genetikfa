package de.kevinmenden.genetikfa.ui.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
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
import de.kevinmenden.genetikfa.core.CardPhase
import de.kevinmenden.genetikfa.core.IntervalFormatter
import de.kevinmenden.genetikfa.data.memory
import de.kevinmenden.genetikfa.ui.EmptyState
import de.kevinmenden.genetikfa.ui.SoftCard
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(container: AppContainer) {
    val cards by remember { container.db.cards().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val now = remember { Instant.now() }
    Scaffold(topBar = { TopAppBar(title = { Text("Karten") }) }) { padding ->
        if (cards.isEmpty()) {
            EmptyState(Icons.Outlined.Style, "Noch keine Karten", "Karten entstehen aus Markierungen im Buch oder aus Visualisierungen.",
                Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            items(cards, key = { it.id }) { card ->
                val m = card.memory
                SoftCard(Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
                    Text(card.front, style = MaterialTheme.typography.titleMedium)
                    Text(card.back, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val due = if (!m.due.isAfter(now)) "fällig" else "in " + IntervalFormatter.short(now, m.due)
                        AssistChip(onClick = {}, label = { Text(due) })
                        AssistChip(onClick = {}, label = { Text(phaseLabel(m.phase)) })
                    }
                }
            }
        }
    }
}

private fun phaseLabel(p: CardPhase) = when (p) {
    CardPhase.NEW -> "neu"
    CardPhase.LEARNING -> "in Lernphase"
    CardPhase.REVIEW -> "Wiederholung"
    CardPhase.RELEARNING -> "neu lernen"
}

