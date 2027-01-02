# Inhaltliche Prüfung der Lerninhalte (Januar 2027)

Geprüft wurden alle KI-geschriebenen Inhalte in `Knowledge/`: 70 Themennotizen, 566 Karteikarten und 34 Fälle (jede Notiz, jede Karte, jeder Fallschritt). Geprüft hat Claude, nicht eine Fachärztin. **Alle Inhalte bleiben `status: entwurf`**, bis die fachliche Prüfung durch die Nutzerin erfolgt ist.

## Wie geprüft wurde

- **Fachwissen des Modells:** jede Aussage gegen den Stand der Fachliteratur (GeneReviews, Leitlinien, Lehrbuchwissen, soweit dem Modell bekannt). Das ist die Hauptprüfung und ersetzt keine Prüfung gegen Originalquellen.
- **Orphanet-Daten im Repo** (`orphanet/diseases.json`, Release 1.15, Dezember 2026): Orpha-Codes in `topics.json` und in allen Fällen passen zum genannten Krankheitsbild; Erbgänge und Hauptgene der Notizen widersprechen Orphanet nicht.
- **Online nachgeschlagen** (Aussagen, die sich seit dem Wissensstand des Modells geändert haben könnten):
  - Neugeborenenscreening: G-BA-Beschluss vom 15.05.2025, neue Zielkrankheiten ab Mai 2026 (KBV-Praxisnachricht vom 22.05.2025, G-BA-Pressemitteilung 1257).
  - CFTR-Modulatoren: CHMP-Empfehlung vom Februar 2025 zur Erweiterung von Kaftrio (EMA-Meldung).
  - OTOF-Gentherapie: FDA-Zulassung im April 2026 (FDA-Pressemitteilung).
  - Bedenkzeit vor prädiktiver Diagnostik: „mindestens vier Wochen nach nationaler und internationaler Übereinkunft“ (Infoblatt der Deutschen Huntington-Hilfe); das GenDG selbst nennt keine Frist.
  - BRCA-Risiken: Kuchenbaecker et al., JAMA 2017 (PubMed 28632866).
- **Rechnungen in den Fällen** (Bayes, Risiken, ACMG-Punkte, Repeat-Bereiche) wurden nachgerechnet; zusätzlich prüft `CaseTest.kt` sie automatisch.
- Nicht erreichbar bzw. nicht im Volltext gelesen: AWMF-Leitlinien, Konsortium Familiärer Brust- und Eierstockkrebs, S3-Leitlinie Kolorektales Karzinom, GEKO-Richtlinien. Aussagen dazu beruhen auf dem Modellwissen.

## Korrigiert

| Wo | Vorher | Jetzt |
|---|---|---|
| Notiz X-Inaktivierung | Rett als Beispiel für stark verschobene X-Inaktivierung | Nur Incontinentia pigmenti; beim Rett-Syndrom ist das Muster meist zufällig |
| Notiz und Karte 3 Prädiktive Diagnostik | Bedenkzeit „in der Regel vier Wochen“ als GenDG-Regel | GenDG: angemessene Bedenkzeit ohne Frist; bei Huntington üblich mindestens vier Wochen |
| Notiz und Karte 5 Neugeborenenscreening | Liste ohne die Erweiterung | Seit 2026 zusätzlich Vitamin-B12-Mangel, Homocystinurie, Propionazidämie, Methylmalonazidurie |
| Notiz und Karten 5, 6 Mukoviszidose | ETI nur „bei mindestens einer F508del-Variante“ | In der EU seit 2025 auch bei mindestens einer Nicht-Klasse-I-Variante; 5T mit alter Bezeichnung IVS8 |
| Notiz Hörstörungen | OTOF-Gentherapie „in Studien“ | 2026 in den USA zugelassen, EU offen |
| Notiz und Karte 2 HBOC | Brustkrebs BRCA1 60–70 % | Beide etwa 70 % (72 % bzw. 69 % bis 80 Jahre) |
| Notiz und Karte 2 Thrombophilie | Faktor-V-Leiden homozygot 50–80-fach | Je nach Studie etwa 10–80-fach |
| Notiz Marfan | „oder systemischer Score ≥ 7“ (ohne Aortenkriterium) | Aortenwurzel plus systemischer Score ≥ 7 |
| Fall Huntington, letzter Schritt | „Pränataldiagnostik … kann besprochen werden“ | Pränatal nach GenDG § 15 Abs. 2 nicht zulässig; nur PID |
| Fall Habituelle Aborte | „Das GenDG erlaubt, Angehörige über Tobias zu informieren“ | GenDG § 10 Abs. 3: Empfehlung an Tobias, die Ärztin kontaktiert nicht selbst |
| Fall Long-QT | Risikofrage zu den Eltern, Antwort zu den Kindern | Frage und Antwort beziehen sich auf Leas Kinder |
| Fall Zusatzbefund | „Zusatzbefund“ für einen ungesuchten Befund | „Zufalls- oder Zusatzbefund“, passend zur Begriffsklärung in der Notiz |

Karten-IDs wurden nicht geändert. Bereits hinzugefügte Karten behalten ihren alten Text.

## Zweifelsfälle für die fachliche Prüfung

Diese Punkte sind nicht falsch im engeren Sinn, aber Zahlen oder Einordnungen, bei denen Quellen auseinandergehen oder die Prüfung deutsche Besonderheiten erwartet:

1. **Bedenkzeit (Prädiktive Diagnostik, Karte 3):** Wird in der Prüfung „vier Wochen“ als feste Zahl erwartet?
2. **Neugeborenenscreening:** Sind die vier neuen Zielkrankheiten inzwischen wirklich in allen Screeninglaboren eingeführt?
3. **BRCA:** Welche Risikozahlen und Altersgrenzen für die risikoreduzierende Adnexektomie (BRCA1 ab 35–40, BRCA2 ab 40–45) lehrt das Deutsche Konsortium aktuell?
4. **Lynch:** Koloskopie „jährlich bis zweijährlich ab etwa 25“: Stimmen Intervalle und genabhängige Startalter mit der aktuellen S3-Leitlinie überein?
5. **Trisomie 13:** „etwa 20 % Translokationstrisomie“; manche Quellen nennen weniger.
6. **Fall Robertson-Translokation:** „Etwa die Hälfte bis zwei Drittel der Translokationen sind de novo“; häufig wird etwa drei Viertel genannt.
7. **22q11.2-Deletion:** Häufigkeit „1 auf 3.000–4.000“; neuere Studien schätzen eher 1 auf 2.000.
8. **Fall Huntington:** Vater 44 CAG, Tochter 38 CAG. Eine Verkürzung um sechs Repeats bei väterlicher Weitergabe ist möglich, aber ungewöhnlich. Didaktisch so gewollt?
9. **Fall Long-QT:** Der Bruder starb beim Schwimmen (typisch LQT1), gefunden wird KCNH2 (LQT2). Möglich, aber eventuell verwirrend.
10. **Fall Versicherung:** Dass die Familienanamnese angegeben werden muss, wenn danach gefragt wird, ist rechtlich umstritten.
11. **Rett (Trofinetid)** und **OTOF-Gentherapie:** Stand der EU-Zulassung prüfen.
12. **Allgemein:** Prozentangaben sind gerundet (Ausbeuten von Microarray und Exom, Häufigkeiten, Anteile von Mechanismen). Wo eine Prüfung eine bestimmte Lehrbuchzahl erwartet, bitte an Schaaf/Zschocke angleichen.

## Zweiter Durchgang

Der Quellenabgleich je Thema steht in [quellenabgleich-2027-01.md](quellenabgleich-2027-01.md).
