# Knowledge – Referenzwissen für die KI

Plattformneutrale Wissensbasis (JSON und Markdown, UTF-8, ohne Kommentare). Die Android-App kopiert diesen Ordner beim Build in ihre Assets. Ziel: Die KI erfindet medizinische Fakten nicht selbst, sondern bekommt zum Thema passendes, geprüftes Wissen mitgeschickt.

## Inhalt

| Datei | Inhalt |
|---|---|
| `topics.json` | Prüfungsthemen (Gliederung nach den Weiterbildungsinhalten Facharzt Humangenetik), je Thema Stichwörter, Orphanet-Codes und ggf. eine Notiz |
| `notes/<id>.md` | Eigene deutsche Themennotizen mit Kopf (`id`, `title`, `status`, `sources`) |
| `orphanet/diseases.json` | 8.494 Erkrankungen aus Orphanet: deutsche Namen und Definitionen, Erbgang, Beginn, Prävalenz, Gene, OMIM-Nummern |
| `trusted-sites.json` | Seiten, die die Websuche „Tiefer gehen“ verwenden darf (Android: `core/.../research/WebResearch.kt`). Die App verwirft jede Quelle, die nicht auf einer dieser Domains oder ihren Subdomains liegt |
| `cases/<id>.json` | Erfundene Patientenfälle für das Falltraining (Android), Liste in `cases/index.json`; Aufbau in `android/core/.../cases/CaseSpec.kt`, berechnete Antworten prüft `CaseTest.kt` |
| `cards/<thema>.json` | Fertige Karteikarten je Thema (Android), aus den Themennotizen geschrieben; Aufbau in `android/core/.../cards/StarterCards.kt` |
| `context-cases.json` | Gemeinsame Testfälle für die Themenauswahl (Python und Android) |
| `scripts/` | `build_orphanet.py` (Orphanet neu erzeugen), `build_context.py` (Referenz für den Prompt), `check_knowledge.py` (Prüfung), Tests |

Jede JSON-Datei hat ein ganzzahliges Feld `version`. Wird das Format inkompatibel geändert, steigt die Version.

## Themennotizen

- `status: entwurf` = von Claude geschrieben, noch nicht fachlich gegengelesen. `status: geprueft` = von der Nutzerin bestätigt. Die App kann den Status anzeigen.
- Höchstens 6.000 Zeichen, weil die Notiz vollständig in den Prompt geht.
- Keine Texte aus dem Lehrbuch (Schaaf/Zschocke) und keine wörtlichen Übernahmen aus GeneReviews, AWMF-Leitlinien oder anderen geschützten Quellen. Quellen werden nur verlinkt.
- Neue Notiz: Datei anlegen, in `topics.json` bei `note` eintragen, `python3 Knowledge/scripts/check_knowledge.py` ausführen.

## Auswahl für den Prompt

Referenz ist `scripts/build_context.py`; die App setzt dasselbe um und muss `context-cases.json` bestehen.

1. Text normalisieren: Kleinbuchstaben, `ß` → `ss`, alle Nicht-Wort-Zeichen zu Leerzeichen.
2. Themen bewerten: Stichwort als ganzes Wort enthalten = 3 Punkte (bis 4 Zeichen: 2), Titelwort (über 4 Zeichen, nicht generisch) = 2 Punkte. Ab 2 Punkten zählt ein Thema, höchstens 2 Themen.
3. Erkrankungen: zuerst direkt genannte (Name oder Synonym ab 5 Zeichen, auch ohne angehängtes „-Syndrom“/„-Krankheit“, längster Treffer zuerst; ein Gensymbol in Großbuchstaben zählt nur, wenn keine Erkrankung beim Namen genannt ist), dann ein einzelnes Wort, das einen Krankheitsnamen anführt (kürzester Name), dann die Orphanet-Codes der Themen. Höchstens 4.
4. Baustein: Anweisung, Notizen, je Erkrankung Erbgang, Beginn, Prävalenz, bis zu 8 ursächliche Gene, Definition. Höchstens 9.000 Zeichen.
5. Der Baustein wird als eigene Nachricht nach dem System-Prompt und vor dem Thema gesendet. Gibt es keinen Treffer, wird nichts mitgeschickt.

Ausprobieren: `python3 Knowledge/scripts/build_context.py "Bayes bei Duchenne"`

## Orphanet aktualisieren

```
python3 Knowledge/scripts/build_orphanet.py --download /tmp/orphadata
python3 -m unittest discover -s Knowledge/scripts
```

Orphanet erscheint etwa zweimal im Jahr neu. Codes in `topics.json`, die es nicht mehr gibt, meldet die Prüfung.

## Lizenzen und Quellenangaben

Diese Angaben muss die App in den Einstellungen anzeigen (maschinenlesbar in `orphanet/diseases.json` unter `license.attribution`).

- **Orphanet:** Orphadata: Free access data from Orphanet. © INSERM 1999. Verfügbar unter https://www.orphadata.com. Lizenz [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Für GenetikFA gekürzt und in ein eigenes Format umgewandelt; die Datenversion steht in `diseases.json` unter `source.release`. Orphanet-Daten ersetzen keine ärztliche Beurteilung.
- **Themennotizen und Themenliste:** eigene Texte für GenetikFA. Die Gliederung folgt den Weiterbildungsinhalten der (Muster-)Weiterbildungsordnung der Bundesärztekammer; Wortlaut nicht übernommen.
- Bewusst **nicht** eingebaut, nur verlinkt oder später über die Websuche gelesen: GeneReviews (nur nichtkommerzielle Nutzung, keine Änderungen), OMIM (Lizenz nötig), AWMF-Leitlinien (urheberrechtlich geschützt).

## Fertige Karteikarten

- Eine Datei je Thema (Dateiname = Themen-ID): `{"version": 1, "topic": "…", "status": "entwurf", "cards": [{"id": "1", "front": "…", "back": "…"}]}`. Eine einzelne Karte kann ein eigenes `status` haben.
- Nur Inhalte aus den eigenen Notizen, kein Buchtext. Frage höchstens 200, Antwort höchstens 400 Zeichen.
- **Karten-IDs nie umnummerieren oder neu vergeben.** Die App leitet daraus die Kennung der hinzugefügten Karte ab und erkennt so, welche Karten schon hinzugefügt sind und zu welchem Thema sie gehören. Eine Karte verbessern: Text ändern, ID behalten (bereits hinzugefügte Karten behalten ihren alten Text). Neue Karten bekommen die nächste freie Nummer.
- In der App: „Karten › Fertige Karten“ oder im Lernplan beim Thema. Neue Karten kommen höchstens „neue Karten pro Tag“ viele dran.
- Prüfen: `python3 Knowledge/scripts/check_knowledge.py` und `cd android/core && ../gradlew test` (`StarterCardsTest`).

## Fälle

- Nur erfundene Patienten, kein Buchtext, keine Übernahmen aus GeneReviews, OMIM oder AWMF. Status `entwurf` oder `geprueft` wie bei den Notizen.
- Schritte: `presentation`, `pedigree`, `suspicion`, `diagnostics`, `finding`, `counselling`. Aufgaben: `checklist` (Selbstkontrolle), `inheritance`, `choice`, `tests` (Kennungen aus `DiagnosticTest`), `acmg`, `risk`, `repeatCategory`.
- Wo es geht, rechnet die App die Lösung selbst aus der Visualisierung des Schritts (oder der letzten davor). Angaben wie `expected` oder `value` dienen nur der Kontrolle: `CaseTest.kt` schlägt fehl, wenn sie nicht zur Rechnung passen.
- Neuer Fall: Datei anlegen, in `cases/index.json` eintragen, `python3 Knowledge/scripts/check_knowledge.py` und `cd android/core && ../gradlew test` ausführen.
