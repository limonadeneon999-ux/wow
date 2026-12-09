#!/usr/bin/env bash
# Reproducible CELLGUARD build: tests, release APK, Magisk module, checksums.
set -euo pipefail
cd "$(dirname "$0")/.."

: "${ANDROID_HOME:=/workspace/android-sdk}"
: "${JAVA_HOME:=/usr/lib/jvm/java-21-openjdk-amd64}"
export ANDROID_HOME JAVA_HOME
GRADLE="${GRADLE:-/workspace/gradle-9.9.3/bin/gradle}"

# Signing material is never committed: it comes from the environment or from a
# git-ignored signing/keystore.properties. Refuse to build an unsigned release.
if [ -z "${CELLGUARD_KEYSTORE:-}" ] && [ ! -f signing/keystore.properties ]; then
    echo "ERROR: no signing material." >&2
    echo "Set CELLGUARD_KEYSTORE, CELLGUARD_KEYSTORE_PASSWORD, CELLGUARD_KEY_ALIAS" >&2
    echo "(and CELLGUARD_KEY_PASSWORD) or create signing/keystore.properties." >&2
    exit 1
fi

echo "== Unit tests =="
"$GRADLE" :app:testDebugUnitTest --no-daemon

echo "== Engine harness =="
( cd engine-tests && ./run.sh )

echo "== Release build =="
"$GRADLE" :app:assembleRelease :app:collectDist --no-daemon

echo "== Signature =="
APK=$(ls -t dist/cellguard-*.apk | head -1)
APKSIGNER=$(ls "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | head -1)
if [ -n "$APKSIGNER" ]; then
    "$APKSIGNER" verify --print-certs "$APK" | grep -E "Signer #1 certificate (DN|SHA-256)"
else
    echo "apksigner not found, skipping signature report" >&2
fi

echo "== Checksums =="
( cd dist && sha256sum "$(basename "$APK")" cellguard-module.zip > SHA256SUMS && cat SHA256SUMS )
