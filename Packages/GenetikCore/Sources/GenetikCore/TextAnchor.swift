import Foundation

/// Verankert eine Textstelle robust über das Zitat plus etwas Kontext davor und danach
/// (ähnlich dem W3C "TextQuoteSelector"). Übersteht kleine Änderungen am HTML.
public struct TextAnchor: Codable, Hashable, Sendable {
    /// Kapiteldatei relativ zum Buchordner
    public var href: String
    public var quote: String
    public var prefix: String
    public var suffix: String
    /// Ungefähre Position im Kapitel (0…1), nur als Rückfallebene
    public var progression: Double

    public init(href: String, quote: String, prefix: String, suffix: String, progression: Double) {
        self.href = href; self.quote = quote; self.prefix = prefix; self.suffix = suffix; self.progression = progression
    }

    /// Findet die beste Fundstelle des Zitats in `text` (gleiche Logik wie im JavaScript des Readers).
    /// Gibt den Zeichenoffset (UTF-16) zurück.
    public func locate(in text: String) -> Int? {
        let hay = text as NSString
        let q = quote as NSString
        guard q.length > 0 else { return nil }
        var best: (offset: Int, score: Int)?
        var searchRange = NSRange(location: 0, length: hay.length)
        while true {
            let r = hay.range(of: quote, options: [], range: searchRange)
            if r.location == NSNotFound { break }
            var score = 0
            let pre = hay.substring(with: NSRange(location: max(0, r.location - (prefix as NSString).length),
                                                 length: min(r.location, (prefix as NSString).length)))
            let postStart = r.location + r.length
            let suf = hay.substring(with: NSRange(location: postStart,
                                                 length: min(hay.length - postStart, (suffix as NSString).length)))
            score += Self.commonSuffix(pre, prefix) + Self.commonPrefix(suf, suffix)
            // Nähe zur gespeicherten Position als Gleichstandsentscheidung
            let pos = Double(r.location) / Double(max(hay.length, 1))
            score = score * 1000 - Int(abs(pos - progression) * 100)
            if best == nil || score > best!.score { best = (r.location, score) }
            let next = r.location + 1
            if next >= hay.length { break }
            searchRange = NSRange(location: next, length: hay.length - next)
        }
        return best?.offset
    }

    static func commonPrefix(_ a: String, _ b: String) -> Int {
        zip(a, b).prefix { $0 == $1 }.count
    }

    static func commonSuffix(_ a: String, _ b: String) -> Int {
        zip(a.reversed(), b.reversed()).prefix { $0 == $1 }.count
    }
}
