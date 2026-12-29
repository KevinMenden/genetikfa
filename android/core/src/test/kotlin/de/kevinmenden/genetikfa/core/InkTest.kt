package de.kevinmenden.genetikfa.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InkTest {
    private val line = InkStroke.of(InkStroke.PEN, "#1C1C1E", 0.004f, listOf(0.1f, 0.1f, 0.5f, 0.5f, 0.1f, 0.7f))
    private val dot = InkStroke.of(InkStroke.HIGHLIGHTER, "#FFCC00", 0.02f, listOf(0.8f, 0.9f, 1f))

    @Test fun roundTripAndRounding() {
        val ink = Ink(strokes = listOf(InkStroke.of("pen", "#000000", 0.004f, listOf(0.123456f, 0.5f, 0.33333f)), dot))
        val back = Ink.fromJson(ink.toJson())!!
        assertEquals(ink, back)
        assertEquals(0.1235f, back.strokes[0].x(0))
    }

    @Test fun unreadableIsNull() {
        assertNull(Ink.fromJson("kein json"))
        assertNull(Ink.fromJson(""))
        assertNull(Ink.fromJson(null))
        // unbekannte Felder und Werkzeuge stören nicht
        val ink = Ink.fromJson("""{"version":2,"strokes":[{"tool":"brush","points":[0,0,1]}],"paper":"grid"}""")!!
        assertEquals("brush", ink.strokes.single().tool)
    }

    @Test fun eraserRemovesTouchedStrokesOnly() {
        val ink = Ink(strokes = listOf(line, dot))
        assertEquals(listOf(dot), ink.erasing(0.3f, 0.1f, 0.01f).strokes, "Mitte des ersten Segments")
        assertEquals(listOf(line), ink.erasing(0.8f, 0.9f, 0.001f).strokes)
        assertEquals(2, ink.erasing(0.9f, 0.1f, 0.01f).strokes.size)
        assertEquals(0.9f, ink.bottom)
    }

    @Test fun exportCarriesStrokesOptionally() {
        val t = Instant.parse("2027-01-01T10:00:00Z")
        val h = StudyExport.HighlightRecord("H", "B", TextAnchor("c.xhtml", "q", "", "", 0.0), "K", "yellow", "", null, t, t,
            strokes = Ink(strokes = listOf(dot)))
        val json = GenetikJson.encodeToString(StudyExport.HighlightRecord.serializer(), h)
        assertTrue("\"strokes\"" in json)
        assertEquals(h, GenetikJson.decodeFromString(StudyExport.HighlightRecord.serializer(), json))
        // ohne Handschrift kein Feld (iOS-Exporte bleiben gleich)
        val plain = GenetikJson.encodeToString(StudyExport.HighlightRecord.serializer(), h.copy(strokes = null))
        assertTrue("strokes" !in plain)
    }
}
