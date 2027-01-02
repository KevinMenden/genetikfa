package de.kevinmenden.genetikfa.ui.research

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.research.WebResearch
import de.kevinmenden.genetikfa.data.AiSettings
import de.kevinmenden.genetikfa.ui.SoftCard
import de.kevinmenden.genetikfa.ui.plan.NoteBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Knopf „Tiefer gehen“ für Themen und Visualisierungen */
@Composable
fun DeeperButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Outlined.TravelExplore, null, Modifier.padding(end = 8.dp))
        Text("Tiefer gehen (Websuche)")
    }
}

/**
 * „Tiefer gehen“: optionale eigene Frage, Suche nur auf vertrauenswürdigen Seiten, Antwort mit Quellen.
 * Die Antwort steht getrennt vom eingebauten Wissen und ist als „aus dem Netz, nicht geprüft“ gekennzeichnet.
 * [initial] nur für Vorschau und Screenshots.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeeperDialog(container: AppContainer, topic: String, onDismiss: () -> Unit, initial: WebResearch.Answer? = null) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val enabled = container.aiSettings.webSearch
    val hasKey = remember { initial != null || container.secrets.apiKey != null }
    var own by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var answer by remember { mutableStateOf(initial) }
    var note by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }

    fun search() {
        if (loading) return
        loading = true; error = null
        scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { container.ai.research(topic, own) }
                answer = r.answer; note = r.note; saved = false
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            } finally {
                loading = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(title = { Text("Tiefer gehen: $topic", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Schließen") } })
            },
        ) { p ->
            Column(Modifier.padding(p).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when {
                        !enabled -> Text("Die Websuche ist ausgeschaltet (Heute › Zahnrad › KI › Tiefer gehen).",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        !hasKey -> Text("Für die Websuche braucht die App einen OpenRouter-Schlüssel (Heute › Zahnrad › KI).",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> {
                            Text("Sucht nur auf vertrauenswürdigen Seiten: " +
                                container.knowledge.trustedSites.sites.joinToString(", ") { it.name.substringBefore(" (") } + ".",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(own, { own = it }, Modifier.fillMaxWidth(), enabled = !loading,
                                label = { Text("Was genau? (optional)") },
                                placeholder = { Text("z. B. aktuelle Leitlinie, Penetranz, Therapie") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { search() }),
                                supportingText = { Text("Gesendet werden nur das Thema und diese Frage, nie Buchtext. Etwa 1 bis 3 Cent.") })
                            FilledTonalButton(onClick = { search() }, enabled = !loading) {
                                Icon(Icons.Outlined.TravelExplore, null, Modifier.padding(end = 8.dp))
                                Text(if (answer == null) "Im Netz suchen" else "Neu suchen")
                            }
                            if (loading) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                Text("Suche läuft, das dauert meist 10 bis 30 Sekunden …", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    answer?.let { a ->
                        AnswerCard(a, note)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(enabled = !saved, onClick = {
                                scope.launch {
                                    container.actions.saveCard(null, "Tiefer gehen: ${a.question}", a.asText(), null, null)
                                    saved = true
                                    snackbar.showSnackbar("Als Karteikarte gespeichert. Du kannst sie unter Karten bearbeiten.")
                                }
                            }) {
                                Icon(Icons.Outlined.Style, null, Modifier.padding(end = 8.dp))
                                Text(if (saved) "Gespeichert" else "Als Karteikarte speichern")
                            }
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(a.asText()))
                                scope.launch { snackbar.showSnackbar("Kopiert, z. B. für die eigene Notiz.") }
                            }) {
                                Icon(Icons.Outlined.ContentCopy, null, Modifier.padding(end = 8.dp))
                                Text("Text kopieren")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnswerCard(a: WebResearch.Answer, note: String?) {
    val uri = LocalUriHandler.current
    SoftCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Public, null, tint = MaterialTheme.colorScheme.tertiary)
            Text("Aus dem Netz, nicht geprüft", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
        }
        Text(a.question, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        NoteBody(a.summary)
        HorizontalDivider()
        Text("Quellen", style = MaterialTheme.typography.titleSmall)
        a.sources.forEach { s ->
            Row(Modifier.fillMaxWidth().clickable { runCatching { uri.openUri(s.url) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(s.site + " · " + s.url.removePrefix("https://").removePrefix("www."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Öffnen", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
            }
        }
        val meta = listOfNotNull(
            if (a.searches == 1) "1 Suche" else "${a.searches} Suchen",
            AiSettings.formatUsd(a.cost) + if (a.costEstimated) " (geschätzt)" else "",
            a.model,
            if (a.rejected > 0) "${a.rejected} Link${if (a.rejected == 1) "" else "s"} auf andere Seiten verworfen" else null,
        ).joinToString(" · ")
        Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
        Text("KI-Zusammenfassung von Webseiten. Vor dem Lernen an der Quelle prüfen; ersetzt keine Leitlinie.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}
