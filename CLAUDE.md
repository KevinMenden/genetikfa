# GenetikFA – Hinweise für die Weiterentwicklung

**Seit Ende 2026 ist Android die Hauptplattform** (Galaxy Tab S10 FE, Abschnitt „Android“ unten, Anleitung in `docs/ANDROID.md`). Die iOS-Version bleibt im Repo, bekommt aber keine neuen Funktionen.

Lern-App (SwiftUI, iPad + iPhone) für die Facharztprüfung Humangenetik. Kein Mac: gebaut wird nur über GitHub Actions, verteilt über TestFlight. Neue Funktionen wünscht sich die Nutzerin; sie kommen als TestFlight-Update zu ihr.

## Oberste Regel: Lernstand darf nie verloren gehen

Notizen, Markierungen, Karteikarten und Lernverlauf müssen **jedes Update** überleben.

- Bundle-ID (`Config/App.xcconfig`, `APP_BUNDLE_ID`) nie ändern. Neue Bundle-ID = neue App = leere Daten.
- Datenbank nie löschen oder zurücksetzen, auch nicht bei Fehlern (siehe `Store` in `GenetikFAApp.swift`).
- Automatische Sicherungen (`BackupService`) liegen in Documents/Sicherungen und sind in der Dateien-App sichtbar.
- Das Exportformat (`GenetikCore/StudyExport.swift`) nur abwärtskompatibel erweitern: neue Felder optional, bei inkompatiblen Änderungen `currentVersion` erhöhen und alte Versionen weiter lesen können.

### Datenmodell ändern (SwiftData, `App/Sources/Model/Models.swift`)

- **Jede Änderung** an den Modellen (auch eine neue Eigenschaft oder ein neues Modell) ändert den Schema-Hash. Weil die App einen Migrationsplan nutzt, kann sie eine Datenbank mit unbekanntem Hash nicht öffnen. Deshalb immer eine neue Schema-Version:
  1. Die Modelle der aktuellen Version als eingefrorene Kopien in ihr `enum SchemaVn { @Model final class Book {…} … }` legen (siehe `SchemaV1`).
  2. `SchemaVn+1` mit den Modellen oben anlegen, `AppMigrationPlan.schemas` und `stages` ergänzen (`.lightweight` für neue optionale Felder/Modelle, `.custom` zum Umrechnen).
  3. `CurrentSchema` umstellen.
  4. `Tests/MigrationTests.swift` um einen Test „alte Version mit Daten → neue Version“ ergänzen.
- Neue Eigenschaften optional oder mit Standardwert, damit `.lightweight` reicht. Umbenennen mit `@Attribute(originalName:)`.
- Schema 1 = v0.2 (Buch, Markierung, Karte, Wiederholung). Schema 2 = v0.3 (+ `Visual`, `Flashcard.visualID`).
- Vor jedem Release mit Modelländerung: Release-Notes erwähnen und einen manuellen Export empfehlen.

## Aufbau

- `Packages/GenetikCore`: plattformunabhängige Logik (EPUB-Parser, FSRS-5, Exportformat, Beispielbuch). Testbar unter Linux:
  `docker run --rm -v "$PWD/Packages/GenetikCore":/pkg -w /pkg swift:6.1-noble swift test`
- `App/Sources`: SwiftUI. Reader = WKWebView + eingespieltes JS (`Reader/ReaderScript.swift`), Markierungen über Text-Zitat-Anker.
- `Tests/ReaderJS`: jsdom-Tests für das Reader-JS.
- `Knowledge/`: plattformneutrales Referenzwissen für die KI (Themenliste, eigene Themennotizen, Orphanet-Daten CC BY 4.0, erlaubte Seiten für die Websuche). Siehe `Knowledge/README.md`. Prüfen: `python3 Knowledge/scripts/check_knowledge.py`. Nur Quellen mit passender Lizenz einbauen (Repo ist öffentlich); GeneReviews, OMIM und AWMF nur verlinken.
- App-Target in Swift-5-Sprachmodus (weniger Concurrency-Hürden), Package in Swift 6.

## CI

- Jeder Push: Tests + Screenshots mit Demo-Daten (`-demo -tab …`, siehe `LaunchOptions.swift`), abgelegt im Branch `ci-screenshots/<branch>`.
- Run workflow › `testflight` lädt hoch. Buildnummer = Laufnummer.Versuch.
- Runner über Repo-Variable `MACOS_RUNNER` (Standard `macos-26-intel`).

## Konventionen

- Oberfläche und Texte auf Deutsch.
- Buchinhalt (EPUB) nie ins Repo, in Builds, Logs oder Screenshots. Für Screenshots nur das eingebaute Beispielbuch.
- Keine echten Patientendaten.

## Android (`android/`)

- Kotlin, Jetpack Compose, Material 3, Room. AGP mit eingebautem Kotlin (kein `kotlin-android`-Plugin). Versionen in `android/gradle/libs.versions.toml`.
- **applicationId `de.kevinmenden.genetikfa` nie ändern. Signaturschlüssel nie wechseln** (sonst lässt sich kein Update installieren, nur Neuinstallation mit leeren Daten). Debug-Builds haben `.debug` und eigene Daten.
- `android/core`: reine Kotlin-Portierung von `GenetikCore` (FSRS, Export, EPUB, Visualisierungen, KI-Anfrage). Eigenständiger Build (`includeBuild`), ohne Android SDK testbar.
- Gemeinsame Testdaten in `Tests/Fixtures`, erzeugt von den Swift-Tests (`GENETIKFA_WRITE_FIXTURES=1 swift test`), geprüft von `FixtureTest.kt`. Wer Logik auf einer Seite ändert, ändert sie auf beiden oder bewusst nur auf Android und erzeugt die Daten neu.
- Datenbank ändern: Entität anpassen, `version` in `AppDatabase` erhöhen, `Migration` in `AppDatabase.MIGRATIONS` ergänzen (nie `fallbackToDestructiveMigration`), neues Schema aus `app/schemas` einchecken (CI legt es auch in `ci-screenshots` ab und schlägt fehl, wenn es fehlt), Test in `DatabaseTest.kt` ergänzen.
- Zeiten in der Datenbank als Epoch-Millisekunden, im Export ISO 8601 wie bei iOS.
- Screenshots: Roborazzi unter Robolectric (`ScreenshotTest.kt`), Tablet quer 1344 x 840 dp.
- CI: `.github/workflows/android.yml` (ubuntu). Run workflow erstellt ein GitHub Release mit signierter APK, `versionCode` = Laufnummer. Der iOS-Workflow läuft nur noch bei Änderungen an iOS-Dateien.
