package de.kevinmenden.genetikfa.core

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class EPUBTest {
    private val tmp: File = Files.createTempDirectory("epub").toFile()

    @AfterTest fun cleanup() { tmp.deleteRecursively() }

    @Test fun demoBookParses() {
        val dir = File(tmp, "demo"); DemoBook.write(dir)
        val pkg = EPUBReader.parse(dir)
        assertEquals(DemoBook.TITLE, pkg.title)
        assertEquals(DemoBook.IDENTIFIER, pkg.identifier)
        assertEquals("GenetikFA", pkg.author)
        assertEquals(listOf("OEBPS/kap1.xhtml", "OEBPS/kap2.xhtml", "OEBPS/kap3.xhtml"), pkg.spine.map { it.href })
        assertEquals(3, pkg.toc.size)
        assertEquals("2 Genomische Prägung", pkg.chapterTitle("OEBPS/kap2.xhtml"))
    }

    @Test fun zippedEPUBUnpacks() {
        val dir = File(tmp, "src"); DemoBook.write(dir)
        val zip = File(tmp, "demo.epub")
        ZipOutputStream(zip.outputStream()).use { z ->
            dir.walkTopDown().filter { it.isFile }.forEach { f ->
                z.putNextEntry(ZipEntry(f.relativeTo(dir).invariantSeparatorsPath)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
        assertEquals(3, EPUBReader.unpack(zip, File(tmp, "out")).spine.size)
    }

    @Test fun garbageIsRejected() {
        val f = File(tmp, "x.epub").apply { writeText("nope") }
        assertFailsWith<EPUBException.NotAnEPUB> { EPUBReader.unpack(f, File(tmp, "out")) }
    }

    @Test fun zipSlipIsRejected() {
        val zip = File(tmp, "evil.epub")
        ZipOutputStream(zip.outputStream()).use { z -> z.putNextEntry(ZipEntry("../../evil.txt")); z.write(1); z.closeEntry() }
        assertFailsWith<EPUBException.NotAnEPUB> { EPUBReader.unpack(zip, File(tmp, "out")) }
    }

    @Test fun ncxFallbackAndNestedTOC() {
        val dir = File(tmp, "ncx"); DemoBook.write(dir)
        val opf = File(dir, "OEBPS/content.opf")
        opf.writeText(opf.readText().replace(" properties=\"nav\"", "")
            .replace("</manifest>", "<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/></manifest>")
            .replace("<spine>", "<spine toc=\"ncx\">"))
        File(dir, "OEBPS/toc.ncx").writeText("""
<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>
  <navPoint id="a"><navLabel><text>Teil A</text></navLabel><content src="kap1.xhtml"/>
    <navPoint id="a1"><navLabel><text>Dominant</text></navLabel><content src="kap1.xhtml#k1-1"/></navPoint>
  </navPoint>
  <navPoint id="b"><navLabel><text>Teil B</text></navLabel><content src="kap2.xhtml"/></navPoint>
</navMap></ncx>
""".trimStart())
        val pkg = EPUBReader.parse(dir)
        assertEquals(listOf("Teil A", "Teil B"), pkg.toc.map { it.title })
        assertEquals("OEBPS/kap1.xhtml#k1-1", pkg.toc[0].children.first().href)
        assertEquals("k1-1", pkg.toc[0].children.first().fragment)
        assertEquals("Teil B", pkg.chapterTitle("OEBPS/kap3.xhtml"))
    }

    @Test fun drmDetection() {
        val dir = File(tmp, "drm"); DemoBook.write(dir)
        File(dir, "META-INF/encryption.xml").writeText("""
<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
  <enc:EncryptedData><enc:EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/>
  <enc:CipherData><enc:CipherReference URI="OEBPS/kap1.xhtml"/></enc:CipherData></enc:EncryptedData>
</encryption>""")
        assertFailsWith<EPUBException.DrmProtected> { EPUBReader.parse(dir) }
    }

    @Test fun fontObfuscationIsNotDRM() {
        val enc = """
<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
  <enc:EncryptedData><enc:EncryptionMethod Algorithm="http://www.idpf.org/2008/embedding"/>
  <enc:CipherData><enc:CipherReference URI="OEBPS/fonts/a.otf"/></enc:CipherData></enc:EncryptedData>
</encryption>"""
        assertFalse(EPUBReader.isContentEncrypted(enc.toByteArray()))
    }

    @Test fun resolve() {
        assertEquals("OEBPS/Text/a b.xhtml#x", EPUBReader.resolve("../Text/a%20b.xhtml#x", "OEBPS/nav"))
        assertEquals("c.xhtml", EPUBReader.resolve("c.xhtml", ""))
        assertEquals("a+b.xhtml", EPUBReader.resolve("a+b.xhtml", ""))
    }
}
