#!/usr/bin/env bash
# CELLGUARD *test* build, signed with a throwaway QA key.
#
# This script exists so that a build can be installed and exercised without the
# production key. Its output lives in dist-qa/ and is never a release artifact:
# build-all.sh refuses anything that does not carry the official identity, and
# this script refuses to write into dist/.
#
# The QA key is generated on the fly when CELLGUARD_QA_KEYSTORE is not set. It is
# stored under ~/.cellguard-qa/ so that consecutive QA builds share an identity
# and can be updated in place.
set -euo pipefail
cd "$(dirname "$0")/.."

: "${ANDROID_HOME:=/workspace/android-sdk}"
: "${JAVA_HOME:=/usr/lib/jvm/java-21-openjdk-amd64}"
export ANDROID_HOME JAVA_HOME
GRADLE="${GRADLE:-/workspace/gradle-9.9.3/bin/gradle}"
OUT=dist-qa

die() { echo "ERROR: $*" >&2; exit 1; }

APKSIGNER=$(ls "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
ZIPALIGN=$(ls "$ANDROID_HOME"/build-tools/*/zipalign 2>/dev/null | sort -V | tail -1 || true)
[ -n "$APKSIGNER" ] && [ -x "$APKSIGNER" ] || die "apksigner not found"
[ -n "$ZIPALIGN" ] && [ -x "$ZIPALIGN" ] || die "zipalign not found"

QA_DIR=${CELLGUARD_QA_DIR:-$HOME/.cellguard-qa}
KEYSTORE=${CELLGUARD_QA_KEYSTORE:-$QA_DIR/qa.jks}
STORE_PASS=${CELLGUARD_QA_PASSWORD:-}
mkdir -p "$QA_DIR"
if [ ! -f "$KEYSTORE" ]; then
    [ -n "$STORE_PASS" ] || STORE_PASS=$(head -c 18 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 20)
    printf '%s\n' "$STORE_PASS" > "$QA_DIR/password"
    chmod 600 "$QA_DIR/password"
    "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" -storepass "$STORE_PASS" \
        -keypass "$STORE_PASS" -alias cellguard-qa -keyalg RSA -keysize 4096 \
        -validity 3650 -dname "CN=CELLGUARD QA, OU=Test, O=CELLGUARD, C=FR" >/dev/null 2>&1 ||
        die "could not create the QA keystore"
fi
[ -n "$STORE_PASS" ] || STORE_PASS=$(cat "$QA_DIR/password" 2>/dev/null || true)
[ -n "$STORE_PASS" ] || die "QA keystore password unknown"

echo "== Release build (unsigned) =="
"$GRADLE" :app:assembleRelease --no-daemon

APK=$(ls -t app/build/outputs/apk/release/app-release*.apk | head -1)
VERSION=$(sed -n 's/^[[:space:]]*versionName = "\([0-9.]*\)".*/\1/p' app/build.gradle.kts | head -1)
[ -n "$VERSION" ] || die "cannot read versionName"

mkdir -p "$OUT"
TARGET="$OUT/cellguard-${VERSION}-qa.apk"
"$ZIPALIGN" -f -p 4 "$APK" /tmp/cellguard-qa-aligned.apk
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass "pass:$STORE_PASS" --key-pass "pass:$STORE_PASS" \
    --ks-key-alias cellguard-qa --out "$TARGET" /tmp/cellguard-qa-aligned.apk
rm -f /tmp/cellguard-qa-aligned.apk "$TARGET.idsig"

"$APKSIGNER" verify --print-certs "$TARGET" | sed -n 's/^Signer #1 certificate \(DN\|SHA-256 digest\): /  \1: /p'

# A QA build must never be mistaken for a release, and must never land in dist/.
case "$TARGET" in
    dist/*) die "internal error: QA artifact in the production directory" ;;
esac
echo "QA artifact: $TARGET (not a release; do not publish as production)"
( cd "$OUT" && sha256sum "$(basename "$TARGET")" > SHA256SUMS && cat SHA256SUMS )
