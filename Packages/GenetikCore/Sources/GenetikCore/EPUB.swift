import Foundation
import ZIPFoundation

public enum EPUBError: Error, LocalizedError, Equatable {
    case notAnEPUB
    case missingContainer
    case missingPackage(String)
    case invalidXML(String)
    case drmProtected
    case emptySpine

    public var errorDescription: String? {
        switch self {
        case .notAnEPUB: "Die Datei ist kein gültiges EPUB."
        case .missingContainer: "META-INF/container.xml fehlt."
        case .missingPackage(let p): "Paketdatei \(p) fehlt."
        case .invalidXML(let m): "Ungültiges XML: \(m)"
        case .drmProtected: "Dieses EPUB ist per DRM geschützt und kann nicht geöffnet werden. Bitte die DRM-freie Ausgabe (z. B. direkt bei Springer) verwenden."
        case .emptySpine: "Das EPUB enthält keine lesbaren Kapitel."
        }
    }
}

public struct SpineItem: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    /// Pfad relativ zum entpackten Buchordner, z. B. "OEBPS/ch01.xhtml"
    public var href: String
    public var mediaType: String

    public init(id: String, href: String, mediaType: String) {
        self.id = id; self.href = href; self.mediaType = mediaType
    }
}

public struct TOCEntry: Codable, Hashable, Sendable, Identifiable {
    public var id: String { href + "|" + title }
    public var title: String
    /// Relativ zum Buchordner, ggf. mit #Fragment
    public var href: String
    public var children: [TOCEntry]

    public init(title: String, href: String, children: [TOCEntry]) {
        self.title = title; self.href = href; self.children = children
    }

    /// href ohne Fragment
    public var file: String { String(href.split(separator: "#", maxSplits: 1).first ?? "") }
    public var fragment: String? {
        let parts = href.split(separator: "#", maxSplits: 1)
        return parts.count == 2 ? String(parts[1]) : nil
    }
}

/// Beschreibung eines entpackten EPUBs.
public struct EPUBPackage: Codable, Hashable, Sendable {
    public var title: String
    public var author: String?
    public var identifier: String?
    public var language: String?
    public var coverHref: String?
    public var spine: [SpineItem]
    public var toc: [TOCEntry]

    public init(title: String, author: String?, identifier: String?, language: String?, coverHref: String?,
                spine: [SpineItem], toc: [TOCEntry]) {
        self.title = title
        self.author = author
        self.identifier = identifier
        self.language = language
        self.coverHref = coverHref
        self.spine = spine
        self.toc = toc
    }

    /// Flache TOC-Liste (für Suche nach Kapitelnamen).
    public var flatTOC: [TOCEntry] {
        func walk(_ e: [TOCEntry]) -> [TOCEntry] { e.flatMap { [$0] + walk($0.children) } }
        return walk(toc)
    }

    /// Bester Kapitelname für eine Spine-Datei.
    public func chapterTitle(for file: String) -> String {
        if let hit = flatTOC.last(where: { $0.file == file }) ?? flatTOC.first(where: { $0.file == file }) {
            return hit.title
        }
        // Nächster TOC-Eintrag davor in Spine-Reihenfolge
        if let idx = spine.firstIndex(where: { $0.href == file }) {
            for i in stride(from: idx, through: 0, by: -1) {
                if let e = flatTOC.last(where: { $0.file == spine[i].href }) { return e.title }
            }
        }
        return (file as NSString).lastPathComponent
    }
}

public enum EPUBReader {
    /// Entpackt `epubFile` nach `destination` und liest die Struktur.
    public static func unpack(_ epubFile: URL, to destination: URL) throws -> EPUBPackage {
        let fm = FileManager.default
        var isDir: ObjCBool = false
        if fm.fileExists(atPath: epubFile.path, isDirectory: &isDir), isDir.boolValue {
            // Manche Apps liefern EPUBs als Ordner aus
            try fm.copyItem(at: epubFile, to: destination)
        } else {
            try fm.createDirectory(at: destination, withIntermediateDirectories: true)
            do {
                try fm.unzipItem(at: epubFile, to: destination)
            } catch {
                throw EPUBError.notAnEPUB
            }
        }
        return try parse(directory: destination)
    }

    /// Liest ein bereits entpacktes EPUB.
    public static func parse(directory root: URL) throws -> EPUBPackage {
        let fm = FileManager.default
        let containerURL = root.appendingPathComponent("META-INF/container.xml")
        guard let containerData = fm.contents(atPath: containerURL.path) else { throw EPUBError.missingContainer }
        if fm.fileExists(atPath: root.appendingPathComponent("META-INF/encryption.xml").path),
           let enc = fm.contents(atPath: root.appendingPathComponent("META-INF/encryption.xml").path),
           try isContentEncrypted(enc) {
            throw EPUBError.drmProtected
        }
        let container = try XMLTreeBuilder.parse(containerData)
        guard let opfPath = container.first("rootfile")?.attr("full-path") else { throw EPUBError.missingContainer }
        guard let opfData = fm.contents(atPath: root.appendingPathComponent(opfPath).path) else {
            throw EPUBError.missingPackage(opfPath)
        }
        let opf = try XMLTreeBuilder.parse(opfData)
        let base = (opfPath as NSString).deletingLastPathComponent

        let metadata = opf.first("metadata")
        let title = metadata?.first("title")?.deepText.nonEmpty ?? "Unbenanntes Buch"
        let author = metadata?.all("creator").map(\.deepText).filter { !$0.isEmpty }.joined(separator: ", ").nonEmpty
        let identifier = uniqueIdentifier(opf: opf, metadata: metadata)
        let language = metadata?.first("language")?.deepText.nonEmpty

        struct ManifestItem { let id, href, mediaType: String; let properties: String }
        var manifest: [String: ManifestItem] = [:]
        for item in opf.first("manifest")?.directChildren("item") ?? [] {
            guard let id = item.attr("id"), let href = item.attr("href") else { continue }
            manifest[id] = ManifestItem(id: id, href: resolve(href, base: base),
                                        mediaType: item.attr("media-type") ?? "",
                                        properties: item.attr("properties") ?? "")
        }

        let spineNode = opf.first("spine")
        let spine: [SpineItem] = (spineNode?.directChildren("itemref") ?? []).compactMap { ref in
            guard let idref = ref.attr("idref"), let m = manifest[idref] else { return nil }
            if ref.attr("linear") == "no" { return nil }
            return SpineItem(id: m.id, href: m.href, mediaType: m.mediaType)
        }
        guard !spine.isEmpty else { throw EPUBError.emptySpine }

        // Inhaltsverzeichnis: EPUB 3 nav, sonst EPUB 2 NCX
        var toc: [TOCEntry] = []
        if let nav = manifest.values.first(where: { $0.properties.split(separator: " ").contains("nav") }),
           let data = fm.contents(atPath: root.appendingPathComponent(nav.href).path) {
            toc = (try? parseNav(data, navHref: nav.href)) ?? []
        }
        if toc.isEmpty, let ncxID = spineNode?.attr("toc") ?? manifest.values.first(where: { $0.mediaType == "application/x-dtbncx+xml" })?.id,
           let ncx = manifest[ncxID], let data = fm.contents(atPath: root.appendingPathComponent(ncx.href).path) {
            toc = (try? parseNCX(data, ncxHref: ncx.href)) ?? []
        }
        if toc.isEmpty {
            toc = spine.enumerated().map { TOCEntry(title: "Abschnitt \($0.offset + 1)", href: $0.element.href, children: []) }
        }

        var cover: String?
        if let c = manifest.values.first(where: { $0.properties.split(separator: " ").contains("cover-image") }) {
            cover = c.href
        } else if let coverID = metadata?.all("meta").first(where: { $0.attr("name") == "cover" })?.attr("content"),
                  let c = manifest[coverID] {
            cover = c.href
        }

        return EPUBPackage(title: title, author: author, identifier: identifier, language: language,
                           coverHref: cover, spine: spine, toc: toc)
    }

    // MARK: Hilfen

    static func uniqueIdentifier(opf: XMLNode, metadata: XMLNode?) -> String? {
        let ids = metadata?.all("identifier") ?? []
        if let uid = opf.attr("unique-identifier"), let hit = ids.first(where: { $0.attr("id") == uid }) {
            return hit.deepText.nonEmpty
        }
        return ids.first?.deepText.nonEmpty
    }

    /// Fonts werden oft "obfuskiert" (kein DRM). Nur verschlüsselte Inhaltsdateien gelten als DRM.
    static func isContentEncrypted(_ data: Data) throws -> Bool {
        let tree = try XMLTreeBuilder.parse(data)
        let fontAlgorithms = ["http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC"]
        for enc in tree.all("EncryptedData") {
            let algo = enc.first("EncryptionMethod")?.attr("Algorithm") ?? ""
            let uri = enc.first("CipherReference")?.attr("URI") ?? ""
            let isFont = fontAlgorithms.contains(algo) || uri.range(of: #"\.(otf|ttf|woff2?)$"#, options: [.regularExpression, .caseInsensitive]) != nil
            if !isFont { return true }
        }
        return false
    }

    /// Löst einen relativen href gegen einen Basisordner auf und normalisiert "..".
    public static func resolve(_ href: String, base: String) -> String {
        let decoded = href.removingPercentEncoding ?? href
        let parts = decoded.split(separator: "#", maxSplits: 1, omittingEmptySubsequences: false)
        var comps = base.isEmpty ? [] : base.split(separator: "/").map(String.init)
        for c in parts[0].split(separator: "/").map(String.init) {
            if c == ".." { _ = comps.popLast() } else if c != "." && !c.isEmpty { comps.append(c) }
        }
        var out = comps.joined(separator: "/")
        if parts.count == 2 { out += "#" + parts[1] }
        return out
    }

    static func parseNav(_ data: Data, navHref: String) throws -> [TOCEntry] {
        let tree = try XMLTreeBuilder.parse(data)
        let base = (navHref as NSString).deletingLastPathComponent
        let navs = tree.all("nav")
        guard let tocNav = navs.first(where: { $0.attr("type") == "toc" }) ?? navs.first,
              let ol = tocNav.first("ol") else { return [] }
        func walk(_ ol: XMLNode) -> [TOCEntry] {
            ol.directChildren("li").compactMap { li in
                let a = li.directChildren("a").first ?? li.first("a")
                let span = li.directChildren("span").first
                let title = (a ?? span)?.deepText ?? ""
                let children = li.directChildren("ol").first.map(walk) ?? []
                guard let href = a?.attr("href") else {
                    return children.isEmpty ? nil : TOCEntry(title: title, href: children[0].href, children: children)
                }
                return TOCEntry(title: title, href: resolve(href, base: base), children: children)
            }
        }
        return walk(ol)
    }

    static func parseNCX(_ data: Data, ncxHref: String) throws -> [TOCEntry] {
        let tree = try XMLTreeBuilder.parse(data)
        let base = (ncxHref as NSString).deletingLastPathComponent
        guard let navMap = tree.first("navMap") else { return [] }
        func walk(_ node: XMLNode) -> [TOCEntry] {
            node.directChildren("navPoint").compactMap { p in
                guard let src = p.first("content")?.attr("src") else { return nil }
                let title = p.directChildren("navLabel").first?.deepText ?? ""
                return TOCEntry(title: title, href: resolve(src, base: base), children: walk(p))
            }
        }
        return walk(navMap)
    }
}

extension String {
    var nonEmpty: String? {
        let t = trimmingCharacters(in: .whitespacesAndNewlines)
        return t.isEmpty ? nil : t
    }
}
