#!/usr/bin/env bash
# Construction reproductible de l'APK debug + empreintes + manifeste de version.
# Usage : tools/build-apk.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

# Environnement Android (JAVA_HOME, ANDROID_HOME, PATH) si le fichier existe.
if [ -f "$HOME/orbit-env.sh" ]; then
  # shellcheck disable=SC1091
  source "$HOME/orbit-env.sh"
fi

BUILD_TOOLS="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
GRADLE_CMD="${GRADLE_CMD:-./gradlew}"

echo "== Compilation =="
$GRADLE_CMD :app:assembleDebug --console=plain

APK="app/build/outputs/apk/debug/app-debug.apk"
[ -f "$APK" ] || { echo "APK absent : $APK"; exit 1; }

echo "== Alignement et signature =="
"$BUILD_TOOLS/zipalign" -c 4 "$APK"
"$BUILD_TOOLS/apksigner" verify "$APK"

echo "== Copie dans dist/ =="
mkdir -p ../dist
cp "$APK" ../dist/ORBIT-Pedometer-debug.apk
cd ../dist
sha256sum ORBIT-Pedometer-debug.apk | tee ORBIT-Pedometer-debug.apk.sha256
sha256sum ORBIT-Pedometer-debug.apk > SHA256SUMS
sha256sum -c SHA256SUMS

VERSION_NAME="$(grep -oP 'versionName = "\K[^"]+' "$ROOT/app/build.gradle.kts")"
VERSION_CODE="$(grep -oP 'versionCode = \K[0-9]+' "$ROOT/app/build.gradle.kts")"
BYTES="$(stat -c%s ORBIT-Pedometer-debug.apk)"
SHA="$(cut -d' ' -f1 SHA256SUMS)"
BUILT_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

cat > MANIFESTE-VERSION.json <<JSON
{
  "nom": "ORBIT — Podomètre",
  "paquet": "com.orbit.pedometer.debug",
  "versionName": "$VERSION_NAME",
  "versionCode": $VERSION_CODE,
  "fichier": "ORBIT-Pedometer-debug.apk",
  "octets": $BYTES,
  "sha256": "$SHA",
  "signature": "debug, schéma v2, aligné 4 octets",
  "compile_le": "$BUILT_AT"
}
JSON

echo "== Terminé =="
cat MANIFESTE-VERSION.json
