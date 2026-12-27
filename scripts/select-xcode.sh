#!/usr/bin/env bash
# Wählt das neueste stabile Xcode 26.x auf dem GitHub-Runner (Apple verlangt seit 28.04.2026 das iOS-26-SDK).
set -euo pipefail
XCODE=$(ls -d /Applications/Xcode_26*.app 2>/dev/null | grep -viE 'beta|rc' | sort -V | tail -1 || true)
if [[ -z "${XCODE}" ]]; then
  echo "::error::Kein Xcode 26 auf dem Runner gefunden. Vorhanden:"; ls -d /Applications/Xcode*.app; exit 1
fi
sudo xcode-select -s "${XCODE}/Contents/Developer"
xcodebuild -version
