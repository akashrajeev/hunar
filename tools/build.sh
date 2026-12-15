#!/usr/bin/env bash
# Gradle build. This is the only build: llama-bro is a Maven dependency and cannot be linked by a
# bare javac/d8 pass.
set -euo pipefail
cd "$(dirname "$0")/.."
GRADLE="${GRADLE:-/tmp/dl/gradle-8.13/bin/gradle}"
export ANDROID_HOME="${ANDROID_HOME:-/tmp/sdk}"
if [ -z "${JAVA_HOME:-}" ]; then
  JAVA_HOME="$(ls -d /tmp/dl/jdk-17* | head -1)"
  export JAVA_HOME
fi
exec "$GRADLE" --no-daemon assembleDebug "$@"
