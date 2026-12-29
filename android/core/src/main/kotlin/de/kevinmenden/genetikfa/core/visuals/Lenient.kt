package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/** Enum mit festem JSON-Text je Wert. */
interface JsonName { val json: String }

/**
 * Liest unbekannte oder falsche Werte als [fallback] statt mit einem Fehler abzubrechen
 * (wie `(try? c.decode(...)) ?? fallback` in Swift).
 */
open class LenientEnumSerializer<E>(name: String, private val values: Array<E>, private val fallback: E) : KSerializer<E>
        where E : Enum<E>, E : JsonName {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: E) = encoder.encodeString(value.json)
    override fun deserialize(decoder: Decoder): E {
        val text = if (decoder is JsonDecoder) (decoder.decodeJsonElement() as? JsonPrimitive)?.takeIf { it.isString }?.content
        else runCatching { decoder.decodeString() }.getOrNull()
        return values.firstOrNull { it.json == text } ?: fallback
    }
}

/** Wie [LenientEnumSerializer], aber unbekannt = null (für optionale Felder). */
open class OptionalEnumSerializer<E>(name: String, private val values: Array<E>) : KSerializer<E?>
        where E : Enum<E>, E : JsonName {
    override val descriptor = PrimitiveSerialDescriptor("$name?", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: E?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value.json)
    }
    override fun deserialize(decoder: Decoder): E? {
        val text = if (decoder is JsonDecoder) (decoder.decodeJsonElement() as? JsonPrimitive)?.takeIf { it.isString }?.content
        else runCatching { decoder.decodeString() }.getOrNull()
        return values.firstOrNull { it.json == text }
    }
}

/** Strenger Enum-Serializer: unbekannter Wert = Fehler (wie Swift ohne `try?`). */
open class StrictEnumSerializer<E>(name: String, private val values: Array<E>) : KSerializer<E>
        where E : Enum<E>, E : JsonName {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: E) = encoder.encodeString(value.json)
    override fun deserialize(decoder: Decoder): E {
        val text = decoder.decodeString()
        return values.firstOrNull { it.json == text }
            ?: throw kotlinx.serialization.SerializationException("Unbekannter Wert „$text“")
    }
}
