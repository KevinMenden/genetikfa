import Foundation

/// Exakter Bruch für Risikorechnungen (z. B. 1/9 statt 0,111…).
/// In JSON als Zeichenkette "1/9"; beim Lesen werden auch Zahlen wie 0.25 oder Prozentangaben "25%" akzeptiert.
public struct Fraction: Hashable, Sendable, Comparable, CustomStringConvertible {
    public let numerator: Int64
    public let denominator: Int64

    public init(_ numerator: Int64, _ denominator: Int64 = 1) {
        precondition(denominator != 0, "Nenner 0")
        let sign: Int64 = denominator < 0 ? -1 : 1
        let g = Fraction.gcd(abs(numerator), abs(denominator))
        let d = max(g, 1)
        self.numerator = sign * numerator / d
        self.denominator = sign * denominator / d
    }

    public static let zero = Fraction(0)
    public static let one = Fraction(1)

    static func gcd(_ a: Int64, _ b: Int64) -> Int64 { b == 0 ? a : gcd(b, a % b) }

    public var doubleValue: Double { Double(numerator) / Double(denominator) }

    public var description: String { denominator == 1 ? "\(numerator)" : "\(numerator)/\(denominator)" }

    /// "11,1 %"
    public var percentString: String {
        let p = doubleValue * 100
        let s = p == p.rounded() ? String(format: "%.0f", p) : (p < 1 ? String(format: "%.2f", p) : String(format: "%.1f", p))
        return s.replacingOccurrences(of: ".", with: ",") + " %"
    }

    public static func + (a: Fraction, b: Fraction) -> Fraction {
        let l = a.denominator / gcd(a.denominator, b.denominator) * b.denominator
        return Fraction(a.numerator * (l / a.denominator) + b.numerator * (l / b.denominator), l)
    }

    public static func - (a: Fraction, b: Fraction) -> Fraction { a + Fraction(-b.numerator, b.denominator) }

    public static func * (a: Fraction, b: Fraction) -> Fraction {
        let g1 = max(gcd(abs(a.numerator), b.denominator), 1)
        let g2 = max(gcd(abs(b.numerator), a.denominator), 1)
        return Fraction((a.numerator / g1) * (b.numerator / g2), (a.denominator / g2) * (b.denominator / g1))
    }

    public static func / (a: Fraction, b: Fraction) -> Fraction {
        precondition(b.numerator != 0, "Division durch 0")
        return a * Fraction(b.denominator, b.numerator)
    }

    public static func < (a: Fraction, b: Fraction) -> Bool {
        a.numerator * b.denominator < b.numerator * a.denominator
    }

    /// Liest "1/4", "0.25", "0,25", "25%", "1".
    public init?(string raw: String) {
        let s = raw.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: ".")
        if s.hasSuffix("%"), let p = Double(s.dropLast().trimmingCharacters(in: .whitespaces)) {
            self = Fraction(approximating: p / 100)
            return
        }
        let parts = s.split(separator: "/")
        if parts.count == 2,
           let n = Int64(parts[0].trimmingCharacters(in: .whitespaces)),
           let d = Int64(parts[1].trimmingCharacters(in: .whitespaces)), d != 0 {
            self = Fraction(n, d)
            return
        }
        if let v = Double(s) {
            self = Fraction(approximating: v)
            return
        }
        return nil
    }

    /// Nähert eine Dezimalzahl durch einen Bruch mit Nenner ≤ 100 000 an (Kettenbruch).
    public init(approximating value: Double, maxDenominator: Int64 = 100_000) {
        var h1: Int64 = 1, h0: Int64 = 0, k1: Int64 = 0, k0: Int64 = 1
        var x = value
        for _ in 0..<40 {
            let a = Int64(x.rounded(.down))
            let h2 = a * h1 + h0, k2 = a * k1 + k0
            if k2 > maxDenominator { break }
            h0 = h1; h1 = h2; k0 = k1; k1 = k2
            let frac = x - Double(a)
            if abs(frac) < 1e-12 { break }
            x = 1 / frac
        }
        self = Fraction(h1, max(k1, 1))
    }
}

extension Fraction: Codable {
    public init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if let d = try? c.decode(Double.self) {
            self = Fraction(approximating: d)
        } else {
            let s = try c.decode(String.self)
            guard let f = Fraction(string: s) else {
                throw DecodingError.dataCorruptedError(in: c, debugDescription: "Kein gültiger Bruch: \(s)")
            }
            self = f
        }
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        try c.encode(description)
    }
}
