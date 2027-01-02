package de.kevinmenden.genetikfa.ui.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.data.AiSettings
import de.kevinmenden.genetikfa.ui.CardTitle
import de.kevinmenden.genetikfa.ui.SoftCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** KI über OpenRouter: Schlüssel, Modell, Monatslimit und Kosten */
@Composable
fun AiSettingsCard(container: AppContainer, onMessage: (String) -> Unit) {
    val settings = container.aiSettings
    var hasKey by remember { mutableStateOf(container.secrets.apiKey != null) }
    var keyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(settings.model) }
    var limit by remember { mutableStateOf(settings.monthlyLimit.toString().removeSuffix(".0")) }
    var useKnowledge by remember { mutableStateOf(settings.useKnowledge) }
    var caseAi by remember { mutableStateOf(settings.caseAi) }
    var webSearch by remember { mutableStateOf(settings.webSearch) }
    val ledger = remember { settings.ledger }

    SoftCard(Modifier.fillMaxWidth()) {
        CardTitle("KI (OpenRouter)", Icons.Outlined.AutoAwesome)
        Text("Die KI wählt einen Baustein und füllt ihn aus; die App zeichnet und prüft selbst. Gesendet werden nur das Thema und " +
            "passendes Referenzwissen aus der App, nie Buchtext.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (hasKey) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Schlüssel ist verschlüsselt gespeichert.", Modifier.weight(1f))
                OutlinedButton(onClick = { container.secrets.apiKey = null; hasKey = false; onMessage("Schlüssel entfernt.") }) { Text("Entfernen") }
            }
        } else {
            OutlinedTextField(keyInput, { keyInput = it.trim() }, Modifier.fillMaxWidth(), label = { Text("OpenRouter-Schlüssel") },
                singleLine = true, placeholder = { Text("sk-or-…") },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (showKey) "Verbergen" else "Zeigen")
                    }
                },
                supportingText = { Text("Bleibt auf dem Gerät (Android Keystore), nicht in Sicherungen oder Exporten.") })
            FilledTonalButton(enabled = keyInput.isNotEmpty(), onClick = {
                container.secrets.apiKey = keyInput; keyInput = ""; hasKey = container.secrets.apiKey != null
                onMessage(if (hasKey) "Schlüssel gespeichert." else "Speichern fehlgeschlagen.")
            }) { Text("Schlüssel speichern") }
        }
        OutlinedTextField(model, { model = it; if (it.isNotBlank()) settings.model = it }, Modifier.fillMaxWidth(),
            label = { Text("Modell") }, singleLine = true,
            supportingText = { Text("Jedes OpenRouter-Modell mit strukturierter Ausgabe. Standard: ${AiSettings.DEFAULT_MODEL}") })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiSettings.suggestedModels.forEach { m -> SuggestionChip(onClick = { model = m; settings.model = m }, label = { Text(m) }) }
        }
        OutlinedTextField(limit, { v ->
            limit = v
            v.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { settings.monthlyLimit = it }
        }, Modifier.fillMaxWidth(), label = { Text("Monatslimit in US-Dollar") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        val max = settings.monthlyLimit
        Text("Diesen Monat: ${AiSettings.formatUsd(ledger.total)} von ${AiSettings.formatUsd(max)}, ${ledger.requests} Anfragen")
        LinearProgressIndicator(progress = { (ledger.total / max).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Referenzwissen mitschicken")
                Text("Passende Themennotiz und Orphanet-Einträge, damit die KI weniger erfindet.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(useKnowledge, { useKnowledge = it; settings.useKnowledge = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("KI im Falltraining")
                Text("Neue Fälle zu einem Thema und kurze Rückmeldung zu freien Antworten. Gesendet werden Thema, Fall und deine Antwort.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(caseAi, { caseAi = it; settings.caseAi = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tiefer gehen (Websuche)")
                Text("Sucht zu einem Thema oder einer Visualisierung nur auf vertrauenswürdigen Seiten (NCBI, Orphanet, AWMF, GfH …). " +
                    "Etwa 1 bis 3 Cent je Suche. Gesendet werden Thema und deine Frage.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(webSearch, { webSearch = it; settings.webSearch = it })
        }
    }
}

/** Herkunft des eingebauten Referenzwissens (Orphanet verlangt die Nennung, CC BY 4.0) */
@Composable
fun KnowledgeAttribution(container: AppContainer) {
    val info by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val k = container.knowledge
                "Referenzwissen: ${k.topicCount} eigene Themen, ${k.diseaseCount} Erkrankungen aus Orphanet. " +
                    (k.orphanetAttribution ?: "Orphanet, CC BY 4.0.")
            }.getOrNull()
        }
    }
    if (info == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else Text(info!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
