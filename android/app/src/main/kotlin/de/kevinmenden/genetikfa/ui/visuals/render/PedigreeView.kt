package de.kevinmenden.genetikfa.ui.visuals.render

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kevinmenden.genetikfa.core.visuals.Pedigree
import de.kevinmenden.genetikfa.core.visuals.Verdict

@Composable
fun PedigreeView(pedigree: Pedigree, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Zoomable { PedigreeDiagram(pedigree) }
        PedigreeLegend()
        if (!hideAnswers) InheritanceAssessmentView(pedigree)
    }
}

private const val UNIT = 92f
private const val GEN_HEIGHT = 118f
private const val SYMBOL = 34f
private const val LEFT = 44f
private const val TOP = 22f

/** „II-3“: Generation römisch, Nummer von links */
fun pedigreeNumbering(l: Pedigree.Layout): Map<String, String> {
    val result = HashMap<String, String>()
    l.position.entries.groupBy { it.value.generation }.forEach { (g, entries) ->
        entries.sortedBy { it.value.x }.forEachIndexed { i, e -> result[e.key] = "${VisualStyle.roman(g + 1)}-${i + 1}" }
    }
    return result
}

/**
 * Stammbaum mit üblichen Symbolen: Quadrat männlich, Kreis weiblich, Raute unbekannt, gefüllt = betroffen,
 * Punkt = Anlageträger, Schrägstrich = verstorben, Pfeil = Indexperson.
 */
@Composable
fun PedigreeDiagram(pedigree: Pedigree) {
    val layout = remember(pedigree) { pedigree.layout() }
    val numbers = remember(layout) { pedigreeNumbering(layout) }
    val measurer = rememberTextMeasurer()
    val line = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val background = MaterialTheme.colorScheme.surface
    val width = LEFT + layout.width.toFloat() * UNIT + 16
    val height = TOP + layout.generationCount * GEN_HEIGHT
    val summary = "Stammbaum mit ${pedigree.people.size} Personen, davon ${pedigree.people.count { it.affected }} betroffen"
    Canvas(Modifier.size(width.dp, height.dp).semantics { contentDescription = summary }) {
        drawPedigree(pedigree, layout, numbers, measurer, line, muted, background)
    }
}

private fun DrawScope.drawPedigree(
    pedigree: Pedigree, l: Pedigree.Layout, numbers: Map<String, String>, measurer: TextMeasurer,
    line: Color, muted: Color, background: Color,
) {
    val d = density
    fun center(id: String): Offset? = l.position[id]?.let {
        Offset((LEFT + it.x.toFloat() * UNIT + UNIT / 2) * d, (TOP + it.generation * GEN_HEIGHT + SYMBOL / 2) * d)
    }
    val s = SYMBOL * d
    val thin = Stroke(1.6f * d, cap = StrokeCap.Round)
    val medium = Stroke(1.8f * d)

    fun text(t: String, at: Offset, style: TextStyle, anchorTop: Boolean) {
        val m = measurer.measure(t, style)
        val x = at.x - m.size.width / 2
        val y = if (anchorTop) at.y else at.y - m.size.height / 2
        drawText(m, topLeft = Offset(x, y))
    }

    for (g in 0 until l.generationCount) {
        text(VisualStyle.roman(g + 1), Offset(16 * d, (TOP + g * GEN_HEIGHT + SYMBOL / 2) * d),
            TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = muted), anchorTop = false)
    }

    for (c in l.couples) {
        val a = center(c.left) ?: continue
        val b = center(c.right) ?: continue
        val (left, right) = if (a.x < b.x) a to b else b to a
        drawLine(line, Offset(left.x + s / 2, left.y), Offset(right.x - s / 2, right.y), thin.width, StrokeCap.Round)
        val kids = c.children.mapNotNull(::center)
        if (kids.isEmpty()) continue
        val mid = Offset((a.x + b.x) / 2, a.y)
        val sibY = mid.y + GEN_HEIGHT * d * 0.5f
        drawLine(line, mid, Offset(mid.x, sibY), thin.width, StrokeCap.Round)
        val xs = kids.map { it.x } + mid.x
        drawLine(line, Offset(xs.min(), sibY), Offset(xs.max(), sibY), thin.width, StrokeCap.Round)
        kids.forEach { k -> drawLine(line, Offset(k.x, sibY), Offset(k.x, k.y - s / 2), thin.width, StrokeCap.Round) }
    }

    for (person in pedigree.people) {
        val c = center(person.id) ?: continue
        val topLeft = Offset(c.x - s / 2, c.y - s / 2)
        val fill = if (person.affected) VisualStyle.affected else background
        when (person.sex) {
            Pedigree.Sex.MALE -> {
                drawRect(fill, topLeft, Size(s, s)); drawRect(line, topLeft, Size(s, s), style = medium)
            }
            Pedigree.Sex.FEMALE -> {
                drawCircle(fill, s / 2, c); drawCircle(line, s / 2, c, style = medium)
            }
            Pedigree.Sex.UNKNOWN -> {
                val e = 3 * d
                val p = Path().apply {
                    moveTo(c.x, topLeft.y - e); lineTo(c.x + s / 2 + e, c.y); lineTo(c.x, c.y + s / 2 + e); lineTo(c.x - s / 2 - e, c.y); close()
                }
                drawPath(p, fill); drawPath(p, line, style = medium)
            }
        }
        if (person.carrier) drawCircle(line, 5 * d, c)
        if (person.deceased) drawLine(line, Offset(topLeft.x - 6 * d, c.y + s / 2 + 6 * d), Offset(c.x + s / 2 + 6 * d, topLeft.y - 6 * d), medium.width)
        if (person.proband) {
            val tip = Offset(topLeft.x - 3 * d, c.y + s / 2 + 3 * d)
            val w = 2 * d
            drawLine(line, Offset(tip.x - 16 * d, tip.y + 16 * d), tip, w, StrokeCap.Round)
            drawLine(line, tip, Offset(tip.x - 7 * d, tip.y + 1 * d), w, StrokeCap.Round)
            drawLine(line, tip, Offset(tip.x - 1 * d, tip.y + 7 * d), w, StrokeCap.Round)
        }
        val below = c.y + s / 2
        text(numbers[person.id] ?: person.id, Offset(c.x, below + 6 * d), TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = muted), true)
        person.label?.takeIf { it.isNotEmpty() }?.let {
            text(it, Offset(c.x, below + 20 * d), TextStyle(fontSize = 11.sp, color = line), true)
        }
    }
}

@Composable
fun PedigreeLegend() {
    val line = MaterialTheme.colorScheme.onSurface
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable
        fun item(text: String, symbol: @Composable () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
            symbol(); Spacer(Modifier.width(5.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item("betroffen") { Spacer(Modifier.size(12.dp).background(VisualStyle.affected)) }
        item("Anlageträger") {
            Canvas(Modifier.size(12.dp)) { drawCircle(line, size.minDimension / 2 - 1, style = Stroke(1.5f)); drawCircle(line, 2.5f * density) }
        }
        item("männlich") { Spacer(Modifier.size(12.dp).border(1.5.dp, line)) }
        item("weiblich") { Spacer(Modifier.size(12.dp).border(1.5.dp, line, CircleShape)) }
        item("Indexperson") { Icon(Icons.Outlined.NorthEast, null, Modifier.size(14.dp)) }
    }
}

/** Welche Erbgänge passen zum Stammbaum? Mit Begründung. */
@Composable
fun InheritanceAssessmentView(pedigree: Pedigree) {
    val assessments = remember(pedigree) { pedigree.assessInheritance() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Welcher Erbgang passt?", style = MaterialTheme.typography.titleMedium)
        val claimed = pedigree.claimedMode
        if (claimed != null && pedigree.assess(claimed).verdict == Verdict.EXCLUDED) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = VisualStyle.affected); Spacer(Modifier.width(6.dp))
                Text("Der angegebene Erbgang (${claimed.label}) passt nicht zum Stammbaum.", color = VisualStyle.affected,
                    style = MaterialTheme.typography.titleSmall)
            }
        }
        assessments.forEach { a ->
            val color = verdictColor(a.verdict)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusIcon(when (a.verdict) { Verdict.COMPATIBLE -> true; Verdict.EXCLUDED -> false; Verdict.UNLIKELY -> null })
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.mode.label, style = MaterialTheme.typography.titleSmall)
                        Text(a.verdict.label, color = color, style = MaterialTheme.typography.labelMedium)
                        if (claimed == a.mode) Text("dargestellt", style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    a.reasons.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        Hint("Annahmen: seltene Erkrankung, volle Penetranz, keine Neumutation.")
    }
}

internal fun verdictColor(v: Verdict) = when (v) {
    Verdict.COMPATIBLE -> VisualStyle.unaffected
    Verdict.UNLIKELY -> VisualStyle.carrier
    Verdict.EXCLUDED -> VisualStyle.affected
}
