package de.kevinmenden.genetikfa.core

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Handschrift (S Pen) plattformneutral: Striche aus Punkten mit Druck.
 * Koordinaten relativ zur Seitenbreite (0…1 waagerecht, senkrecht beliebig weit), damit die Notiz
 * auf jedem Bildschirm gleich aussieht. Im Export als optionales Feld `strokes` der Markierung.
 */
@Serializable
data class Ink(
    val version: Int = CURRENT_VERSION,
    val strokes: List<InkStroke> = emptyList(),
) {
    val isEmpty: Boolean get() = strokes.isEmpty()

    /** Unterkante der Zeichnung (relativ zur Breite), für die Seitenhöhe */
    val bottom: Float get() = strokes.maxOfOrNull { it.maxY } ?: 0f

    /** Striche ohne die, die der Radierer an (x, y) berührt */
    fun erasing(x: Float, y: Float, radius: Float): Ink = copy(strokes = strokes.filterNot { it.hits(x, y, radius) })

    fun toJson(): String = GenetikJson.encodeToString(serializer(), this)

    companion object {
        const val CURRENT_VERSION = 1

        /** Liest gespeicherte Handschrift; Unlesbares ergibt null statt eines Fehlers */
        fun fromJson(text: String?): Ink? =
            text?.takeIf { it.isNotBlank() }?.let { runCatching { GenetikJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

@Serializable
data class InkStroke(
    /** "pen" oder "highlighter"; Unbekanntes wird wie "pen" gezeichnet */
    val tool: String = PEN,
    /** #RRGGBB */
    val color: String = "#1C1C1E",
    /** Grundbreite relativ zur Seitenbreite */
    val width: Float = 0.004f,
    /** x, y, Druck (0…1) hintereinander */
    val points: List<Float> = emptyList(),
) {
    val pointCount: Int get() = points.size / 3
    fun x(i: Int) = points[3 * i]
    fun y(i: Int) = points[3 * i + 1]
    fun pressure(i: Int) = points[3 * i + 2]

    val maxY: Float get() = (0 until pointCount).maxOfOrNull { y(it) } ?: 0f

    fun hits(px: Float, py: Float, radius: Float): Boolean {
        val r = radius + width / 2
        if (pointCount == 1) return hypot(x(0) - px, y(0) - py) <= r
        for (i in 1 until pointCount) {
            if (distanceToSegment(px, py, x(i - 1), y(i - 1), x(i), y(i)) <= r) return true
        }
        return false
    }

    companion object {
        const val PEN = "pen"
        const val HIGHLIGHTER = "highlighter"

        /** Baut einen Strich und rundet auf 4 Stellen (hält Export und Datenbank klein) */
        fun of(tool: String, color: String, width: Float, xyp: List<Float>): InkStroke =
            InkStroke(tool, color, width, xyp.map { (it * 10_000).roundToInt() / 10_000f })

        private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = bx - ax; val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
            return hypot(px - (ax + t * dx), py - (ay + t * dy))
        }
    }
}
