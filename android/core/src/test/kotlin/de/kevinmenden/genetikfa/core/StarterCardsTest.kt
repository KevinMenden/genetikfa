package de.kevinmenden.genetikfa.core

import de.kevinmenden.genetikfa.core.cards.StarterCards
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fertige Karteikarten (Knowledge/cards) */
class StarterCardsTest {
    private val fixtures = File(System.getProperty("fixtures") ?: "../../Tests/Fixtures")
    private val root = File(fixtures, "../../Knowledge")
    private fun read(path: String) = File(root, path).takeIf { it.isFile }?.readText()
    private val knowledge = Knowledge.load(::read)

    @Test fun everyTopicHasADeck() {
        val errors = mutableListOf<String>()
        val catalogue = StarterCards.load(knowledge.topics.topics.map { it.id }, ::read, errors)
        assertEquals(emptyList(), errors)
        assertEquals(knowledge.topics.topics.map { it.id }, catalogue.decks.map { it.topic }, "Jedes Thema braucht einen Stapel, in Themenreihenfolge")
        val files = File(root, "cards").listFiles()!!.map { it.nameWithoutExtension }.toSet()
        assertEquals(files, catalogue.decks.map { it.topic }.toSet(), "Dateien ohne Thema in topics.json")
        assertTrue(catalogue.cardCount >= 5 * catalogue.decks.size)
        for (d in catalogue.decks) assertTrue(d.cards.size >= 5, "${d.topic}: zu wenige Karten")
    }

    @Test fun idsAreStableAndUnique() {
        // Diese Kennung darf sich nie ändern, sonst erkennt die App hinzugefügte Karten nicht mehr
        assertEquals(StarterCards.cardId("acmg", "1"), StarterCards.cardId("acmg", "1"))
        assertEquals(36, StarterCards.cardId("acmg", "1").length)
        assertEquals(StarterCards.cardId("acmg", "1").uppercase(), StarterCards.cardId("acmg", "1"))
        val catalogue = StarterCards.load(knowledge.topics.topics.map { it.id }, ::read)
        val ids = catalogue.decks.flatMap { d -> d.cards.map { StarterCards.cardId(d.topic, it.id) } }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun catalogueFindsAddedCards() {
        val catalogue = StarterCards.load(knowledge.topics.topics.map { it.id }, ::read)
        val deck = catalogue.deck("hardy-weinberg")!!
        val first = catalogue.entries(deck).first()
        assertEquals("hardy-weinberg", catalogue.topicOf(first.cardId))
        assertTrue(first.isDraft)
        assertEquals(deck.cards.size - 1, catalogue.missing(deck, setOf(first.cardId)).size)
        assertNull(catalogue.entry("DEMO-CARD-0"))
    }

    @Test fun cardStatusOverridesDeck() {
        val deck = StarterCards.decode("""{"topic":"x","status":"entwurf","cards":[{"id":"1","front":"F","back":"B","status":"geprueft"},{"id":"2","front":"F2","back":"B2"}]}""")
        val c = de.kevinmenden.genetikfa.core.cards.StarterCatalogue(listOf(deck))
        assertEquals(listOf(false, true), c.entries(deck).map { it.isDraft })
    }
}
