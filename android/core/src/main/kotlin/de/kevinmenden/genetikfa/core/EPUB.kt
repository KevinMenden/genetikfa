package de.kevinmenden.genetikfa.core

import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.util.zip.ZipException
import java.util.zip.ZipFile

sealed class EPUBException(message: String) : Exception(message) {
    class NotAnEPUB : EPUBException("Die Datei ist kein gültiges EPUB.")
    class MissingContainer : EPUBException("META-INF/container.xml fehlt.")
    class MissingPackage(path: String) : EPUBException("Paketdatei $path fehlt.")
    class InvalidXML(detail: String) : EPUBException("Ungültiges XML: $detail")
    class DrmProtected : EPUBException(
        "Dieses EPUB ist per DRM geschützt und kann nicht geöffnet werden. Bitte die DRM-freie Ausgabe (z. B. direkt bei Springer) verwenden.")
    class EmptySpine : EPUBException("Das EPUB enthält keine lesbaren Kapitel.")
}

@Serializable
data class SpineItem(
    val id: String,
    /** Pfad relativ zum entpackten Buchordner, z. B. „OEBPS/ch01.xhtml“ */
    val href: String,
    val mediaType: String,
)

@Serializable
data class TOCEntry(
    val title: String,
    /** Relativ zum Buchordner, ggf. mit #Fragment */
    val href: String,
    val children: List<TOCEntry> = emptyList(),
) {
    /** href ohne Fragment */
    val file: String get() = href.substringBefore('#')
    val fragment: String? get() = if ('#' in href) href.substringAfter('#') else null
}

/** Beschreibung eines entpackten EPUBs. */
@Serializable
data class EPUBPackage(
    val title: String,
    val author: String? = null,
    val identifier: String? = null,
    val language: String? = null,
    val coverHref: String? = null,
    val spine: List<SpineItem>,
    val toc: List<TOCEntry>,
) {
    /** Flache TOC-Liste (für Suche nach Kapitelnamen). */
    val flatTOC: List<TOCEntry>
        get() {
            fun walk(e: List<TOCEntry>): List<TOCEntry> = e.flatMap { listOf(it) + walk(it.children) }
            return walk(toc)
        }

    /** Bester Kapitelname für eine Spine-Datei. */
    fun chapterTitle(file: String): String {
        val flat = flatTOC
        (flat.lastOrNull { it.file == file } ?: flat.firstOrNull { it.file == file })?.let { return it.title }
        val idx = spine.indexOfFirst { it.href == file }
        if (idx >= 0) {
            for (i in idx downTo 0) flat.lastOrNull { it.file == spine[i].href }?.let { return it.title }
        }
        return file.substringAfterLast('/')
    }
}

object EPUBReader {
    /** Entpackt [epubFile] nach [destination] und liest die Struktur. */
    fun unpack(epubFile: File, destination: File): EPUBPackage {
        if (epubFile.isDirectory) {
            // Manche Apps liefern EPUBs als Ordner aus
            epubFile.copyRecursively(destination, overwrite = true)
        } else {
            destination.mkdirs()
            try {
                unzip(epubFile, destination)
            } catch (e: ZipException) {
                throw EPUBException.NotAnEPUB()
            } catch (e: IOException) {
                throw EPUBException.NotAnEPUB()
            }
        }
        return parse(destination)
    }

    private fun unzip(zip: File, to: File) {
        val root = to.canonicalFile
        ZipFile(zip).use { z ->
            for (entry in z.entries()) {
                val out = File(root, entry.name).canonicalFile
                // Schutz vor „Zip Slip“ (Pfade außerhalb des Zielordners)
                if (!out.path.startsWith(root.path + File.separator) && out != root) throw EPUBException.NotAnEPUB()
                if (entry.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                z.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
            }
        }
    }

    /** Liest ein bereits entpacktes EPUB. */
    fun parse(root: File): EPUBPackage {
        fun read(path: String): ByteArray? = File(root, path).takeIf { it.isFile }?.readBytes()

        val containerData = read("META-INF/container.xml") ?: throw EPUBException.MissingContainer()
        read("META-INF/encryption.xml")?.let { if (isContentEncrypted(it)) throw EPUBException.DrmProtected() }
        val container = XNode.parse(containerData)
        val opfPath = container.first("rootfile")?.attr("full-path") ?: throw EPUBException.MissingContainer()
        val opf = XNode.parse(read(opfPath) ?: throw EPUBException.MissingPackage(opfPath))
        val base = opfPath.substringBeforeLast('/', "")

        val metadata = opf.first("metadata")
        val title = metadata?.first("title")?.deepText?.nonEmpty() ?: "Unbenanntes Buch"
        val author = metadata?.all("creator")?.map { it.deepText }?.filter { it.isNotEmpty() }?.joinToString(", ")?.nonEmpty()
        val identifier = uniqueIdentifier(opf, metadata)
        val language = metadata?.first("language")?.deepText?.nonEmpty()

        data class Item(val id: String, val href: String, val mediaType: String, val properties: List<String>)
        val manifest = LinkedHashMap<String, Item>()
        for (item in opf.first("manifest")?.directChildren("item").orEmpty()) {
            val id = item.attr("id") ?: continue
            val href = item.attr("href") ?: continue
            manifest[id] = Item(id, resolve(href, base), item.attr("media-type") ?: "",
                (item.attr("properties") ?: "").split(' ').filter { it.isNotEmpty() })
        }

        val spineNode = opf.first("spine")
        val spine = spineNode?.directChildren("itemref").orEmpty().mapNotNull { ref ->
            val m = ref.attr("idref")?.let { manifest[it] } ?: return@mapNotNull null
            if (ref.attr("linear") == "no") null else SpineItem(m.id, m.href, m.mediaType)
        }
        if (spine.isEmpty()) throw EPUBException.EmptySpine()

        // Inhaltsverzeichnis: EPUB 3 nav, sonst EPUB 2 NCX
        var toc: List<TOCEntry> = emptyList()
        manifest.values.firstOrNull { "nav" in it.properties }?.let { nav ->
            read(nav.href)?.let { toc = runCatching { parseNav(it, nav.href) }.getOrDefault(emptyList()) }
        }
        if (toc.isEmpty()) {
            val ncxId = spineNode?.attr("toc") ?: manifest.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" }?.id
            val ncx = ncxId?.let { manifest[it] }
            ncx?.let { n -> read(n.href)?.let { toc = runCatching { parseNCX(it, n.href) }.getOrDefault(emptyList()) } }
        }
        if (toc.isEmpty()) toc = spine.mapIndexed { i, s -> TOCEntry("Abschnitt ${i + 1}", s.href) }

        val cover = manifest.values.firstOrNull { "cover-image" in it.properties }?.href
            ?: metadata?.all("meta")?.firstOrNull { it.attr("name") == "cover" }?.attr("content")?.let { manifest[it]?.href }

        return EPUBPackage(title, author, identifier, language, cover, spine, toc)
    }

    internal fun uniqueIdentifier(opf: XNode, metadata: XNode?): String? {
        val ids = metadata?.all("identifier").orEmpty()
        opf.attr("unique-identifier")?.let { uid -> ids.firstOrNull { it.attr("id") == uid }?.let { return it.deepText.nonEmpty() } }
        return ids.firstOrNull()?.deepText?.nonEmpty()
    }

    /** Fonts werden oft „obfuskiert“ (kein DRM). Nur verschlüsselte Inhaltsdateien gelten als DRM. */
    fun isContentEncrypted(data: ByteArray): Boolean {
        val tree = XNode.parse(data)
        val fontAlgorithms = setOf("http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC")
        val fontFile = Regex("\\.(otf|ttf|woff2?)$", RegexOption.IGNORE_CASE)
        return tree.all("EncryptedData").any { enc ->
            val algo = enc.first("EncryptionMethod")?.attr("Algorithm") ?: ""
            val uri = enc.first("CipherReference")?.attr("URI") ?: ""
            !(algo in fontAlgorithms || fontFile.containsMatchIn(uri))
        }
    }

    /** Löst einen relativen href gegen einen Basisordner auf und normalisiert „..“. */
    fun resolve(href: String, base: String): String {
        val decoded = runCatching { URLDecoder.decode(href.replace("+", "%2B"), "UTF-8") }.getOrDefault(href)
        val path = decoded.substringBefore('#')
        val comps = if (base.isEmpty()) mutableListOf() else base.split('/').filter { it.isNotEmpty() }.toMutableList()
        for (c in path.split('/')) {
            when {
                c == ".." -> if (comps.isNotEmpty()) comps.removeAt(comps.size - 1)
                c != "." && c.isNotEmpty() -> comps += c
            }
        }
        var out = comps.joinToString("/")
        if ('#' in decoded) out += "#" + decoded.substringAfter('#')
        return out
    }

    internal fun parseNav(data: ByteArray, navHref: String): List<TOCEntry> {
        val tree = XNode.parse(data)
        val base = navHref.substringBeforeLast('/', "")
        val navs = tree.all("nav")
        val tocNav = navs.firstOrNull { it.attr("type") == "toc" } ?: navs.firstOrNull() ?: return emptyList()
        val ol = tocNav.first("ol") ?: return emptyList()
        fun walk(ol: XNode): List<TOCEntry> = ol.directChildren("li").mapNotNull { li ->
            val a = li.directChildren("a").firstOrNull() ?: li.first("a")
            val span = li.directChildren("span").firstOrNull()
            val title = (a ?: span)?.deepText ?: ""
            val children = li.directChildren("ol").firstOrNull()?.let { walk(it) }.orEmpty()
            val href = a?.attr("href")
            if (href == null) {
                if (children.isEmpty()) null else TOCEntry(title, children[0].href, children)
            } else TOCEntry(title, resolve(href, base), children)
        }
        return walk(ol)
    }

    internal fun parseNCX(data: ByteArray, ncxHref: String): List<TOCEntry> {
        val tree = XNode.parse(data)
        val base = ncxHref.substringBeforeLast('/', "")
        val navMap = tree.first("navMap") ?: return emptyList()
        fun walk(node: XNode): List<TOCEntry> = node.directChildren("navPoint").mapNotNull { p ->
            val src = p.first("content")?.attr("src") ?: return@mapNotNull null
            val title = p.directChildren("navLabel").firstOrNull()?.deepText ?: ""
            TOCEntry(title, resolve(src, base), walk(p))
        }
        return walk(navMap)
    }
}
