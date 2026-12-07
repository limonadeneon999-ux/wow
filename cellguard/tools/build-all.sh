#!/usr/bin/env bash
# Reproducible CELLGUARD build: tests, release APK, Magisk module, checksums.
set -euo pipefail
cd "$(dirname "$0")/.."

: "${ANDROID_HOME:=/workspace/android-sdk}"
export ANDROID_HOME
GRADLE="${GRADLE:-/workspace/gradle-9.9.3/bin/gradle}"

echo "== Unit tests =="
"$GRADLE" :app:testDebugUnitTest --no-daemon

echo "== Engine harness =="
( cd engine-tests && ./run.sh )

echo "== Release build =="
"$GRADLE" :app:assembleRelease :app:collectDist --no-daemon

echo "== Checksums =="
( cd dist && sha256sum cellguard-1.0.0.apk cellguard-module.zip > SHA256SUMS && cat SHA256SUMS )
