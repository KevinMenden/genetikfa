package de.kevinmenden.genetikfa.core

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookSearchTest {
    @Test fun findsInDemoBookAcrossChapters() {
        val dir = Files.createTempDirectory("search").toFile()
        try {
            DemoBook.write(dir)
            val pkg = EPUBReader.parse(dir)
            val hits = BookSearch.search(dir, pkg, "rezessiv")
            assertTrue(hits.size >= 2, "mehrere Treffer")
            val h = hits.first()
            assertEquals("rezessiv", h.snippet.substring(h.matchStart, h.matchStart + h.matchLength).lowercase())
            assertTrue(h.chapterTitle.isNotBlank())
            assertTrue(BookSearch.search(dir, pkg, "x").isEmpty(), "zu kurz")
            assertTrue(BookSearch.search(dir, pkg, "gibtesnicht").isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun plainTextDropsMarkupAndDecodesEntities() {
        val html = "<html><head><title>T</title><style>p{}</style></head><body><p>A&amp;B&#160;C&nbsp;<b>D</b>&#x2013;E Ge&shy;ne</p></body></html>"
        assertEquals("A&B C D –E Gene", BookSearch.plainText(html))
    }
}
