# GenetikFA

iPad-Lern-App für die Facharztprüfung Humangenetik (SwiftUI). Gebaut wird komplett ohne Mac über GitHub Actions, verteilt über TestFlight oder, als Plan B, Ad Hoc.

Später soll die App auch andere Genetik-Inhalte aufnehmen können (z. B. Paper). Start ist das Lehrbuch.

## Stand: Version 0.2 (Phase 1)

Universelle App für iPad und iPhone (iPad: Seitenleiste, iPhone: Tab-Leiste).

- **Heute:** Countdown bis zur Prüfung, fällige Karten, Weiterlesen, Lernserie.
- **Bibliothek:** DRM-freies EPUB aus der Dateien-App importieren (bleibt nur auf dem Gerät), eingebautes Beispielkapitel zum Ausprobieren.
- **Reader:** Inhaltsverzeichnis, Kapitelwechsel, Schriftgröße und Schriftart, Hell/Dunkel, Markierungen in vier Farben. Text auswählen, dann Farbe, „Notiz“ oder „Karte“.
- **Notizen:** Text und Apple-Pencil-Skizze pro Markierung, durchsuchbar, mit Sprung zur Buchstelle.
- **Karteikarten:** aus Markierungen oder frei, Spaced Repetition mit FSRS-5, Rücksprung zur Quelle beim Lernen, Tastaturkürzel (Leertaste, 1–4).
- **Daten:** Export und Import von Markierungen, Notizen, Karten und Lernverlauf als JSON (ohne Buchtext), Prüfungstermin, neue Karten pro Tag.

## Aufbau

| Pfad | Inhalt |
|---|---|
| `Config/App.xcconfig` | **Name (`APP_DISPLAY_NAME`), Bundle-ID (`APP_BUNDLE_ID`), Version, iPad/iPhone.** Die einzige Stelle zum Ändern. |
| `project.yml` | XcodeGen-Projektbeschreibung (die `.xcodeproj` wird in CI erzeugt) |
| `App/Sources` | SwiftUI-Code (Reader, Notizen, Karten, Daten) |
| `Packages/GenetikCore` | Plattformunabhängige Logik: EPUB-Parser, FSRS, Exportformat. Läuft auch unter Linux (`swift test`). |
| `App/Resources` | Assets (App-Icon, Akzentfarbe) |
| `Tests` | App-Unit-Tests und Tests für das Reader-JavaScript (`Tests/ReaderJS`) |
| `scripts/` | CI-Skripte (Xcode wählen, Zertifikat importieren, Archiv + Export, Ad-Hoc-Seite) |
| `.github/workflows/ios.yml` | Test + Screenshots bei jedem Push; TestFlight und Ad Hoc auf Knopfdruck |
| `docs/SETUP.md` | **Schritt-für-Schritt-Anleitung** für Apple-Account, API-Schlüssel und Secrets |

## Workflow

- **Push / Pull Request:** Tests (Kernlogik, App, Reader-JavaScript), dann Screenshots aller Ansichten auf iPad und iPhone mit Demo-Daten als Artefakt `screenshots`.
- **Actions › iOS › Run workflow:** Auswahl `testflight`, `adhoc`, `both` oder `none`.
- **Tag `v*`:** TestFlight-Upload.
- **Monatlich (1., 04:00 UTC):** TestFlight-Upload, damit der Build nicht nach 90 Tagen abläuft.

## Regeln

- Das Buch (EPUB) wird nur lokal in der App importiert, nie ins Repo oder den Build.
- Zugangsdaten nur als GitHub Secrets. Das Repo ist öffentlich.
