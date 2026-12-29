#!/bin/bash
# Screenshots der echten App im Android-Emulator (CI). Prüft auch, dass der Reader das
# Beispielbuch anzeigt und die Markierungen per Reader-JS setzt (Datei reader-ready).
# Aufruf: scripts/android-emulator-shots.sh <apk> <ausgabeordner>
set -u
APK="$1"; OUT="$2"
PKG=de.kevinmenden.genetikfa.debug
ACT=$PKG/de.kevinmenden.genetikfa.MainActivity
mkdir -p "$OUT"

adb install -r "$APK" || exit 1
adb logcat -c

shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "Screenshot $1"; }
start() { adb shell am force-stop $PKG; adb shell am start -W -n $ACT "$@" >/dev/null; }

# 1. Reader mit Beispielbuch, an einer Markierung
start --ez demo true --ez ci true --es open demo-book --es highlight DEMO-HL-0
ok=0
for i in $(seq 1 40); do
  if adb shell run-as $PKG ls files/reader-ready >/dev/null 2>&1; then ok=1; break; fi
  sleep 1
done
shot emu-1-reader 2
adb logcat -d -s Reader:* chromium:* > "$OUT/reader-log.txt" 2>/dev/null || true
if [ "$ok" != 1 ]; then
  echo "::error::Reader hat keine Markierungen gemeldet (siehe reader-log.txt)"
  STATUS=1
else
  echo "Reader bereit, Markierungen gesetzt."
  STATUS=0
fi

# 2. Reader im zweiten Kapitel (ohne Markierung), dunkel
adb shell cmd uimode night yes
start --ez ci true --es open demo-book --es highlight DEMO-HL-2
shot emu-2-reader-dunkel 6
adb shell cmd uimode night no

# 3. Hauptansichten
start --es tab today;  shot emu-3-heute
start --es tab notes;  shot emu-4-notizen
start --ez review true; shot emu-5-lernen

# 4. Visualisierungen: im Reader neben dem Buch und in der Galerie
start --es open demo-book --es visual example:example.pedigree.ad; shot emu-6-reader-stammbaum 6
start --es tab visuals --es visual example:example.ideogram.t1122; shot emu-7-ideogramm
start --es tab visuals --es visual example:example.acmg.frameshift; shot emu-8-acmg

# Abstürze sichtbar machen
adb logcat -d -b crash > "$OUT/crash-log.txt" 2>/dev/null || true
if [ -s "$OUT/crash-log.txt" ]; then
  echo "::error::App ist abgestürzt (siehe crash-log.txt)"; grep -m 20 -E "Exception|Error|at de\.kevinmenden" "$OUT/crash-log.txt"
  STATUS=1
fi

exit $STATUS
