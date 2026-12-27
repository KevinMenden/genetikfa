import XCTest
import ZIPFoundation
@testable import GenetikCore

final class EPUBTests: XCTestCase {
    var tmp: URL!

    override func setUpWithError() throws {
        tmp = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: tmp, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(at: tmp)
    }

    func testDemoBookParses() throws {
        let dir = tmp.appendingPathComponent("demo")
        try DemoBook.write(to: dir)
        let pkg = try EPUBReader.parse(directory: dir)
        XCTAssertEqual(pkg.title, DemoBook.title)
        XCTAssertEqual(pkg.identifier, DemoBook.identifier)
        XCTAssertEqual(pkg.author, "GenetikFA")
        XCTAssertEqual(pkg.spine.map(\.href), ["OEBPS/kap1.xhtml", "OEBPS/kap2.xhtml", "OEBPS/kap3.xhtml"])
        XCTAssertEqual(pkg.toc.count, 3)
        XCTAssertEqual(pkg.chapterTitle(for: "OEBPS/kap2.xhtml"), "2 Genomische Prägung")
    }

    func testZippedEPUBUnpacks() throws {
        let dir = tmp.appendingPathComponent("src")
        try DemoBook.write(to: dir)
        let zip = tmp.appendingPathComponent("demo.epub")
        try FileManager.default.zipItem(at: dir, to: zip, shouldKeepParent: false)
        let pkg = try EPUBReader.unpack(zip, to: tmp.appendingPathComponent("out"))
        XCTAssertEqual(pkg.spine.count, 3)
    }

    func testGarbageIsRejected() throws {
        let f = tmp.appendingPathComponent("x.epub")
        try Data("nope".utf8).write(to: f)
        XCTAssertThrowsError(try EPUBReader.unpack(f, to: tmp.appendingPathComponent("out"))) {
            XCTAssertEqual($0 as? EPUBError, .notAnEPUB)
        }
    }

    func testNCXFallbackAndNestedTOC() throws {
        let dir = tmp.appendingPathComponent("ncx")
        try DemoBook.write(to: dir)
        let opfURL = dir.appendingPathComponent("OEBPS/content.opf")
        var opf = try String(contentsOf: opfURL, encoding: .utf8)
        opf = opf.replacingOccurrences(of: " properties=\"nav\"", with: "")
            .replacingOccurrences(of: "</manifest>", with: "<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/></manifest>")
            .replacingOccurrences(of: "<spine>", with: "<spine toc=\"ncx\">")
        try opf.write(to: opfURL, atomically: true, encoding: .utf8)
        try """
        <?xml version="1.0" encoding="UTF-8"?>
        <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>
          <navPoint id="a"><navLabel><text>Teil A</text></navLabel><content src="kap1.xhtml"/>
            <navPoint id="a1"><navLabel><text>Dominant</text></navLabel><content src="kap1.xhtml#k1-1"/></navPoint>
          </navPoint>
          <navPoint id="b"><navLabel><text>Teil B</text></navLabel><content src="kap2.xhtml"/></navPoint>
        </navMap></ncx>
        """.write(to: dir.appendingPathComponent("OEBPS/toc.ncx"), atomically: true, encoding: .utf8)
        let pkg = try EPUBReader.parse(directory: dir)
        XCTAssertEqual(pkg.toc.map(\.title), ["Teil A", "Teil B"])
        XCTAssertEqual(pkg.toc[0].children.first?.href, "OEBPS/kap1.xhtml#k1-1")
        XCTAssertEqual(pkg.toc[0].children.first?.fragment, "k1-1")
        XCTAssertEqual(pkg.chapterTitle(for: "OEBPS/kap3.xhtml"), "Teil B")
    }

    func testDRMDetection() throws {
        let dir = tmp.appendingPathComponent("drm")
        try DemoBook.write(to: dir)
        let enc = """
        <encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
          <enc:EncryptedData><enc:EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/>
          <enc:CipherData><enc:CipherReference URI="OEBPS/kap1.xhtml"/></enc:CipherData></enc:EncryptedData>
        </encryption>
        """
        try enc.write(to: dir.appendingPathComponent("META-INF/encryption.xml"), atomically: true, encoding: .utf8)
        XCTAssertThrowsError(try EPUBReader.parse(directory: dir)) { XCTAssertEqual($0 as? EPUBError, .drmProtected) }
    }

    func testFontObfuscationIsNotDRM() throws {
        let enc = """
        <encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
          <enc:EncryptedData><enc:EncryptionMethod Algorithm="http://www.idpf.org/2008/embedding"/>
          <enc:CipherData><enc:CipherReference URI="OEBPS/fonts/a.otf"/></enc:CipherData></enc:EncryptedData>
        </encryption>
        """
        XCTAssertFalse(try EPUBReader.isContentEncrypted(Data(enc.utf8)))
    }

    func testResolve() {
        XCTAssertEqual(EPUBReader.resolve("../Text/a%20b.xhtml#x", base: "OEBPS/nav"), "OEBPS/Text/a b.xhtml#x")
        XCTAssertEqual(EPUBReader.resolve("c.xhtml", base: ""), "c.xhtml")
    }
}
