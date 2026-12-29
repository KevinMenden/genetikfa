package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.Serializable

/** Ablaufdiagramm, z. B. Diagnostikpfad. Knoten werden in Ebenen angeordnet. Wie `Diagrams.swift`. */
@Serializable
data class Flowchart(val nodes: List<Node>, val edges: List<Edge>) {
    @Serializable(with = Style.Serializer::class)
    enum class Style(override val json: String) : JsonName {
        START("start"), STEP("step"), DECISION("decision"), RESULT("result");
        object Serializer : LenientEnumSerializer<Style>("Style", entries.toTypedArray(), STEP)
    }

    @Serializable data class Node(val id: String, val text: String, val style: Style = Style.STEP)
    @Serializable data class Edge(val from: String, val to: String, val label: String? = null)

    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (nodes.isEmpty()) p += "Das Ablaufdiagramm hat keine Schritte."
        val seen = HashSet<String>()
        for (n in nodes) if (!seen.add(n.id)) p += "Schritt „${n.id}“ kommt doppelt vor."
        for (e in edges) {
            if (e.from !in seen) p += "Pfeil von unbekanntem Schritt „${e.from}“."
            if (e.to !in seen) p += "Pfeil zu unbekanntem Schritt „${e.to}“."
        }
        return p
    }

    /** Ebene je Knoten (längster Weg ab einem Startknoten; Rückwärtspfeile werden ignoriert) */
    fun levels(): List<List<Node>> {
        val ids = nodes.map { it.id }
        val level = HashMap<String, Int>()
        val incoming = edges.groupBy { it.to }
        val visiting = HashSet<String>()
        fun depth(id: String): Int {
            level[id]?.let { return it }
            if (id in visiting) return 0
            visiting += id
            val parents = incoming[id].orEmpty().map { it.from }.filter { it in ids }
            val d = parents.maxOfOrNull { depth(it) + 1 } ?: 0
            visiting -= id
            level[id] = d
            return d
        }
        for (id in ids) depth(id)
        val maxLevel = level.values.maxOrNull() ?: return emptyList()
        return (0..maxLevel).map { l -> nodes.filter { level[it.id] == l } }
    }
}

/** Vergleichstabelle, z. B. Prader-Willi vs. Angelman. */
@Serializable
data class ComparisonTable(val columns: List<String>, val rows: List<Row>) {
    @Serializable data class Row(val label: String, val cells: List<String>)

    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (columns.size < 2) p += "Ein Vergleich braucht mindestens zwei Spalten."
        for (r in rows) if (r.cells.size != columns.size) p += "Zeile „${r.label}“ hat ${r.cells.size} statt ${columns.size} Einträge."
        return p
    }
}

/** Repeat-Bereiche einer Repeat-Erkrankung, z. B. HTT CAG. */
@Serializable
data class RepeatRanges(
    val gene: String,
    val repeatUnit: String,
    val disease: String = "",
    val ranges: List<Range>,
    /** z. B. Messwerte eines Falls */
    val markers: List<Marker> = emptyList(),
) {
    @Serializable(with = Category.Serializer::class)
    enum class Category(override val json: String, val label: String) : JsonName {
        NORMAL("normal", "normal"),
        INTERMEDIATE("intermediate", "Grauzone"),
        REDUCED_PENETRANCE("reducedPenetrance", "reduzierte Penetranz"),
        PREMUTATION("premutation", "Prämutation"),
        FULL_PENETRANCE("fullPenetrance", "volle Penetranz"),
        FULL_MUTATION("fullMutation", "Vollmutation");
        object Serializer : StrictEnumSerializer<Category>("Category", entries.toTypedArray())
    }

    @Serializable
    data class Range(
        val min: Int,
        /** null = nach oben offen */
        val max: Int? = null,
        val category: Category,
        val note: String? = null,
    ) {
        val label: String get() = max?.let { if (min == it) "$min" else "$min–$it" } ?: "≥ $min"
    }

    @Serializable data class Marker(val label: String, val value: Int)

    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (ranges.isEmpty()) p += "Keine Bereiche angegeben."
        ranges.forEachIndexed { i, r ->
            if (r.max != null && r.max < r.min) p += "Bereich ${r.label} endet vor seinem Anfang."
            if (r.max == null && i != ranges.size - 1) p += "Nur der letzte Bereich darf nach oben offen sein."
            val prevMax = if (i > 0) ranges[i - 1].max else null
            if (prevMax != null && r.min != prevMax + 1) {
                p += if (r.min <= prevMax) "Bereiche ${ranges[i - 1].label} und ${r.label} überlappen."
                else "Lücke zwischen ${ranges[i - 1].label} und ${r.label}."
            }
        }
        return p
    }

    fun category(value: Int): Category? = ranges.firstOrNull { value >= it.min && value <= (it.max ?: Int.MAX_VALUE) }?.category
}
