package de.kevinmenden.genetikfa.ui.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.data.CardEntity
import de.kevinmenden.genetikfa.data.HighlightEntity
import de.kevinmenden.genetikfa.ui.Quote
import de.kevinmenden.genetikfa.ui.theme.HighlightColors
import kotlinx.coroutines.launch

/** Was bearbeitet wird: neue Karte (optional aus einer Markierung) oder vorhandene Karte */
data class CardDraft(val card: CardEntity? = null, val highlight: HighlightEntity? = null) {
    val bookId: String? get() = card?.bookId ?: highlight?.bookId
    val highlightId: String? get() = card?.highlightId ?: highlight?.id
}

/** Karte anlegen oder bearbeiten. Aus einer Markierung: Rückseite ist das Zitat, die Frage schreibt man selbst. */
@Composable
fun CardEditor(container: AppContainer, draft: CardDraft, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var front by remember { mutableStateOf(draft.card?.front ?: "") }
    var back by remember { mutableStateOf(draft.card?.back ?: draft.highlight?.quote ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (draft.card == null) "Neue Karte" else "Karte bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                draft.highlight?.let { Quote(it.quote, HighlightColors.of(it.color), maxLines = 4) }
                draft.card?.let { container.knowledge.starterCards.entry(it.id) }?.let { e ->
                    Text("Fertige Karte zum Thema „${container.knowledge.knowledge.topics.topics.firstOrNull { it.id == e.deck.topic }?.title ?: e.deck.topic}“" +
                        (if (e.isDraft) ", Entwurf (noch nicht fachlich geprüft)." else "."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(front, { front = it }, Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    label = { Text("Frage (Vorderseite)") })
                OutlinedTextField(back, { back = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    label = { Text("Antwort (Rückseite)") })
                if (draft.card != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Karte löschen", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = front.isNotBlank() && back.isNotBlank(), onClick = {
                scope.launch {
                    container.actions.saveCard(draft.card, front, back, draft.bookId, draft.highlightId)
                    onDismiss()
                }
            }) { Text("Sichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Karte löschen?") },
            text = { Text("Die Karte und ihr Lernstand werden entfernt. Der Lernverlauf bleibt in der Statistik.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { draft.card?.let { container.actions.deleteCard(it) }; confirmDelete = false; onDismiss() }
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}
