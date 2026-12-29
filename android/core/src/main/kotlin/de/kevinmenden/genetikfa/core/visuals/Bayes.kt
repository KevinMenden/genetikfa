package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.Serializable

/**
 * Bayes-Tabelle wie in der genetischen Beratung, wie `Bayes.swift`.
 * Die App rechnet selbst mit exakten Brüchen; Werte der KI werden nur verglichen.
 */
@Serializable
data class BayesProblem(
    val question: String,
    val hypotheses: List<Hypothesis>,
    val observations: List<Observation>,
    /** Optional: Folgerisiko aus der A-posteriori-Wahrscheinlichkeit, je Hypothese der Faktor */
    val followUp: FollowUp? = null,
    /** Optional: Ergebnis, das die KI angibt; die App warnt, wenn es nicht stimmt */
    val claimedPosterior: Fraction? = null,
) {
    @Serializable data class Hypothesis(val label: String, val prior: Fraction)
    /** Je Hypothese (gleiche Reihenfolge) die Wahrscheinlichkeit dieser Beobachtung */
    @Serializable data class Observation(val label: String, val likelihoods: List<Fraction>)
    @Serializable data class FollowUp(val label: String, val factors: List<Fraction>)

    data class Result(
        /** Produkt aller bedingten Wahrscheinlichkeiten je Hypothese */
        val combinedLikelihood: List<Fraction>,
        val joint: List<Fraction>,
        val posterior: List<Fraction>,
        val followUpRisk: Fraction?,
    )

    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (hypotheses.size < 2) p += "Mindestens zwei Hypothesen nötig."
        val sum = hypotheses.fold(Fraction.ZERO) { a, h -> a + h.prior }
        if (sum != Fraction.ONE) p += "Die A-priori-Wahrscheinlichkeiten ergeben $sum, nicht 1."
        for (h in hypotheses) if (h.prior < Fraction.ZERO || h.prior > Fraction.ONE)
            p += "A-priori von „${h.label}“ liegt nicht zwischen 0 und 1."
        for (o in observations) {
            if (o.likelihoods.size != hypotheses.size) p += "„${o.label}“ braucht ${hypotheses.size} Werte, hat ${o.likelihoods.size}."
            for (l in o.likelihoods) if (l < Fraction.ZERO || l > Fraction.ONE) p += "Wert $l bei „${o.label}“ liegt nicht zwischen 0 und 1."
        }
        followUp?.let { if (it.factors.size != hypotheses.size) p += "Folgerisiko braucht ${hypotheses.size} Faktoren." }
        if (p.isEmpty()) {
            val r = result()
            if (r != null && claimedPosterior != null && claimedPosterior != r.posterior[0])
                p += "Angegebenes Ergebnis $claimedPosterior stimmt nicht; richtig ist ${r.posterior[0]}."
        }
        if (p.isEmpty() && result() == null) p += "Die Beobachtungen sind unter keiner Hypothese möglich."
        return p
    }

    /** null, wenn die Eingaben nicht zusammenpassen oder die Summe 0 ist */
    fun result(): Result? {
        if (hypotheses.size < 2 || observations.any { it.likelihoods.size != hypotheses.size }) return null
        val combined = hypotheses.indices.map { i -> observations.fold(Fraction.ONE) { a, o -> a * o.likelihoods[i] } }
        val joint = hypotheses.indices.map { hypotheses[it].prior * combined[it] }
        val total = joint.fold(Fraction.ZERO) { a, b -> a + b }
        if (total == Fraction.ZERO) return null
        val posterior = joint.map { it / total }
        val follow = followUp?.takeIf { it.factors.size == hypotheses.size }?.let { f ->
            posterior.zip(f.factors).fold(Fraction.ZERO) { a, (p, x) -> a + p * x }
        }
        return Result(combined, joint, posterior, follow)
    }
}
