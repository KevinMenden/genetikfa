package de.kevinmenden.genetikfa.core

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Verankert eine Textstelle über das Zitat plus Kontext davor und danach (wie W3C TextQuoteSelector).
 * Gleiches Format und gleiche Suche wie `TextAnchor.swift` und das Reader-JS.
 */
@Serializable
data class TextAnchor(
    /** Kapiteldatei relativ zum Buchordner */
    val href: String,
    val quote: String,
    val prefix: String,
    val suffix: String,
    /** Ungefähre Position im Kapitel (0…1), nur als Rückfallebene */
    val progression: Double,
) {
    /** Beste Fundstelle des Zitats in [text], als Zeichenoffset (UTF-16). */
    fun locate(text: String): Int? {
        if (quote.isEmpty()) return null
        var best: Pair<Int, Int>? = null
        var from = 0
        while (true) {
            val at = text.indexOf(quote, from)
            if (at < 0) break
            val pre = text.substring(max(0, at - prefix.length), at)
            val postStart = at + quote.length
            val suf = text.substring(postStart, min(text.length, postStart + suffix.length))
            var score = commonSuffix(pre, prefix) + commonPrefix(suf, suffix)
            val pos = at.toDouble() / max(text.length, 1)
            score = score * 1000 - (abs(pos - progression) * 100).toInt()
            if (best == null || score > best.second) best = at to score
            from = at + 1
            if (from >= text.length) break
        }
        return best?.first
    }

    companion object {
        fun commonPrefix(a: String, b: String) = a.zip(b).takeWhile { it.first == it.second }.size
        fun commonSuffix(a: String, b: String) = a.reversed().zip(b.reversed()).takeWhile { it.first == it.second }.size
    }
}
