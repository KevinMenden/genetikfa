# GenetikFA – Hinweise für die Weiterentwicklung

Lern-App (SwiftUI, iPad + iPhone) für die Facharztprüfung Humangenetik. Kein Mac: gebaut wird nur über GitHub Actions, verteilt über TestFlight. Neue Funktionen wünscht sich die Nutzerin; sie kommen als TestFlight-Update zu ihr.

## Oberste Regel: Lernstand darf nie verloren gehen

Notizen, Markierungen, Karteikarten und Lernverlauf müssen **jedes Update** überleben.

- Bundle-ID (`Config/App.xcconfig`, `APP_BUNDLE_ID`) nie ändern. Neue Bundle-ID = neue App = leere Daten.
- Datenbank nie löschen oder zurücksetzen, auch nicht bei Fehlern (siehe `Store` in `GenetikFAApp.swift`).
- Automatische Sicherungen (`BackupService`) liegen in Documents/Sicherungen und sind in der Dateien-App sichtbar.
- Das Exportformat (`GenetikCore/StudyExport.swift`) nur abwärtskompatibel erweitern: neue Felder optional, bei inkompatiblen Änderungen `currentVersion` erhöhen und alte Versionen weiter lesen können.

### Datenmodell ändern (SwiftData, `App/Sources/Model/Models.swift`)

- **Erlaubt ohne Migration:** neue Eigenschaft mit Standardwert (`var x: Int = 0`) oder optional (`var y: String?`), neues Modell.
- **Braucht eine neue Schema-Version:** Umbenennen (`@Attribute(originalName:)` reicht oft), Typ ändern, Eigenschaft entfernen, Daten umrechnen.
  1. Aktuelle Modelle als eingefrorene Kopien in `enum SchemaV1 { @Model final class Book {…} … }` verschieben.
  2. `SchemaV2` mit den neuen Modellen anlegen, `AppMigrationPlan.schemas` und `stages` ergänzen (`.lightweight` oder `.custom`).
  3. `Store.open()` auf die neueste Version umstellen.
- Vor jedem Release mit Modelländerung: Release-Notes erwähnen und einen manuellen Export empfehlen.

## Aufbau

- `Packages/GenetikCore`: plattformunabhängige Logik (EPUB-Parser, FSRS-5, Exportformat, Beispielbuch). Testbar unter Linux:
  `docker run --rm -v "$PWD/Packages/GenetikCore":/pkg -w /pkg swift:6.1-noble swift test`
- `App/Sources`: SwiftUI. Reader = WKWebView + eingespieltes JS (`Reader/ReaderScript.swift`), Markierungen über Text-Zitat-Anker.
- `Tests/ReaderJS`: jsdom-Tests für das Reader-JS.
- App-Target in Swift-5-Sprachmodus (weniger Concurrency-Hürden), Package in Swift 6.

## CI

- Jeder Push: Tests + Screenshots mit Demo-Daten (`-demo -tab …`, siehe `LaunchOptions.swift`), abgelegt im Branch `ci-screenshots/<branch>`.
- Run workflow › `testflight` lädt hoch. Buildnummer = Laufnummer.Versuch.
- Runner über Repo-Variable `MACOS_RUNNER` (Standard `macos-26-intel`).

## Konventionen

- Oberfläche und Texte auf Deutsch.
- Buchinhalt (EPUB) nie ins Repo, in Builds, Logs oder Screenshots. Für Screenshots nur das eingebaute Beispielbuch.
- Keine echten Patientendaten.
