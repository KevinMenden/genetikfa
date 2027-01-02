#!/usr/bin/env python3
"""Prüft Knowledge/ auf Konsistenz. Läuft in CI und lokal: python3 Knowledge/scripts/check_knowledge.py

Geprüft wird u. a.: gültiges UTF-8-JSON mit version-Feld, eindeutige Themen-IDs, vorhandene Bereiche,
Notizdateien mit passendem Kopf, Orphanet-Codes, die in diseases.json existieren, Längenbegrenzung der Notizen.
Nur Standardbibliothek.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAX_NOTE_CHARS = 6000  # die Notiz geht vollständig in den Prompt
STATUSES = {"entwurf", "geprueft"}


def parse_front_matter(text: str) -> tuple[dict, str]:
    """Kleiner YAML-Teilmengen-Leser: key: value und Listen mit „  - wert“. Mehr nutzen die Notizen nicht."""
    if not text.startswith("---\n"):
        raise ValueError("Kopf (---) fehlt")
    end = text.find("\n---\n", 4)
    if end < 0:
        raise ValueError("Kopf wird nicht mit --- beendet")
    meta: dict = {}
    key = None
    for line in text[4:end].splitlines():
        if not line.strip():
            continue
        m = re.match(r"^([A-Za-z]+):\s*(.*)$", line)
        if m:
            key, value = m.group(1), m.group(2).strip()
            if value == "[]":
                meta[key] = []
            elif value == "":
                meta[key] = []
            else:
                meta[key] = value.strip('"')
            continue
        m = re.match(r"^\s+-\s+(.*)$", line)
        if m and key and isinstance(meta.get(key), list):
            meta[key].append(m.group(1).strip().strip('"'))
            continue
        raise ValueError(f"Kopfzeile nicht verstanden: {line!r}")
    return meta, text[end + 5:]


def load_json(path: Path, errors: list[str]):
    try:
        raw = path.read_bytes()
        data = json.loads(raw.decode("utf-8"))
    except Exception as e:  # noqa: BLE001
        errors.append(f"{path.relative_to(ROOT)}: kein gültiges UTF-8-JSON ({e})")
        return None
    if not isinstance(data, dict) or not isinstance(data.get("version"), int):
        errors.append(f"{path.relative_to(ROOT)}: ganzzahliges Feld 'version' fehlt")
    return data


def check(root: Path = ROOT) -> tuple[list[str], list[str]]:
    errors: list[str] = []
    warnings: list[str] = []

    topics = load_json(root / "topics.json", errors)
    diseases = load_json(root / "orphanet" / "diseases.json", errors)
    sites = load_json(root / "trusted-sites.json", errors)
    if topics is None:
        return errors, warnings

    codes: set[int] = set()
    if diseases is not None:
        lic = diseases.get("license") or {}
        if lic.get("id") != "CC-BY-4.0" or not lic.get("attribution"):
            errors.append("diseases.json: license.id CC-BY-4.0 und license.attribution nötig")
        seen = set()
        for d in diseases.get("diseases", []):
            c = d.get("orpha")
            if not isinstance(c, int) or c in seen:
                errors.append(f"diseases.json: ungültiger oder doppelter Code {c!r}")
            seen.add(c)
            if not d.get("nameDe") or not d.get("nameEn"):
                errors.append(f"diseases.json: ORPHA {c} ohne Namen")
        codes = seen

    if sites is not None:
        for s in sites.get("sites", []):
            dom = s.get("domain", "")
            if not re.fullmatch(r"[a-z0-9.-]+\.[a-z]{2,}", dom):
                errors.append(f"trusted-sites.json: ungültige Domain {dom!r}")

    areas = {a["id"] for a in topics.get("areas", [])}
    ids: set[str] = set()
    referenced_notes: set[str] = set()
    for t in topics.get("topics", []):
        tid = t.get("id", "")
        where = f"topics.json [{tid}]"
        if not re.fullmatch(r"[a-z0-9]+(-[a-z0-9]+)*", tid):
            errors.append(f"{where}: ID nur aus Kleinbuchstaben, Ziffern und Bindestrichen")
        if tid in ids:
            errors.append(f"{where}: doppelte ID")
        ids.add(tid)
        if t.get("area") not in areas:
            errors.append(f"{where}: unbekannter Bereich {t.get('area')!r}")
        if not t.get("title"):
            errors.append(f"{where}: Titel fehlt")
        if not t.get("keywords"):
            warnings.append(f"{where}: keine Stichwörter")
        for c in t.get("orpha", []):
            if not isinstance(c, int):
                errors.append(f"{where}: Orphanet-Code {c!r} ist keine Zahl")
            elif codes and c not in codes:
                errors.append(f"{where}: ORPHA {c} nicht in diseases.json")
        note = t.get("note")
        if note is None:
            continue
        referenced_notes.add(note)
        path = root / note
        if not path.is_file():
            errors.append(f"{where}: Notiz {note} fehlt")
            continue
        text = path.read_text(encoding="utf-8")
        try:
            meta, body = parse_front_matter(text)
        except ValueError as e:
            errors.append(f"{note}: {e}")
            continue
        if meta.get("id") != tid:
            errors.append(f"{note}: id im Kopf ({meta.get('id')!r}) passt nicht zu {tid!r}")
        if meta.get("title") != t.get("title"):
            errors.append(f"{note}: Titel weicht von topics.json ab")
        if meta.get("status") not in STATUSES:
            errors.append(f"{note}: status muss {sorted(STATUSES)} sein")
        for url in meta.get("sources", []):
            if not url.startswith("https://"):
                errors.append(f"{note}: Quelle ohne https: {url}")
        if len(body) > MAX_NOTE_CHARS:
            errors.append(f"{note}: {len(body)} Zeichen, höchstens {MAX_NOTE_CHARS}")
        if not body.strip():
            errors.append(f"{note}: leer")

    for path in sorted((root / "notes").glob("*.md")):
        rel = f"notes/{path.name}"
        if rel not in referenced_notes:
            errors.append(f"{rel}: wird in topics.json nicht verwendet")

    check_cases(root, {t["id"]: t for t in topics.get("topics", [])}, codes, errors)
    check_cards(root, ids, errors)
    return errors, warnings


MAX_CARD_FRONT = 200
MAX_CARD_BACK = 400


def check_cards(root: Path, topic_ids: set[str], errors: list[str]) -> None:
    """Fertige Karteikarten in cards/<thema>.json (ein Stapel je Thema)."""
    folder = root / "cards"
    if not folder.is_dir():
        return
    for path in sorted(folder.glob("*.json")):
        where = f"cards/{path.name}"
        d = load_json(path, errors)
        if d is None:
            continue
        if d.get("topic") != path.stem:
            errors.append(f"{where}: topic passt nicht zum Dateinamen")
        if path.stem not in topic_ids:
            errors.append(f"{where}: unbekanntes Thema")
        if d.get("status") not in CASE_STATUSES:
            errors.append(f"{where}: status muss {sorted(CASE_STATUSES)} sein")
        cards = d.get("cards") or []
        if not cards:
            errors.append(f"{where}: keine Karten")
        seen: set[str] = set()
        fronts: set[str] = set()
        for c in cards:
            cid = c.get("id")
            if not isinstance(cid, str) or not re.fullmatch(r"[a-z0-9-]+", cid) or cid in seen:
                errors.append(f"{where}: ungültige oder doppelte Karten-ID {cid!r}")
            seen.add(cid)
            front, back = (c.get("front") or "").strip(), (c.get("back") or "").strip()
            if not front or not back:
                errors.append(f"{where} [{cid}]: Frage oder Antwort fehlt")
            if len(front) > MAX_CARD_FRONT or len(back) > MAX_CARD_BACK:
                errors.append(f"{where} [{cid}]: zu lang (Frage ≤ {MAX_CARD_FRONT}, Antwort ≤ {MAX_CARD_BACK} Zeichen)")
            if front in fronts:
                errors.append(f"{where} [{cid}]: Frage doppelt")
            fronts.add(front)
            if c.get("status") is not None and c.get("status") not in CASE_STATUSES:
                errors.append(f"{where} [{cid}]: status muss {sorted(CASE_STATUSES)} sein")


CASE_STATUSES = {"entwurf", "geprueft"}
STAGES = {"presentation", "pedigree", "suspicion", "diagnostics", "finding", "counselling"}
TASKS = {"checklist", "inheritance", "choice", "tests", "acmg", "risk", "repeatCategory"}


def check_cases(root: Path, topics: dict, codes: set[int], errors: list[str]) -> None:
    """Aufbau der Fälle in cases/. Die berechneten Antworten prüft CaseTest.kt (android/core)."""
    folder = root / "cases"
    if not folder.is_dir():
        return
    index = load_json(folder / "index.json", errors) or {}
    listed = index.get("cases", [])
    files = {p.stem for p in folder.glob("*.json") if p.name != "index.json"}
    for cid in sorted(set(listed) - files):
        errors.append(f"cases/index.json: {cid}.json fehlt")
    for cid in sorted(files - set(listed)):
        errors.append(f"cases/{cid}.json: fehlt in index.json")
    if len(listed) != len(set(listed)):
        errors.append("cases/index.json: doppelte Einträge")
    for cid in sorted(files & set(listed)):
        where = f"cases/{cid}.json"
        c = load_json(folder / f"{cid}.json", errors)
        if c is None:
            continue
        if c.get("id") != cid:
            errors.append(f"{where}: id passt nicht zum Dateinamen")
        if c.get("status") not in CASE_STATUSES:
            errors.append(f"{where}: status muss {sorted(CASE_STATUSES)} sein")
        topic = topics.get(c.get("topic"))
        if topic is None:
            errors.append(f"{where}: unbekanntes Thema {c.get('topic')!r}")
        elif c.get("area") != topic.get("area"):
            errors.append(f"{where}: Bereich {c.get('area')!r} passt nicht zum Thema ({topic.get('area')!r})")
        for code in c.get("orpha", []):
            if codes and code not in codes:
                errors.append(f"{where}: ORPHA {code} nicht in diseases.json")
        steps = c.get("steps") or []
        if not steps:
            errors.append(f"{where}: keine Schritte")
        for i, st in enumerate(steps, 1):
            if st.get("stage") not in STAGES:
                errors.append(f"{where} Schritt {i}: unbekannte Stufe {st.get('stage')!r}")
            if not st.get("question"):
                errors.append(f"{where} Schritt {i}: Frage fehlt")
            if (st.get("task") or {}).get("type") not in TASKS:
                errors.append(f"{where} Schritt {i}: unbekannter Aufgabentyp")


def main() -> int:
    errors, warnings = check()
    for w in warnings:
        print("Warnung:", w)
    for e in errors:
        print("Fehler:", e)
    if errors:
        return 1
    print("Knowledge/ ist in Ordnung.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
