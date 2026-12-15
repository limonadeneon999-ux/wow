#!/usr/bin/env bash
# Reproducible CELLGUARD *production* build: tests, signed release APK, Magisk
# module, checksums.
#
# Nothing is copied into dist/ unless the APK carries the official signing
# identity. A build signed with any other key (including the QA key) is refused
# here: publishing it as a production artifact would make in-place updates
# impossible for every user who installed 1.0.1+.
set -euo pipefail
cd "$(dirname "$0")/.."

# Identity of the production key (1.0.1 and later). Not a secret: it is the
# certificate fingerprint, printed by apksigner and by the app's diagnostics.
OFFICIAL_SHA256="6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be"

: "${ANDROID_HOME:=/workspace/android-sdk}"
: "${JAVA_HOME:=/usr/lib/jvm/java-21-openjdk-amd64}"
export ANDROID_HOME JAVA_HOME
GRADLE="${GRADLE:-/workspace/gradle-9.9.3/bin/gradle}"

die() { echo "ERROR: $*" >&2; exit 1; }

# --- 1. signing material ----------------------------------------------------
if [ -f signing/keystore.properties ]; then
    # shellcheck disable=SC1091
    . signing/keystore.properties
fi
KEYSTORE=${CELLGUARD_KEYSTORE:-}
STORE_PASS=${CELLGUARD_KEYSTORE_PASSWORD:-}
ALIAS=${CELLGUARD_KEY_ALIAS:-}
KEY_PASS=${CELLGUARD_KEY_PASSWORD:-$STORE_PASS}

[ -n "$KEYSTORE" ] || die "CELLGUARD_KEYSTORE is not set (no signing material)"
[ -n "$STORE_PASS" ] || die "CELLGUARD_KEYSTORE_PASSWORD is not set"
[ -n "$ALIAS" ] || die "CELLGUARD_KEY_ALIAS is not set"
[ -n "$KEY_PASS" ] || die "CELLGUARD_KEY_PASSWORD is not set"
[ -f "$KEYSTORE" ] || die "keystore not found: $KEYSTORE"

APKSIGNER=$(ls "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
[ -n "$APKSIGNER" ] && [ -x "$APKSIGNER" ] || die "apksigner not found in $ANDROID_HOME/build-tools"

echo "== Unit tests =="
"$GRADLE" :app:testDebugUnitTest --no-daemon

echo "== Engine harness =="
( cd engine-tests && ./run.sh )

echo "== Release build =="
"$GRADLE" :app:assembleRelease --no-daemon

APK=$(ls -t app/build/outputs/apk/release/app-release*.apk 2>/dev/null | head -1)
[ -n "$APK" ] || die "no release APK was produced"
echo "APK: $APK"

# --- 2. the APK must be signed, and by the official key ---------------------
echo "== Signature =="
set +e
VERIFY=$(tools/verify-apk.sh "$APK")
RC=$?
set -e
printf '%s\n' "$VERIFY"
case "$RC" in
    0) : ;;
    2) die "$(basename "$APK") is not signed, or its signature is broken" ;;
    *) die "refusing to publish: the APK is signed with an unofficial identity.
  expected: $OFFICIAL_SHA256
  found:    $(printf '%s\n' "$VERIFY" | sed -n 's/^CERT_SHA256=//p')
Nothing was copied into dist/. Use tools/build-qa.sh for a test build." ;;
esac
CERT_SHA=$(printf '%s\n' "$VERIFY" | sed -n 's/^CERT_SHA256=//p')

# --- 3. the embedded module must be the module that ships -------------------
echo "== Embedded module =="
STANDALONE=app/build/outputs/module/cellguard-module.zip
[ -f "$STANDALONE" ] || die "module zip was not produced: $STANDALONE"
# python3, not `unzip`: the build host may not ship unzip (and an empty stream
# would make every APK look like it embeds nothing).
EMBEDDED_SHA=$(python3 - "$APK" <<'PYEMB'
import hashlib, sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    try:
        data = z.read("assets/cellguard-module.zip")
    except KeyError:
        sys.exit(0)
print(hashlib.sha256(data).hexdigest())
PYEMB
)
STANDALONE_SHA=$(sha256sum "$STANDALONE" | cut -d' ' -f1)
[ -n "$EMBEDDED_SHA" ] || die "the APK does not embed assets/cellguard-module.zip"
[ "$EMBEDDED_SHA" = "$STANDALONE_SHA" ] ||
    die "the embedded module differs from the standalone zip
  embedded:   $EMBEDDED_SHA
  standalone: $STANDALONE_SHA"

# --- 4. publish, then checksum what was actually written --------------------
echo "== Publish =="
mkdir -p dist
VERSION=$(sed -n 's/^[[:space:]]*versionName = "\([0-9.]*\)".*/\1/p' app/build.gradle.kts | head -1)
case "$VERSION" in
    ''|*[!0-9.]*) die "cannot read versionName from app/build.gradle.kts" ;;
esac
TARGET="dist/cellguard-${VERSION}.apk"
cp "$APK" "$TARGET"
cp "$STANDALONE" dist/cellguard-module.zip
# An artifact must never be published under a QA name from this script.
case "$TARGET" in
    *-qa*) die "internal error: QA name in a production path" ;;
esac

echo "== Checksums =="
( cd dist && sha256sum "$(basename "$TARGET")" cellguard-module.zip > SHA256SUMS && cat SHA256SUMS )

echo
echo "Published: $TARGET (identity $CERT_SHA)"
