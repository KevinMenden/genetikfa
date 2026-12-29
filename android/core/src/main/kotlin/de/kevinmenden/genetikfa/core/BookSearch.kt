package de.kevinmenden.genetikfa.core

import java.io.File

/** Volltextsuche über alle Kapitel eines entpackten EPUBs (ohne Index, für ein Lehrbuch schnell genug). */
object BookSearch {
    data class Hit(
        val href: String,
        val chapterTitle: String,
        /** Textausschnitt um den Treffer */
        val snippet: String,
        /** Lage des Treffers im Ausschnitt */
        val matchStart: Int,
        val matchLength: Int,
        /** Ungefähre Position im Kapitel (0…1) */
        val progression: Double,
    )

    fun search(root: File, pkg: EPUBPackage, query: String, limit: Int = 200, context: Int = 60): List<Hit> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val hits = mutableListOf<Hit>()
        for (item in pkg.spine) {
            val file = File(root, item.href)
            if (!file.isFile) continue
            val text = plainText(file.readText())
            var idx = text.indexOf(q, ignoreCase = true)
            while (idx >= 0 && hits.size < limit) {
                val from = maxOf(0, idx - context)
                val to = minOf(text.length, idx + q.length + context)
                val lead = if (from > 0) "…" else ""
                val snippet = lead + text.substring(from, to) + if (to < text.length) "…" else ""
                hits += Hit(item.href, pkg.chapterTitle(item.href), snippet, lead.length + idx - from, q.length,
                    idx.toDouble() / maxOf(text.length, 1))
                idx = text.indexOf(q, idx + q.length, ignoreCase = true)
            }
            if (hits.size >= limit) break
        }
        return hits
    }

    private val head = Regex("(?is)<head[^>]*>.*?</head>")
    private val scripts = Regex("(?is)<(script|style)[^>]*>.*?</\\1>")
    private val tags = Regex("<[^>]+>")
    private val numeric = Regex("&#(x?)([0-9a-fA-F]+);")
    private val spaces = Regex("[\\s\\u00A0]+")
    private val named = mapOf("&nbsp;" to " ", "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'",
        "&shy;" to "", "&ndash;" to "–", "&mdash;" to "—", "&auml;" to "ä", "&ouml;" to "ö", "&uuml;" to "ü",
        "&Auml;" to "Ä", "&Ouml;" to "Ö", "&Uuml;" to "Ü", "&szlig;" to "ß")

    /** Lesbarer Text eines (X)HTML-Kapitels, Leerraum zusammengefasst */
    fun plainText(html: String): String {
        var s = head.replace(html, " ")
        s = scripts.replace(s, " ")
        s = tags.replace(s, " ")
        s = numeric.replace(s) { m ->
            val cp = runCatching { m.groupValues[2].toInt(if (m.groupValues[1].isEmpty()) 10 else 16) }.getOrNull()
            when (cp) { null, 0xAD -> ""; 0xA0 -> " "; else -> String(Character.toChars(cp)) }
        }
        for ((k, v) in named) s = s.replace(k, v)
        return spaces.replace(s, " ").trim()
    }
}
