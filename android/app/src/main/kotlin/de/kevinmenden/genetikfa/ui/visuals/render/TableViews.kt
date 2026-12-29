package de.kevinmenden.genetikfa.ui.visuals.render

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.core.visuals.BayesProblem
import de.kevinmenden.genetikfa.core.visuals.ComparisonTable
import de.kevinmenden.genetikfa.core.visuals.Fraction
import de.kevinmenden.genetikfa.core.visuals.Pedigree
import de.kevinmenden.genetikfa.core.visuals.PunnettSpec
import de.kevinmenden.genetikfa.core.visuals.RepeatRanges

/** Bayes-Tabelle, wie sie in der Beratung aufgeschrieben wird. Alle Werte rechnet die App selbst. */
@Composable
fun BayesTableView(problem: BayesProblem, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    val labelWidth = 200.dp
    val colWidth = 150.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Muted(problem.question)
        val r = problem.result()
        if (r == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = VisualStyle.affected)
                Spacer(Modifier.width(8.dp)); Text("Die Angaben passen nicht zusammen.")
            }
            return@Column
        }
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Column(Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp)
                .width(IntrinsicSize.Max)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(labelWidth))
                    problem.hypotheses.forEach {
                        Text(it.label, Modifier.width(colWidth).padding(vertical = 10.dp), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleSmall)
                    }
                }
                HorizontalDivider()
                @Composable
                fun row(label: String, note: String? = null, highlighted: Boolean = false, value: @Composable (Int) -> Unit) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(labelWidth).padding(vertical = 8.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal),
                                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            if (note != null) Hint(note)
                        }
                        problem.hypotheses.indices.forEach { i ->
                            Box(Modifier.width(colWidth).padding(vertical = 8.dp), contentAlignment = Alignment.Center) { value(i) }
                        }
                    }
                    HorizontalDivider()
                }
                row("A priori") { FractionText(problem.hypotheses[it].prior) }
                problem.observations.forEach { o -> row("Bedingt: ${o.label}") { FractionText(o.likelihoods[it]) } }
                row("Gemeinsam", "A priori × bedingt") { FractionText(r.joint[it], hidden = hideAnswers) }
                row("A posteriori", "Gemeinsam ÷ Summe", highlighted = true) { FractionText(r.posterior[it], hidden = hideAnswers, emphasized = true) }
            }
        }
        if (!hideAnswers) {
            val total = r.joint.fold(Fraction.ZERO) { a, b -> a + b }
            Text("Summe der gemeinsamen Wahrscheinlichkeiten: ${r.joint.joinToString(" + ")} = $total. " +
                "A posteriori „${problem.hypotheses[0].label}“ = ${r.joint[0]} ÷ $total = ${r.posterior[0]} (${r.posterior[0].percentString}).",
                style = MaterialTheme.typography.bodyMedium)
            val follow = problem.followUp
            val risk = r.followUpRisk
            if (follow != null && risk != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(VisualStyle.carrier.copy(alpha = 0.12f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(follow.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    FractionText(risk, emphasized = true)
                }
            }
        }
    }
}

/** Kreuzungsschema: Zeilen Mutter, Spalten Vater */
@Composable
fun PunnettView(spec: PunnettSpec, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    val grid = spec.grid()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Muted(spec.mode.label)
        Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(90.dp)) { Hint("♂ Vater →"); Hint("♀ Mutter ↓") }
                spec.father.forEach { AlleleHeader(it, 120.dp) }
            }
            grid.forEachIndexed { r, cells ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AlleleHeader(spec.mother.getOrElse(r) { "" }, 90.dp)
                    cells.forEach { PunnettCell(it, hideAnswers) }
                }
            }
        }
        if (!hideAnswers) spec.summary().forEach { s ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${s.group}:", style = MaterialTheme.typography.titleSmall)
                Text(s.shares.joinToString(", ") { "${it.second} ${it.first.label}" })
            }
        }
    }
}

@Composable
private fun AlleleHeader(allele: String, width: Dp) {
    Text(allele, Modifier.width(width), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold))
}

@Composable
private fun PunnettCell(c: PunnettSpec.Cell, hideAnswers: Boolean) {
    val color = if (hideAnswers) MaterialTheme.colorScheme.outline else VisualStyle.color(c.phenotype)
    Column(Modifier.width(120.dp).heightIn(min = 78.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.12f)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
        Text(c.genotype, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace))
        if (!hideAnswers) {
            val sex = when (c.sex) { Pedigree.Sex.MALE -> "♂ "; Pedigree.Sex.FEMALE -> "♀ "; else -> "" }
            Text(sex + c.phenotype.label, color = color, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Vergleichstabelle */
@Composable
fun ComparisonView(table: ComparisonTable, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.horizontalScroll(rememberScrollState())) {
        Column(Modifier.width(IntrinsicSize.Max)) {
            Row {
                Spacer(Modifier.width(170.dp))
                table.columns.forEach {
                    Text(it, Modifier.width(240.dp).padding(horizontal = 8.dp, vertical = 10.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
            HorizontalDivider()
            table.rows.forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Text(row.label, Modifier.width(170.dp).padding(vertical = 10.dp), style = MaterialTheme.typography.titleSmall)
                    row.cells.forEach {
                        Text(if (hideAnswers) "…" else it, Modifier.width(240.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

/** Repeat-Bereiche als farbige Leiste, gleich breite Abschnitte mit Grenzwerten */
@Composable
fun RepeatRangesView(ranges: RepeatRanges, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Muted("${ranges.gene} · ${ranges.repeatUnit}-Repeats" + if (ranges.disease.isEmpty()) "" else " · ${ranges.disease}")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(14.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            ranges.ranges.forEach { r ->
                Column(Modifier.weight(1f).heightIn(min = 72.dp).background(if (hideAnswers) Color.Gray else VisualStyle.color(r.category))
                    .padding(horizontal = 6.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(r.label, color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(if (hideAnswers) "?" else r.category.label, color = Color.White, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (!hideAnswers) ranges.ranges.forEach { r -> r.note?.let { Hint("${r.label}: $it") } }
        ranges.markers.forEach { m ->
            val cat = ranges.category(m.value)
            val color = cat?.let { VisualStyle.color(it) } ?: MaterialTheme.colorScheme.onSurface
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ArrowDropUp, null, tint = color, modifier = Modifier.size(22.dp))
                Text("${m.label}: ${m.value} Repeats" + if (hideAnswers || cat == null) "" else " → ${cat.label}", color = color)
            }
        }
    }
}

@Composable
internal fun Chips(items: List<Pair<String, Color>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (t, c) ->
            Text(t, Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium)
        }
    }
}
