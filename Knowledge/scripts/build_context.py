#!/usr/bin/env python3
"""Referenz-Umsetzung: wählt zu einem eingetippten Thema das passende Wissen und baut den Prompt-Baustein.

Die Android-App setzt dieselbe Logik in Kotlin um (siehe Knowledge/README.md, „Auswahl für den Prompt“).
Dieses Skript dient als Vorlage und zum Ausprobieren von Prompts:

  python3 Knowledge/scripts/build_context.py "Bayes bei Duchenne"
"""
from __future__ import annotations

import json
import re
import sys
import unicodedata
from functools import lru_cache
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAX_TOPICS = 2
MAX_DISEASES = 4
MAX_GENES = 8
MAX_CONTEXT_CHARS = 9000
MIN_TOPIC_SCORE = 2
# Wörter, die in vielen Titeln und Krankheitsnamen vorkommen und nichts unterscheiden
GENERIC = {"syndrom", "syndrome", "erkrankung", "erkrankungen", "krankheit", "disease", "erbliche", "erblicher",
           "genetische", "genetik", "angeborene", "familiäre", "hereditäre", "störung", "störungen", "mangel",
           "stammbaum", "risiko", "kreuzungsschema", "alpha", "beta", "gamma", "delta", "kongenitale",
           "kongenitales", "primäre", "isolierte", "isoliertes", "hydrops"}

INSTRUCTION = (
    "Unten steht Referenzwissen aus geprüften Quellen (eigene Themennotizen und Orphanet). "
    "Stütze dich darauf. Wenn dein eigenes Wissen davon abweicht, folge dem Referenzwissen und erwähne die Abweichung in summary. "
    "Nenne Zahlen und Grenzwerte nur, wenn sie im Referenzwissen stehen oder sehr gut belegt sind."
)


def norm(s: str) -> str:
    """Kleinbuchstaben, ß → ss, Bindestriche und Satzzeichen zu Leerzeichen; Umlaute bleiben erhalten."""
    s = unicodedata.normalize("NFC", s).lower().replace("ß", "ss")
    s = re.sub(r"[^\w*]+", " ", s)
    return f" {s.strip()} "


SUFFIXES = ("syndrom", "syndrome", "krankheit", "disease", "erkrankung")


def strip_generic_suffix(name: str) -> str:
    words = norm(name).split()
    return " ".join(words[:-1]) if len(words) > 1 and words[-1] in SUFFIXES else name


def contains(haystack: str, needle: str) -> bool:
    n = norm(needle).strip()
    return bool(n) and f" {n} " in haystack


@lru_cache(maxsize=1)
def load(root: str = str(ROOT)):
    r = Path(root)
    topics = json.loads((r / "topics.json").read_text(encoding="utf-8"))
    diseases = json.loads((r / "orphanet" / "diseases.json").read_text(encoding="utf-8"))
    return topics, diseases


def match_topics(query: str, topics: dict) -> list[dict]:
    q = norm(query)
    scored = []
    for t in topics["topics"]:
        score = 0
        for kw in t.get("keywords", []):
            if contains(q, kw):
                score += 3 if len(kw) > 4 else 2
        title_words = [w for w in norm(t["title"]).split() if len(w) > 4 and w not in GENERIC]
        score += 2 * sum(1 for w in title_words if f" {w} " in q)
        if score >= MIN_TOPIC_SCORE:
            scored.append((score, t))
    scored.sort(key=lambda x: -x[0])
    return [t for _, t in scored[:MAX_TOPICS]]


def match_diseases(query: str, topics: list[dict], diseases: dict) -> list[dict]:
    by_code = {d["orpha"]: d for d in diseases["diseases"]}
    picked: list[dict] = []
    q = norm(query)
    # Zuerst direkte Nennung einer Erkrankung (Name oder Synonym, mindestens 5 Zeichen) oder eines Gensymbols
    raw_tokens = set(re.findall(r"\b[A-Z][A-Z0-9]{2,9}\b", query))
    direct = []  # (Länge des getroffenen Namens, Eintrag): genauere (längere) Treffer zuerst
    for d in diseases["diseases"]:
        names = [d["nameDe"], d["nameEn"], *d.get("synonymsDe", []), *d.get("synonymsEn", [])]
        # Auch ohne angehängtes „-Syndrom“/„-Krankheit“ („Li-Fraumeni“ trifft „Li-Fraumeni-Syndrom“)
        names += [short for n in names if (short := strip_generic_suffix(n)) != n]
        hit = max((len(n) for n in names if len(n) >= 5 and contains(q, n)), default=0)
        if hit:
            direct.append((hit, d))
        elif raw_tokens and d.get("type") == "Disease" and any(
                g["symbol"] in raw_tokens and g["association"].startswith("causal") for g in d.get("genes", [])):
            direct.append((0, d))
    # Gensymbole nur, wenn keine Erkrankung beim Namen genannt wurde (TP53 gehört zu vielen Tumoren)
    if any(h for h, _ in direct):
        direct = [x for x in direct if x[0]]
    direct.sort(key=lambda x: -x[0])
    picked.extend(d for _, d in direct[:MAX_DISEASES])
    # Einzelnes Wort, das einen Krankheitsnamen anführt („Gaucher“ → Gaucher-Krankheit): kürzester Name gewinnt
    words = [w for w in q.split() if len(w) >= 5 and w not in GENERIC]
    for w in words:
        if len(picked) >= MAX_DISEASES:
            break
        cands = [d for d in diseases["diseases"] if d not in picked and d.get("type") in ("Disease", "Clinical group",
                 "Malformation syndrome") and any(norm(n).split()[:1] == [w] for n in (d["nameDe"], d["nameEn"]))]
        if cands:
            picked.append(min(cands, key=lambda d: len(d["nameDe"])))
    # Danach die Erkrankungen der passenden Themen (direkt genannte haben Vorrang)
    for t in topics:
        for c in t.get("orpha", []):
            if c in by_code and by_code[c] not in picked:
                picked.append(by_code[c])
    return picked[:MAX_DISEASES]


def note_body(topic: dict, root: Path = ROOT) -> str | None:
    if not topic.get("note"):
        return None
    text = (root / topic["note"]).read_text(encoding="utf-8")
    end = text.find("\n---\n", 4)
    return text[end + 5:].strip() if text.startswith("---\n") and end > 0 else text.strip()


def disease_block(d: dict, labels: dict) -> str:
    lines = [f"### Orphanet: {d['nameDe']} (ORPHA:{d['orpha']})"]
    if d.get("inheritance"):
        lines.append("Erbgang: " + ", ".join(labels["inheritance"].get(i, i) for i in d["inheritance"]))
    if d.get("onset"):
        lines.append("Beginn: " + ", ".join(labels["onset"].get(o, o) for o in d["onset"]))
    if d.get("prevalence"):
        p = d["prevalence"]
        region = "Europa" if p["region"] == "europe" else "weltweit"
        kind = {"point": "Prävalenz", "birth": "Geburtsprävalenz", "incidence": "jährliche Inzidenz",
                "lifetime": "Lebenszeitprävalenz"}.get(p["type"], p["type"])
        lines.append(f"{kind} ({region}): {p['class']}")
    genes = [g for g in d.get("genes", []) if g["association"].startswith("causal") or g["association"] == "susceptibility"]
    if genes:
        shown = genes[:MAX_GENES]
        more = f" und {len(genes) - len(shown)} weitere" if len(genes) > len(shown) else ""
        lines.append("Gene: " + ", ".join(
            f"{g['symbol']} ({g.get('locus', '?')}, {labels['geneAssociation'].get(g['association'], g['association'])})"
            for g in shown) + more)
    if d.get("definitionDe"):
        lines.append("Definition: " + d["definitionDe"])
    elif d.get("definitionEn"):
        lines.append("Definition (englisch): " + d["definitionEn"])
    return "\n".join(lines)


def build_context(query: str, root: Path = ROOT) -> str | None:
    topics, diseases = load(str(root))
    hits = match_topics(query, topics)
    dis = match_diseases(query, hits, diseases)
    if not hits and not dis:
        return None
    parts = [INSTRUCTION]
    for t in hits:
        body = note_body(t, root)
        if body:
            parts.append(f"### Themennotiz: {t['title']}\n{body}")
    for d in dis:
        parts.append(disease_block(d, diseases["labels"]))
    parts.append("Quellen: eigene Themennotizen (GenetikFA); Orphanet/Orphadata, CC BY 4.0.")
    out = "\n\n".join(parts)
    if len(out) > MAX_CONTEXT_CHARS:
        out = out[:MAX_CONTEXT_CHARS].rsplit("\n", 1)[0] + "\n[gekürzt]"
    return out


def main() -> int:
    query = " ".join(sys.argv[1:]) or "Bayes bei Duchenne"
    ctx = build_context(query)
    print(ctx or "(kein passendes Referenzwissen)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
