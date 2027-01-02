package de.kevinmenden.genetikfa.ui.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.cards.StarterCatalogue
import de.kevinmenden.genetikfa.core.cards.StarterDeck
import de.kevinmenden.genetikfa.ui.SoftCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Auswahl für „neue Karten pro Tag“ */
private val perDayOptions = listOf(5, 10, 20, 30)

/** „8 Karten“, „1 Karte“ */
fun cardsLabel(n: Int) = if (n == 1) "1 Karte" else "$n Karten"

/**
 * Fertige Karteikarten nach Thema: ansehen, einzeln oder alle hinzufügen. Hinzugefügte Karten sind danach
 * normale Karten (bearbeiten, löschen). Neue Karten kommen höchstens „pro Tag“ viele dran.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StarterCardsSheet(container: AppContainer, onDismiss: () -> Unit, initiallyOpen: String? = null) {
    val catalogue = container.knowledge.starterCards
    val topics = remember { container.knowledge.knowledge.topics }
    val titles = remember(topics) { topics.topics.associate { it.id to it.title } }
    val areaOf = remember(topics) { topics.topics.associate { it.id to it.area } }
    val cards by remember { container.db.cards().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val existing = remember(cards) { cards.map { it.id }.toSet() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var perDay by remember { mutableIntStateOf(container.settings.newCardsPerDay) }
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    var confirmAll by remember { mutableStateOf(false) }

    val allMissing = catalogue.decks.flatMap { catalogue.missing(it, existing) }
    val waitingNew = cards.count { it.phase == 0 }

    fun add(entries: List<StarterCatalogue.Entry>, what: String) = addWithUndo(container, scope, snackbar, entries, what)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(title = { Text("Fertige Karten") },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Schließen") } },
                    actions = {
                        if (allMissing.isNotEmpty()) Button(onClick = { confirmAll = true }, modifier = Modifier.padding(end = 12.dp)) {
                            Text("Alle hinzufügen (${allMissing.size})")
                        }
                    })
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { p ->
            LazyColumn(Modifier.padding(p).fillMaxWidth(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 48.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                item {
                    Column(Modifier.widthIn(max = 820.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${catalogue.cardCount} Karten zu ${catalogue.decks.size} Themen, geschrieben aus den eigenen Themennotizen. " +
                            "Alle sind Entwürfe und noch nicht fachlich geprüft. Hinzugefügte Karten kannst du wie eigene bearbeiten oder löschen.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Neue Karten pro Tag", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (n in perDayOptions) FilterChip(selected = perDay == n, onClick = {
                                perDay = n; container.settings.newCardsPerDay = n
                            }, label = { Text("$n") })
                        }
                        Text(paceText(perDay, waitingNew), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val byArea = catalogue.decks.groupBy { areaOf[it.topic] }
                for (area in topics.areas) {
                    val decks = byArea[area.id].orEmpty()
                    if (decks.isEmpty()) continue
                    item(key = "area-${area.id}") {
                        Text(area.title, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth().padding(top = 12.dp))
                    }
                    items(decks, key = { it.topic }) { deck ->
                        DeckRow(catalogue, deck, titles[deck.topic] ?: deck.topic, existing, expanded = open == deck.topic,
                            onToggle = { open = if (open == deck.topic) null else deck.topic },
                            onAdd = { add(catalogue.missing(deck, existing), titles[deck.topic] ?: deck.topic) })
                    }
                }
            }
        }
    }

    if (confirmAll) {
        val days = (allMissing.size + perDay - 1) / maxOf(1, perDay)
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("${allMissing.size} Karten hinzufügen?") },
            text = {
                Text("Die Karten kommen in der Reihenfolge der Themen als neue Karten dran, höchstens $perDay pro Tag. " +
                    "Bis jede einmal dran war, dauert es etwa $days Tage. Einzelne Themen hinzuzufügen geht auch, etwa das Thema des Tages.")
            },
            confirmButton = {
                TextButton(onClick = { confirmAll = false; add(allMissing, "alle Themen") }) { Text("Hinzufügen") }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Abbrechen") } },
        )
    }
}

/** Hinweis, wie lange die wartenden neuen Karten reichen */
private fun paceText(perDay: Int, waitingNew: Int): String =
    if (waitingNew == 0) "Höchstens so viele neue Karten kommen täglich zum Lernen dazu. Fällige Wiederholungen kommen immer dran."
    else {
        val days = (waitingNew + perDay - 1) / perDay
        "${cardsLabel(waitingNew).replace("Karte", "neue Karte")} ${if (waitingNew == 1) "wartet" else "warten"}. " +
            if (days <= 1) "Bei $perDay pro Tag kommen alle heute dran." else "Bei $perDay pro Tag sind sie in etwa $days Tagen alle einmal dran gewesen."
    }

/** Fügt hinzu und bietet „Rückgängig“ an (entfernt nur noch nicht gelernte Karten) */
fun addWithUndo(container: AppContainer, scope: CoroutineScope, snackbar: SnackbarHostState,
                entries: List<StarterCatalogue.Entry>, what: String) {
    scope.launch {
        val added = container.actions.addStarterCards(entries)
        if (added == 0) return@launch
        val r = snackbar.showSnackbar("${cardsLabel(added)} hinzugefügt ($what)", actionLabel = "Rückgängig",
            duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) container.actions.removeUnlearnedCards(entries.map { it.cardId })
    }
}

@Composable
private fun DeckRow(catalogue: StarterCatalogue, deck: StarterDeck, title: String, existing: Set<String>, expanded: Boolean,
                    onToggle: () -> Unit, onAdd: () -> Unit) {
    val entries = catalogue.entries(deck)
    val added = entries.count { it.cardId in existing }
    SoftCard(Modifier.widthIn(max = 820.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onToggle)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(cardsLabel(entries.size), when (added) {
                    0 -> null
                    entries.size -> "alle hinzugefügt"
                    else -> "$added hinzugefügt"
                }, if (deck.isDraft) "Entwurf" else "geprüft").joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (added < entries.size) FilledTonalButton(onClick = onAdd, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(if (added == 0) "Hinzufügen" else "${entries.size - added} weitere")
            } else Icon(Icons.Outlined.CheckCircle, "Alle hinzugefügt", tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp))
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (expanded) "Zuklappen" else "Karten ansehen")
        }
        if (expanded) {
            entries.forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.CheckCircle, null, Modifier.padding(top = 2.dp).size(18.dp),
                        tint = if (e.cardId in existing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.weight(1f)) {
                        Text(e.card.front, style = MaterialTheme.typography.bodyLarge)
                        Text(e.card.back, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
