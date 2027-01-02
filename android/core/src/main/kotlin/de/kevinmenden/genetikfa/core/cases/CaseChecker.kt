package de.kevinmenden.genetikfa.core.cases

import de.kevinmenden.genetikfa.core.visuals.ACMG
import de.kevinmenden.genetikfa.core.visuals.ACMGSpec
import de.kevinmenden.genetikfa.core.visuals.BayesProblem
import de.kevinmenden.genetikfa.core.visuals.Fraction
import de.kevinmenden.genetikfa.core.visuals.InheritanceMode
import de.kevinmenden.genetikfa.core.visuals.Pedigree
import de.kevinmenden.genetikfa.core.visuals.RepeatRanges
import de.kevinmenden.genetikfa.core.visuals.VisualContent
import de.kevinmenden.genetikfa.core.visuals.Verdict
import kotlin.math.abs
import kotlin.math.max

/** Antwort der Nutzerin auf einen Schritt */
sealed class CaseAnswer {
    /** Freier Text und die Punkte der Checkliste, die sie nach dem Auflösen abhakt */
    data class Text(val text: String, val ticked: Set<Int> = emptySet()) : CaseAnswer()
    data class Modes(val modes: Set<InheritanceMode>) : CaseAnswer()
    data class Choices(val picked: Set<Int>) : CaseAnswer()
    data class Tests(val picked: Set<String>) : CaseAnswer()
    data class AcmgClass(val classNumber: Int) : CaseAnswer()
    data class Risk(val text: String) : CaseAnswer()
    data class Repeat(val category: RepeatRanges.Category) : CaseAnswer()
}

enum class Grade(val json: String, val label: String) {
    RIGHT("right", "richtig"), PARTIAL("partial", "teilweise"), WRONG("wrong", "falsch");
    companion object {
        fun of(json: String?) = entries.firstOrNull { it.json == json }
        /** Im Prüfungsmodus: Checkliste noch nicht selbst bewertet (Punktzahl 0, bis sie am Ende abgehakt wird) */
        const val OPEN = "open"
    }
}

/** Ergebnis eines Schritts */
data class StepResult(
    val grade: Grade,
    /** 0 bis 1 */
    val score: Double,
    /** Die richtige Lösung, kurz */
    val solution: String,
    /** Rückmeldung zu ihrer Antwort (z. B. warum ein Erbgang ausgeschlossen ist) */
    val feedback: List<String> = emptyList(),
)

/** Prüft Antworten. Wo möglich rechnet die App selbst (Stammbaum, Bayes, ACMG, Repeat-Bereiche). */
object CaseChecker {
    fun pedigree(case: CaseSpec, index: Int): Pedigree? =
        case.visualFor(index) { (it.content as? VisualContent.PedigreeContent)?.value }
    fun bayes(case: CaseSpec, index: Int): BayesProblem? =
        case.visualFor(index) { (it.content as? VisualContent.BayesContent)?.value }
    fun acmg(case: CaseSpec, index: Int): ACMGSpec? =
        case.visualFor(index) { (it.content as? VisualContent.AcmgContent)?.value }
    fun repeats(case: CaseSpec, index: Int): RepeatRanges? =
        case.visualFor(index) { (it.content as? VisualContent.RepeatRangesContent)?.value }

    /** Erbgänge, die als richtig gelten: die ohne Widerspruch, sonst die nur unwahrscheinlichen */
    fun expectedModes(p: Pedigree): Set<InheritanceMode> {
        val a = p.assessInheritance()
        val compatible = a.filter { it.verdict == Verdict.COMPATIBLE }.map { it.mode }.toSet()
        return compatible.ifEmpty { a.filter { it.verdict == Verdict.UNLIKELY }.map { it.mode }.toSet() }
    }

    /** Richtiges Risiko, null wenn es sich nicht berechnen lässt */
    fun expectedRisk(case: CaseSpec, index: Int, task: CaseTask.Risk): Fraction? = when (task.from) {
        CaseTask.RiskSource.VALUE -> task.value
        CaseTask.RiskSource.BAYES_POSTERIOR -> bayes(case, index)?.result()?.posterior?.getOrNull(task.hypothesis)
        CaseTask.RiskSource.BAYES_FOLLOW_UP -> bayes(case, index)?.result()?.followUpRisk
    }

    fun expectedClass(case: CaseSpec, index: Int): Int? = acmg(case, index)?.let { ACMG.classify(it.criteria).richards.classNumber }

    fun expectedRepeat(case: CaseSpec, index: Int, task: CaseTask.RepeatCategory): RepeatRanges.Category? =
        repeats(case, index)?.category(task.count)

    /** Fehler im Fall selbst (für CI und für KI-Fälle) */
    fun validateTask(case: CaseSpec, index: Int): List<String> {
        val step = case.steps[index]
        val p = mutableListOf<String>()
        when (val t = step.task) {
            is CaseTask.Checklist -> if (t.points.isEmpty()) p += "Checkliste ohne Punkte."
            is CaseTask.Inheritance -> {
                val ped = pedigree(case, index)
                if (ped == null) p += "Kein Stammbaum für die Erbgangsfrage."
                else {
                    val expected = expectedModes(ped)
                    if (expected.isEmpty()) p += "Kein Erbgang passt zum Stammbaum."
                    if (t.expected != null && t.expected.toSet() != expected)
                        p += "Angegebene Erbgänge ${t.expected.joinToString { it.json }} stimmen nicht; berechnet: ${expected.joinToString { it.json }}."
                }
            }
            is CaseTask.Choice -> {
                if (t.options.size < 2) p += "Mindestens zwei Antworten nötig."
                if (t.options.none { it.correct }) p += "Keine Antwort ist als richtig markiert."
            }
            is CaseTask.Tests -> {
                if (t.required.isEmpty()) p += "Keine nötige Diagnostik angegeben."
                for (id in t.required + t.acceptable) if (DiagnosticTest.of(id) == null) p += "Unbekannte Diagnostik „$id“."
                if (t.required.any { it in t.acceptable }) p += "Diagnostik steht zugleich bei required und acceptable."
            }
            is CaseTask.Acmg -> {
                val c = expectedClass(case, index)
                if (c == null) p += "Keine ACMG-Visualisierung für die Klassifikation."
                else if (t.expectedClass != null && t.expectedClass != c) p += "Angegebene Klasse ${t.expectedClass} stimmt nicht; berechnet: $c."
            }
            is CaseTask.Risk -> {
                val r = expectedRisk(case, index, t)
                if (r == null) p += when (t.from) {
                    CaseTask.RiskSource.VALUE -> "Risiko ohne Wert."
                    CaseTask.RiskSource.BAYES_POSTERIOR -> "Keine passende Bayes-Tabelle oder Hypothese ${t.hypothesis} fehlt."
                    CaseTask.RiskSource.BAYES_FOLLOW_UP -> "Keine Bayes-Tabelle mit Folgerisiko."
                }
                else if (t.from != CaseTask.RiskSource.VALUE && t.value != null && t.value != r)
                    p += "Angegebenes Risiko ${t.value} stimmt nicht; berechnet: $r."
            }
            is CaseTask.RepeatCategory -> if (expectedRepeat(case, index, t) == null) p += "Repeat-Zahl ${t.count} liegt in keinem Bereich (oder Visualisierung fehlt)."
            is CaseTask.Unsupported -> p += "Aufgabentyp „${t.typeName}“ wird nicht unterstützt."
        }
        return p
    }

    /** Lösung ohne Antwort (zum Anzeigen, z. B. im Prüfungsmodus am Ende) */
    fun solution(case: CaseSpec, index: Int): String {
        val step = case.steps[index]
        return when (val t = step.task) {
            is CaseTask.Checklist -> t.points.joinToString("\n") { "• $it" }
            is CaseTask.Inheritance -> pedigree(case, index)?.let { expectedModes(it).sortedBy { m -> m.ordinal }.joinToString(", ") { m -> m.label } } ?: ""
            is CaseTask.Choice -> t.options.filter { it.correct }.joinToString("\n") { it.text }
            is CaseTask.Tests -> buildString {
                append(t.required.mapNotNull { DiagnosticTest.of(it)?.label }.joinToString(", "))
                if (t.acceptable.isNotEmpty()) append("\nAuch vertretbar: " + t.acceptable.mapNotNull { DiagnosticTest.of(it)?.label }.joinToString(", "))
            }
            is CaseTask.Acmg -> acmg(case, index)?.let { a ->
                val r = ACMG.classify(a.criteria)
                "Klasse ${r.richards.classNumber}: ${r.richards.raw} (${a.criteria.joinToString(", ")}; Regel: ${r.rule})"
            } ?: ""
            is CaseTask.Risk -> expectedRisk(case, index, t)?.let { "${t.label}: $it (${it.percentString})" } ?: ""
            is CaseTask.RepeatCategory -> expectedRepeat(case, index, t)?.let { "${t.count} Repeats: ${it.label}" } ?: ""
            is CaseTask.Unsupported -> "Dieser Aufgabentyp wird von dieser App-Version nicht unterstützt."
        }
    }

    fun check(case: CaseSpec, index: Int, answer: CaseAnswer): StepResult {
        val step = case.steps[index]
        val solution = solution(case, index)
        fun result(score: Double, feedback: List<String> = emptyList(), exact: Boolean = score >= 0.999) =
            StepResult(if (exact) Grade.RIGHT else if (score > 0) Grade.PARTIAL else Grade.WRONG, score.coerceIn(0.0, 1.0), solution, feedback)

        return when (val t = step.task) {
            is CaseTask.Checklist -> {
                val a = answer as? CaseAnswer.Text ?: return result(0.0)
                val n = t.points.size
                val ticked = a.ticked.count { it in 0 until n }
                val score = if (n == 0) 1.0 else ticked.toDouble() / n
                result(score, exact = score >= 0.75)
            }
            is CaseTask.Inheritance -> {
                val ped = pedigree(case, index) ?: return result(0.0)
                val picked = (answer as? CaseAnswer.Modes)?.modes ?: emptySet()
                val expected = expectedModes(ped)
                val byMode = ped.assessInheritance().associateBy { it.mode }
                val feedback = mutableListOf<String>()
                for (m in picked - expected) byMode[m]?.let { a ->
                    feedback += "${m.label} ${a.verdict.label}: " + a.reasons.joinToString(" ")
                }
                for (m in expected - picked) feedback += "${m.label} passt auch."
                // Nur unwahrscheinliche Erbgänge zählen nicht als Fehler, aber auch nicht als Treffer
                val wrong = picked.count { it !in expected && byMode[it]?.verdict == Verdict.EXCLUDED }
                val hits = (picked intersect expected).size
                val score = if (expected.isEmpty()) 0.0 else hits.toDouble() / (expected.size + wrong)
                result(score, feedback, exact = picked == expected)
            }
            is CaseTask.Choice -> {
                val picked = (answer as? CaseAnswer.Choices)?.picked ?: emptySet()
                val correct = t.options.indices.filter { t.options[it].correct }.toSet()
                val union = (picked union correct).size
                val score = if (union == 0) 0.0 else (picked intersect correct).size.toDouble() / union
                val feedback = picked.sorted().mapNotNull { i -> t.options.getOrNull(i)?.let { o -> o.note?.let { "${o.text}: $it" } } }
                result(score, feedback, exact = picked == correct)
            }
            is CaseTask.Tests -> {
                val picked = (answer as? CaseAnswer.Tests)?.picked ?: emptySet()
                val missing = t.required.filter { it !in picked }
                val unneeded = picked.filter { it !in t.required && it !in t.acceptable }
                val feedback = mutableListOf<String>()
                if (missing.isNotEmpty()) feedback += "Es fehlt: " + missing.mapNotNull { DiagnosticTest.of(it)?.label }.joinToString(", ")
                if (unneeded.isNotEmpty()) feedback += "Hier nicht sinnvoll: " + unneeded.mapNotNull { DiagnosticTest.of(it)?.label }.joinToString(", ")
                val found = t.required.size - missing.size
                val score = found.toDouble() / t.required.size - 0.25 * unneeded.size
                result(max(score, if (found > 0) 0.1 else 0.0), feedback, exact = missing.isEmpty() && unneeded.isEmpty())
            }
            is CaseTask.Acmg -> {
                val expected = expectedClass(case, index) ?: return result(0.0)
                val picked = (answer as? CaseAnswer.AcmgClass)?.classNumber ?: 0
                val sameSide = (picked >= 4 && expected >= 4) || (picked <= 2 && expected <= 2)
                val score = if (picked == expected) 1.0 else if (sameSide) 0.5 else 0.0
                result(score)
            }
            is CaseTask.Risk -> {
                val expected = expectedRisk(case, index, t) ?: return result(0.0)
                val text = (answer as? CaseAnswer.Risk)?.text.orEmpty()
                val given = Fraction.parse(text) ?: return result(0.0, listOf("„$text“ ist keine Zahl. Beispiele: 1/4, 25 %, 0,25."))
                val e = expected.doubleValue; val g = given.doubleValue
                val diff = abs(g - e)
                val score = when {
                    given == expected || diff <= max(0.0005, 0.02 * e) -> 1.0
                    diff <= 0.15 * e -> 0.5
                    else -> 0.0
                }
                val feedback = if (score < 1) listOf("Deine Angabe: $given (${given.percentString})") else emptyList()
                result(score, feedback)
            }
            is CaseTask.RepeatCategory -> {
                val expected = expectedRepeat(case, index, t) ?: return result(0.0)
                result(if ((answer as? CaseAnswer.Repeat)?.category == expected) 1.0 else 0.0)
            }
            is CaseTask.Unsupported -> StepResult(Grade.PARTIAL, 0.0, solution)
        }
    }
}
