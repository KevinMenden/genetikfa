#!/usr/bin/env bash
# Startet die App mit Demo-Daten im Simulator und macht Screenshots der wichtigsten Ansichten.
#   scripts/screenshots.sh <simulator-udid> <pfad/zur/App.app> <prefix>
set -euo pipefail
UDID="$1"; APP="$2"; PREFIX="$3"
OUT=screenshots
mkdir -p "$OUT"
BUNDLE_ID=$(/usr/libexec/PlistBuddy -c 'Print CFBundleIdentifier' "$APP/Info.plist")

xcrun simctl boot "$UDID" 2>/dev/null || true
xcrun simctl bootstatus "$UDID" -b
xcrun simctl status_bar "$UDID" override --time "9:41" --batteryState charged --batteryLevel 100 || true
xcrun simctl install "$UDID" "$APP"

# Wartet, bis die App läuft und gezeichnet hat; Konsolenausgabe landet in screenshots/<prefix>-console.log
shot() {
  local name="$1"; local wait="$2"; shift 2
  xcrun simctl terminate "$UDID" "$BUNDLE_ID" 2>/dev/null || true
  { echo "=== $name ($*)"; } >> "$OUT/$PREFIX-console.log"
  xcrun simctl launch --console-pty --terminate-running-process "$UDID" "$BUNDLE_ID" -demo "$@" >> "$OUT/$PREFIX-console.log" 2>&1 &
  local pid=$!
  sleep "$wait"
  xcrun simctl io "$UDID" screenshot "$OUT/$PREFIX-$name.png" >/dev/null
  kill "$pid" 2>/dev/null || true
  wait "$pid" 2>/dev/null || true
  echo "  $OUT/$PREFIX-$name.png"
}

# Erster Start (Datenbank, WebKit) dauert im CI-Simulator lange: einmal aufwärmen
shot 0-aufwaermen 25 -reader

xcrun simctl ui "$UDID" appearance light
shot 1-heute 12 -tab today
shot 2-bibliothek 12 -tab library
shot 3-reader 20 -reader
shot 4-notizen 12 -tab notes
shot 5-karten 12 -tab cards
shot 6-lernen 12 -review
xcrun simctl ui "$UDID" appearance dark
shot 7-reader-dunkel 20 -reader
xcrun simctl ui "$UDID" appearance light
rm -f "$OUT/$PREFIX-0-aufwaermen.png"
xcrun simctl shutdown "$UDID" || true
