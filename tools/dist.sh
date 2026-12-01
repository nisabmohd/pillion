#!/usr/bin/env bash
# Builds a release into build/dist/v<version>/ (same layout as Burrow and Asusual):
#   pillion-<v>.apk          GitHub Releases download (R8, signed with keystore/ if present)
#   pillion-<v>-dev.apk      dev build: same app + Settings › Console bench and the Maps log (same app id)
#   pillion-<v>-source.zip   source code these were built from
#   README.txt, SHA256SUMS.txt
# Runs every unit test first. Fails if the release APK is 5 MB or more, or asks for INTERNET.
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew :console:testDebugUnitTest :app:testFossDebugUnitTest :app:assembleFossRelease :app:assembleDevRelease -q

ver=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts | head -1)
code=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
out="build/dist/v$ver"
rm -rf "$out" && mkdir -p "$out"

release=app/build/outputs/apk/foss/release/app-foss-release.apk
cp "$release" "$out/pillion-$ver.apk"
cp app/build/outputs/apk/dev/release/app-dev-release.apk "$out/pillion-$ver-dev.apk"

bytes=$(stat -f%z "$release" 2>/dev/null || stat -c%s "$release")
if [ "$bytes" -ge $((5 * 1024 * 1024)) ]; then echo "Release APK is $bytes bytes (limit 5 MB)" >&2; exit 1; fi
if grep -q 'android.permission.INTERNET"' app/build/intermediates/merged_manifests/fossRelease/processFossReleaseManifest/AndroidManifest.xml; then
  echo "Release manifest asks for INTERNET" >&2; exit 1
fi

sdk=$(sed -n 's/^sdk.dir=//p' local.properties)
apksigner=$(ls -d "$sdk"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1)
cert=$("$apksigner" verify --print-certs "$release" 2>/dev/null | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)
signer="release key (keystore/)"
[ -f keystore/keystore.properties ] || signer="DEBUG key (no keystore/ yet: not for publishing)"

# Source = exactly what git tracks (private notes are never tracked).
from=$(git rev-parse --short HEAD)
[ -z "$(git status --porcelain)" ] || from="$from + uncommitted changes"
git archive --format=zip -o "$out/pillion-$ver-source.zip" HEAD

cat > "$out/README.txt" <<TXT
Pillion $ver (version code $code), built $(date +%Y-%m-%d) from $from.
Signed with: $signer
Certificate SHA-256: $cert

pillion-$ver.apk          GitHub Releases download (no INTERNET permission)
pillion-$ver-dev.apk      same app + Settings > Console bench + Google Maps notification log (installs over the normal one)
pillion-$ver-source.zip   source code these were built from
SHA256SUMS.txt            checksums
TXT

(cd "$out" && shasum -a 256 *.apk *.zip > SHA256SUMS.txt)
echo "$out"
ls -la "$out"
