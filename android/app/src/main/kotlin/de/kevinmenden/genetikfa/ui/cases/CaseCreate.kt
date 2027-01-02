package de.kevinmenden.genetikfa.ui.cases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import de.kevinmenden.genetikfa.data.AiSettings
import de.kevinmenden.genetikfa.data.CaseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Neuer Fall mit KI. Gesendet werden nur das Thema und passendes Referenzwissen, nie Buchtext.
 * Gespeichert wird der Fall nur, wenn die Prüfungen der App nichts finden.
 */
@Composable
fun CaseCreateDialog(container: AppContainer, onDismiss: () -> Unit, onCreated: (CaseSpec) -> Unit) {
    val scope = rememberCoroutineScope()
    var topic by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val settings = container.aiSettings
    val ledger = remember(busy) { settings.ledger }
    val hasKey = remember { container.secrets.apiKey != null }

    val match by produceState<Knowledge.Match?>(null, topic) {
        if (topic.isBlank() || !settings.useKnowledge) { value = null; return@produceState }
        delay(350)
        value = withContext(Dispatchers.Default) { runCatching { container.knowledge.knowledge.match(topic) }.getOrNull() }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Outlined.AutoAwesome, null) },
        title = { Text("Neuer Fall mit KI") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(topic, { if (it.length <= VisualGeneration.MAX_TOPIC_LENGTH) topic = it }, Modifier.fillMaxWidth(),
                    label = { Text("Thema") }, placeholder = { Text("z. B. Myotone Dystrophie Typ 1, Antizipation") },
                    enabled = !busy, minLines = 2,
                    supportingText = { Text("Nur ein Thema, kein Buchtext. ${topic.length}/${VisualGeneration.MAX_TOPIC_LENGTH}") })
                match?.let { m ->
                    if (m.topics.isEmpty() && m.diseases.isEmpty()) {
                        Text("Kein passendes Referenzwissen in der App; die KI schreibt aus eigenem Wissen.",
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
                    Spacer(Modifier.width(10.dp)); Text("Fall wird geschrieben und geprüft …")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("KI-Fälle sind nicht fachlich geprüft. Die App rechnet Stammbaum, Risiken, ACMG und Repeats selbst nach und " +
                    "verwirft Fälle, die nicht aufgehen.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && topic.isNotBlank() && hasKey, onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        val case = withContext(Dispatchers.IO) {
                            val r = container.ai.generateCase(topic)
                            val now = System.currentTimeMillis()
                            container.db.cases().upsert(CaseEntity(r.case.id, r.case.title, r.case.toJson(), now, now))
                            r.case
                        }
                        onCreated(case)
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
