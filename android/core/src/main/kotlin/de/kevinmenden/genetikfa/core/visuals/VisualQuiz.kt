package de.kevinmenden.genetikfa.core.visuals

/** Übungsfragen zu einer Visualisierung. Die Antwort berechnet die App, nicht die KI. Wie `VisualQuiz.swift`. */
object VisualQuiz {
    data class Question(val front: String, val back: String)

    fun question(spec: VisualSpec): Question = when (val c = spec.content) {
        is VisualContent.PedigreeContent -> {
            val a = c.value.assessInheritance()
            val fitting = a.filter { it.verdict == Verdict.COMPATIBLE }.map { it.mode.label }
            val excluded = a.filter { it.verdict == Verdict.EXCLUDED }.map { it.mode.label }
            var back = if (fitting.isEmpty()) "Kein Erbgang passt ohne Zusatzannahmen." else "Passt: " + fitting.joinToString(", ") + "."
            if (excluded.isNotEmpty()) back += "\nAusgeschlossen: " + excluded.joinToString(", ") + "."
            c.value.claimedMode?.let { back += "\nDargestellt: ${it.label}." }
            Question("Welcher Erbgang passt zu diesem Stammbaum? Begründe.", back)
        }
        is VisualContent.BayesContent -> {
            val b = c.value
            val r = b.result()
            if (r == null) generic(spec) else {
                var back = "A posteriori „${b.hypotheses[0].label}“: ${r.posterior[0]} (${r.posterior[0].percentString})"
                val f = b.followUp; val risk = r.followUpRisk
                if (f != null && risk != null) back += "\n${f.label}: $risk (${risk.percentString})"
                Question(b.question + "\nWie hoch ist die A-posteriori-Wahrscheinlichkeit?", back)
            }
        }
        is VisualContent.PunnettContent -> {
            val p = c.value
            val back = p.summary().joinToString("\n") { s -> "${s.group}: " + s.shares.joinToString(", ") { "${it.second} ${it.first.label}" } }
            Question("Kreuzung ${p.mother.joinToString("")} × ${p.father.joinToString("")} (${p.mode.label}): Welche Anteile erwartest du?", back)
        }
        is VisualContent.RepeatRangesContent -> {
            val r = c.value
            Question("${r.gene} (${r.repeatUnit}): Welche Repeat-Bereiche gibt es?", r.ranges.joinToString("\n") { "${it.label}: ${it.category.label}" })
        }
        is VisualContent.ComparisonContent -> {
            val t = c.value
            Question("Vergleiche: " + t.columns.joinToString(" vs. "), t.rows.joinToString("\n") { "${it.label}: " + it.cells.joinToString(" | ") })
        }
        is VisualContent.IdeogramContent -> {
            val i = c.value
            val k = i.karyotype
            if (k != null) {
                val der = i.derivatives().joinToString(", ") { it.name }
                Question("Welche Karyotypformel hat der balancierte Träger, und welche Derivate entstehen?",
                    k + if (der.isEmpty()) "" else "\nDerivate: $der")
            } else {
                val back = i.regions.joinToString("\n") { "${it.label}: ${it.chromosome}${it.from}${it.to?.let { t -> "–$t" } ?: ""}" }
                if (back.isEmpty()) generic(spec) else Question("Welche Regionen sind markiert, und was bedeuten sie?", back)
            }
        }
        is VisualContent.ImprintingContent -> {
            val s = c.value
            val back = s.mechanisms.joinToString("\n") { m -> val o = s.outcome(m); "${m.label}: ${o.phenotype}; Methylierung: ${o.methylationResult}" }
            Question("${s.region}: Was folgt aus den einzelnen Mechanismen?", back)
        }
        is VisualContent.AcmgContent -> {
            val a = c.value
            val r = ACMG.classify(a.criteria)
            Question("${a.variant} mit ${a.criteria.joinToString(", ")}: Welche Klasse?",
                "${r.richards.raw} (Klasse ${r.richards.classNumber}), Regel: ${r.rule}. Punkte: ${r.points} → ${r.pointsCategory.raw}")
        }
        is VisualContent.FlowchartContent, is VisualContent.Unsupported -> generic(spec)
    }

    private fun generic(spec: VisualSpec) = Question("${spec.title}: Was sind die Kernpunkte?",
        if (spec.keyPoints.isEmpty()) spec.summary else spec.keyPoints.joinToString("\n") { "• $it" })
}
