#!/usr/bin/env bash
# Lädt XcodeGen direkt von GitHub (schneller als brew install, das erst Homebrew aktualisiert).
set -euo pipefail
VERSION="${XCODEGEN_VERSION:-2.44.1}"
DIR="${RUNNER_TEMP:-/tmp}/xcodegen"
curl -fsSL "https://github.com/yonaskolb/XcodeGen/releases/download/${VERSION}/xcodegen.zip" -o "${DIR}.zip"
rm -rf "$DIR" && mkdir -p "$DIR" && unzip -q "${DIR}.zip" -d "$DIR"
BIN=$(dirname "$(find "$DIR" -type f -name xcodegen -perm -u+x | head -1)")
echo "$BIN" >> "${GITHUB_PATH:-/dev/null}"
"$BIN/xcodegen" --version
