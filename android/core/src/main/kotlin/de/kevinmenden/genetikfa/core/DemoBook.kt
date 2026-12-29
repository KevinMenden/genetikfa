package de.kevinmenden.genetikfa.core

import java.io.File

/** Ein kleines, selbst geschriebenes Beispielbuch zum Ausprobieren der App (kein Verlagsinhalt). Identisch mit `DemoBook.swift`. */
object DemoBook {
    const val IDENTIFIER = "urn:genetikfa:demo-book:1"
    const val TITLE = "Beispielkapitel Humangenetik"

    internal data class Chapter(val file: String, val title: String, val body: String)

    internal val chapters = listOf(
        Chapter("kap1.xhtml", "1 Mendel'sche Erbgänge", """
<h1 id="k1">1 Mendel'sche Erbgänge</h1>
<p>Monogene Merkmale folgen den Regeln, die Gregor Mendel an Erbsen beschrieben hat. Für die humangenetische Beratung entscheidend ist, ob ein Merkmal <strong>autosomal</strong> oder <strong>X-chromosomal</strong> und ob es <strong>dominant</strong> oder <strong>rezessiv</strong> vererbt wird.</p>
<h2 id="k1-1">1.1 Autosomal-dominanter Erbgang</h2>
<p>Bei einem autosomal-dominanten Erbgang genügt eine veränderte Kopie des Gens, damit sich das Merkmal ausprägt. Jedes Kind einer betroffenen Person hat ein Wiederholungsrisiko von 50 Prozent, unabhängig vom Geschlecht. Typisch sind betroffene Personen in mehreren aufeinanderfolgenden Generationen.</p>
<p>Unvollständige Penetranz und variable Expressivität können das Bild verschleiern: Anlageträger können gesund erscheinen oder sehr unterschiedlich schwer betroffen sein.</p>
<h2 id="k1-2">1.2 Autosomal-rezessiver Erbgang</h2>
<p>Beim autosomal-rezessiven Erbgang sind beide Genkopien verändert. Die Eltern eines betroffenen Kindes sind in der Regel gesunde heterozygote Anlageträger. Für jedes weitere Kind beträgt das Risiko 25 Prozent. Blutsverwandtschaft der Eltern erhöht die Wahrscheinlichkeit, dass beide dieselbe seltene Variante tragen.</p>
<h2 id="k1-3">1.3 X-chromosomaler Erbgang</h2>
<p>X-chromosomal-rezessive Erkrankungen betreffen überwiegend Männer, weil sie nur ein X-Chromosom besitzen (Hemizygotie). Eine Überträgerin gibt die Variante mit 50 Prozent Wahrscheinlichkeit weiter; Söhne sind dann betroffen, Töchter meist Überträgerinnen. Eine Vater-zu-Sohn-Vererbung kommt nicht vor.</p>
""".trim()),
        Chapter("kap2.xhtml", "2 Genomische Prägung", """
<h1 id="k2">2 Genomische Prägung (Imprinting)</h1>
<p>Bei geprägten Genen hängt die Aktivität davon ab, von welchem Elternteil die Kopie stammt. Die Prägung wird über DNA-Methylierung an Imprinting-Kontrollregionen gesteuert und in der Keimbahn neu gesetzt.</p>
<h2 id="k2-1">2.1 Prader-Willi- und Angelman-Syndrom</h2>
<p>Beide Syndrome betreffen die Region 15q11–q13. Fehlt der väterliche Beitrag dieser Region, etwa durch eine Deletion auf dem väterlichen Chromosom oder eine maternale uniparentale Disomie, entsteht das Prader-Willi-Syndrom. Fehlt die mütterliche Funktion von <em>UBE3A</em>, entsteht das Angelman-Syndrom.</p>
<p>Diagnostisch steht die Methylierungsanalyse am Anfang, weil sie alle wesentlichen Mechanismen erfasst. Danach klärt man den Mechanismus, da er das Wiederholungsrisiko bestimmt.</p>
""".trim()),
        Chapter("kap3.xhtml", "3 Risikoberechnung mit Bayes", """
<h1 id="k3">3 Risikoberechnung mit dem Satz von Bayes</h1>
<p>In der genetischen Beratung wird ein Vorab-Risiko (a priori) mit bedingten Wahrscheinlichkeiten aus zusätzlichen Informationen kombiniert, etwa der Zahl gesunder Söhne einer möglichen Überträgerin.</p>
<p>Beispiel: Eine Frau hat a priori ein Überträgerinnenrisiko von 1/2. Sie hat drei gesunde Söhne. Die bedingte Wahrscheinlichkeit dafür beträgt als Überträgerin (1/2)³ = 1/8, als Nicht-Überträgerin 1. Die gemeinsame Wahrscheinlichkeit ist 1/16 gegenüber 1/2, das A-posteriori-Risiko also (1/16) / (1/16 + 8/16) = 1/9.</p>
""".trim()),
    )

    /** Schreibt das Beispielbuch entpackt in [directory]. */
    fun write(directory: File) {
        val oebps = File(directory, "OEBPS")
        File(directory, "META-INF").mkdirs()
        oebps.mkdirs()
        File(directory, "mimetype").writeText("application/epub+zip")
        File(directory, "META-INF/container.xml").writeText("""
<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>
""".trimStart())
        val manifest = chapters.mapIndexed { i, c -> "<item id=\"c${i + 1}\" href=\"${c.file}\" media-type=\"application/xhtml+xml\"/>" }
            .joinToString("\n    ")
        val spine = chapters.indices.joinToString("\n    ") { "<itemref idref=\"c${it + 1}\"/>" }
        File(oebps, "content.opf").writeText("""
<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="uid">$IDENTIFIER</dc:identifier>
    <dc:title>$TITLE</dc:title>
    <dc:creator>GenetikFA</dc:creator>
    <dc:language>de</dc:language>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    $manifest
  </manifest>
  <spine>
    $spine
  </spine>
</package>
""".trimStart())
        val navItems = chapters.joinToString("\n") { "<li><a href=\"${it.file}\">${it.title}</a></li>" }
        File(oebps, "nav.xhtml").writeText(xhtml("Inhalt", "<nav epub:type=\"toc\"><ol>\n$navItems\n</ol></nav>"))
        for (c in chapters) File(oebps, c.file).writeText(xhtml(c.title, c.body))
    }

    internal fun xhtml(title: String, body: String) = """
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="de">
<head><meta charset="utf-8"/><title>$title</title></head>
<body>
$body
</body>
</html>
""".trimStart()
}
