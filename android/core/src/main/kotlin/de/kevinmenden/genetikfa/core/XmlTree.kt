package de.kevinmenden.genetikfa.core

import org.w3c.dom.Element
import org.w3c.dom.Node
import javax.xml.parsers.DocumentBuilderFactory

/** Minimaler XML-Baum mit lokalen Namen (ohne Präfix), genug für container.xml, OPF, NCX und nav.xhtml. */
internal class XNode(private val el: Element) {
    val name: String = el.tagName.substringAfterLast(':')

    fun attr(key: String): String? {
        if (el.hasAttribute(key)) return el.getAttribute(key)
        // Attribute mit Präfix (z. B. epub:type, opf:role)
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i)
            if (a.nodeName.substringAfterLast(':') == key) return a.nodeValue
        }
        return null
    }

    val children: List<XNode>
        get() {
            val out = mutableListOf<XNode>()
            val nodes = el.childNodes
            for (i in 0 until nodes.length) {
                val n = nodes.item(i)
                if (n.nodeType == Node.ELEMENT_NODE) out += XNode(n as Element)
            }
            return out
        }

    fun first(name: String): XNode? {
        for (c in children) {
            if (c.name == name) return c
            c.first(name)?.let { return it }
        }
        return null
    }

    fun all(name: String): List<XNode> = children.flatMap { c -> (if (c.name == name) listOf(c) else emptyList()) + c.all(name) }

    fun directChildren(name: String) = children.filter { it.name == name }

    /** Gesamter Textinhalt inklusive Kinder, Leerraum zusammengefasst. */
    val deepText: String get() = el.textContent.replace(Regex("\\s+"), " ").trim()

    companion object {
        fun parse(bytes: ByteArray): XNode {
            val f = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isValidating = false
                isExpandEntityReferences = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", false) }
                runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val doc = try {
                f.newDocumentBuilder().apply { setErrorHandler(null) }.parse(bytes.inputStream())
            } catch (e: Exception) {
                throw EPUBException.InvalidXML(e.message ?: "unbekannt")
            }
            return XNode(doc.documentElement)
        }
    }
}

internal fun String.nonEmpty(): String? = trim().ifEmpty { null }
