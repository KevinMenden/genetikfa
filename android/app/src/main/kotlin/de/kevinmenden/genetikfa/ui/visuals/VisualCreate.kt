package de.kevinmenden.genetikfa.ui.visuals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.Knowledge
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import de.kevinmenden.genetikfa.data.AiSettings
import de.kevinmenden.genetikfa.data.HighlightEntity
import de.kevinmenden.genetikfa.data.VisualEntity
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Thema eingeben, Baustein wählen, KI erzeugen lassen. Gesendet werden nur das Thema und passendes
 * Referenzwissen aus der App (Themennotiz, Orphanet), nie Buchtext.
 */
@Composable
fun VisualCreateDialog(
    container: AppContainer,
    bookId: String? = null,
    highlight: HighlightEntity? = null,
    onDismiss: () -> Unit,
    onCreated: (VisualEntity) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var topic by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(VisualGeneration.Kind.AUTOMATIC) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val settings = container.aiSettings
    val ledger = remember(busy) { settings.ledger }
    val hasKey = remember { container.secrets.apiKey != null }

    // Welches Referenzwissen passt? (verzögert, Daten werden beim ersten Mal geladen)
    val match by produceState<Knowledge.Match?>(null, topic) {
        if (topic.isBlank() || !settings.useKnowledge) { value = null; return@produceState }
        delay(350)
        value = withContext(Dispatchers.Default) { runCatching { container.knowledge.knowledge.match(topic) }.getOrNull() }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Outlined.AutoAwesome, null) },
        title = { Text("Visualisierung mit KI") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(topic, { if (it.length <= VisualGeneration.MAX_TOPIC_LENGTH) topic = it }, Modifier.fillMaxWidth(),
                    label = { Text("Thema") }, placeholder = { Text("z. B. Bayes bei Duchenne, Konduktorin mit gesundem Sohn") },
                    enabled = !busy, minLines = 2,
                    supportingText = { Text("Nur ein Thema, kein Buchtext. ${topic.length}/${VisualGeneration.MAX_TOPIC_LENGTH}") })
                Text("Baustein", style = MaterialTheme.typography.labelLarge)
                var open by remember { mutableStateOf(false) }
                Box {
                    FilterChip(true, { open = true }, label = { Text(kind.label) }, enabled = !busy,
                        leadingIcon = { Icon(VisualStyle.icon(kind.raw), null, Modifier.size(18.dp)) })
                    DropdownMenu(open, { open = false }) {
                        VisualGeneration.Kind.entries.forEach { k ->
                            DropdownMenuItem(text = { Text(k.label) }, leadingIcon = { Icon(VisualStyle.icon(k.raw), null) },
                                onClick = { kind = k; open = false })
                        }
                    }
                }
                match?.let { m ->
                    if (m.topics.isEmpty() && m.diseases.isEmpty()) {
                        Text("Kein passendes Referenzwissen in der App; die KI antwortet aus eigenem Wissen.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.AutoMirrored.Outlined.MenuBook, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Referenzwissen wird mitgeschickt: " + (m.topics.map { it.title } + m.diseases.map { "${it.nameDe} (Orphanet)" })
                            .take(5).joinToString(", "), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Modell: ${settings.model} · diesen Monat ${AiSettings.formatUsd(ledger.total)} von ${AiSettings.formatUsd(settings.monthlyLimit)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!hasKey) Text("Noch kein OpenRouter-Schlüssel hinterlegt: Heute › Zahnrad › KI.", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
                if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp)); Text("Wird erstellt und geprüft …")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("KI-Antworten können fachlich falsch sein. Die App prüft Rechnungen selbst und zeigt die Herkunft immer an.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && topic.isNotBlank() && hasKey, onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        val r = withContext(Dispatchers.IO) { container.ai.generate(topic, kind) }
                        val v = container.actions.saveVisual(r.spec, bookId = highlight?.bookId ?: bookId, highlightId = highlight?.id)
                        onCreated(v)
                    } catch (e: Exception) {
                        error = e.message ?: e.toString()
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Erstellen") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Abbrechen") } },
    )
}
