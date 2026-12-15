#!/usr/bin/env bash
# The JVM checks over the pure core: no Android SDK, no emulator, no network.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=${TMPDIR:-/tmp}/hunar-harness
YAML=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches" -name 'snakeyaml-2.2.jar' 2>/dev/null | head -1)
if [ -z "$YAML" ]; then
  echo "snakeyaml-2.2.jar is not in the Gradle cache yet; run ./gradlew assembleDebug once." >&2
  exit 1
fi
JAVAC=javac
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then JAVAC="$JAVA_HOME/bin/javac"; fi
JAVA=java
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then JAVA="$JAVA_HOME/bin/java"; fi
rm -rf "$OUT" && mkdir -p "$OUT"
"$JAVAC" -nowarn -d "$OUT" -cp "$YAML" \
  $(find app/src/main/java/com/hunar/agent/core -name '*.java') jvmtest/Harness.java
"$JAVA" -cp "$OUT:$YAML" com.hunar.agent.jvmtest.Harness
