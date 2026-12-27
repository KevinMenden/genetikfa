#!/usr/bin/env bash
# Optional: importiert ein selbst erzeugtes Apple-Distribution-Zertifikat (.p12) in einen temporären Schlüsselbund.
# Ohne dieses Zertifikat signiert Xcode per Cloud Signing. Mit Zertifikat entstehen keine verwaisten
# Zertifikate pro Build (Apple begrenzt deren Anzahl).
set -euo pipefail
if [[ -z "${DIST_CERT_P12_BASE64:-}" ]]; then
  echo "Kein DIST_CERT_P12_BASE64 gesetzt, nutze Cloud Signing."
  exit 0
fi
KEYCHAIN="${RUNNER_TEMP}/signing.keychain-db"
KEYCHAIN_PW="$(openssl rand -hex 24)"
P12="${RUNNER_TEMP}/dist.p12"
echo "${DIST_CERT_P12_BASE64}" | base64 --decode > "${P12}"
security create-keychain -p "${KEYCHAIN_PW}" "${KEYCHAIN}"
security set-keychain-settings -lut 21600 "${KEYCHAIN}"
security unlock-keychain -p "${KEYCHAIN_PW}" "${KEYCHAIN}"
security import "${P12}" -P "${DIST_CERT_P12_PASSWORD:-}" -A -t cert -f pkcs12 -k "${KEYCHAIN}"
security set-key-partition-list -S apple-tool:,apple: -k "${KEYCHAIN_PW}" "${KEYCHAIN}" >/dev/null
security list-keychain -d user -s "${KEYCHAIN}" $(security list-keychains -d user | tr -d '"')
rm -f "${P12}"
security find-identity -v -p codesigning "${KEYCHAIN}"
