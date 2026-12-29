#!/usr/bin/env python3
"""Schreibt Tests/Fixtures/knowledge-contexts.json: erwartete KI-Bausteine aus der Python-Referenz.

Die Kotlin-Fassung (android/core, Knowledge.kt) muss genau denselben Text liefern.
Neu erzeugen, wenn sich Knowledge/ oder build_context.py ändern:
  python3 scripts/make_knowledge_fixture.py
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "Knowledge" / "scripts"))
import build_context as bc  # noqa: E402

EXTRA = [
    "Stammbaum mit Konsanguinität", "Fragiles-X-Syndrom Prämutation", "Chorea Huntington CAG", "BRCA1 und BRCA2",
    "Trisomie 21 Risiko", "Angelman UBE3A", "Hämochromatose HFE", "Spinale Muskelatrophie SMN1",
    "Neurofibromatose Typ 1", "X-chromosomal rezessiv Konduktorin", "Punnett AR", "Mitochondriale Vererbung",
]

cases = json.loads((ROOT / "Knowledge" / "context-cases.json").read_text(encoding="utf-8"))["cases"]
queries = [c["query"] for c in cases] + EXTRA
topics, diseases = bc.load(str(ROOT / "Knowledge"))
out = []
for q in queries:
    hits = bc.match_topics(q, topics)
    dis = bc.match_diseases(q, hits, diseases)
    out.append({"query": q, "topics": [t["id"] for t in hits], "orpha": [d["orpha"] for d in dis],
                "context": bc.build_context(q, ROOT / "Knowledge")})
path = ROOT / "Tests" / "Fixtures" / "knowledge-contexts.json"
path.write_text(json.dumps({"version": 1, "source": "scripts/make_knowledge_fixture.py", "cases": out},
                           ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
print(f"{len(out)} Fälle nach {path.relative_to(ROOT)} geschrieben.")
