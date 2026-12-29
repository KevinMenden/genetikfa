package de.kevinmenden.genetikfa.core.visuals

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/**
 * Exakter Bruch für Risikorechnungen (z. B. 1/9 statt 0,111…), wie `Fraction.swift`.
 * Im JSON als Text „1/9“; gelesen werden auch Zahlen wie 0.25 und Prozentangaben „25%“.
 */
@Serializable(with = Fraction.Serializer::class)
class Fraction private constructor(
    val numerator: Long,
    val denominator: Long,
    // Nur damit `Fraction(a, b)` auch innerhalb der Klasse über `invoke` läuft und immer gekürzt wird
    @Suppress("UNUSED_PARAMETER") reduced: Unit,
) : Comparable<Fraction> {
    companion object {
        operator fun invoke(numerator: Long, denominator: Long = 1): Fraction {
            require(denominator != 0L) { "Nenner 0" }
            val sign = if (denominator < 0) -1 else 1
            val d = max(gcd(abs(numerator), abs(denominator)), 1)
            return Fraction(sign * numerator / d, sign * denominator / d, Unit)
        }
        operator fun invoke(numerator: Int, denominator: Int = 1) = invoke(numerator.toLong(), denominator.toLong())

        val ZERO = Fraction(0L)
        val ONE = Fraction(1L)

        internal tailrec fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)

        /** Liest „1/4“, „0.25“, „0,25“, „25%“, „1“. */
        fun parse(raw: String): Fraction? {
            val s = raw.trim().replace(',', '.')
            if (s.endsWith("%")) s.dropLast(1).trim().toDoubleOrNull()?.let { return approximating(it / 100) }
            val parts = s.split('/')
            if (parts.size == 2) {
                val n = parts[0].trim().toLongOrNull(); val d = parts[1].trim().toLongOrNull()
                if (n != null && d != null && d != 0L) return Fraction(n, d)
            }
            return s.toDoubleOrNull()?.let { approximating(it) }
        }

        /** Nähert eine Dezimalzahl durch einen Bruch mit Nenner ≤ 100 000 an (Kettenbruch). */
        fun approximating(value: Double, maxDenominator: Long = 100_000): Fraction {
            var h1 = 1L; var h0 = 0L; var k1 = 0L; var k0 = 1L
            var x = value
            repeat(40) {
                val a = floor(x).toLong()
                val h2 = a * h1 + h0; val k2 = a * k1 + k0
                if (k2 > maxDenominator) return Fraction(h1, max(k1, 1))
                h0 = h1; h1 = h2; k0 = k1; k1 = k2
                val frac = x - a
                if (abs(frac) < 1e-12) return Fraction(h1, max(k1, 1))
                x = 1 / frac
            }
            return Fraction(h1, max(k1, 1))
        }
    }

    val doubleValue: Double get() = numerator.toDouble() / denominator

    override fun toString() = if (denominator == 1L) "$numerator" else "$numerator/$denominator"

    /** „11,1 %“ */
    val percentString: String
        get() {
            val p = doubleValue * 100
            val s = when {
                p == Math.rint(p) -> String.format(java.util.Locale.ROOT, "%.0f", p)
                p < 1 -> String.format(java.util.Locale.ROOT, "%.2f", p)
                else -> String.format(java.util.Locale.ROOT, "%.1f", p)
            }
            return s.replace('.', ',') + " %"
        }

    operator fun plus(b: Fraction): Fraction {
        val l = denominator / gcd(denominator, b.denominator) * b.denominator
        return Fraction(numerator * (l / denominator) + b.numerator * (l / b.denominator), l)
    }

    operator fun minus(b: Fraction) = this + Fraction(-b.numerator, b.denominator)

    operator fun times(b: Fraction): Fraction {
        val g1 = max(gcd(abs(numerator), b.denominator), 1)
        val g2 = max(gcd(abs(b.numerator), denominator), 1)
        return Fraction((numerator / g1) * (b.numerator / g2), (denominator / g2) * (b.denominator / g1))
    }

    operator fun div(b: Fraction): Fraction {
        require(b.numerator != 0L) { "Division durch 0" }
        return this * Fraction(b.denominator, b.numerator)
    }

    override fun compareTo(other: Fraction) = (numerator * other.denominator).compareTo(other.numerator * denominator)
    override fun equals(other: Any?) = other is Fraction && numerator == other.numerator && denominator == other.denominator
    override fun hashCode() = 31 * numerator.hashCode() + denominator.hashCode()

    object Serializer : KSerializer<Fraction> {
        override val descriptor = PrimitiveSerialDescriptor("Fraction", PrimitiveKind.STRING)
        override fun serialize(encoder: Encoder, value: Fraction) = encoder.encodeString(value.toString())
        override fun deserialize(decoder: Decoder): Fraction {
            if (decoder is JsonDecoder) {
                val el = decoder.decodeJsonElement() as? JsonPrimitive ?: throw SerializationException("Kein gültiger Bruch")
                if (!el.isString) el.doubleOrNull?.let { return approximating(it) }
                return parse(el.content) ?: throw SerializationException("Kein gültiger Bruch: ${el.content}")
            }
            val s = decoder.decodeString()
            return parse(s) ?: throw SerializationException("Kein gültiger Bruch: $s")
        }
    }
}
