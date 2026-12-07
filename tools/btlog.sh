#!/usr/bin/env bash
# Builds Pillion BT Log (btlog/) into build/dist/btlog-v<version>/ and copies it to ~/Downloads.
# With a phone on adb (or --install): installs it and runs the two one-time grants.
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew :btlog:assembleRelease -q

ver=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' btlog/build.gradle.kts | head -1)
apk=btlog/build/outputs/apk/release/btlog-release.apk
manifest=btlog/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml
if grep -q 'android.permission.INTERNET"' "$manifest"; then echo "BT Log asks for INTERNET" >&2; exit 1; fi

out="build/dist/btlog-v$ver"
rm -rf "$out" && mkdir -p "$out"
cp "$apk" "$out/pillion-btlog-$ver.apk"
cp "$apk" ~/Downloads/"pillion-btlog-$ver.apk"
(cd "$out" && shasum -a 256 *.apk > SHA256SUMS.txt)
ls -la "$out"

if [ "${1:-}" = "--install" ] || adb get-state >/dev/null 2>&1; then
  adb install -r -g "$apk"
  adb shell pm grant app.pillion.btlog android.permission.READ_LOGS
  adb shell dumpsys deviceidle whitelist +app.pillion.btlog
  echo "Installed and granted on $(adb shell getprop ro.product.model | tr -d '\r')"
fi
