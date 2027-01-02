package de.kevinmenden.genetikfa.ui.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.StudyExport
import de.kevinmenden.genetikfa.data.BackupService
import de.kevinmenden.genetikfa.ui.CardTitle
import de.kevinmenden.genetikfa.ui.SoftCard
import de.kevinmenden.genetikfa.ui.reports.ReportsScreen
import androidx.compose.material.icons.outlined.Flag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Daten und Einstellungen: Prüfungstermin, Export/Import, Sicherungen, Version. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataScreen(container: AppContainer, onDismiss: () -> Unit, initiallyShowReports: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var examDate by remember { mutableStateOf(container.settings.examDate) }
    var pickDate by remember { mutableStateOf(false) }
    var lastBackup by remember { mutableStateOf(container.backup.lastBackupDate) }
    var showReports by remember { mutableStateOf(initiallyShowReports) }
    val reports by remember { container.db.reports().observeAll() }.collectAsStateWithLifecycle(emptyList())

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val msg = runCatching {
                withContext(Dispatchers.IO) {
                    val json = container.study.export().toJson()
                    context.contentResolver.openOutputStream(uri)!!.use { it.write(json.toByteArray()) }
                }
            }.fold({ "Export gespeichert." }, { "Export fehlgeschlagen: ${it.message}" })
            snackbar.showSnackbar(msg)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val msg = runCatching {
                withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                    container.study.import(StudyExport.fromJson(text)).text
                }
            }.getOrElse { it.message ?: "Import fehlgeschlagen." }
            snackbar.showSnackbar(msg)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(title = { Text("Daten und Einstellungen") },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Schließen") } })
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { p ->
            Column(Modifier.padding(p).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SoftCard(Modifier.fillMaxWidth()) {
                        CardTitle("Prüfung", Icons.Outlined.School)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Termin", Modifier.weight(1f))
                            TextButton(onClick = { pickDate = true }) {
                                Text(examDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.GERMANY)))
                            }
                        }
                    }
                    SoftCard(Modifier.fillMaxWidth()) {
                        CardTitle("Export und Import", Icons.Outlined.SwapVert)
                        Text("Notizen, Markierungen, Karteikarten, Lernverlauf und Visualisierungen als Datei. Bücher sind nicht enthalten.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { exportLauncher.launch("GenetikFA-Export-${LocalDate.now()}.json") }) { Text("Exportieren") }
                            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Importieren") }
                        }
                        Text("Beim Import wird nichts gelöscht; vorhandene Einträge werden nur durch neuere ersetzt.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SoftCard(Modifier.fillMaxWidth()) {
                        CardTitle("Automatische Sicherung", Icons.Outlined.Backup)
                        Text("Einmal täglich in „${BackupService.PUBLIC_PATH.replace("Documents", "Dokumente")}“ (Dateien-App). Die letzten ${BackupService.KEEP} bleiben erhalten.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Letzte Sicherung: ${lastBackup ?: "noch keine"}")
                        FilledTonalButton(onClick = {
                            scope.launch {
                                val name = withContext(Dispatchers.IO) { container.backup.backup() }
                                lastBackup = container.backup.lastBackupDate
                                snackbar.showSnackbar(name?.let { "Gesichert: $it" } ?: "Noch nichts zu sichern.")
                            }
                        }) { Text("Jetzt sichern") }
                    }
                    SoftCard(Modifier.fillMaxWidth()) {
                        CardTitle("Fehlermeldungen", Icons.Outlined.Flag)
                        val open = reports.count { it.resolvedAt == null }
                        Text(if (reports.isEmpty()) "Noch keine. Stimmt auf einer Karte, in einer Themennotiz oder in einem Fall etwas nicht, " +
                                "tippe dort oben auf das Fähnchen."
                            else "$open offen, ${reports.size - open} erledigt. Die Liste lässt sich als Text teilen, zum Beispiel per Mail.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (reports.isNotEmpty()) FilledTonalButton(onClick = { showReports = true }) { Text("Liste öffnen") }
                    }
                    AiSettingsCard(container) { scope.launch { snackbar.showSnackbar(it) } }
                    SoftCard(Modifier.fillMaxWidth()) {
                        CardTitle("Über", Icons.Outlined.Info)
                        Text("GenetikFA ${container.appVersion}")
                        Text("Chromosomenbanden: ideogram.js (CC0), NCBI. KI-Inhalte können fachlich falsch sein, die Quelle wird immer angezeigt.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        KnowledgeAttribution(container)
                    }
                }
            }
        }
    }

    if (showReports) ReportsScreen(container) { showReports = false }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = examDate.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(onDismissRequest = { pickDate = false }, confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let {
                    examDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    container.settings.examDate = examDate
                }
                pickDate = false
            }) { Text("Übernehmen") }
        }, dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Abbrechen") } }) {
            DatePicker(state)
        }
    }
}
