package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.visuals.ACMG
import de.kevinmenden.genetikfa.core.visuals.Cytobands
import de.kevinmenden.genetikfa.core.visuals.VisualContent
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import de.kevinmenden.genetikfa.core.visuals.VisualQuiz
import de.kevinmenden.genetikfa.core.visuals.VisualSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Prüft die Kotlin-Version gegen die Testdaten, die die Swift-Version erzeugt (Tests/Fixtures).
 * Beide Apps müssen gleich rechnen und dieselben Dateien lesen können.
 */
class FixtureTest {
    private val dir = File(System.getProperty("fixtures") ?: "../../Tests/Fixtures")
    private fun load(name: String): JsonElement = Json.parseToJsonElement(File(dir, name).readText())
    private val JsonElement.str get() = jsonPrimitive.content
    private fun strings(e: JsonElement?) = e!!.jsonArray.map { it.str }

    @Test fun visualExamplesMatchSwift() {
        val fixtures = load("visual-examples.json").jsonArray
        assertEquals(VisualExamples.all.map { it.id }, fixtures.map { it.jsonObject["id"]!!.str })
        for ((ex, fx) in VisualExamples.all.zip(fixtures.map { it.jsonObject })) {
            val id = ex.id
            // Swift-JSON lesen ergibt dasselbe Beispiel, und Kotlin schreibt dasselbe JSON
            assertEquals(ex.spec, VisualSpec.decode(fx["spec"].toString()), id)
            assertEquals(fx["spec"], Json.parseToJsonElement(ex.spec.toJson()), id)
            assertEquals(strings(fx["problems"]), ex.spec.validate(), id)
            val q = VisualQuiz.question(ex.spec)
            assertEquals(fx["quiz"]!!.jsonObject["front"]!!.str, q.front, id)
            assertEquals(fx["quiz"]!!.jsonObject["back"]!!.str, q.back, id)

            when (val c = ex.spec.content) {
                is VisualContent.PedigreeContent -> {
                    val l = c.value.layout()
                    val layout = fx["layout"]!!.jsonObject
                    assertEquals(layout.keys, l.position.keys, id)
                    for ((pid, pos) in l.position) {
                        val (g, x) = layout[pid]!!.jsonArray.map { it.jsonPrimitive.double }
                        assertEquals(g.toInt(), pos.generation, "$id $pid")
                        assertEquals(x, pos.x, 1e-9, "$id $pid")
                    }
                    assertEquals(fx["couples"]!!.jsonArray.map { it.jsonObject["left"]!!.str to it.jsonObject["right"]!!.str },
                        l.couples.map { it.left to it.right }, id)
                    val a = c.value.assessInheritance()
                    val fa = fx["assessments"]!!.jsonArray.map { it.jsonObject }
                    assertEquals(fa.map { it["mode"]!!.str }, a.map { it.mode.json }, id)
                    assertEquals(fa.map { it["verdict"]!!.str }, a.map { it.verdict.label }, id)
                    assertEquals(fa.map { strings(it["reasons"]) }, a.map { it.reasons }, id)
                }
                is VisualContent.BayesContent -> {
                    val r = c.value.result()!!
                    val fr = fx["result"]!!.jsonObject
                    assertEquals(strings(fr["posterior"]), r.posterior.map { it.toString() }, id)
                    assertEquals(strings(fr["joint"]), r.joint.map { it.toString() }, id)
                    assertEquals(strings(fr["combined"]), r.combinedLikelihood.map { it.toString() }, id)
                    assertEquals(strings(fr["percent"]), r.posterior.map { it.percentString }, id)
                    assertEquals((fr["followUp"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content, r.followUpRisk?.toString(), id)
                }
                is VisualContent.PunnettContent -> {
                    val grid = fx["grid"]!!.jsonArray.map { row -> row.jsonArray.map { it.jsonObject } }
                    val mine = c.value.grid()
                    assertEquals(grid.map { r -> r.map { it["genotype"]!!.str } }, mine.map { r -> r.map { it.genotype } }, id)
                    assertEquals(grid.map { r -> r.map { it["sex"]!!.str } }, mine.map { r -> r.map { it.sex.json } }, id)
                    assertEquals(grid.map { r -> r.map { it["phenotype"]!!.str } }, mine.map { r -> r.map { it.phenotype.name.lowercase() } }, id)
                }
                is VisualContent.FlowchartContent ->
                    assertEquals(fx["levels"]!!.jsonArray.map { strings(it) }, c.value.levels().map { l -> l.map { it.id } }, id)
                is VisualContent.IdeogramContent -> {
                    val i = c.value
                    assertEquals((fx["karyotype"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content, i.karyotype, id)
                    val fd = fx["derivatives"]!!.jsonArray.map { it.jsonObject }
                    val d = i.derivatives()
                    assertEquals(fd.map { it["name"]!!.str }, d.map { it.name }, id)
                    assertEquals(fd.map { it["centromereOffset"]!!.jsonPrimitive.int }, d.map { it.centromereOffset }, id)
                    assertEquals(fd.map { f -> f["pieces"]!!.jsonArray.map { p -> p.jsonObject.let {
                        listOf(it["chromosome"]!!.str, it["start"]!!.str, it["end"]!!.str, it["reversed"]!!.jsonPrimitive.boolean.toString()) } } },
                        d.map { x -> x.pieces.map { listOf(it.chromosome, "${it.start}", "${it.end}", "${it.reversed}") } }, id)
                    assertEquals(fx["spans"]!!.jsonArray.map { s -> s.jsonArray.map { it.jsonPrimitive.int } },
                        i.regions.map { r -> r.span?.let { listOf(it.first, it.last) } ?: emptyList() }, id)
                }
                is VisualContent.ImprintingContent -> {
                    val fo = fx["outcomes"]!!.jsonArray.map { it.jsonObject }
                    val s = c.value
                    assertEquals(fo.map { it["label"]!!.str }, s.mechanisms.map { it.label }, id)
                    assertEquals(fo.map { it["phenotype"]!!.str }, s.mechanisms.map { s.outcome(it).phenotype }, id)
                    assertEquals(fo.map { it["methylation"]!!.str }, s.mechanisms.map { s.outcome(it).methylationResult }, id)
                    assertEquals(fo.map { it["risk"]!!.str }, s.mechanisms.map { s.outcome(it).recurrenceRisk }, id)
                    assertEquals(fo.map { o -> o["active"]!!.jsonObject.mapValues { it.value.jsonPrimitive.int } },
                        s.mechanisms.map { s.outcome(it).activeCopies }, id)
                }
                is VisualContent.AcmgContent -> {
                    val fa = fx["acmg"]!!.jsonObject
                    val r = ACMG.classify(c.value.criteria)
                    assertEquals(fa["richards"]!!.str, r.richards.raw, id)
                    assertEquals(fa["rule"]!!.str, r.rule, id)
                    assertEquals(fa["points"]!!.jsonPrimitive.int, r.points, id)
                    assertEquals(fa["pointsCategory"]!!.str, r.pointsCategory.raw, id)
                    assertEquals(fa["conflicting"]!!.jsonPrimitive.boolean, r.conflicting, id)
                }
                else -> {}
            }
        }
    }

    @Test fun fsrsMatchesSwift() {
        val fsrs = FSRS()
        for (seq in load("fsrs-sequences.json").jsonArray.map { it.jsonObject }) {
            var s = MemoryState.new(Instant.ofEpochSecond(1_800_000_000))
            for (step in seq["steps"]!!.jsonArray.map { it.jsonObject }) {
                val at = Instant.ofEpochMilli((step["at"]!!.jsonPrimitive.double * 1000).toLong())
                s = fsrs.schedule(s, Rating.of(step["rating"]!!.jsonPrimitive.int), at)
                val ctx = "${seq["ratings"]} @ ${step["at"]}"
                assertEquals(step["phase"]!!.jsonPrimitive.int, s.phase.value, ctx)
                assertEquals(step["stability"]!!.jsonPrimitive.double, s.stability, 1e-9, ctx)
                assertEquals(step["difficulty"]!!.jsonPrimitive.double, s.difficulty, 1e-9, ctx)
                assertEquals(step["due"]!!.jsonPrimitive.double, s.due.toEpochMilli() / 1000.0, 0.01, ctx)
                assertEquals(step["reps"]!!.jsonPrimitive.int, s.reps, ctx)
                assertEquals(step["lapses"]!!.jsonPrimitive.int, s.lapses, ctx)
                assertEquals(step["label"]!!.str, IntervalFormatter.short(at, s.due), ctx)
            }
        }
    }

    @Test fun readsSwiftExportAndWritesTheSameJSON() {
        val text = File(dir, "export-v1.json").readText()
        val export = StudyExport.fromJson(text)
        assertEquals(1, export.cards.size)
        assertEquals("33333333-3333-4333-8333-333333333333", export.cards[0].id)
        assertEquals("44444444-4444-4444-8444-444444444444", export.cards[0].visualID)
        assertEquals(CardPhase.REVIEW, export.cards[0].memory.phase)
        assertEquals(Rating.GOOD, export.reviews[0].rating)
        assertEquals(VisualExamples.bayesXLR, VisualSpec.decode(export.visuals!![0].spec))
        // Kotlin schreibt inhaltlich dasselbe JSON (Schlüsselreihenfolge egal)
        assertEquals(Json.parseToJsonElement(text), Json.parseToJsonElement(export.toJson()))
        // FSRS-Stand im Export entspricht der Kotlin-Rechnung
        val now = Instant.ofEpochSecond(1_800_000_000)
        val mine = FSRS().schedule(MemoryState.new(now), Rating.GOOD, now)
        assertEquals(mine.stability, export.cards[0].memory.stability, 1e-12)
        assertEquals(mine.due, export.cards[0].memory.due)
    }

    /** Prompt, Schema und Bandendaten liegen als Dateien vor; sie müssen den Texten in der Swift-Version entsprechen. */
    @Test fun sharedTextsMatchSwiftSources() {
        val root = dir.parentFile.parentFile
        val visuals = File(root, "Packages/GenetikCore/Sources/GenetikCore/Visuals")
        val bands = File(visuals, "ChromosomeBandData.swift").readText()
            .substringAfter("static let raw = \"\"\"\n").substringBefore("\n\"\"\"")
        assertEquals(bands.trim(), Cytobands.raw.trim())
        val gen = File(visuals, "VisualGeneration.swift").readText()
        val prompt = gen.substringAfter("public static let systemPrompt = \"\"\"\n").substringBefore("\n    \"\"\"")
            .lines().joinToString("\n") { it.removePrefix("    ") }.replace("\\\n", "")
        assertEquals(prompt, VisualGeneration.systemPrompt)
        val schema = gen.substringAfter("public static let jsonSchema: String = #\"\"\"\n").substringBefore("\n    \"\"\"#")
        assertEquals(Json.parseToJsonElement(schema), Json.parseToJsonElement(VisualGeneration.jsonSchema))
        assertEquals(24, Cytobands.chromosomeNames.size)
        assertEquals(248_956_422, Cytobands.length("1"))
    }

}
