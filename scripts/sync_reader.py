#!/usr/bin/env python3
"""Überträgt Shared/reader.js und Shared/reader.css in App/Sources/Reader/ReaderScript.swift (iOS).

Die gemeinsame Quelle ist Shared/. Android lädt die Dateien direkt als Assets.
  python3 scripts/sync_reader.py          # Swift-Datei neu schreiben
  python3 scripts/sync_reader.py --check  # nur prüfen (CI), Exit 1 bei Abweichung
"""
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SWIFT = ROOT / "App/Sources/Reader/ReaderScript.swift"


def indent(text: str) -> str:
    return "".join(("    " + line) if line.strip() else line for line in text.splitlines(keepends=True))


def body(path: pathlib.Path) -> str:
    # Kopfkommentar weglassen, der gilt nur für die gemeinsame Datei
    lines = path.read_text(encoding="utf-8").splitlines(keepends=True)
    while lines and (lines[0].startswith("//") or lines[0].startswith("/*")):
        lines.pop(0)
    return "".join(lines)


def render() -> str:
    css = body(ROOT / "Shared/reader.css")
    js = body(ROOT / "Shared/reader.js")
    if '"""' in css or '"""#' in js:
        sys.exit("Dreifache Anführungszeichen in Shared/reader.* sind nicht erlaubt (Swift-Literal).")
    return (
        "import Foundation\n\n"
        "// ERZEUGT aus Shared/reader.js und Shared/reader.css mit scripts/sync_reader.py. Nicht hier bearbeiten.\n\n"
        "/// JavaScript und CSS, die in jede Kapitelseite eingespielt werden.\n"
        "enum ReaderScript {\n"
        '    static let css = """\n' + indent(css) + '    """\n\n'
        '    static let js = #"""\n' + indent(js) + '    """#\n\n'
        "    /// Fertiges Skript mit eingebettetem CSS.\n"
        "    static var source: String {\n"
        '        let cssLiteral = (try? String(data: JSONEncoder().encode(css), encoding: .utf8)) ?? "\\"\\""\n'
        '        return js.replacingOccurrences(of: "__CSS__", with: cssLiteral)\n'
        "    }\n"
        "}\n"
    )


if __name__ == "__main__":
    want = render()
    if "--check" in sys.argv:
        if SWIFT.read_text(encoding="utf-8") != want:
            sys.exit("ReaderScript.swift ist nicht aktuell: python3 scripts/sync_reader.py ausführen.")
        print("ReaderScript.swift passt zu Shared/.")
    else:
        SWIFT.write_text(want, encoding="utf-8")
        print("ReaderScript.swift geschrieben.")
