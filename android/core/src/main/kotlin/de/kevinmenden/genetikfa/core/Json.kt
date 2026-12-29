package de.kevinmenden.genetikfa.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

/** JSON wie in der iOS-App: fehlende Felder erlaubt, unbekannte Felder ignoriert, nil wird weggelassen. */
val GenetikJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    prettyPrint = true
    prettyPrintIndent = "  "
}

/** ISO 8601 wie Swifts `.iso8601`: Sekundengenau, UTC mit „Z“. */
object InstantIso8601 : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Instant) =
        encoder.encodeString(value.truncatedTo(ChronoUnit.SECONDS).toString())
    override fun deserialize(decoder: Decoder): Instant {
        val s = decoder.decodeString()
        return runCatching { Instant.parse(s) }.getOrElse { OffsetDateTime.parse(s).toInstant() }
    }
}

/** Neue Kennungen im selben Format wie Swifts UUID (Großbuchstaben). */
fun newId(): String = java.util.UUID.randomUUID().toString().uppercase()
