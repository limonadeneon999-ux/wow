#!/usr/bin/env bash
# Check that an APK carries the official CELLGUARD signing identity.
#
# usage: verify-apk.sh <apk>
# exit 0: signed with the official key
# exit 2: unsigned, or the signature is broken
# exit 3: signed, but with another identity (a QA build, for example)
set -uo pipefail

OFFICIAL_SHA256="6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be"
: "${ANDROID_HOME:=/workspace/android-sdk}"
APK=${1:-}
[ -n "$APK" ] && [ -f "$APK" ] || { echo "ERROR: no such APK: ${APK:-<none>}" >&2; exit 1; }

APKSIGNER=$(ls "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
[ -n "$APKSIGNER" ] && [ -x "$APKSIGNER" ] || { echo "ERROR: apksigner not found" >&2; exit 1; }

if ! OUT=$("$APKSIGNER" verify --print-certs "$APK" 2>&1); then
    echo "SIGNED=no"
    printf '%s\n' "$OUT" >&2
    exit 2
fi

# apksigner 36 prints "Signer #1 certificate ...", 37 prints "V2 Signer:
# certificate ...": both are accepted, the first signer wins.
CERT_SHA=$(printf '%s\n' "$OUT" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1 | tr 'A-F' 'a-f')
CERT_DN=$(printf '%s\n' "$OUT" | sed -n 's/.*certificate DN: //p' | head -1)
[ -n "$CERT_SHA" ] || { echo "SIGNED=no"; exit 2; }

echo "SIGNED=yes"
echo "CERT_DN=$CERT_DN"
echo "CERT_SHA256=$CERT_SHA"
if [ "$CERT_SHA" = "$OFFICIAL_SHA256" ]; then
    echo "IDENTITY=official"
    exit 0
fi
echo "IDENTITY=other"
echo "OFFICIAL_SHA256=$OFFICIAL_SHA256"
exit 3
