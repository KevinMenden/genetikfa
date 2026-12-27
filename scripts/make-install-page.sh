#!/usr/bin/env bash
# Erzeugt eine kleine Webseite (index.html + manifest.plist + App.ipa) für die Ad-Hoc-Installation per Safari.
set -euo pipefail
IPA="$1"; BASE="$2"; BUNDLE_ID="$3"; VERSION="$4"; BUILD="$5"; NAME="$6"; OUT="$7"
mkdir -p "$OUT"
cp "$IPA" "$OUT/App.ipa"
cat > "$OUT/manifest.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>items</key>
  <array><dict>
    <key>assets</key>
    <array><dict>
      <key>kind</key><string>software-package</string>
      <key>url</key><string>${BASE}/App.ipa</string>
    </dict></array>
    <key>metadata</key>
    <dict>
      <key>bundle-identifier</key><string>${BUNDLE_ID}</string>
      <key>bundle-version</key><string>${VERSION}</string>
      <key>kind</key><string>software</string>
      <key>title</key><string>${NAME}</string>
    </dict>
  </dict></array>
</dict>
</plist>
PLIST
cat > "$OUT/index.html" <<HTML
<!doctype html>
<html lang="de"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${NAME} installieren</title>
<style>body{font:18px -apple-system,sans-serif;max-width:560px;margin:60px auto;padding:0 20px;text-align:center}
a.btn{display:inline-block;padding:16px 28px;border-radius:14px;background:#2e6b8f;color:#fff;text-decoration:none;font-weight:600}</style>
</head><body>
<h1>${NAME}</h1>
<p>Version ${VERSION} (${BUILD})</p>
<p><a class="btn" href="itms-services://?action=download-manifest&amp;url=${BASE}/manifest.plist">Auf diesem iPad installieren</a></p>
<p style="color:#888;font-size:14px">Funktioniert nur auf Geräten, die im Apple-Developer-Account registriert sind.<br>
Beim ersten Start: Einstellungen › Datenschutz &amp; Sicherheit › Entwicklermodus einschalten.</p>
</body></html>
HTML
ls -la "$OUT"
