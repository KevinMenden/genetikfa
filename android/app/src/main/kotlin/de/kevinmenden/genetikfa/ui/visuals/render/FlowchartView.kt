package de.kevinmenden.genetikfa.ui.visuals.render

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kevinmenden.genetikfa.core.visuals.Flowchart
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Ablaufdiagramm: Ebenen untereinander, Pfeile über die Rahmen der Schritte */
@Composable
fun FlowchartView(chart: Flowchart, modifier: Modifier = Modifier) {
    val bounds = remember(chart) { mutableStateMapOf<String, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val levels = remember(chart) { chart.levels() }
    val measurer = rememberTextMeasurer()
    val arrowColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelBg = MaterialTheme.colorScheme.surface
    val labelColor = MaterialTheme.colorScheme.onSurface
    Column(
        modifier.fillMaxWidth().padding(vertical = 6.dp)
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            .drawWithContent {
                drawContent()
                val d = density
                for (e in chart.edges) {
                    val a = bounds[e.from]?.translate(-origin) ?: continue
                    val b = bounds[e.to]?.translate(-origin) ?: continue
                    val down = b.top > a.bottom
                    val start = if (down) Offset(a.center.x, a.bottom) else Offset(a.right, a.center.y)
                    val end = if (down) Offset(b.center.x, b.top - 2 * d) else Offset(b.right, b.center.y)
                    val p = Path().apply {
                        moveTo(start.x, start.y)
                        if (down) {
                            val midY = (start.y + end.y) / 2
                            cubicTo(start.x, midY, end.x, midY, end.x, end.y)
                        } else {
                            val out = max(a.right, b.right) + 30 * d
                            cubicTo(out, start.y, out, end.y, end.x, end.y)
                        }
                        val angle = if (down) Math.PI / 2 else Math.PI
                        for (delta in listOf(-0.45, 0.45)) {
                            moveTo(end.x, end.y)
                            lineTo((end.x - 7 * d * cos(angle + delta)).toFloat(), (end.y - 7 * d * sin(angle + delta)).toFloat())
                        }
                    }
                    drawPath(p, arrowColor, style = Stroke(1.5f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    val label = e.label
                    if (!label.isNullOrEmpty()) {
                        val m = measurer.measure(label, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = labelColor))
                        val c = Offset((a.center.x + b.center.x) / 2, (a.bottom + b.top) / 2)
                        val w = m.size.width + 12 * d; val h = m.size.height + 4 * d
                        drawRoundRect(labelBg, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(h / 2))
                        drawText(m, topLeft = Offset(c.x - m.size.width / 2, c.y - m.size.height / 2))
                    }
                }
            },
        verticalArrangement = Arrangement.spacedBy(34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        levels.forEach { level ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
                level.forEach { node ->
                    FlowNode(node, Modifier.onGloballyPositioned { bounds[node.id] = it.boundsInRoot() })
                }
            }
        }
    }
}

@Composable
private fun FlowNode(node: Flowchart.Node, modifier: Modifier) {
    val color: Color = when (node.style) {
        Flowchart.Style.START -> MaterialTheme.colorScheme.primary
        Flowchart.Style.STEP -> MaterialTheme.colorScheme.onSurfaceVariant
        Flowchart.Style.DECISION -> VisualStyle.carrier
        Flowchart.Style.RESULT -> VisualStyle.unaffected
    }
    val shape = RoundedCornerShape(if (node.style == Flowchart.Style.START) 22.dp else 10.dp)
    Row(
        modifier.widthIn(min = 120.dp, max = 240.dp)
            .background(color.copy(alpha = if (node.style == Flowchart.Style.STEP) 0.08f else 0.16f), shape)
            .border(1.2.dp, color.copy(alpha = 0.7f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (node.style == Flowchart.Style.DECISION) {
            Icon(Icons.AutoMirrored.Outlined.HelpOutline, null, Modifier.size(18.dp), tint = color)
            Spacer(Modifier.width(6.dp))
        }
        Text(node.text, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (node.style == Flowchart.Style.STEP) FontWeight.Normal else FontWeight.SemiBold))
    }
}
