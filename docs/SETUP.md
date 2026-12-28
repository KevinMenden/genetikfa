# Einrichtung ohne Mac

Alles passiert im Browser (developer.apple.com, appstoreconnect.apple.com, github.com) und für ein paar Befehle in einem Linux- oder Windows-Terminal mit OpenSSL. Rechne mit etwa einer Stunde.

> **Vor dem ersten Upload entscheiden:** App-Name und Bundle-ID in `Config/App.xcconfig`. Die Bundle-ID (derzeit `de.kevinmenden.genetikfa`) lässt sich nach dem ersten Upload nicht mehr ändern.

## Übersicht der GitHub Secrets

| Secret | Woher | Pflicht |
|---|---|---|
| `APPLE_TEAM_ID` | Schritt 1 | ja |
| `ASC_KEY_ID` | Schritt 2 | ja |
| `ASC_ISSUER_ID` | Schritt 2 | ja |
| `ASC_API_KEY_P8` | Schritt 2, Inhalt der `.p8`-Datei | ja |
| `DIST_CERT_P12_BASE64` | Schritt 4 | optional |
| `DIST_CERT_P12_PASSWORD` | Schritt 4 | optional |
| `ADHOC_ARTIFACT_PASSWORD` | Schritt 8 | nur für Plan B |

---

## 1. Apple Developer Program und Team ID

1. Mitgliedschaft im Apple Developer Program abschließen (99 €/Jahr) unter https://developer.apple.com/programs/enroll/ . Die Freischaltung kann ein bis zwei Tage dauern.
2. https://developer.apple.com/account › **Membership details** › **Team ID** (10 Zeichen) notieren → Secret `APPLE_TEAM_ID`.

## 2. App-Store-Connect-API-Schlüssel

1. https://appstoreconnect.apple.com › **Benutzer und Zugriff** › **Integrationen** › **App Store Connect API** › **Teamschlüssel**.
2. Beim ersten Mal den Zugriff anfordern bzw. bestätigen.
3. **Schlüssel generieren**, Name z. B. `github-actions`, **Zugriff: Admin**.
   - Warum Admin: Signieren per Xcode (`-allowProvisioningUpdates`) scheitert mit „Cloud signing permission error“, wenn der Schlüssel nur „Developer“ oder „App Manager“ hat. Die Rolle lässt sich nachträglich nicht ändern.
4. Die `.p8`-Datei **sofort herunterladen**, das geht nur einmal.
5. Notieren: **Schlüssel-ID** → `ASC_KEY_ID`, **Aussteller-ID** (oben über der Liste) → `ASC_ISSUER_ID`.
6. Der komplette Inhalt der `.p8`-Datei (inklusive `-----BEGIN PRIVATE KEY-----`) → `ASC_API_KEY_P8`.

## 3. Bundle-ID und App-Eintrag anlegen

1. https://developer.apple.com/account/resources/identifiers › **+** › **App IDs** › **App**.
   Beschreibung `GenetikFA`, **Explicit**, Bundle ID genau wie in `Config/App.xcconfig`. Keine Capabilities nötig.
2. https://appstoreconnect.apple.com › **Apps** › **+** › **Neue App**:
   Plattform iOS, Name (muss im App Store eindeutig sein; wenn „GenetikFA“ vergeben ist, z. B. „GenetikFA Lernen“, das ist nur der Store-Name), Sprache Deutsch, die Bundle-ID aus 1., SKU `genetikfa`, Zugriff „Voller Zugriff“.

## 4. Distributionszertifikat per OpenSSL (optional)

Normalerweise nicht nötig: Mit einem Admin-API-Schlüssel signiert Apple in der Cloud (so läuft es auch bei rohditor). Nur falls ein Lauf mit „maximum number of certificates“ scheitert, hier ein eigenes Zertifikat anlegen.

```bash
mkdir -p ~/genetikfa-signing && cd ~/genetikfa-signing
openssl genrsa -out dist.key 2048
openssl req -new -key dist.key -out dist.csr -subj "/CN=GenetikFA Distribution/C=DE"
```

1. https://developer.apple.com/account/resources/certificates › **+** › **Apple Distribution** › `dist.csr` hochladen › `distribution.cer` herunterladen und in den Ordner legen.
2. In `.p12` umwandeln (die PBE-Optionen sorgen dafür, dass der macOS-Schlüsselbund die Datei lesen kann):

```bash
openssl x509 -inform DER -in distribution.cer -out dist.pem
P12_PW=$(openssl rand -hex 16); echo "Passwort: $P12_PW"
openssl pkcs12 -export -inkey dist.key -in dist.pem -out dist.p12 -passout pass:$P12_PW \
  -keypbe PBE-SHA1-3DES -certpbe PBE-SHA1-3DES -macalg sha1
base64 -w0 dist.p12 > dist.p12.b64     # macOS/BSD: base64 -i dist.p12 -o dist.p12.b64
```

3. Inhalt von `dist.p12.b64` → `DIST_CERT_P12_BASE64`, das Passwort → `DIST_CERT_P12_PASSWORD`.
4. Den Ordner sicher aufbewahren (Passwortmanager) und **nie** ins Repo legen. Das Zertifikat gilt ein Jahr.

## 5. GitHub Secrets eintragen

Die Secrets liegen in einem **GitHub-Environment namens `testflight`** (wie im Repo rohditor). Nur die Upload-Jobs dürfen sie lesen.

Repo › **Settings** › **Environments** › **New environment** › Name `testflight` › unter **Environment secrets** jede Zeile der Tabelle oben eintragen.

Oder mit der GitHub-CLI:

```bash
gh secret set APPLE_TEAM_ID  -R KevinMenden/genetikfa -e testflight -b "ABCDE12345"
gh secret set ASC_KEY_ID     -R KevinMenden/genetikfa -e testflight -b "XXXXXXXXXX"
gh secret set ASC_ISSUER_ID  -R KevinMenden/genetikfa -e testflight -b "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
gh secret set ASC_API_KEY_P8 -R KevinMenden/genetikfa -e testflight < AuthKey_XXXXXXXXXX.p8
# optional:
gh secret set DIST_CERT_P12_BASE64   -R KevinMenden/genetikfa -e testflight < dist.p12.b64
gh secret set DIST_CERT_P12_PASSWORD -R KevinMenden/genetikfa -e testflight -b "$P12_PW"
```

Secrets werden in Logs automatisch geschwärzt, auch im öffentlichen Repo.

## 6. Erster Lauf

1. Nach jedem Push läuft der Job **Test + Screenshots** von selbst (etwa 25 Minuten). Die Bilder der App auf iPad und iPhone liegen danach im Branch `ci-screenshots` (Link in der Lauf-Zusammenfassung) und als Artefakt `screenshots`. Dieser Job braucht noch keine Apple-Daten.
2. **Actions › iOS › Run workflow › distribution: `testflight`**.
3. Grün heißt: hochgeladen. In App Store Connect › App › **TestFlight** erscheint der Build nach 5 bis 30 Minuten.

## 7. Deine Frau als interne Testerin

1. App Store Connect › **Benutzer und Zugriff** › **+**: ihre Apple-ID-E-Mail, Rolle z. B. **Marketing** (wenig Rechte), App-Zugriff nur auf diese App. Sie nimmt die Einladung per Mail an.
2. App › **TestFlight** › **Interne Tests** › **+** Gruppe „Familie“, sie hinzufügen, **Automatische Verteilung** einschalten.
3. Auf dem iPad die App **TestFlight** aus dem App Store laden, mit derselben Apple-ID anmelden, GenetikFA installieren.
4. **Fertig mit Phase 0, wenn die App startet** und „Version 0.1.0 (…)“ zeigt.

Neue Builds kommen danach automatisch: monatlich per Zeitplan oder per „Run workflow“.

> GitHub schaltet Zeitpläne in öffentlichen Repos ab, wenn 60 Tage lang kein Commit kam. Dann einfach manuell „Run workflow“ starten; TestFlight-Builds halten 90 Tage.

## 8. Plan B: Ad Hoc (falls TestFlight streikt)

Seit August 2026 melden Entwickler vorzeitig abgelaufene TestFlight-Builds und „The requested app is not available or doesn't exist“ (https://developer.apple.com/forums/thread/813703). Dann so:

**Einmalig vorbereiten**

1. **UDID des iPads herausfinden** (ohne Mac):
   - Linux: `sudo apt install libimobiledevice-utils ideviceinstaller`, iPad per Kabel anschließen, auf dem iPad „Vertrauen“ tippen, dann `idevice_id -l`.
   - Windows: App „Apple Geräte“ (oder iTunes) öffnen, auf die Seriennummer klicken, bis die UDID erscheint.
2. https://developer.apple.com/account/resources/devices › **+** › Name „iPad“, UDID eintragen.
3. Ein langes Passwort erzeugen (`openssl rand -hex 24`) und als Secret **`ADHOC_ARTIFACT_PASSWORD`** speichern (zusätzlich im Passwortmanager).

**Bauen und installieren (Standardweg, nichts wird öffentlich)**

1. **Run workflow › distribution: `adhoc`**, Haken bei „Installationsseite“ **nicht** setzen.
2. Im fertigen Lauf unter Artifacts `adhoc-ipa-encrypted` herunterladen und entpacken. Die IPA ist verschlüsselt, weil Artefakte in öffentlichen Repos für jeden angemeldeten GitHub-Nutzer sichtbar sind und das eingebettete Profil die UDID des iPads enthält.
3. Entschlüsseln und per Kabel installieren (Linux):

```bash
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -in GenetikFA.ipa.enc -out GenetikFA.ipa
ideviceinstaller -i GenetikFA.ipa        # ältere Versionen: ideviceinstaller install GenetikFA.ipa
```

4. Beim ersten Mal auf dem iPad: Einstellungen › Datenschutz & Sicherheit › **Entwicklermodus** einschalten (iPad startet neu). Fehlt der Schalter, vorher `idevicedevmodectl reveal` ausführen.

Ad-Hoc-Builds laufen erst ab, wenn das Provisioning-Profil oder das Zertifikat abläuft (bis zu einem Jahr).

**Optional: Installation über Safari ohne Kabel**

Der Workflow kann zusätzlich eine Installationsseite auf GitHub Pages veröffentlichen (Haken „Installationsseite“, vorher einmalig Settings › Pages › Source: GitHub Actions). **Achtung:** Diese Seite ist öffentlich; jeder kann die App laden und die UDID aus dem Profil lesen. Installieren können sie nur registrierte Geräte. Nur bei Bedarf nutzen und danach unter Settings › Pages wieder abschalten.

## 9. Kosten

Öffentliches Repo: GitHub-Actions-Minuten auf Standard-Runnern (auch macOS) sind kostenlos. Wird das Repo privat, gelten die 2.000 Freiminuten mit Faktor 10 für macOS.

## 10. Fehlersuche

| Meldung | Ursache und Lösung |
|---|---|
| `Secret/Variable … fehlt` | Secret aus Schritt 5 fehlt oder ist falsch benannt. |
| `Cloud signing permission error` | API-Schlüssel ist nicht „Admin“. Neuen Admin-Schlüssel anlegen (Schritt 2). |
| `maximum number of certificates` | Zu viele Distributionszertifikate. Alte unter Certificates widerrufen und Schritt 4 nutzen. |
| `No profiles for '…' were found` / `No Accounts` | Bundle-ID aus Schritt 3 fehlt oder Team ID falsch. |
| `Kein Xcode 26 auf dem Runner gefunden` | Runner-Image hat sich geändert; Repo-Variable `MACOS_RUNNER` anpassen. |
| Job bleibt lange „Queued“ / „not acquired by Runner“ | GitHub hat zu wenig macOS-Kapazität. Standard ist deshalb `macos-26-intel`. Repo › Settings › Secrets and variables › Actions › Variables › `MACOS_RUNNER` = `macos-26` (ARM, schneller) oder `macos-26-intel`. |
| Export schlägt mit unsigniertem Archiv fehl | Bitte Log an Claude geben; Ausweichweg: Archiv mit Entwicklungszertifikat signieren. |
| TestFlight: „The requested app is not available …“ | Apple-Störung, siehe Plan B. |
