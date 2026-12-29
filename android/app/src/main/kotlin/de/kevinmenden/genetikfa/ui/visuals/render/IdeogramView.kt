package de.kevinmenden.genetikfa.ui.visuals.render

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kevinmenden.genetikfa.core.visuals.Cytobands
import de.kevinmenden.genetikfa.core.visuals.IdeogramSpec
import kotlin.math.max

private data class IdeoColumn(val name: String, val pieces: List<IdeogramSpec.Piece>, val centromere: Int, val isDerivative: Boolean)

/** Chromosomen-Ideogramm mit Banden, markierten Regionen und Derivaten bei Translokationen */
@Composable
fun IdeogramView(spec: IdeogramSpec, hideAnswers: Boolean, modifier: Modifier = Modifier) {
    val columns = remember(spec, hideAnswers) {
        val cols = spec.shownChromosomes.filter(Cytobands::isValid).map { c ->
            IdeoColumn(c, listOf(IdeogramSpec.Piece(c, 0, Cytobands.length(c), false)), Cytobands.centromere(c), false)
        }.toMutableList()
        if (!hideAnswers) cols += spec.derivatives().map { IdeoColumn(it.name, it.pieces, it.centromereOffset, true) }
        cols
    }
    val t = spec.translocation
    val tintA = t?.let { IdeogramSpec.normalize(it.chromosomeA) }
    val tintB = t?.let { IdeogramSpec.normalize(it.chromosomeB) }
    fun tint(chromosome: String) = if (chromosome == tintA) VisualStyle.blue else VisualStyle.orange

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        spec.karyotype?.let { k ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Muted("Karyotyp des Trägers")
                Text(if (hideAnswers) "?" else k, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold))
            }
        }
        val maxLen = columns.maxOfOrNull { c -> c.pieces.sumOf { it.length } }?.coerceAtLeast(1) ?: 1
        Zoomable {
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.Top) {
                columns.forEach { col ->
                    val len = col.pieces.sumOf { it.length }
                    val height = max(80f, 380f * len / maxLen)
                    val regions = if (col.isDerivative) emptyList() else spec.regions.filter { IdeogramSpec.normalize(it.chromosome) == col.name }
                    val breakpoints = if (col.isDerivative || t == null || t.kind != IdeogramSpec.Translocation.Kind.RECIPROCAL) emptyList()
                    else listOfNotNull(t.breakpointA.takeIf { tintA == col.name }, t.breakpointB.takeIf { tintB == col.name })
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChromosomeCanvas(col.pieces, col.centromere, regions, breakpoints, if (col.isDerivative) ::tint else null, hideAnswers,
                            Modifier.size(if (regions.isEmpty()) 110.dp else 200.dp, (height + 20).dp))
                        Text(if (col.isDerivative) col.name else "Chr. ${col.name}", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        if (t != null && !hideAnswers) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LegendItem(VisualStyle.blue.copy(alpha = 0.45f), "Anteil Chr. $tintA")
            LegendItem(VisualStyle.orange.copy(alpha = 0.45f), "Anteil Chr. $tintB")
        }
        Hint("Banden nach ISCN (ca. 400 Banden, GRCh38), vereinfacht.")
    }
}

/** Zeichnet ein Chromosom (oder Derivat) aus Stücken, oben = pter */
@Composable
fun ChromosomeCanvas(
    pieces: List<IdeogramSpec.Piece>, centromere: Int, regions: List<IdeogramSpec.Region>, breakpoints: List<String>,
    tint: ((String) -> Color)?, hideLabels: Boolean, modifier: Modifier,
) {
    val measurer = rememberTextMeasurer()
    val outlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val d = density
        val total = pieces.sumOf { it.length }.toFloat()
        if (total <= 0f) return@Canvas
        val top = 10 * d
        val h = size.height - 20 * d
        val x0 = 46 * d
        val bar = 24 * d
        fun y(offset: Int) = top + h * offset / total
        val cenY = y(centromere)
        val r = CornerRadius(bar / 2.2f)
        val outline = Path().apply {
            addRoundRect(RoundRect(Rect(x0, top, x0 + bar, top + max(cenY - top, 1f)), r))
            addRoundRect(RoundRect(Rect(x0, cenY, x0 + bar, cenY + max(top + h - cenY, 1f)), r))
        }
        clipPath(outline) {
            var cursor = 0
            for (piece in pieces) {
                for (band in Cytobands.bands[piece.chromosome].orEmpty()) {
                    val s = max(band.start, piece.start); val e = minOf(band.end, piece.end)
                    if (e <= s) continue
                    val a = if (piece.reversed) piece.end - e else s - piece.start
                    val b = if (piece.reversed) piece.end - s else e - piece.start
                    drawRect(stainColor(band.stain), Offset(x0, y(cursor + a)), Size(bar, max(y(cursor + b) - y(cursor + a), 0.5f)))
                }
                if (tint != null) drawRect(tint(piece.chromosome).copy(alpha = 0.35f), Offset(x0, y(cursor)), Size(bar, y(cursor + piece.length) - y(cursor)))
                cursor += piece.length
            }
        }
        drawPath(outline, outlineColor, style = Stroke(1 * d))

        fun label(t: String, at: Offset, style: TextStyle, anchor: Int) { // -1 rechtsbündig, 0 mittig, 1 linksbündig
            val m = measurer.measure(t, style)
            val x = when (anchor) { -1 -> at.x - m.size.width; 0 -> at.x - m.size.width / 2; else -> at.x }
            drawText(m, topLeft = Offset(x, at.y - m.size.height / 2))
        }
        val small = TextStyle(fontSize = 11.sp, color = muted)
        label("p", Offset(x0 - 30 * d, (top + cenY) / 2), small, 0)
        label("q", Offset(x0 - 30 * d, (cenY + top + h) / 2), small, 0)

        val chr = pieces.singleOrNull()?.chromosome ?: return@Canvas
        for (region in regions) {
            val span = region.span ?: continue
            val y1 = y(span.first); val y2 = max(y(span.last), y1 + 3 * d)
            val color = regionColor(region.kind)
            val bx = x0 + bar + 6 * d
            val bracket = Path().apply { moveTo(bx, y1); lineTo(bx + 6 * d, y1); lineTo(bx + 6 * d, y2); lineTo(bx, y2) }
            drawPath(bracket, color, style = Stroke(2.5f * d))
            drawRect(color.copy(alpha = 0.35f), Offset(x0, y1), Size(bar, y2 - y1))
            if (!hideLabels) {
                label(region.label, Offset(bx + 12 * d, (y1 + y2) / 2 - 7 * d), TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color), 1)
                val to = region.to
                val bandText = region.from + if (to == null || to == region.from) "" else "–$to"
                label(bandText, Offset(bx + 12 * d, (y1 + y2) / 2 + 8 * d), small, 1)
            }
        }
        for (bp in breakpoints) {
            val range = Cytobands.range(bp, chr) ?: continue
            val yy = y(if (bp.lowercase().contains("q")) range.first else range.last)
            drawLine(VisualStyle.affected, Offset(x0 - 14 * d, yy), Offset(x0 - 2 * d, yy), 2 * d)
            label(bp, Offset(x0 - 16 * d, yy), TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = VisualStyle.affected), -1)
        }
    }
}

private fun stainColor(stain: String): Color = when (stain) {
    "gneg" -> Color(0xFFF7F7F7)
    "gpos25" -> Color(0xFFC7C7C7)
    "gpos50" -> Color(0xFF999999)
    "gpos75" -> Color(0xFF6B6B6B)
    "gpos100" -> Color(0xFF383838)
    "acen" -> Color(0xFFBF5959)
    "gvar" -> Color(0xFFA6BFD9)
    "stalk" -> Color(0xFFCCD9E6)
    else -> Color(0xFFD9D9D9)
}

internal fun regionColor(kind: IdeogramSpec.RegionKind): Color = when (kind) {
    IdeogramSpec.RegionKind.DELETION -> VisualStyle.affected
    IdeogramSpec.RegionKind.DUPLICATION -> VisualStyle.blue
    IdeogramSpec.RegionKind.IMPRINTED -> VisualStyle.purple
    IdeogramSpec.RegionKind.GENE -> VisualStyle.unaffected
    IdeogramSpec.RegionKind.OTHER -> VisualStyle.carrier
}

