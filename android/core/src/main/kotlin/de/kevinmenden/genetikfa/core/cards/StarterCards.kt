package de.kevinmenden.genetikfa.core.cards

import de.kevinmenden.genetikfa.core.GenetikJson
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Fertige Karteikarten je Thema (Knowledge/cards/<thema>.json), aus den eigenen Themennotizen geschrieben.
 *
 * Eine hinzugefügte Karte ist danach eine ganz normale Karte der Nutzerin (bearbeiten, löschen, Lernverlauf).
 * Ihre Kennung wird aus Thema und Karten-ID abgeleitet ([cardId]). So erkennt die App ohne eigene Tabelle,
 * welche Karten schon hinzugefügt sind und zu welchem Thema sie gehören, auch nach Export und Import.
 * Deshalb dürfen Karten-IDs in den Dateien nie umnummeriert oder neu vergeben werden.
 */
@Serializable
data class StarterDeck(
    val version: Int = 1,
    val topic: String,
    /** entwurf = von Claude geschrieben, geprueft = fachlich bestätigt */
    val status: String = "entwurf",
    val cards: List<StarterCard> = emptyList(),
) {
    val isDraft: Boolean get() = status != "geprueft"
}

@Serializable
data class StarterCard(
    val id: String,
    val front: String,
    val back: String,
    /** Abweichender Status einer einzelnen Karte (sonst gilt der des Stapels) */
    val status: String? = null,
)

/** Alle fertigen Stapel in der Reihenfolge der Themenliste */
class StarterCatalogue(val decks: List<StarterDeck>) {
    data class Entry(val deck: StarterDeck, val card: StarterCard, val cardId: String) {
        val isDraft: Boolean get() = (card.status ?: deck.status) != "geprueft"
    }

    private val entries: Map<String, Entry> =
        decks.flatMap { d -> d.cards.map { c -> Entry(d, c, StarterCards.cardId(d.topic, c.id)) } }.associateBy { it.cardId }

    val cardCount: Int get() = entries.size

    fun deck(topicId: String): StarterDeck? = decks.firstOrNull { it.topic == topicId }

    /** Fertige Karte zu einer Kartenkennung aus der Datenbank, sonst null */
    fun entry(cardId: String): Entry? = entries[cardId]

    fun topicOf(cardId: String): String? = entries[cardId]?.deck?.topic

    fun entries(deck: StarterDeck): List<Entry> = deck.cards.map { Entry(deck, it, StarterCards.cardId(deck.topic, it.id)) }

    /** Karten des Stapels, die noch nicht unter den vorhandenen Kennungen sind (in Dateireihenfolge) */
    fun missing(deck: StarterDeck, existing: Set<String>): List<Entry> = entries(deck).filter { it.cardId !in existing }
}

object StarterCards {
    private const val NAMESPACE = "genetikfa-starter-card"

    /** Feste Kennung (UUID in Großbuchstaben wie bei allen Karten) aus Thema und Karten-ID */
    fun cardId(topic: String, id: String): String =
        UUID.nameUUIDFromBytes("$NAMESPACE/$topic/$id".toByteArray(Charsets.UTF_8)).toString().uppercase()

    fun decode(text: String): StarterDeck = GenetikJson.decodeFromString(StarterDeck.serializer(), text)

    /** Lädt die Stapel zu den Themen (fehlende Dateien gibt es einfach nicht); Fehler landen in [errors] */
    fun load(topicIds: List<String>, read: (String) -> String?, errors: MutableList<String>? = null): StarterCatalogue =
        StarterCatalogue(topicIds.mapNotNull { id ->
            val text = read("cards/$id.json") ?: return@mapNotNull null
            runCatching { decode(text) }.onFailure { errors?.add("$id: ${it.message}") }.getOrNull()
                ?.takeIf { it.topic == id && it.cards.isNotEmpty() }
        })
}
