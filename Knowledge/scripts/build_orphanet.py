#!/usr/bin/env python3
"""Baut Knowledge/orphanet/diseases.json aus den Orphadata-XML-Dateien (CC BY 4.0).

Benötigte Dateien (https://www.orphadata.com/data/xml/):
  en_product1.xml   Nomenklatur und Definitionen (englisch)
  de_product1.xml   Nomenklatur und Definitionen (deutsch)
  en_product6.xml   Gene
  en_product9_ages.xml  Erbgang und Erkrankungsalter
  en_product9_prev.xml  Prävalenz

Aufruf:
  python3 Knowledge/scripts/build_orphanet.py --download /tmp/orphadata
  python3 Knowledge/scripts/build_orphanet.py /tmp/orphadata   (Dateien schon vorhanden)

Nur Standardbibliothek. Die Ausgabe ist sortiert und deterministisch, damit Diffs lesbar bleiben.
"""
from __future__ import annotations

import argparse
import json
import sys
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

BASE_URL = "https://www.orphadata.com/data/xml/"
FILES = ["en_product1.xml", "de_product1.xml", "en_product6.xml", "en_product9_ages.xml", "en_product9_prev.xml"]
FORMAT_VERSION = 1
OUT = Path(__file__).resolve().parent.parent / "orphanet" / "diseases.json"

# Reine Kategorien (z. B. „seltene genetische Erkrankung“) werden nicht übernommen; Krankheitsgruppen schon,
# weil Prüfungsthemen oft auf Gruppenebene liegen (z. B. Duchenne/Becker, Long-QT)
SKIP_GROUPS: set[str] = set()
SKIP_TYPES = {"Category"}

INHERITANCE = {
    "Autosomal dominant": "AD",
    "Autosomal recessive": "AR",
    "X-linked recessive": "XLR",
    "X-linked dominant": "XLD",
    "Y-linked": "YL",
    "Mitochondrial inheritance": "MT",
    "Multigenic/multifactorial": "MF",
    "Semi-dominant": "SD",
    "Oligogenic": "OG",
    "Not applicable": "NA",
}
INHERITANCE_DE = {
    "AD": "autosomal-dominant", "AR": "autosomal-rezessiv", "XLR": "X-chromosomal-rezessiv",
    "XLD": "X-chromosomal-dominant", "YL": "Y-chromosomal", "MT": "mitochondrial",
    "MF": "multifaktoriell/polygen", "SD": "semidominant", "OG": "oligogen", "NA": "nicht erblich/nicht zutreffend",
}
ONSET = {
    "Antenatal": "antenatal", "Neonatal": "neonatal", "Infancy": "infancy", "Childhood": "childhood",
    "Adolescent": "adolescent", "Adult": "adult", "Elderly": "elderly", "All ages": "all",
}
ONSET_DE = {
    "antenatal": "pränatal", "neonatal": "Neugeborenenalter", "infancy": "Säuglingsalter",
    "childhood": "Kindheit", "adolescent": "Jugend", "adult": "Erwachsenenalter",
    "elderly": "höheres Alter", "all": "jedes Alter",
}
GENE_ASSOC = {
    "Disease-causing germline mutation(s) in": "causal",
    "Disease-causing germline mutation(s) (loss of function) in": "causal-lof",
    "Disease-causing germline mutation(s) (gain of function) in": "causal-gof",
    "Disease-causing somatic mutation(s) in": "somatic",
    "Major susceptibility factor in": "susceptibility",
    "Modifying germline mutation in": "modifier",
    "Role in the phenotype of": "role",
    "Candidate gene tested in": "candidate",
    "Part of a fusion gene in": "fusion",
    "Biomarker tested in": "biomarker",
}
GENE_ASSOC_DE = {
    "causal": "krankheitsverursachend (Keimbahn)",
    "causal-lof": "krankheitsverursachend (Keimbahn, Funktionsverlust)",
    "causal-gof": "krankheitsverursachend (Keimbahn, Funktionsgewinn)",
    "somatic": "krankheitsverursachend (somatisch)",
    "susceptibility": "wesentlicher Suszeptibilitätsfaktor",
    "modifier": "modifizierende Keimbahnvariante",
    "role": "Rolle im Phänotyp",
    "candidate": "Kandidatengen",
    "fusion": "Teil eines Fusionsgens",
    "biomarker": "Biomarker",
    "other": "sonstige",
}
PREVALENCE_TYPE = {"Point prevalence": "point", "Prevalence at birth": "birth", "Annual incidence": "incidence",
                   "Lifetime Prevalence": "lifetime"}
# Reihenfolge der Bevorzugung: Europa vor weltweit, Punktprävalenz vor Geburtsprävalenz
PREVALENCE_TYPE_RANK = {"point": 0, "birth": 1, "lifetime": 2, "incidence": 3}
PREVALENCE_GEO_RANK = {"Europe": 0, "Worldwide": 1}


NON_RARE_PREFIXES = ("NON RARE IN EUROPE:", "NICHT SELTENE KRANKHEIT IN EUROPA:")


def strip_prefix(name: str) -> str:
    for p in NON_RARE_PREFIXES:
        if name.startswith(p):
            return name[len(p):].strip()
    return name


def download(target: Path) -> None:
    target.mkdir(parents=True, exist_ok=True)
    for name in FILES:
        dest = target / name
        print(f"Lade {name} …", file=sys.stderr)
        with urllib.request.urlopen(BASE_URL + name, timeout=300) as r, open(dest, "wb") as f:
            while chunk := r.read(1 << 20):
                f.write(chunk)


def text(el: ET.Element | None, path: str) -> str | None:
    if el is None:
        return None
    v = el.findtext(path)
    v = v.strip() if v else None
    return v or None


def disorders(path: Path):
    root = ET.parse(path).getroot()
    lst = root.find("DisorderList")
    return root, (lst if lst is not None else [])


def release_info(root: ET.Element) -> dict:
    return {"date": (root.get("date") or "")[:10], "version": root.get("version") or ""}


def definition(d: ET.Element) -> str | None:
    for ts in d.iter("TextSection"):
        if text(ts, "TextSectionType/Name") in ("Definition", "Krankheitsdefinition"):
            return text(ts, "Contents")
    # Falls die Abschnittsbezeichnung anders lautet: erster Text
    for ts in d.iter("TextSection"):
        c = text(ts, "Contents")
        if c:
            return c
    return None


def parse_product1(path: Path, lang: str) -> tuple[dict, dict]:
    root, lst = disorders(path)
    out = {}
    for d in lst:
        code = text(d, "OrphaCode")
        if not code:
            continue
        name = text(d, "Name") or ""
        non_rare = name.startswith(NON_RARE_PREFIXES)
        # Inaktive Einträge auslassen, außer den in Europa nicht seltenen (z. B. Klinefelter, FH):
        # Orphanet führt sie als inaktiv, für die Prüfung sind sie aber zentral
        if text(d, "Active") == "false" and not non_rare:
            continue
        out[int(code)] = {
            "name": strip_prefix(name),
            "nonRare": non_rare,
            "synonyms": [strip_prefix(s.text.strip()) for s in d.iter("Synonym") if s.text and s.text.strip()],
            "group": text(d, "DisorderGroup/Name"),
            "type": text(d, "DisorderType/Name"),
            "definition": definition(d),
            "omim": sorted({text(a, "Reference") for a in d.iter("DisorderExternalReferenceSourceAssociation")
                            if text(a, "ExternalReferenceSource/Source") == "OMIM" and text(a, "Reference")}),
        }
    return out, release_info(root)


def parse_genes(path: Path) -> dict:
    _, lst = disorders(path)
    out = {}
    for d in lst:
        code = text(d, "OrphaCode")
        if not code:
            continue
        genes = []
        for a in d.iter("DisorderGeneAssociation"):
            symbol = text(a, "Gene/Smb") or text(a, "Gene/Symbol")
            if not symbol:
                continue
            assoc = GENE_ASSOC.get(text(a, "Type/Name") or text(a, "DisorderGeneAssociationType/Name") or "", "other")
            locus = next((text(l, "Name") or text(l, "GeneLocus") for l in a.iter("Locus")), None)
            g = {"symbol": symbol, "association": assoc}
            if locus:
                g["locus"] = locus
            genes.append(g)
        rank = {k: i for i, k in enumerate(GENE_ASSOC_DE)}
        genes.sort(key=lambda g: (rank.get(g["association"], 99), g["symbol"]))
        out[int(code)] = genes
    return out


def parse_ages(path: Path) -> dict:
    _, lst = disorders(path)
    out = {}
    for d in lst:
        code = text(d, "OrphaCode")
        if not code:
            continue
        inh = [INHERITANCE[n] for n in (text(t, "Name") for t in d.iter("TypeOfInheritance")) if n in INHERITANCE]
        onset = [ONSET[n] for n in (text(t, "Name") for t in d.iter("AverageAgeOfOnset")) if n in ONSET]
        order = list(ONSET.values())
        out[int(code)] = {"inheritance": sorted(set(inh), key=list(INHERITANCE.values()).index),
                          "onset": sorted(set(onset), key=order.index)}
    return out


def parse_prevalence(path: Path) -> dict:
    _, lst = disorders(path)
    out = {}
    for d in lst:
        code = text(d, "OrphaCode")
        if not code:
            continue
        best = None
        for p in d.iter("Prevalence"):
            ptype = PREVALENCE_TYPE.get(text(p, "PrevalenceType/Name") or "")
            cls = text(p, "PrevalenceClass/Name")
            geo = text(p, "PrevalenceContinent/Name") or text(p, "PrevalenceGeographic/Name")
            if not ptype or not cls or cls in ("Unknown", "Not yet documented") or geo not in PREVALENCE_GEO_RANK:
                continue
            key = (PREVALENCE_TYPE_RANK[ptype], PREVALENCE_GEO_RANK[geo])
            if best is None or key < best[0]:
                best = (key, {"class": cls, "type": ptype, "region": "europe" if geo == "Europe" else "worldwide"})
        if best:
            out[int(code)] = best[1]
    return out


def build(src: Path) -> dict:
    en, info = parse_product1(src / "en_product1.xml", "en")
    de, _ = parse_product1(src / "de_product1.xml", "de")
    genes = parse_genes(src / "en_product6.xml")
    ages = parse_ages(src / "en_product9_ages.xml")
    prev = parse_prevalence(src / "en_product9_prev.xml")

    diseases = []
    for code in sorted(en):
        e = en[code]
        if e["group"] in SKIP_GROUPS or e["type"] in SKIP_TYPES:
            continue
        g = de.get(code, {})
        entry: dict = {"orpha": code, "nameDe": g.get("name") or e["name"], "nameEn": e["name"]}
        syn = g.get("synonyms") or []
        if syn:
            entry["synonymsDe"] = syn
        if e["synonyms"]:
            entry["synonymsEn"] = e["synonyms"]
        if e["type"]:
            entry["type"] = e["type"]
        if e["nonRare"]:
            entry["nonRareInEurope"] = True
        if g.get("definition"):
            entry["definitionDe"] = g["definition"]
        elif e["definition"]:
            entry["definitionEn"] = e["definition"]
        a = ages.get(code)
        if a and a["inheritance"]:
            entry["inheritance"] = a["inheritance"]
        if a and a["onset"]:
            entry["onset"] = a["onset"]
        if code in prev:
            entry["prevalence"] = prev[code]
        if genes.get(code):
            entry["genes"] = genes[code]
        if e["omim"]:
            entry["omim"] = e["omim"]
        diseases.append(entry)

    return {
        "version": FORMAT_VERSION,
        "source": {
            "name": "Orphanet / Orphadata",
            "url": "https://www.orphadata.com/",
            "release": info["version"],
            "date": info["date"],
            "files": FILES,
        },
        "license": {
            "id": "CC-BY-4.0",
            "url": "https://creativecommons.org/licenses/by/4.0/",
            "attribution": (f"Orphadata: Free access data from Orphanet. © INSERM 1999. Verfügbar unter "
                            f"https://www.orphadata.com. Datenversion {info['version']}. Lizenz CC BY 4.0. "
                            "Für GenetikFA gekürzt und in ein eigenes Format umgewandelt."),
        },
        "labels": {"inheritance": INHERITANCE_DE, "onset": ONSET_DE, "geneAssociation": GENE_ASSOC_DE},
        "diseases": diseases,
    }


def dumps_lines(data: dict) -> str:
    """Gültiges JSON, aber ein Eintrag pro Zeile, damit Git-Diffs bei neuen Orphanet-Versionen lesbar sind."""
    def compact(v):
        return json.dumps(v, ensure_ascii=False, separators=(",", ":"))
    head = [f"{compact(k)}:{compact(v)}" for k, v in data.items() if k != "diseases"]
    rows = ",\n".join(compact(d) for d in data["diseases"])
    return "{" + ",\n".join(head) + ',\n"diseases":[\n' + rows + "\n]}\n"


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("src", type=Path, help="Ordner mit den Orphadata-XML-Dateien")
    ap.add_argument("--download", action="store_true", help="Dateien vorher in den Ordner laden")
    ap.add_argument("--out", type=Path, default=OUT)
    args = ap.parse_args()
    if args.download:
        download(args.src)
    data = build(args.src)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as f:
        f.write(dumps_lines(data))
    print(f"{len(data['diseases'])} Einträge → {args.out}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
