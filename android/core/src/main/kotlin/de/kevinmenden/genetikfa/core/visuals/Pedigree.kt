package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.Serializable
import kotlin.math.max

/** Stammbaum. Personen verweisen auf ihre Eltern; Generationen und Anordnung berechnet die App. Wie `Pedigree.swift`. */
@Serializable
data class Pedigree(
    val people: List<Person>,
    /** Paare ohne gemeinsame Kinder im Stammbaum (Paare mit Kindern ergeben sich aus den Eltern) */
    val partners: List<List<String>> = emptyList(),
    /** Erbgang, den die Darstellung zeigen soll (optional, wird gegen den Stammbaum geprüft) */
    @Serializable(with = InheritanceMode.Optional::class) val claimedMode: InheritanceMode? = null,
) {
    @Serializable(with = Sex.Serializer::class)
    enum class Sex(override val json: String) : JsonName {
        MALE("male"), FEMALE("female"), UNKNOWN("unknown");
        object Serializer : LenientEnumSerializer<Sex>("Sex", entries.toTypedArray(), UNKNOWN)
    }

    @Serializable
    data class Person(
        val id: String,
        val sex: Sex = Sex.UNKNOWN,
        val affected: Boolean = false,
        /** Heterozygote Anlageträgerin/Anlageträger (Punkt im Symbol) */
        val carrier: Boolean = false,
        val deceased: Boolean = false,
        val proband: Boolean = false,
        val father: String? = null,
        val mother: String? = null,
        /** Kurzer Text unter dem Symbol, z. B. Alter oder Genotyp */
        val label: String? = null,
    )

    fun person(id: String?): Person? = id?.let { i -> people.firstOrNull { it.id == i } }

    fun children(of: String) = people.filter { it.father == of || it.mother == of }

    // Prüfung

    fun validate(): List<String> {
        if (people.isEmpty()) return listOf("Der Stammbaum enthält keine Personen.")
        val problems = mutableListOf<String>()
        val seen = HashSet<String>()
        for (p in people) if (!seen.add(p.id)) problems += "Person „${p.id}“ kommt doppelt vor."
        val ids = people.map { it.id }.toSet()
        for (p in people) {
            p.father?.let { f ->
                if (f !in ids) problems += "Vater „$f“ von „${p.id}“ fehlt."
                else if (person(f)?.sex == Sex.FEMALE) problems += "Vater „$f“ von „${p.id}“ ist weiblich."
            }
            p.mother?.let { m ->
                if (m !in ids) problems += "Mutter „$m“ von „${p.id}“ fehlt."
                else if (person(m)?.sex == Sex.MALE) problems += "Mutter „$m“ von „${p.id}“ ist männlich."
            }
            if ((p.father == null) != (p.mother == null)) problems += "„${p.id}“ hat nur einen Elternteil; bitte beide angeben."
            if (p.affected && p.carrier) problems += "„${p.id}“ ist zugleich betroffen und Anlageträger."
        }
        for (pair in partners) {
            if (pair.size != 2) { problems += "Ein Paar muss genau zwei Personen haben."; continue }
            for (id in pair) if (id !in ids) problems += "Partner „$id“ fehlt."
        }
        if (people.count { it.proband } > 1) problems += "Mehr als ein Indexpatient markiert."
        if (hasCycle()) problems += "Der Stammbaum enthält einen Kreis (jemand ist sein eigener Vorfahr)."
        return problems
    }

    private fun hasCycle(): Boolean {
        val state = HashMap<String, Int>() // 1 = in Arbeit, 2 = fertig
        fun visit(id: String): Boolean {
            if (state[id] == 1) return true
            if (state[id] == 2) return false
            state[id] = 1
            person(id)?.let { p -> for (parent in listOfNotNull(p.father, p.mother)) if (visit(parent)) return true }
            state[id] = 2
            return false
        }
        return people.any { visit(it.id) }
    }

    // Anordnung

    /** Paar mit Kindern oder ohne */
    data class Couple(val left: String, val right: String, val children: MutableList<String> = mutableListOf())

    data class Position(val generation: Int, val x: Double)

    data class Layout(
        /** Generation (0 = oben) und Position in der Reihe, je Person */
        val position: Map<String, Position>,
        val couples: List<Couple>,
        val generationCount: Int,
        val width: Double,
    )

    /**
     * Ordnet Personen in Generationen an. Eingeheiratete Partner stehen neben ihrem Partner,
     * Geschwister in Reihenfolge der Eingabe, Kinder mittig unter den Eltern.
     */
    fun layout(): Layout {
        if (validate().any { "Kreis" in it || "doppelt" in it }) return Layout(emptyMap(), emptyList(), 0, 0.0)
        val couples = mutableListOf<Couple>()
        fun coupleIndex(a: String, b: String): Int {
            val i = couples.indexOfFirst { setOf(it.left, it.right) == setOf(a, b) }
            if (i >= 0) return i
            // Mann links, wenn bekannt
            val left = if (person(b)?.sex == Sex.MALE && person(a)?.sex != Sex.MALE) b else a
            couples += Couple(left, if (left == a) b else a)
            return couples.size - 1
        }
        for (p in people) if (p.father != null && p.mother != null) couples[coupleIndex(p.father, p.mother)].children += p.id
        for (pair in partners) if (pair.size == 2) coupleIndex(pair[0], pair[1])

        // Generationen: Kinder eine unter dem tieferen Elternteil; Partner auf gleiche Höhe
        val gen = LinkedHashMap<String, Int>()
        for (p in people) gen[p.id] = 0
        for (iteration in 0 until people.size * 2 + 2) {
            var changed = false
            for (p in people) {
                val pg = listOfNotNull(p.father, p.mother).mapNotNull { gen[it] }.maxOrNull()
                if (pg != null && gen.getValue(p.id) < pg + 1) { gen[p.id] = pg + 1; changed = true }
            }
            for (c in couples) {
                val g = max(gen[c.left] ?: 0, gen[c.right] ?: 0)
                for (id in listOf(c.left, c.right)) {
                    // Nur Personen ohne eigene Eltern im Stammbaum dürfen nach unten rutschen
                    if (gen[id] != g && person(id)?.father == null) { gen[id] = g; changed = true }
                }
            }
            if (!changed) break
        }

        // Reihenfolge: Tiefensuche ab den Gründern, Geschwister in Eingabereihenfolge
        val generationCount = (gen.values.maxOrNull() ?: 0) + 1
        val rows = MutableList(generationCount) { mutableListOf<String>() }
        val placed = HashSet<String>()
        fun place(id: String) {
            val g = gen[id] ?: return
            if (!placed.add(id)) return
            rows[g] += id
            for (c in couples) if (c.left == id || c.right == id) {
                val other = if (c.left == id) c.right else c.left
                if (other !in placed && person(other)?.father == null && gen[other] == g) {
                    placed += other
                    rows[g] += other
                }
            }
            for (c in couples) if (c.left == id || c.right == id) for (child in c.children) place(child)
        }
        for (p in people) if (p.father == null) place(p.id)
        for (p in people) place(p.id)

        // x-Positionen: erst gleichmäßig, dann Kinder unter Eltern zentrieren, Überlappungen nach rechts auflösen
        val x = HashMap<String, Double>()
        for (row in rows) row.forEachIndexed { i, id -> x[id] = i.toDouble() }
        for (g in 1 until max(generationCount, 1)) {
            var cursor = Double.NEGATIVE_INFINITY
            val row = rows[g]
            val desired = HashMap<String, Double>()
            for (c in couples) if (c.children.isNotEmpty() && c.children.all { gen[it] == g }) {
                val mid = ((x[c.left] ?: 0.0) + (x[c.right] ?: 0.0)) / 2
                val start = mid - (c.children.size - 1) / 2.0
                c.children.forEachIndexed { i, child -> desired[child] = start + i }
            }
            row.forEachIndexed { i, id ->
                var want = desired[id] ?: (x[id] ?: i.toDouble())
                // eingeheiratete Partner: rechts neben dem vorherigen
                if (desired[id] == null && i > 0) want = cursor + 1
                val pos = max(want, cursor + 1)
                x[id] = pos
                cursor = pos
            }
            rows[g] = row.sortedBy { x[it] ?: 0.0 }.toMutableList()
        }
        // Eltern über breiten Geschwisterreihen: Eltern auf die Mitte ihrer Kinder schieben, wenn Platz
        for (g in generationCount - 2 downTo 0) {
            var cursor = Double.NEGATIVE_INFINITY
            for (id in rows[g]) {
                val c = couples.firstOrNull { it.left == id && it.children.isNotEmpty() }
                if (c != null) {
                    val kids = c.children.mapNotNull { x[it] }
                    val mid = (kids.min() + kids.max()) / 2
                    val leftWant = max(mid - 0.5, cursor + 1)
                    if (leftWant > (x[id] ?: 0.0)) {
                        val shift = leftWant - (x[id] ?: 0.0)
                        var after = false
                        for (other in rows[g]) {
                            if (other == id) after = true
                            if (after) x[other] = (x[other] ?: 0.0) + shift
                        }
                    }
                }
                cursor = x[id] ?: cursor
            }
        }
        val minX = x.values.minOrNull() ?: 0.0
        for (k in x.keys) x[k] = x.getValue(k) - minX
        val position = LinkedHashMap<String, Position>()
        for (p in people) position[p.id] = Position(gen[p.id] ?: 0, x[p.id] ?: 0.0)
        return Layout(position, couples, generationCount, (x.values.maxOrNull() ?: 0.0) + 1)
    }

    // Erbgänge

    /**
     * Prüft jeden Erbgang gegen den Stammbaum. Annahmen: seltene Erkrankung, volle Penetranz,
     * keine Neumutation. Abweichungen davon führen zu „unwahrscheinlich“, nicht zu „ausgeschlossen“.
     */
    fun assessInheritance(): List<InheritanceAssessment> = InheritanceMode.entries.map { assess(it) }

    private fun name(p: Person) = p.label?.let { "${p.id} ($it)" } ?: p.id

    fun assess(mode: InheritanceMode): InheritanceAssessment {
        val excluded = mutableListOf<String>()
        val unlikely = mutableListOf<String>()
        val affected = people.filter { it.affected }
        if (affected.isEmpty()) return InheritanceAssessment(mode, Verdict.COMPATIBLE, listOf("Niemand ist als betroffen markiert."))

        for (child in people) {
            val f = person(child.father) ?: continue
            val m = person(child.mother) ?: continue
            val c = name(child)
            when (mode) {
                InheritanceMode.AD -> if (child.affected && !f.affected && !m.affected)
                    unlikely += "$c ist betroffen, beide Eltern nicht (nur mit Neumutation oder reduzierter Penetranz)."
                InheritanceMode.AR -> {
                    if (!child.affected && f.affected && m.affected) excluded += "$c ist gesund, obwohl beide Eltern betroffen sind."
                    if (child.affected && f.affected != m.affected) {
                        val healthy = if (f.affected) m else f
                        if (!healthy.carrier) unlikely += "$c ist betroffen; dann müsste der gesunde Elternteil ${name(healthy)} Anlageträger sein (Pseudodominanz)."
                    }
                }
                InheritanceMode.XLD -> {
                    if (f.affected && child.sex == Sex.FEMALE && !child.affected)
                        excluded += "Tochter $c eines betroffenen Vaters ist gesund (er gibt sein X an alle Töchter)."
                    if (f.affected && !m.affected && child.sex == Sex.MALE && child.affected)
                        excluded += "Sohn $c ist betroffen, nur der Vater ist betroffen (Vater-Sohn-Weitergabe)."
                    if (child.affected && !f.affected && !m.affected)
                        unlikely += "$c ist betroffen, beide Eltern nicht (nur mit Neumutation)."
                }
                InheritanceMode.XLR -> {
                    if (child.sex == Sex.FEMALE && child.affected && !f.affected)
                        excluded += "Tochter $c ist betroffen, ihr Vater ${name(f)} nicht."
                    if (m.affected && child.sex == Sex.MALE && !child.affected)
                        excluded += "Sohn $c einer betroffenen Mutter ist gesund."
                    if (child.sex == Sex.MALE && child.affected && f.affected && !m.affected && !m.carrier)
                        unlikely += "$c ist betroffen wie sein Vater; X-chromosomal geht das nur über die Mutter ${name(m)}, die dann Anlageträgerin sein müsste."
                }
                InheritanceMode.MT -> {
                    if (child.affected && !m.affected)
                        unlikely += "$c ist betroffen, die Mutter ${name(m)} nicht (nur bei geringer Heteroplasmie der Mutter)."
                    if (f.affected && !m.affected && child.affected)
                        excluded += "Weitergabe vom Vater ${name(f)} an $c: Mitochondrien werden nur mütterlich vererbt."
                }
            }
        }

        if (mode == InheritanceMode.XLR) {
            val females = affected.count { it.sex == Sex.FEMALE }
            val males = affected.count { it.sex == Sex.MALE }
            if (females > males) unlikely += "Mehr betroffene Frauen als Männer; bei X-rezessiv sind fast nur Männer betroffen."
        }
        if (mode == InheritanceMode.AR) {
            val positions = layout().position
            val generations = affected.mapNotNull { positions[it.id]?.generation }.toSet()
            if (generations.size >= 3)
                unlikely += "Betroffene in ${generations.size} Generationen; autosomal-rezessiv tritt meist nur in einer Geschwisterschaft auf."
        }
        if (excluded.isNotEmpty()) return InheritanceAssessment(mode, Verdict.EXCLUDED, excluded + unlikely)
        if (unlikely.isNotEmpty()) return InheritanceAssessment(mode, Verdict.UNLIKELY, unlikely)
        return InheritanceAssessment(mode, Verdict.COMPATIBLE, listOf("Keine Widersprüche im Stammbaum."))
    }
}

@Serializable(with = InheritanceMode.Serializer::class)
enum class InheritanceMode(override val json: String, val label: String) : JsonName {
    AD("AD", "Autosomal-dominant"),
    AR("AR", "Autosomal-rezessiv"),
    XLD("XLD", "X-chromosomal-dominant"),
    XLR("XLR", "X-chromosomal-rezessiv"),
    MT("MT", "Mitochondrial");

    object Serializer : StrictEnumSerializer<InheritanceMode>("InheritanceMode", entries.toTypedArray())
    object Optional : OptionalEnumSerializer<InheritanceMode>("InheritanceMode", entries.toTypedArray())
}

enum class Verdict(val label: String) { EXCLUDED("ausgeschlossen"), UNLIKELY("unwahrscheinlich"), COMPATIBLE("passt") }

data class InheritanceAssessment(
    val mode: InheritanceMode,
    val verdict: Verdict,
    /** Begründungen, bezogen auf Personen im Stammbaum */
    val reasons: List<String>,
)
