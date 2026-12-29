package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

data class ChromosomeBand(
    val chromosome: String,
    /** „p“ oder „q“ */
    val arm: String,
    /** „11.2“ */
    val band: String,
    val start: Int,
    val end: Int,
    /** gneg, gpos25…gpos100, acen, gvar, stalk */
    val stain: String,
) {
    val name get() = arm + band
}

/**
 * Chromosomenbanden (ISCN, ca. 400 Banden, GRCh38). Quelle: ideogram.js (CC0-1.0), ursprünglich NCBI.
 * Daten in `resources/genetikfa/cytobands-400.txt`, identisch mit `ChromosomeBandData.swift`.
 */
object Cytobands {
    /** Reihenfolge wie im Karyogramm */
    val chromosomeNames: List<String> = (1..22).map { it.toString() } + listOf("X", "Y")
    val acrocentric = setOf("13", "14", "15", "21", "22")

    val raw: String by lazy {
        Cytobands::class.java.getResourceAsStream("/genetikfa/cytobands-400.txt")!!.bufferedReader().readText()
    }

    val bands: Map<String, List<ChromosomeBand>> by lazy {
        val result = LinkedHashMap<String, MutableList<ChromosomeBand>>()
        for (line in raw.lineSequence()) {
            val p = line.split(' ').filter { it.isNotEmpty() }
            if (p.size != 6) continue
            val s = p[3].toIntOrNull() ?: continue
            val e = p[4].toIntOrNull() ?: continue
            result.getOrPut(p[0]) { mutableListOf() } += ChromosomeBand(p[0], p[1], p[2], s, e, p[5])
        }
        result.mapValues { (_, v) -> v.sortedBy { it.start } }
    }

    fun length(chromosome: String) = bands[chromosome]?.lastOrNull()?.end ?: 0

    /** Position des Zentromers (Grenze p/q) */
    fun centromere(chromosome: String) = bands[chromosome]?.firstOrNull { it.arm == "q" }?.start ?: 0

    /** Normalisiert „15q11.2“, „q11.2“, „Q11“ → („q“, „11.2“) */
    fun parse(raw: String, chromosome: String): Pair<String, String>? {
        var s = raw.trim().lowercase()
        if (s.startsWith(chromosome.lowercase())) s = s.drop(chromosome.length)
        val arm = s.firstOrNull() ?: return null
        if (arm != 'p' && arm != 'q') return null
        return arm.toString() to s.drop(1)
    }

    /** Bereich einer Bande in Basenpaaren. „q11“ umfasst q11.1 und q11.2; „q10“/„p10“ = Zentromer; „pter“/„qter“ = Ende. */
    fun range(raw: String, chromosome: String): IntRange? {
        val list = bands[chromosome]?.takeIf { it.isNotEmpty() } ?: return null
        val lower = raw.trim().lowercase()
        if (lower == "pter") return 0..0
        if (lower == "qter") return length(chromosome)..length(chromosome)
        val (arm, band) = parse(raw, chromosome) ?: return null
        if (band.isEmpty()) return null
        if (band == "10") { val c = centromere(chromosome); return c..c }
        val matching = list.filter { b ->
            b.arm == arm && (b.band == band || b.band.startsWith("$band.") || (band.length == 1 && b.band.startsWith(band)))
        }
        if (matching.isEmpty()) {
            // Feinere Bande als in den Daten (z. B. q11.21 bei 400 Banden): auf die gröbere zurückfallen
            var shorter = band.dropLast(1)
            if (shorter.endsWith(".")) shorter = shorter.dropLast(1)
            return if (shorter.isEmpty() || shorter == band) null else range(arm + shorter, chromosome)
        }
        return matching.first().start..matching.last().end
    }

    fun isValid(chromosome: String) = bands.containsKey(chromosome)
}

/** Chromosomen-Ideogramm mit markierten Regionen und optional einer Translokation. Wie `Ideogram.swift`. */
@Serializable
data class IdeogramSpec(
    /** Welche Chromosomen gezeichnet werden (bei Translokation werden die beteiligten ergänzt) */
    val chromosomes: List<String> = emptyList(),
    val regions: List<Region> = emptyList(),
    val translocation: Translocation? = null,
    /** „XX“ oder „XY“ für die Karyotypformel */
    val sex: String? = null,
) {
    @Serializable(with = RegionKind.Serializer::class)
    enum class RegionKind(override val json: String) : JsonName {
        DELETION("deletion"), DUPLICATION("duplication"), IMPRINTED("imprinted"), GENE("gene"), OTHER("other");
        object Serializer : LenientEnumSerializer<RegionKind>("RegionKind", entries.toTypedArray(), OTHER)
    }

    @Serializable
    data class Region(
        val chromosome: String,
        /** Bande, z. B. „q11.2“ */
        val from: String,
        /** Bande bis einschließlich (leer = wie [from]) */
        val to: String? = null,
        val label: String = "",
        val kind: RegionKind = RegionKind.OTHER,
    ) {
        /** Basenpaare von–bis (null = Bande unbekannt) */
        val span: IntRange?
            get() {
                val a = Cytobands.range(from, chromosome) ?: return null
                val b = Cytobands.range(to ?: from, chromosome) ?: return null
                return min(a.first, b.first)..max(a.last, b.last)
            }
    }

    @Serializable
    data class Translocation(
        val kind: Kind,
        val chromosomeA: String,
        val breakpointA: String,
        val chromosomeB: String,
        val breakpointB: String,
    ) {
        @Serializable(with = Kind.Serializer::class)
        enum class Kind(override val json: String) : JsonName {
            RECIPROCAL("reciprocal"), ROBERTSONIAN("robertsonian");
            object Serializer : StrictEnumSerializer<Kind>("TranslocationKind", entries.toTypedArray())
        }
    }

    /** Normale Chromosomen in Anzeige-Reihenfolge, ohne Doppelte */
    val shownChromosomes: List<String>
        get() {
            val list = chromosomes.map(::normalize) + regions.map { normalize(it.chromosome) } +
                (translocation?.let { listOf(normalize(it.chromosomeA), normalize(it.chromosomeB)) } ?: emptyList())
            return list.distinct()
        }

    companion object {
        fun normalize(s: String): String {
            var t = s.trim()
            if (t.lowercase().startsWith("chr")) t = t.drop(3)
            return if (t.uppercase() == "X" || t.uppercase() == "Y") t.uppercase() else t
        }

        /** Distales Stück ab dem Bruchpunkt (bei q: Bande bis qter, bei p: pter bis Bande) */
        internal fun distal(chromosome: String, breakpoint: String): Pair<Piece, String>? {
            val (arm, _) = Cytobands.parse(breakpoint, chromosome) ?: return null
            val r = Cytobands.range(breakpoint, chromosome) ?: return null
            val len = Cytobands.length(chromosome)
            return if (arm == "q") Piece(chromosome, r.first, len, false) to "q" else Piece(chromosome, 0, r.last, false) to "p"
        }
    }

    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (shownChromosomes.isEmpty()) p += "Kein Chromosom angegeben."
        for (c in shownChromosomes) if (!Cytobands.isValid(c)) p += "Chromosom „$c“ gibt es nicht."
        for (r in regions) {
            val c = normalize(r.chromosome)
            if (!Cytobands.isValid(c)) continue
            if (r.copy(chromosome = c).span == null) p += "Bande ${r.from}${r.to?.let { "–$it" } ?: ""} auf Chromosom $c unbekannt."
        }
        translocation?.let { t ->
            val a = normalize(t.chromosomeA); val b = normalize(t.chromosomeB)
            if (a == b) p += "Eine Translokation braucht zwei verschiedene Chromosomen."
            if (t.kind == Translocation.Kind.ROBERTSONIAN) {
                for (c in listOf(a, b)) if (c !in Cytobands.acrocentric)
                    p += "Robertson-Translokationen betreffen nur akrozentrische Chromosomen (13, 14, 15, 21, 22), nicht $c."
            } else {
                if (Cytobands.isValid(a) && Cytobands.range(t.breakpointA, a) == null) p += "Bruchpunkt ${t.breakpointA} auf $a unbekannt."
                if (Cytobands.isValid(b) && Cytobands.range(t.breakpointB, b) == null) p += "Bruchpunkt ${t.breakpointB} auf $b unbekannt."
            }
        }
        return p
    }

    /** Stück eines Chromosoms in einem Derivat, von oben (pter-Seite) nach unten */
    data class Piece(
        val chromosome: String,
        val start: Int,
        val end: Int,
        /** true: von [end] nach [start] gezeichnet (umgedreht angesetzt) */
        val reversed: Boolean,
    ) {
        val length get() = end - start
    }

    data class Derivative(
        val name: String,
        val pieces: List<Piece>,
        /** Position des Zentromers vom oberen Ende (bp) */
        val centromereOffset: Int,
    ) {
        val length get() = pieces.sumOf { it.length }
    }

    fun derivatives(): List<Derivative> {
        val t = translocation ?: return emptyList()
        if (validate().isNotEmpty()) return emptyList()
        val a = normalize(t.chromosomeA); val b = normalize(t.chromosomeB)
        if (t.kind == Translocation.Kind.ROBERTSONIAN) {
            val ca = Cytobands.centromere(a); val cb = Cytobands.centromere(b)
            // q-Arm von B umgedreht oben, Zentromer, q-Arm von A
            val top = Piece(b, cb, Cytobands.length(b), true)
            val bottom = Piece(a, ca, Cytobands.length(a), false)
            return listOf(Derivative("der($a;$b)(q10;q10)", listOf(top, bottom), top.length))
        }
        val da = distal(a, t.breakpointA) ?: return emptyList()
        val db = distal(b, t.breakpointB) ?: return emptyList()
        fun derivative(x: String, lost: Pair<Piece, String>, gained: Pair<Piece, String>): Derivative {
            val len = Cytobands.length(x)
            val kept = if (lost.second == "q") Piece(x, 0, lost.first.start, false) else Piece(x, lost.first.end, len, false)
            // Das fremde Stück wird mit seinem Bruchende an den Bruch angesetzt
            return if (lost.second == "q") {
                val g = gained.first.copy(reversed = gained.second == "p")
                Derivative("der($x)", listOf(kept, g), Cytobands.centromere(x))
            } else {
                val g = gained.first.copy(reversed = gained.second == "q")
                Derivative("der($x)", listOf(g, kept), g.length + Cytobands.centromere(x) - kept.start)
            }
        }
        return listOf(derivative(a, da, db), derivative(b, db, da))
    }

    /** Karyotypformel des balancierten Trägers, z. B. „46,XX,t(11;22)(q23;q11.2)“ */
    val karyotype: String?
        get() {
            val t = translocation ?: return null
            val a = normalize(t.chromosomeA); val b = normalize(t.chromosomeB)
            val s = (sex ?: "XX").uppercase()
            fun band(raw: String, c: String) = Cytobands.parse(raw, c)?.let { it.first + it.second } ?: raw
            return when (t.kind) {
                Translocation.Kind.ROBERTSONIAN -> "45,$s,der($a;$b)(q10;q10)"
                Translocation.Kind.RECIPROCAL -> "46,$s,t($a;$b)(${band(t.breakpointA, a)};${band(t.breakpointB, b)})"
            }
        }
}
