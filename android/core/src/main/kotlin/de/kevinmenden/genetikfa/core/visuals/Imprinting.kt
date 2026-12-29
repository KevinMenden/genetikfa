package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Imprinting und uniparentale Disomie: welche Allele exprimiert werden, je nach Mechanismus. Wie `Imprinting.swift`. */
@Serializable
data class ImprintingScheme(
    val region: String = "",
    val genes: List<Gene>,
    /** Krankheitsbild, wenn die väterlich bzw. mütterlich exprimierten Gene ausfallen */
    val lossOfPaternal: String? = null,
    val lossOfMaternal: String? = null,
    val mechanisms: List<Mechanism> = listOf(Mechanism.Normal),
) {
    @Serializable(with = Parent.Serializer::class)
    enum class Parent(override val json: String, val label: String, val short: String) : JsonName {
        MATERNAL("maternal", "mütterlich", "mat"), PATERNAL("paternal", "väterlich", "pat");
        val other get() = if (this == MATERNAL) PATERNAL else MATERNAL
        object Serializer : StrictEnumSerializer<Parent>("Parent", entries.toTypedArray())
    }

    /** Allel, das normalerweise aktiv ist: [expressedFrom] */
    @Serializable data class Gene(val name: String, val expressedFrom: Parent)

    @Serializable(with = Mechanism.Serializer::class)
    sealed class Mechanism {
        data object Normal : Mechanism()
        data class Deletion(val parent: Parent) : Mechanism()
        data class Upd(val parent: Parent) : Mechanism()
        data class ImprintingDefect(val parent: Parent) : Mechanism()
        data class PointMutation(val gene: String) : Mechanism()

        val label: String
            get() = when (this) {
                Normal -> "Normal"
                is Deletion -> "Deletion auf dem ${if (parent == Parent.MATERNAL) "mütterlichen" else "väterlichen"} Chromosom"
                is Upd -> "${if (parent == Parent.MATERNAL) "Mütterliche" else "Väterliche"} UPD"
                is ImprintingDefect -> "Imprintingdefekt: beide mit ${if (parent == Parent.MATERNAL) "mütterlichem" else "väterlichem"} Muster"
                is PointMutation -> "Mutation in $gene"
            }

        object Serializer : KSerializer<Mechanism> {
            override val descriptor = buildClassSerialDescriptor("Mechanism")
            override fun serialize(encoder: Encoder, value: Mechanism) {
                val obj = buildJsonObject {
                    when (value) {
                        Normal -> put("type", "normal")
                        is Deletion -> { put("type", "deletion"); put("parent", value.parent.json) }
                        is Upd -> { put("type", "upd"); put("parent", value.parent.json) }
                        is ImprintingDefect -> { put("type", "imprintingDefect"); put("parent", value.parent.json) }
                        is PointMutation -> { put("type", "pointMutation"); put("gene", value.gene) }
                    }
                }
                (encoder as JsonEncoder).encodeJsonElement(obj)
            }

            override fun deserialize(decoder: Decoder): Mechanism {
                val obj = (decoder as JsonDecoder).decodeJsonElement() as? JsonObject
                    ?: throw kotlinx.serialization.SerializationException("Mechanismus muss ein Objekt sein")
                val type = obj["type"]?.jsonPrimitive?.contentOrNull
                    ?: throw kotlinx.serialization.SerializationException("Mechanismus ohne type")
                val parent = Parent.entries.firstOrNull { it.json == (obj["parent"] as? JsonPrimitive)?.contentOrNull } ?: Parent.PATERNAL
                return when (type) {
                    "deletion" -> Deletion(parent)
                    "upd" -> Upd(parent)
                    "imprintingDefect" -> ImprintingDefect(parent)
                    "pointMutation" -> PointMutation((obj["gene"] as? JsonPrimitive)?.contentOrNull ?: "")
                    else -> Normal
                }
            }
        }
    }

    /** Ein Homolog in einer Zelle: Herkunft, Prägungsmuster (Methylierung), Deletion, mutierte Gene */
    data class Homolog(val origin: Parent, val imprint: Parent, val deleted: Boolean, val mutated: Set<String>)

    data class Outcome(
        val mechanism: Mechanism,
        val homologs: List<Homolog>,
        /** Gen → Anzahl aktiver, intakter Kopien */
        val activeCopies: Map<String, Int>,
        /** Welche Prägungsmuster der Methylierungstest findet */
        val methylationPatterns: Set<Parent>,
        val missingExpression: Set<Parent>,
        val phenotype: String,
        val methylationResult: String,
        val recurrenceRisk: String,
    )

    fun outcome(m: Mechanism): Outcome {
        var homologs = mutableListOf(
            Homolog(Parent.MATERNAL, Parent.MATERNAL, false, emptySet()),
            Homolog(Parent.PATERNAL, Parent.PATERNAL, false, emptySet()),
        )
        when (m) {
            Mechanism.Normal -> {}
            is Mechanism.Deletion -> { val i = if (m.parent == Parent.MATERNAL) 0 else 1; homologs[i] = homologs[i].copy(deleted = true) }
            is Mechanism.Upd -> homologs = mutableListOf(Homolog(m.parent, m.parent, false, emptySet()), Homolog(m.parent, m.parent, false, emptySet()))
            is Mechanism.ImprintingDefect -> { homologs[0] = homologs[0].copy(imprint = m.parent); homologs[1] = homologs[1].copy(imprint = m.parent) }
            is Mechanism.PointMutation -> genes.firstOrNull { it.name == m.gene }?.let { g ->
                val i = if (g.expressedFrom == Parent.MATERNAL) 0 else 1
                homologs[i] = homologs[i].copy(mutated = homologs[i].mutated + m.gene)
            }
        }
        val active = genes.associate { g ->
            g.name to homologs.count { !it.deleted && it.imprint == g.expressedFrom && g.name !in it.mutated }
        }
        val patterns = homologs.filter { !it.deleted }.map { it.imprint }.toSet()
        val missing = Parent.entries.filter { p ->
            val ofP = genes.filter { it.expressedFrom == p }
            ofP.isNotEmpty() && ofP.any { active[it.name] == 0 }
        }.toSet()
        var phenotype = "unauffällig"
        if (Parent.PATERNAL in missing && lossOfPaternal != null) phenotype = lossOfPaternal
        if (Parent.MATERNAL in missing && lossOfMaternal != null)
            phenotype = if (Parent.PATERNAL in missing) "$phenotype und $lossOfMaternal" else lossOfMaternal
        if (missing.isNotEmpty() && phenotype == "unauffällig")
            phenotype = "Ausfall der " + missing.map { it.label }.sorted().joinToString(" und ") + " exprimierten Gene"
        val methylation = when {
            patterns.size == 2 -> "beide Muster (normal)"
            patterns.size == 1 -> "nur ${patterns.first().label}es Muster – auffällig"
            else -> "kein Signal"
        }
        val risk = when (m) {
            Mechanism.Normal -> "–"
            is Mechanism.Deletion -> "gering (meist neu entstanden); höher bei elterlicher Translokation"
            is Mechanism.Upd -> "gering (< 1 %); bei Robertson-Translokation eines Elternteils erhöht"
            is Mechanism.ImprintingDefect -> "bis 50 % bei Deletion des Imprintingzentrums, sonst gering"
            is Mechanism.PointMutation -> "bis 50 %, wenn die Mutter Anlageträgerin ist"
        }
        return Outcome(m, homologs, active, patterns, missing, phenotype, methylation, risk)
    }

    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (genes.isEmpty()) p += "Keine Gene angegeben."
        if (mechanisms.isEmpty()) p += "Keine Mechanismen angegeben."
        for (m in mechanisms) if (m is Mechanism.PointMutation && genes.none { it.name == m.gene })
            p += "Mutation in „${m.gene}“: Gen fehlt in der Liste."
        return p
    }
}
