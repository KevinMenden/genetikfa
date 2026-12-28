#!/usr/bin/env bash
# Baut ein Archiv und exportiert es.
#   testflight: signiert für den App Store und lädt direkt zu App Store Connect hoch
#   adhoc:      signiert Ad Hoc (nur registrierte Geräte) und legt build/export/*.ipa ab
# Benötigt (GitHub-Environment "testflight"): APPLE_TEAM_ID, ASC_KEY_ID, ASC_ISSUER_ID, ASC_API_KEY_P8; dazu BUILD_NUMBER
set -euo pipefail
MODE="${1:?testflight oder adhoc}"

for v in APPLE_TEAM_ID ASC_KEY_ID ASC_ISSUER_ID ASC_API_KEY_P8 BUILD_NUMBER; do
  if [[ -z "${!v:-}" ]]; then echo "::error::Secret/Variable ${v} fehlt. Siehe docs/SETUP.md"; exit 1; fi
done

KEY_PATH="${RUNNER_TEMP}/AuthKey_${ASC_KEY_ID}.p8"
(umask 077 && printf '%s\n' "${ASC_API_KEY_P8}" > "${KEY_PATH}")
AUTH=(-allowProvisioningUpdates
      -authenticationKeyPath "${KEY_PATH}"
      -authenticationKeyID "${ASC_KEY_ID}"
      -authenticationKeyIssuerID "${ASC_ISSUER_ID}")

ARCHIVE=build/GenetikFA.xcarchive
OPTIONS="${RUNNER_TEMP}/ExportOptions.plist"

# 1) Unsigniertes Archiv. Signiert wird erst beim Export mit dem Distributionszertifikat.
#    So braucht CI kein Entwicklungszertifikat.
xcodebuild archive \
  -project GenetikFA.xcodeproj -scheme GenetikFA -configuration Release \
  -destination 'generic/platform=iOS' -archivePath "${ARCHIVE}" \
  DEVELOPMENT_TEAM="${APPLE_TEAM_ID}" CURRENT_PROJECT_VERSION="${BUILD_NUMBER}" \
  CODE_SIGNING_ALLOWED=NO | tee build/archive.log | grep -E '^(\*\*|error|warning: .*sign)' || true
test -d "${ARCHIVE}" || { echo "::error::Archiv fehlgeschlagen, siehe build/archive.log"; tail -50 build/archive.log; exit 1; }

# 2) Export-Optionen
if [[ "${MODE}" == "testflight" ]]; then
  METHOD=app-store-connect; DEST=export
else
  METHOD=release-testing; DEST=export
fi
cat > "${OPTIONS}" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key><string>${METHOD}</string>
  <key>destination</key><string>${DEST}</string>
  <key>teamID</key><string>${APPLE_TEAM_ID}</string>
  <key>signingStyle</key><string>automatic</string>
  <key>manageAppVersionAndBuildNumber</key><false/>
  <key>uploadSymbols</key><true/>
  <key>thinning</key><string>&lt;none&gt;</string>
</dict>
</plist>
PLIST

# 3) Export mit Cloud Signing
xcodebuild -exportArchive -archivePath "${ARCHIVE}" \
  -exportOptionsPlist "${OPTIONS}" -exportPath build/export "${AUTH[@]}"
ls -la build/export
IPA=$(ls build/export/*.ipa | head -1)

# 4) Signatur prüfen
mkdir -p build/ipa-check && unzip -q -o "$IPA" -d build/ipa-check
codesign --display --entitlements - --xml build/ipa-check/Payload/GenetikFA.app > build/entitlements.plist
grep -q '<key>application-identifier</key>' build/entitlements.plist || { echo "::error::IPA ist nicht korrekt signiert"; exit 1; }

# 5) Upload zu App Store Connect (wie im Repo rohditor bewährt)
if [[ "${MODE}" == "testflight" ]]; then
  API_PRIVATE_KEYS_DIR="$(dirname "${KEY_PATH}")" xcrun altool --upload-app --type ios --file "$IPA" \
    --apiKey "${ASC_KEY_ID}" --apiIssuer "${ASC_ISSUER_ID}"
fi

rm -f "${KEY_PATH}"
