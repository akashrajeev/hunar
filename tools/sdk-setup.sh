#!/usr/bin/env bash
# One-time SDK setup for the Gradle build. llama-bro's AAR metadata needs API 37, and the
# command-line tools already in the image are too old to list it, so the packages are fetched
# directly and placed by hand.
set -euo pipefail
SDK="${ANDROID_HOME:-/tmp/sdk}"
DL=/tmp/dl
mkdir -p "$SDK/platforms" "$SDK/build-tools" "$DL"

if [ ! -d "$SDK/platforms/android-37.0" ]; then
  curl -sL -o "$DL/plat37.zip" https://dl.google.com/android/repository/platform-37.0_r02.zip
  unzip -q -o "$DL/plat37.zip" -d "$SDK/platforms/"
fi
if [ ! -d "$SDK/build-tools/37.0.0" ]; then
  curl -sL -o "$DL/bt37.zip" https://dl.google.com/android/repository/build-tools_r37_linux.zip
  unzip -q -o "$DL/bt37.zip" -d "$SDK/build-tools/"
  mv "$SDK/build-tools/android-37.0" "$SDK/build-tools/37.0.0"
fi
if [ ! -x /tmp/dl/gradle-8.13/bin/gradle ]; then
  curl -sL -o "$DL/gradle.zip" https://services.gradle.org/distributions/gradle-8.13-bin.zip
  unzip -q -o "$DL/gradle.zip" -d "$DL"
fi
ls "$SDK/platforms" "$SDK/build-tools"
