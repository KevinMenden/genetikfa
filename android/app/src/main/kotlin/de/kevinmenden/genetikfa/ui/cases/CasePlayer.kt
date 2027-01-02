package de.kevinmenden.genetikfa.ui.cases

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.core.reports.ErrorReports
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.ui.reports.ReportButton
import de.kevinmenden.genetikfa.ui.reports.ReportTarget
import de.kevinmenden.genetikfa.core.StudyExport
import de.kevinmenden.genetikfa.core.cases.CaseAnswer
import de.kevinmenden.genetikfa.core.cases.CaseChecker
import de.kevinmenden.genetikfa.core.cases.CaseGeneration
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.cases.CaseStep
import de.kevinmenden.genetikfa.core.cases.CaseTask
import de.kevinmenden.genetikfa.core.cases.DiagnosticTest
import de.kevinmenden.genetikfa.core.cases.Grade
import de.kevinmenden.genetikfa.core.cases.StepResult
import de.kevinmenden.genetikfa.core.newId
import de.kevinmenden.genetikfa.core.visuals.InheritanceMode
import de.kevinmenden.genetikfa.core.visuals.RepeatRanges
import de.kevinmenden.genetikfa.data.CaseAttemptEntity
import de.kevinmenden.genetikfa.data.CaseSteps
import de.kevinmenden.genetikfa.ui.SoftCard
import de.kevinmenden.genetikfa.ui.visuals.render.StatusIcon
import de.kevinmenden.genetikfa.ui.visuals.render.VisualRenderer
import de.kevinmenden.genetikfa.ui.visuals.render.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ein Fall zum Durcharbeiten. Links die Fallakte (wächst mit jedem Schritt), rechts der aktuelle Schritt.
 * Nach jedem Schritt wird der Durchgang gespeichert; ein unfertiger Durchgang wird fortgesetzt.
 * Im Prüfungsmodus gibt es keine Auflösung, Erklärung oder Themennotiz unterwegs, alles kommt erst am Ende.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CasePlayer(container: AppContainer, case: CaseSpec, latest: CaseAttemptEntity?, onBack: (() -> Unit)? = null,
               initialExam: Boolean = false, onDeleted: () -> Unit = {}) {
    var attemptId by remember { mutableStateOf(latest?.id ?: newId()) }
    var startedAt by remember { mutableLongStateOf(latest?.startedAt ?: System.currentTimeMillis()) }
    var finishedAt by remember { mutableStateOf(latest?.finishedAt) }
    val records = remember {
        mutableStateListOf<StudyExport.CaseStepRecord>().apply {
            addAll(latest?.let { CaseSteps.decode(it.stepsJson) }.orEmpty().take(case.steps.size))
        }
    }
    var showNote by remember { mutableStateOf(false) }
    // Ein Durchgang mit offenen Checklisten stammt aus dem Prüfungsmodus
    var exam by rememberSaveable(case.id) { mutableStateOf(initialExam || records.any { it.grade == Grade.OPEN }) }
    val scope = rememberCoroutineScope()
    val current = records.size
    val finished = current >= case.steps.size
    // Aufgelöst-Zustand des aktuellen Schritts (für die Fallakte: Lösung im Stammbaum erst nach dem Auflösen)
    var revealedCurrent by remember { mutableStateOf(false) }

    fun save(done: Boolean) {
        if (done && finishedAt == null) finishedAt = System.currentTimeMillis()
        val entity = CaseAttemptEntity(attemptId, case.id, CaseSteps.encode(records.toList()), startedAt,
            if (done) finishedAt else null, System.currentTimeMillis())
        scope.launch { withContext(Dispatchers.IO) { container.db.cases().upsertAttempt(entity) } }
    }

    fun restart() {
        attemptId = newId()
        startedAt = System.currentTimeMillis()
        finishedAt = null
        records.clear()
        revealedCurrent = false
    }

    val note = remember(case.topic) { case.topic?.let { container.knowledge.knowledge.note(it) } }
    val own = remember(case.id) { container.knowledge.cases.none { it.id == case.id } }
    var confirmDelete by remember { mutableStateOf(false) }
    val feedback: (suspend (Int, String) -> String)? = if (container.aiSettings.caseAi && container.secrets.apiKey != null) {
        { index, answer -> withContext(Dispatchers.IO) { container.ai.caseFeedback(case, index, answer) } }
    } else null

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text(case.title, style = MaterialTheme.typography.titleLarge)
                    Text(listOfNotNull(if (exam) "Prüfungsmodus" else null,
                        when (case.status) {
                            "geprueft" -> "Geprüfter Fall"
                            CaseGeneration.STATUS -> "KI-Fall, nicht geprüft"
                            else -> "Entwurf, noch nicht fachlich geprüft"
                        },
                        "erfunden").joinToString(" · "), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") } },
            actions = {
                if (current == 0) IconToggleButton(exam, { exam = it }) {
                    Icon(Icons.Outlined.Quiz, if (exam) "Prüfungsmodus aus" else "Prüfungsmodus an")
                }
                if (note != null && (!exam || finished)) IconButton(onClick = { showNote = true }) { Icon(Icons.AutoMirrored.Outlined.MenuBook, "Themennotiz") }
                val step = current.takeIf { it < case.steps.size }
                ReportButton(container, ReportTarget(ReportKind.CASE, case.id, case.topic, case.title,
                    step?.let { "Schritt ${it + 1} (${case.steps[it].stage.label}): ${case.steps[it].question}" } ?: "",
                    ErrorReports.caseSource(case.id, builtIn = !own, step = step)))
                if (current > 0) IconButton(onClick = { restart() }) { Icon(Icons.Outlined.Replay, "Neu beginnen") }
                if (own) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Fall löschen") }
            },
        )
    }) { p ->
        Column(Modifier.padding(p).fillMaxSize()) {
            LinearProgressIndicator(progress = { current.toFloat() / case.steps.size }, modifier = Modifier.fillMaxWidth())
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 720.dp
                val stepPanel: @Composable (Modifier) -> Unit = { m ->
                    if (finished) Summary(case, records, exam, m, onRestart = { restart() },
                        onNote = if (note != null) ({ showNote = true }) else null,
                        onRate = { i, r -> records[i] = r; save(done = true) })
                    else key(attemptId, current) {
                        StepPanel(case, current, exam, m, feedback, onReveal = { revealedCurrent = true }) { record ->
                            records.add(record)
                            revealedCurrent = false
                            save(done = records.size >= case.steps.size)
                        }
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        Dossier(case, current, revealedCurrent || finished, Modifier.weight(0.5f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp))
                        VerticalDivider()
                        stepPanel(Modifier.weight(0.5f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp))
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Dossier(case, current, revealedCurrent || finished, Modifier.fillMaxWidth())
                        stepPanel(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    if (showNote && note != null) NoteDialog(note) { showNote = false }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("Fall löschen?") },
        text = { Text("Der Fall verschwindet aus der Liste. Deine Durchgänge bleiben gespeichert und im Export enthalten.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch { withContext(Dispatchers.IO) { container.db.cases().delete(case.id) }; onDeleted() }
            }) { Text("Löschen") }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } })
}

/** Fallakte: alle bisherigen Angaben und Befunde */
@Composable
private fun Dossier(case: CaseSpec, current: Int, revealed: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Fallakte", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        val last = minOf(current, case.steps.size - 1)
        for (i in 0..last) {
            val step = case.steps[i]
            if (step.info.isBlank() && step.visual == null) continue
            SoftCard(Modifier.fillMaxWidth()) {
                Text(step.stage.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (step.info.isNotBlank()) Text(step.info, style = MaterialTheme.typography.bodyLarge)
                step.visual?.let { v ->
                    Text(v.title, style = MaterialTheme.typography.titleSmall)
                    VisualRenderer(v.content, hideAnswers = i == current && !revealed)
                }
            }
        }
    }
}

/** Der aktuelle Schritt: Frage, Antwort, Auflösung */
@Composable
private fun StepPanel(case: CaseSpec, index: Int, exam: Boolean, modifier: Modifier, feedback: (suspend (Int, String) -> String)?,
                      onReveal: () -> Unit,
                      onNext: (StudyExport.CaseStepRecord) -> Unit) {
    val step = case.steps[index]
    var text by remember { mutableStateOf("") }
    var ticked by remember { mutableStateOf(setOf<Int>()) }
    var modes by remember { mutableStateOf(setOf<InheritanceMode>()) }
    var picks by remember { mutableStateOf(setOf<Int>()) }
    var tests by remember { mutableStateOf(setOf<String>()) }
    var acmgClass by remember { mutableStateOf(0) }
    var risk by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf<RepeatRanges.Category?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var aiText by remember { mutableStateOf<String?>(null) }
    var aiBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun answer(): CaseAnswer = when (step.task) {
        is CaseTask.Checklist -> CaseAnswer.Text(text, ticked)
        is CaseTask.Inheritance -> CaseAnswer.Modes(modes)
        is CaseTask.Choice -> CaseAnswer.Choices(picks)
        is CaseTask.Tests -> CaseAnswer.Tests(tests)
        is CaseTask.Acmg -> CaseAnswer.AcmgClass(acmgClass)
        is CaseTask.Risk -> CaseAnswer.Risk(risk)
        is CaseTask.RepeatCategory -> repeat?.let { CaseAnswer.Repeat(it) } ?: CaseAnswer.Text("")
        is CaseTask.Unsupported -> CaseAnswer.Text("")
    }
    val result: StepResult? = if (revealed) CaseChecker.check(case, index, answer()) else null
    val canReveal = when (val t = step.task) {
        is CaseTask.Checklist -> true
        is CaseTask.Inheritance -> modes.isNotEmpty()
        is CaseTask.Choice -> picks.isNotEmpty() || t.options.isEmpty()
        is CaseTask.Tests -> tests.isNotEmpty()
        is CaseTask.Acmg -> acmgClass in 1..5
        is CaseTask.Risk -> risk.isNotBlank()
        is CaseTask.RepeatCategory -> repeat != null
        is CaseTask.Unsupported -> true
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (exam && index == 0) ExamHint()
        Text("Schritt ${index + 1} von ${case.steps.size} · ${step.stage.label}", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        Text(step.question, style = MaterialTheme.typography.headlineSmall)

        when (val t = step.task) {
            is CaseTask.Checklist -> {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), enabled = !revealed, minLines = 3,
                    label = { Text("Deine Antwort (Stichpunkte)") })
                if (revealed) {
                    Text("Was hast du genannt? Abhaken:", style = MaterialTheme.typography.titleSmall)
                    t.points.forEachIndexed { i, point ->
                        Row(Modifier.fillMaxWidth().clickable { ticked = if (i in ticked) ticked - i else ticked + i },
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i in ticked, { ticked = if (it) ticked + i else ticked - i })
                            Text(point, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            is CaseTask.Inheritance -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InheritanceMode.entries.forEach { m ->
                    FilterChip(m in modes, { if (!revealed) modes = if (m in modes) modes - m else modes + m }, label = { Text(m.label) })
                }
            }
            is CaseTask.Choice -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (t.multiple) Text("Mehrere Antworten richtig", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                t.options.forEachIndexed { i, o ->
                    val picked = i in picks
                    val tint = when {
                        !revealed -> null
                        o.correct -> Grade.RIGHT.color()
                        picked -> Grade.WRONG.color()
                        else -> null
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(tint?.copy(alpha = 0.12f) ?: MaterialTheme.colorScheme.surface)
                        .clickable(enabled = !revealed) { picks = if (t.multiple) (if (picked) picks - i else picks + i) else setOf(i) }
                        .padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (t.multiple) Checkbox(picked, null) else RadioButton(picked, null)
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(o.text, style = MaterialTheme.typography.bodyLarge)
                            if (revealed && o.note != null) Text(o.note!!, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            is CaseTask.Tests -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DiagnosticTest.entries.forEach { d ->
                    FilterChip(d.id in tests, { if (!revealed) tests = if (d.id in tests) tests - d.id else tests + d.id }, label = { Text(d.label) })
                }
            }
            is CaseTask.Acmg -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { c -> FilterChip(acmgClass == c, { if (!revealed) acmgClass = c }, label = { Text("Klasse $c") }) }
            }
            is CaseTask.Risk -> OutlinedTextField(risk, { risk = it }, Modifier.fillMaxWidth(), enabled = !revealed, singleLine = true,
                label = { Text(t.label) }, placeholder = { Text("z. B. 1/4 oder 25 %") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
            is CaseTask.RepeatCategory -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatRanges.Category.entries.forEach { c -> FilterChip(repeat == c, { if (!revealed) repeat = c }, label = { Text(c.label) }) }
            }
            is CaseTask.Unsupported -> Text("Diese Aufgabe stammt aus einer neueren App-Version.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (exam) {
            Button(onClick = {
                val a = answer()
                onNext(if (step.task is CaseTask.Checklist) StudyExport.CaseStepRecord(index, Grade.OPEN, 0.0, text.trim())
                else CaseChecker.check(case, index, a).let { r -> StudyExport.CaseStepRecord(index, r.grade.json, r.score, describe(step.task, a)) })
            }, enabled = canReveal) { Text(if (index + 1 >= case.steps.size) "Abgeben und auswerten" else "Antwort abgeben") }
        } else if (!revealed) {
            Button(onClick = { revealed = true; onReveal() }, enabled = canReveal) { Text("Auflösen") }
        } else if (result != null) {
            ResultCard(step, result)
            if (feedback != null && step.task is CaseTask.Checklist && text.isNotBlank()) {
                when {
                    aiText != null -> SoftCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Rückmeldung der KI", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(aiText!!, style = MaterialTheme.typography.bodyMedium)
                        Text("KI-Antwort, kann fachlich falsch sein.", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline)
                    }
                    aiBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp)); Text("KI liest deine Antwort …")
                    }
                    else -> OutlinedButton(onClick = {
                        aiBusy = true
                        scope.launch {
                            aiText = try { feedback(index, text) } catch (e: Exception) { e.message ?: e.toString() }
                            aiBusy = false
                        }
                    }) {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp)); Text("Rückmeldung der KI")
                    }
                }
            }
            Button(onClick = {
                val r = CaseChecker.check(case, index, answer())
                onNext(StudyExport.CaseStepRecord(index, r.grade.json, r.score, describe(step.task, answer())))
            }) { Text(if (index + 1 >= case.steps.size) "Fall abschließen" else "Weiter") }
        }
    }
}

@Composable
private fun ResultCard(step: CaseStep, result: StepResult) {
    SoftCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusIcon(when (result.grade) { Grade.RIGHT -> true; Grade.WRONG -> false; Grade.PARTIAL -> null }, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(result.grade.label.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, color = result.grade.color())
        }
        if (result.solution.isNotBlank() && step.task !is CaseTask.Checklist) {
            Text("Lösung", style = MaterialTheme.typography.titleSmall)
            Text(result.solution, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
        result.feedback.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (step.explanation.isNotBlank()) Text(step.explanation, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ExamHint() {
    Text("Prüfungsmodus: keine Auflösung unterwegs. Lösungen, Erklärungen und die Selbstbewertung der freien Antworten kommen am Ende.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Zusammenfassung am Ende. Nach dem Prüfungsmodus mit Lösung und Erklärung zu jedem Schritt;
 * freie Antworten werden hier abgehakt ([onRate] speichert die neue Bewertung).
 */
@Composable
private fun Summary(case: CaseSpec, records: List<StudyExport.CaseStepRecord>, exam: Boolean, modifier: Modifier,
                    onRestart: () -> Unit, onNote: (() -> Unit)?, onRate: (Int, StudyExport.CaseStepRecord) -> Unit) {
    val score = if (records.isEmpty()) 0.0 else records.sumOf { it.score } / records.size
    val open = records.count { it.grade == Grade.OPEN }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Fall abgeschlossen", style = MaterialTheme.typography.headlineSmall)
        Text("${(score * 100).toInt()} % der Punkte", style = MaterialTheme.typography.titleLarge,
            color = (if (score >= 0.7) Grade.RIGHT else if (score >= 0.4) Grade.PARTIAL else Grade.WRONG).color())
        if (open > 0) Text(if (open == 1) "Eine freie Antwort ist noch nicht bewertet: hake unten ab, was du genannt hast."
            else "$open freie Antworten sind noch nicht bewertet: hake unten ab, was du genannt hast.",
            style = MaterialTheme.typography.bodyMedium, color = VisualStyle.carrier)
        SoftCard(Modifier.fillMaxWidth()) {
            records.forEachIndexed { pos, r ->
                val step = case.steps.getOrNull(r.index) ?: return@forEachIndexed
                val grade = Grade.of(r.grade)
                Row(verticalAlignment = Alignment.Top) {
                    StatusIcon(when (grade) { Grade.RIGHT -> true; Grade.WRONG -> false; else -> null }, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${r.index + 1}. ${step.stage.label}: ${step.question}", style = MaterialTheme.typography.bodyMedium)
                        if (r.answer.isNotBlank()) Text("Deine Antwort: ${r.answer}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val task = step.task
                        if (r.grade == Grade.OPEN && task is CaseTask.Checklist) {
                            SelfRating(task) { ticked ->
                                val a = CaseAnswer.Text(r.answer, ticked)
                                val res = CaseChecker.check(case, r.index, a)
                                onRate(pos, StudyExport.CaseStepRecord(r.index, res.grade.json, res.score, describe(task, a)))
                            }
                        } else if (exam) {
                            val solution = CaseChecker.solution(case, r.index)
                            if (solution.isNotBlank() && task !is CaseTask.Checklist) Text("Lösung: $solution",
                                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            if (step.explanation.isNotBlank()) Text(step.explanation, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        if (case.keyPoints.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Merkpunkte", style = MaterialTheme.typography.titleMedium)
            case.keyPoints.forEach { k ->
                Row {
                    Icon(Icons.Outlined.Verified, null, Modifier.size(18.dp).padding(top = 2.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(k, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRestart) { Text("Noch einmal") }
            if (onNote != null) OutlinedButton(onClick = onNote) { Text("Themennotiz lesen") }
        }
    }
}

/** Checkliste zum Abhaken nach dem Prüfungsmodus */
@Composable
private fun SelfRating(task: CaseTask.Checklist, onDone: (Set<Int>) -> Unit) {
    var ticked by remember { mutableStateOf(setOf<Int>()) }
    Text("Was hast du genannt? Abhaken:", style = MaterialTheme.typography.titleSmall)
    task.points.forEachIndexed { i, point ->
        Row(Modifier.fillMaxWidth().clickable { ticked = if (i in ticked) ticked - i else ticked + i },
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(i in ticked, { ticked = if (it) ticked + i else ticked - i })
            Text(point, style = MaterialTheme.typography.bodyMedium)
        }
    }
    OutlinedButton(onClick = { onDone(ticked) }) { Text("Bewertung speichern") }
}

@Composable
private fun NoteDialog(note: String, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
        title = { Text("Themennotiz") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                note.lines().filter { it.isNotBlank() }.forEach { line ->
                    val clean = line.replace("**", "")
                    when {
                        clean.startsWith("#") -> Text(clean.trimStart('#', ' '), style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 6.dp))
                        clean.startsWith("- ") -> Text("• " + clean.removePrefix("- "), style = MaterialTheme.typography.bodyMedium)
                        else -> Text(clean, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("Eigene Notiz (Entwurf), ersetzt keine Leitlinie.", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline)
            }
        })
}

/** Antwort als kurzer Text (für den gespeicherten Durchgang) */
fun describe(task: CaseTask, answer: CaseAnswer): String = when (answer) {
    is CaseAnswer.Text -> answer.text.trim().let { t ->
        val n = (task as? CaseTask.Checklist)?.points?.size
        listOfNotNull(t.takeIf { it.isNotEmpty() }, n?.let { "${answer.ticked.size} von $it Punkten" }).joinToString(" · ")
    }
    is CaseAnswer.Modes -> answer.modes.sortedBy { it.ordinal }.joinToString(", ") { it.label }
    is CaseAnswer.Choices -> (task as? CaseTask.Choice)?.let { c -> answer.picked.sorted().mapNotNull { c.options.getOrNull(it)?.text }.joinToString("; ") } ?: ""
    is CaseAnswer.Tests -> answer.picked.mapNotNull { DiagnosticTest.of(it)?.label }.joinToString(", ")
    is CaseAnswer.AcmgClass -> "Klasse ${answer.classNumber}"
    is CaseAnswer.Risk -> answer.text.trim()
    is CaseAnswer.Repeat -> answer.category.label
}
