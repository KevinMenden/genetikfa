# GenetikFA

iPad-Lern-App für die Facharztprüfung Humangenetik (SwiftUI). Gebaut wird komplett ohne Mac über GitHub Actions, verteilt über TestFlight oder, als Plan B, Ad Hoc.

Später soll die App auch andere Genetik-Inhalte aufnehmen können (z. B. Paper). Start ist das Lehrbuch.

## Stand: Phase 0

Leere App, die über die ganze Kette aufs iPad kommt. Fertig ist Phase 0, wenn sie auf dem iPad startet.

## Aufbau

| Pfad | Inhalt |
|---|---|
| `Config/App.xcconfig` | **Name (`APP_DISPLAY_NAME`), Bundle-ID (`APP_BUNDLE_ID`), Version, iPad/iPhone.** Die einzige Stelle zum Ändern. |
| `project.yml` | XcodeGen-Projektbeschreibung (die `.xcodeproj` wird in CI erzeugt) |
| `App/Sources` | SwiftUI-Code |
| `App/Resources` | Assets (App-Icon, Akzentfarbe) |
| `Tests` | Unit-Tests |
| `scripts/` | CI-Skripte (Xcode wählen, Zertifikat importieren, Archiv + Export, Ad-Hoc-Seite) |
| `.github/workflows/ios.yml` | Test + Screenshots bei jedem Push; TestFlight und Ad Hoc auf Knopfdruck |
| `docs/SETUP.md` | **Schritt-für-Schritt-Anleitung** für Apple-Account, API-Schlüssel und Secrets |

## Workflow

- **Push / Pull Request:** Tests im iPad-Simulator, Screenshots (hell und dunkel) als Artefakt `screenshots`.
- **Actions › iOS › Run workflow:** Auswahl `testflight`, `adhoc`, `both` oder `none`.
- **Tag `v*`:** TestFlight-Upload.
- **Monatlich (1., 04:00 UTC):** TestFlight-Upload, damit der Build nicht nach 90 Tagen abläuft.

## Regeln

- Das Buch (EPUB) wird nur lokal in der App importiert, nie ins Repo oder den Build.
- Zugangsdaten nur als GitHub Secrets. Das Repo ist öffentlich.
