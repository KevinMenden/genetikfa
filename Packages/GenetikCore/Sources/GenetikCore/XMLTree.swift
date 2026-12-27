import Foundation
#if canImport(FoundationXML)
import FoundationXML
#endif

/// Minimaler XML-Baum, gerade genug für container.xml, OPF, NCX und nav.xhtml.
final class XMLNode {
    let name: String          // lokaler Name ohne Präfix
    let attributes: [String: String]
    var children: [XMLNode] = []
    var text = ""
    weak var parent: XMLNode?

    init(name: String, attributes: [String: String]) {
        self.name = name
        self.attributes = attributes
    }

    func attr(_ key: String) -> String? {
        if let v = attributes[key] { return v }
        // Attribute mit Präfix (z. B. epub:type, opf:role)
        return attributes.first { $0.key.split(separator: ":").last.map(String.init) == key }?.value
    }

    func first(_ name: String) -> XMLNode? {
        for c in children {
            if c.name == name { return c }
            if let f = c.first(name) { return f }
        }
        return nil
    }

    func all(_ name: String) -> [XMLNode] {
        var out: [XMLNode] = []
        for c in children {
            if c.name == name { out.append(c) }
            out.append(contentsOf: c.all(name))
        }
        return out
    }

    func directChildren(_ name: String) -> [XMLNode] { children.filter { $0.name == name } }

    /// Gesamter Textinhalt inklusive Kinder.
    var deepText: String {
        (text + children.map(\.deepText).joined())
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

final class XMLTreeBuilder: NSObject, XMLParserDelegate {
    private(set) var root: XMLNode?
    private var stack: [XMLNode] = []
    private var error: Error?

    static func parse(_ data: Data) throws -> XMLNode {
        let builder = XMLTreeBuilder()
        let parser = XMLParser(data: data)
        parser.shouldProcessNamespaces = false
        parser.shouldResolveExternalEntities = false
        parser.delegate = builder
        if !parser.parse() || builder.root == nil {
            throw EPUBError.invalidXML(parser.parserError?.localizedDescription ?? "unbekannt")
        }
        return builder.root!
    }

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?,
                qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
        let local = elementName.split(separator: ":").last.map(String.init) ?? elementName
        let node = XMLNode(name: local, attributes: attributeDict)
        node.parent = stack.last
        stack.last?.children.append(node)
        if root == nil { root = node }
        stack.append(node)
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        _ = stack.popLast()
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        stack.last?.text += string
    }
}
