#!/usr/bin/env bash
# Every component the manifest names must exist in the APK's dex. A relative name resolves against
# the manifest package, not the Java package, and a mismatch is an instant crash on launch.
set -uo pipefail
cd "$(dirname "$0")/.."
APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
BT="${ANDROID_HOME:-/tmp/sdk}/build-tools/37.0.0"
TMP=$(mktemp -d)
unzip -oq "$APK" "classes*.dex" -d "$TMP"
status=0

echo "launchable: $("$BT/aapt2" dump badging "$APK" | sed -n "s/^launchable-activity: name='\([^']*\)'.*/\1/p")"
for cls in $(grep -oE 'android:name="[A-Za-z][A-Za-z0-9_.]*"' app/src/main/AndroidManifest.xml \
             | sed 's/.*"\(.*\)"/\1/' | grep '^com\.hunar\.'); do
  path=$(echo "$cls" | tr '.' '/')
  if [ "$(cat "$TMP"/classes*.dex | strings | grep -cF "L$path;")" -gt 0 ]; then
    echo "ok      $cls"
  else
    echo "MISSING $cls"; status=1
  fi
done
rm -rf "$TMP"
exit $status
