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
  local container; container=$(xcrun simctl get_app_container "$UDID" "$BUNDLE_ID" data 2>/dev/null || true)
  [[ -n "$container" ]] && rm -f "$container/Documents/reader-ready"
  { echo "=== $name ($*)"; } >> "$OUT/$PREFIX-console.log"
  xcrun simctl launch --console-pty --terminate-running-process "$UDID" "$BUNDLE_ID" -demo "$@" >> "$OUT/$PREFIX-console.log" 2>&1 &
  local pid=$!
  if [[ " $* " == *" -reader "* ]]; then
    # Auf das Fertig-Signal des Readers warten (WebKit startet im CI-Simulator langsam)
    local data; data=$(xcrun simctl get_app_container "$UDID" "$BUNDLE_ID" data 2>/dev/null || true)
    for _ in $(seq 1 90); do
      [[ -n "$data" && -f "$data/Documents/reader-ready" ]] && break
      sleep 1
      [[ -z "$data" ]] && data=$(xcrun simctl get_app_container "$UDID" "$BUNDLE_ID" data 2>/dev/null || true)
    done
    sleep 3
  else
    sleep "$wait"
  fi
  xcrun simctl io "$UDID" screenshot "$OUT/$PREFIX-$name.png" >/dev/null
  # Hängt die App? Hauptthread-Stapel ins Log (Simulator-Apps sind Prozesse auf dem Mac)
  local apppid; apppid=$(grep -Eo "$BUNDLE_ID: [0-9]+" "$OUT/$PREFIX-console.log" | tail -1 | awk '{print $2}' || true)
  if [[ -n "$apppid" ]]; then
    if ! kill -0 "$apppid" 2>/dev/null; then
      echo "!!! $name: App läuft nicht mehr (abgestürzt?)" >> "$OUT/$PREFIX-console.log"
    elif [[ "$name" == 9* ]]; then
      sample "$apppid" 1 -mayDie 2>/dev/null | awk '/Thread_.*main-thread|DispatchQueue_1:/{p=1} p&&n++<60' >> "$OUT/$PREFIX-console.log" || true
    fi
  fi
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
shot 8-visualisierungen 12 -tab visuals
shot 9a-stammbaum 12 -visual example.pedigree.ad
shot 9b-bayes 12 -visual example.bayes.xlr-carrier
shot 9c-kreuzung 12 -visual example.punnett.xlr
shot 9d-repeats 12 -visual example.repeats.fmr1
shot 9e-vergleich 12 -visual example.comparison.pws-as
shot 9f-ablauf 12 -visual example.flow.diagnostics
shot 9g-reader-visualisierung 20 -reader -visuals-panel example.pedigree.ad
xcrun simctl ui "$UDID" appearance dark
shot 7-reader-dunkel 20 -reader
xcrun simctl ui "$UDID" appearance light
rm -f "$OUT/$PREFIX-0-aufwaermen.png"
# Absturzberichte der App mitnehmen
find ~/Library/Logs/DiagnosticReports -name 'GenetikFA*' -mmin -90 -exec cp {} "$OUT/" \; 2>/dev/null || true
xcrun simctl shutdown "$UDID" || true
