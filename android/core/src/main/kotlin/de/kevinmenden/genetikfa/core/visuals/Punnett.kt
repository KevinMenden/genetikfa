package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.Serializable

/** Kreuzungsschema, wie `Punnett.swift`. Allele als kurze Texte, z. B. „A“/„a“ oder „XA“/„Xa“/„Y“. */
@Serializable
data class PunnettSpec(
    val mode: InheritanceMode,
    /** Zwei Allele der Mutter */
    val mother: List<String>,
    /** Zwei Allele des Vaters (bei X-chromosomal: X-Allel und „Y“) */
    val father: List<String>,
    /** Das krankheitsverursachende Allel, z. B. „a“ oder „Xa“ */
    val mutantAllele: String,
) {
    enum class Phenotype(val label: String) { AFFECTED("betroffen"), CARRIER("Anlageträger"), UNAFFECTED("gesund") }

    data class Cell(val fromMother: String, val fromFather: String, val sex: Pedigree.Sex, val phenotype: Phenotype) {
        val genotype get() = fromMother + fromFather
    }

    val isXLinked get() = mode == InheritanceMode.XLD || mode == InheritanceMode.XLR

    fun validate(): List<String> {
        val p = mutableListOf<String>()
        if (mode == InheritanceMode.MT) p += "Für mitochondriale Vererbung gibt es kein Kreuzungsschema."
        if (mother.size != 2) p += "Die Mutter braucht zwei Allele."
        if (father.size != 2) p += "Der Vater braucht zwei Allele."
        if (isXLinked) {
            if ("Y" in mother) p += "Die Mutter kann kein Y haben."
            if (father.size == 2 && father.count { it == "Y" } != 1) p += "Der Vater braucht genau ein Y."
        }
        if (mutantAllele !in mother + father) p += "Das Allel „$mutantAllele“ kommt bei keinem Elternteil vor."
        return p
    }

    /** Zeilen = Allele der Mutter, Spalten = Allele des Vaters */
    fun grid(): List<List<Cell>> {
        if (mother.size != 2 || father.size != 2) return emptyList()
        return mother.map { m ->
            father.map { f ->
                val sex = if (isXLinked) (if (f == "Y") Pedigree.Sex.MALE else Pedigree.Sex.FEMALE) else Pedigree.Sex.UNKNOWN
                val n = listOf(m, f).count { it == mutantAllele }
                val recessive = if (n == 2) Phenotype.AFFECTED else if (n == 1) Phenotype.CARRIER else Phenotype.UNAFFECTED
                val phenotype = when (mode) {
                    InheritanceMode.AD, InheritanceMode.XLD, InheritanceMode.MT -> if (n > 0) Phenotype.AFFECTED else Phenotype.UNAFFECTED
                    InheritanceMode.AR -> recessive
                    InheritanceMode.XLR -> if (sex == Pedigree.Sex.MALE) (if (n > 0) Phenotype.AFFECTED else Phenotype.UNAFFECTED) else recessive
                }
                Cell(m, f, sex, phenotype)
            }
        }
    }

    /** Anteile je Ausprägung, bei X-chromosomal getrennt nach Geschlecht (Anteil innerhalb des Geschlechts) */
    data class Summary(val group: String, val shares: List<Pair<Phenotype, Fraction>>)

    fun summary(): List<Summary> {
        val cells = grid().flatten()
        if (cells.isEmpty()) return emptyList()
        fun shares(cs: List<Cell>) = Phenotype.entries.mapNotNull { ph ->
            val n = cs.count { it.phenotype == ph }
            if (n == 0) null else ph to Fraction(n, cs.size)
        }
        if (isXLinked) {
            return listOf("Söhne" to Pedigree.Sex.MALE, "Töchter" to Pedigree.Sex.FEMALE).mapNotNull { (name, sex) ->
                val cs = cells.filter { it.sex == sex }
                if (cs.isEmpty()) null else Summary(name, shares(cs))
            }
        }
        return listOf(Summary("Kinder", shares(cells)))
    }
}
