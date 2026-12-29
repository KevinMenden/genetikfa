package de.kevinmenden.genetikfa.ui.visuals.render

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.core.visuals.ACMG
import de.kevinmenden.genetikfa.core.visuals.ACMGSpec
import de.kevinmenden.genetikfa.core.visuals.ImprintingScheme

private fun parentColor(p: ImprintingScheme.Parent) = if (p == ImprintingScheme.Parent.MATERNAL) VisualStyle.maternal else VisualStyle.paternal

/** Imprinting/UPD: je Mechanismus die beiden Homologe, aktive Gene und Folgen */
@Composable
fun ImprintingView(scheme: ImprintingScheme, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            if (scheme.region.isNotEmpty()) Muted("Region ${scheme.region}")
            LegendItem(VisualStyle.maternal, "mütterliches Muster")
            LegendItem(VisualStyle.paternal, "väterliches Muster")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Hint("Aktiv vom")
            Chips(scheme.genes.map { "${it.name}: ${it.expressedFrom.short}" to parentColor(it.expressedFrom) })
        }
        BoxWithConstraints {
            val perRow = (maxWidth / 320.dp).toInt().coerceIn(1, 3)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                scheme.mechanisms.chunked(perRow).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { m -> OutcomeCard(scheme, scheme.outcome(m), hideAnswers, Modifier.weight(1f)) }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutcomeCard(scheme: ImprintingScheme, o: ImprintingScheme.Outcome, hideAnswers: Boolean, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(o.mechanism.label, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            o.homologs.forEach { h ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Homolog(h)
                    Hint(if (h.origin == ImprintingScheme.Parent.MATERNAL) "von Mutter" else "von Vater")
                }
            }
            Spacer(Modifier.weight(1f))
            if (!hideAnswers) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                scheme.genes.forEach { g ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusIcon((o.activeCopies[g.name] ?: 0) > 0, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(g.name, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (!hideAnswers) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(o.phenotype, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (o.missingExpression.isEmpty()) VisualStyle.unaffected else VisualStyle.affected)
            Text("Methylierung: ${o.methylationResult}", style = MaterialTheme.typography.bodySmall)
            Text("Wiederholungsrisiko: ${o.recurrenceRisk}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Homolog(h: ImprintingScheme.Homolog) {
    val color = parentColor(h.imprint)
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp, 64.dp)) {
            val r = CornerRadius(size.width / 2)
            if (h.deleted) {
                drawRoundRect(color, cornerRadius = r, style = Stroke(2 * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * density, 3 * density))))
            } else {
                drawRoundRect(color.copy(alpha = 0.75f), cornerRadius = r)
                drawRoundRect(color, cornerRadius = r, style = Stroke(2 * density))
            }
        }
        if (h.deleted) Text("Del", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = VisualStyle.affected)
        else if (h.mutated.isNotEmpty()) Icon(Icons.Filled.Bolt, "Mutation", Modifier.size(14.dp), tint = Color.White)
    }
}

fun acmgColor(c: ACMG.Category): Color = when (c) {
    ACMG.Category.PATHOGENIC -> VisualStyle.affected
    ACMG.Category.LIKELY_PATHOGENIC -> Color(0xFFE07340)
    ACMG.Category.VUS -> Color.Gray
    ACMG.Category.LIKELY_BENIGN -> Color(0xFF59B380)
    ACMG.Category.BENIGN -> VisualStyle.unaffected
}

/** ACMG/AMP-Rechner: Kriterien an- und abwählen, Klasse nach Regeln und nach Punkten */
@Composable
fun AcmgView(spec: ACMGSpec, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    val initial = remember(spec) { spec.criteria.mapNotNull { ACMG.parse(it)?.code } }
    val selected = remember(spec) { mutableStateListOf<String>().apply { addAll(initial) } }
    val result = ACMG.classify(selected.toList())
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(spec.variant, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
            if (selected.toList() != initial) TextButton(onClick = { selected.clear(); selected.addAll(initial) }) { Text("Zurücksetzen") }
        }
        if (!hideAnswers) ResultPanel(result)
        CriteriaGrid(ACMG.Direction.PATHOGENIC, selected)
        CriteriaGrid(ACMG.Direction.BENIGN, selected)
        Hint("Antippen wählt ein Kriterium, gedrückt halten ändert die Stärke. Regeln nach Richards et al. 2015, Punkte nach Tavtigian et al. 2020; ClinGen-Empfehlungen zu einzelnen Kriterien beachten.")
    }
}

@Composable
private fun ResultPanel(r: ACMG.Result) {
    val color = acmgColor(r.richards)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.10f)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Klasse ${r.richards.classNumber}", color = color, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Text(r.richards.raw, color = color, style = MaterialTheme.typography.titleMedium)
        }
        Text("Regel: ${r.rule}", style = MaterialTheme.typography.bodyMedium)
        if (r.conflicting) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WarningAmber, null, tint = VisualStyle.carrier, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text("Pathogene und benigne Kriterien gleichzeitig", color = VisualStyle.carrier, style = MaterialTheme.typography.bodyMedium)
        }
        PointsScale(r.points)
        val same = r.pointsCategory == r.richards
        Text("Punkte: ${r.points} → ${r.pointsCategory.raw}" + if (same) "" else "  (weicht von den Regeln ab)",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (same) FontWeight.Normal else FontWeight.SemiBold))
    }
}

/** Punkteskala −10 … +12 mit Klassengrenzen */
@Composable
private fun PointsScale(points: Int) {
    val lower = -10; val upper = 12
    BoxWithConstraints(Modifier.fillMaxWidth().height(24.dp)) {
        val w = maxWidth
        fun x(v: Int) = w * ((v.coerceIn(lower, upper + 1) - lower).toFloat() / (upper + 1 - lower))
        listOf(Triple(-10, -7, ACMG.Category.BENIGN), Triple(-6, -1, ACMG.Category.LIKELY_BENIGN), Triple(0, 5, ACMG.Category.VUS),
            Triple(6, 9, ACMG.Category.LIKELY_PATHOGENIC), Triple(10, 12, ACMG.Category.PATHOGENIC)).forEach { (a, b, c) ->
            Box(Modifier.offset(x = x(a), y = 12.dp).size(width = (x(b + 1) - x(a) - 2.dp).coerceAtLeast(2.dp), height = 8.dp)
                .background(acmgColor(c).copy(alpha = 0.6f)))
        }
        Icon(Icons.Filled.ArrowDropDown, "Punkte ${points}", Modifier.offset(x = x(points) - 10.dp, y = (-4).dp).size(20.dp))
    }
}

@Composable
private fun CriteriaGrid(direction: ACMG.Direction, selected: MutableList<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (direction == ACMG.Direction.PATHOGENIC) "Pathogen" else "Benigne", style = MaterialTheme.typography.titleMedium)
        BoxWithConstraints {
            val perRow = (maxWidth / 240.dp).toInt().coerceIn(1, 4)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ACMG.criteria.filter { it.direction == direction }.chunked(perRow).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { CriterionChip(it, selected, Modifier.weight(1f)) }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CriterionChip(c: ACMG.Criterion, selected: MutableList<String>, modifier: Modifier) {
    val current = selected.mapNotNull(ACMG::parse).firstOrNull { it.criterion.code == c.code }
    val on = current != null
    val accent = if (c.direction == ACMG.Direction.PATHOGENIC) VisualStyle.affected else VisualStyle.unaffected
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    fun removeThis() { selected.removeAll { ACMG.parse(it)?.criterion?.code == c.code } }
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 82.dp).clip(shape)
                .background(if (on) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer)
                .border(1.5.dp, if (on) accent else Color.Transparent, shape)
                .combinedClickable(onClick = { if (on) removeThis() else selected.add(c.code) }, onLongClick = { menu = true })
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(current?.code ?: c.code, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold))
                Hint((current?.strength ?: c.defaultStrength).label)
            }
            Text(c.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            ACMG.Strength.entries.filter { it != ACMG.Strength.STAND_ALONE || c.code == "BA1" }.forEach { s ->
                DropdownMenuItem(text = { Text(s.label) }, onClick = {
                    removeThis()
                    selected.add(if (s == c.defaultStrength) c.code else "${c.code}_${s.raw.replace(" ", "")}")
                    menu = false
                })
            }
        }
    }
}
