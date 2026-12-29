# GenetikFA für Android

Native App (Kotlin, Jetpack Compose, Material 3) für das Galaxy Tab S10 FE, läuft auch auf Handys.
Quelltext in `android/`. Die iOS-Version in `App/` bleibt im Repo, bekommt aber keine neuen Funktionen.

## Auf dem Linux-PC bauen und testen

Voraussetzung: JDK 21 und das Android SDK (am einfachsten über Android Studio).

```bash
cd android
./gradlew test                     # Kernlogik, Datenbank, gemeinsame Testdaten mit iOS
./gradlew :app:recordRoborazziDebug  # Screenshots nach app/build/outputs/roborazzi
./gradlew :app:installDebug        # Debug-App aufs angeschlossene Tablet (USB-Debugging an)
```

Die Debug-App heißt „GenetikFA Debug“ und hat die Kennung `de.kevinmenden.genetikfa.debug`.
Sie liegt also neben der echten App und hat eigene, getrennte Daten.
Das Kernmodul `android/core` ist reines Kotlin und lässt sich auch ohne Android SDK testen:
`cd android/core && ../gradlew test`.

## Signaturschlüssel (einmalig, nie verlieren)

Android installiert ein Update nur, wenn es mit demselben Schlüssel signiert ist wie die installierte App.
Ein neuer Schlüssel heißt: App deinstallieren, und damit wären alle Daten weg.
Darum den Schlüssel einmal anlegen und an zwei Orten sicher aufbewahren (z. B. Passwortmanager und USB-Stick).

```bash
keytool -genkeypair -v -keystore genetikfa-release.jks -alias genetikfa \
  -keyalg RSA -keysize 4096 -validity 36500 -storetype PKCS12
base64 -w0 genetikfa-release.jks > genetikfa-release.jks.b64
```

Dann im Repo unter Settings › Secrets and variables › Actions diese Secrets anlegen:

| Secret | Inhalt |
| --- | --- |
| `ANDROID_KEYSTORE_B64` | Inhalt von `genetikfa-release.jks.b64` |
| `ANDROID_KEYSTORE_PASSWORD` | Passwort des Keystores |
| `ANDROID_KEY_ALIAS` | `genetikfa` |
| `ANDROID_KEY_PASSWORD` | Passwort des Schlüssels (bei PKCS12 dasselbe wie oben) |

Die `.jks`-Datei nie ins Repo legen (`android/.gitignore` schließt sie aus).
Lokal signieren geht über `android/keystore.properties`:

```properties
storeFile=/pfad/zu/genetikfa-release.jks
storePassword=…
keyAlias=genetikfa
keyPassword=…
```

## Release fürs Tablet

1. Actions › Android › Run workflow (Häkchen „Release“ gesetzt lassen).
2. Der Lauf erstellt ein GitHub Release mit `GenetikFA-<Version>-<Lauf>.apk`. Die Versionsnummer (`versionCode`) ist die Laufnummer und steigt immer.
3. Auf dem Tablet das Release im Browser öffnen, die APK laden und installieren
   (beim ersten Mal „Unbekannte Apps installieren“ für den Browser erlauben).
   Oder vom PC: `adb install -r GenetikFA-….apk`.

Ein Update wird einfach über die alte Version installiert. Daten bleiben erhalten.
Niemals deinstallieren, um ein Update einzuspielen.

## Daten

- Datenbank: Room (`app/src/main/kotlin/.../data`). Jede Änderung an den Entitäten braucht eine neue Datenbankversion mit Migration (siehe CLAUDE.md).
- Sicherungen: täglich als JSON in `Documents/GenetikFA/Sicherungen` (in „Eigene Dateien“ sichtbar), die letzten 14 bleiben.
- Export und Import: Heute › Zahnrad › Daten. Das Format ist dasselbe wie bei iOS (`GenetikCore/StudyExport.swift`).
- Android-Cloud-Sicherung (Google) ist erlaubt; API-Schlüssel sind davon ausgenommen.

## Screenshots

Jeder Push erzeugt Screenshots mit Demo-Daten (Tablet quer und Handy) und legt sie im Branch
`ci-screenshots` unter `android/<branch>/` ab. Dort liegt auch das von Room erzeugte Datenbankschema.
