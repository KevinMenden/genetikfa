package de.kevinmenden.genetikfa.ui.ink

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.core.InkStroke

/** Werkzeug zum Schreiben */
data class InkTool(val kind: Kind, val color: String, val width: Float) {
    enum class Kind { PEN, HIGHLIGHTER, ERASER }

    companion object {
        val penColors = listOf("#1C1C1E", "#0A62C9", "#C62828", "#2E7D32")
        val highlighterColors = listOf("#FFCC00", "#4DCC73", "#FF6B9E")
        val defaultPen = InkTool(Kind.PEN, penColors[0], 0.0045f)
        val defaultHighlighter = InkTool(Kind.HIGHLIGHTER, highlighterColors[0], 0.03f)
        val eraser = InkTool(Kind.ERASER, "#000000", 0.02f)
    }
}

/** Höhe einer leeren Seite relativ zur Breite (A4 hoch) */
private const val PAGE_RATIO = 1.414f

/**
 * Schreibfläche für den S Pen: Der Stift schreibt, der Finger scrollt (außer „mit Finger zeichnen“).
 * Stifttaste oder Radierer-Ende des Stifts radiert ganze Striche. Druck steuert die Strichbreite.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun InkCanvas(ink: Ink, tool: InkTool, withFinger: Boolean, onChange: (Ink) -> Unit, modifier: Modifier = Modifier) {
    var widthPx by remember { mutableIntStateOf(0) }
    val live = remember { mutableStateListOf<Float>() }
    var liveTool by remember { mutableStateOf(tool) }
    var erasing by remember { mutableStateOf(false) }
    // Aktueller Stand auch zwischen zwei Neuzeichnungen (mehrere Radierschritte in einem Ereignis)
    val ref = remember { InkRef(ink) }
    ref.ink = ink
    val currentTool by rememberUpdatedState(tool)
    val currentOnChange by rememberUpdatedState(onChange)
    val density = LocalDensity.current

    // Seite wächst mit dem Geschriebenen
    val heightRel = maxOf(PAGE_RATIO, ink.bottom + 0.35f)
    val heightDp = with(density) { (widthPx * heightRel).toDp() }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(if (widthPx == 0) with(density) { 600.toDp() } else heightDp)
            .background(Color.White)
            .onSizeChanged { widthPx = it.width }
            .pointerInteropFilter { e ->
                if (widthPx == 0) return@pointerInteropFilter false
                val toolType = e.getToolType(0)
                val isStylus = toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER
                if (!isStylus && !withFinger) return@pointerInteropFilter false
                val w = widthPx.toFloat()
                fun pressure(p: Float) = if (isStylus) p.coerceIn(0.05f, 1f) else 0.5f
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        erasing = currentTool.kind == InkTool.Kind.ERASER || toolType == MotionEvent.TOOL_TYPE_ERASER ||
                            (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
                        liveTool = currentTool
                        live.clear()
                        if (erasing) erase(ref, e.x / w, e.y / w, currentOnChange)
                        else live.addAll(listOf(e.x / w, e.y / w, pressure(e.pressure)))
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        for (h in 0 until e.historySize) {
                            if (erasing) erase(ref, e.getHistoricalX(h) / w, e.getHistoricalY(h) / w, currentOnChange)
                            else live.addAll(listOf(e.getHistoricalX(h) / w, e.getHistoricalY(h) / w, pressure(e.getHistoricalPressure(h))))
                        }
                        if (erasing) erase(ref, e.x / w, e.y / w, currentOnChange)
                        else live.addAll(listOf(e.x / w, e.y / w, pressure(e.pressure)))
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!erasing && live.isNotEmpty()) {
                            val t = liveTool
                            val kind = if (t.kind == InkTool.Kind.HIGHLIGHTER) InkStroke.HIGHLIGHTER else InkStroke.PEN
                            val next = ref.ink.copy(strokes = ref.ink.strokes + InkStroke.of(kind, t.color, t.width, live.toList()))
                            ref.ink = next
                            currentOnChange(next)
                        }
                        live.clear()
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> { live.clear(); true }
                    else -> false
                }
            },
    ) {
        if (widthPx == 0) return@Canvas
        drawInk(ink, size.width)
        if (live.size >= 3) {
            val t = liveTool
            val kind = if (t.kind == InkTool.Kind.HIGHLIGHTER) InkStroke.HIGHLIGHTER else InkStroke.PEN
            drawStroke(InkStroke(kind, t.color, t.width, live.toList()), size.width)
        }
    }
}

private class InkRef(var ink: Ink)

private fun erase(ref: InkRef, x: Float, y: Float, onChange: (Ink) -> Unit) {
    val after = ref.ink.erasing(x, y, 0.012f)
    if (after.strokes.size != ref.ink.strokes.size) {
        ref.ink = after
        onChange(after)
    }
}

fun parseColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF1C1C1E))

/** Zeichnet die Handschrift in der Breite [pageWidth] (auch für Vorschaubilder) */
fun DrawScope.drawInk(ink: Ink, pageWidth: Float) {
    // Textmarker zuerst, damit Geschriebenes darüber liegt
    ink.strokes.filter { it.tool == InkStroke.HIGHLIGHTER }.forEach { drawStroke(it, pageWidth) }
    ink.strokes.filter { it.tool != InkStroke.HIGHLIGHTER }.forEach { drawStroke(it, pageWidth) }
}

private fun DrawScope.drawStroke(s: InkStroke, w: Float) {
    val color = parseColor(s.color)
    val n = s.pointCount
    if (n == 0) return
    if (s.tool == InkStroke.HIGHLIGHTER) {
        val path = Path().apply {
            moveTo(s.x(0) * w, s.y(0) * w)
            for (i in 1 until n) lineTo(s.x(i) * w, s.y(i) * w)
        }
        drawPath(path, color.copy(alpha = 0.38f), style = Stroke(s.width * w, cap = StrokeCap.Square, join = StrokeJoin.Round))
        return
    }
    if (n == 1) {
        drawCircle(color, radius = s.width * w * (0.35f + 0.9f * s.pressure(0)) / 2, center = Offset(s.x(0) * w, s.y(0) * w))
        return
    }
    // Stift: Breite folgt dem Druck, Segment für Segment
    for (i in 1 until n) {
        val p = (s.pressure(i - 1) + s.pressure(i)) / 2
        drawLine(color, Offset(s.x(i - 1) * w, s.y(i - 1) * w), Offset(s.x(i) * w, s.y(i) * w),
            strokeWidth = s.width * w * (0.35f + 0.9f * p), cap = StrokeCap.Round)
    }
}
