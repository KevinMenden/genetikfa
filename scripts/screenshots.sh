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

shot() {
  local name="$1"; shift
  xcrun simctl terminate "$UDID" "$BUNDLE_ID" 2>/dev/null || true
  xcrun simctl launch "$UDID" "$BUNDLE_ID" -demo "$@" >/dev/null
  sleep 7
  xcrun simctl io "$UDID" screenshot "$OUT/$PREFIX-$name.png" >/dev/null
  echo "  $OUT/$PREFIX-$name.png"
}

xcrun simctl ui "$UDID" appearance light
shot 1-heute -tab today
shot 2-bibliothek -tab library
shot 3-reader -reader
shot 4-notizen -tab notes
shot 5-karten -tab cards
shot 6-lernen -review
xcrun simctl ui "$UDID" appearance dark
shot 7-reader-dunkel -reader
xcrun simctl ui "$UDID" appearance light
xcrun simctl shutdown "$UDID" || true
