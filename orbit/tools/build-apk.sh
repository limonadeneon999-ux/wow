#!/usr/bin/env bash
# Construit ORBIT, vérifie l'APK et écrit son empreinte.
# Usage : tools/build-apk.sh [debug|release]
set -euo pipefail
cd "$(dirname "$0")/.."

VARIANT="${1:-debug}"
OUT_DIR="../dist"
RESULTS="app/build/test-results/testDebugUnitTest"
mkdir -p "$OUT_DIR"

./gradlew :app:testDebugUnitTest --console=plain

TESTS=$(grep -ho 'tests="[0-9]*"' "$RESULTS"/TEST-*.xml | tr -dc '0-9\n' | awk '{n+=$1} END {print n+0}')
FAILS=$(grep -ho 'failures="[0-9]*" errors="[0-9]*"' "$RESULTS"/TEST-*.xml |
  tr -dc '0-9 ' | awk '{n+=$1+$2} END {print n+0}')

./gradlew ":app:assemble${VARIANT^}" --console=plain

APK=$(ls "app/build/outputs/apk/${VARIANT}"/*.apk | head -1)
DEST="${OUT_DIR}/ORBIT-Pedometer-${VARIANT}.apk"
cp "$APK" "$DEST"

SHA=$(sha256sum "$DEST" | cut -d' ' -f1)
SIZE=$(stat -c%s "$DEST")
VERSION=$(grep -o 'versionName = "[^"]*"' app/build.gradle.kts | cut -d'"' -f2)
CODE=$(grep -o 'versionCode = [0-9]*' app/build.gradle.kts | tr -dc '0-9')

echo "APK    : $DEST"
echo "Taille : $SIZE octets"
echo "SHA256 : $SHA"
echo "Tests  : $TESTS, $FAILS échec(s)"

cat > "${OUT_DIR}/MANIFESTE-${VARIANT}.md" <<MANIFESTE
# Manifeste de livraison — ORBIT ($VARIANT)

- Fichier : \`$(basename "$DEST")\`
- Taille : $SIZE octets
- SHA-256 : \`$SHA\`
- Version : $VERSION (versionCode $CODE)
- Construit le : $(date -u +"%Y-%m-%dT%H:%M:%SZ") (UTC)
- Tests unitaires : $TESTS, $FAILS échec(s)
- Rapport : \`app/build/reports/tests/testDebugUnitTest/index.html\`

Vérifier l'empreinte avant installation :

\`\`\`
sha256sum ORBIT-Pedometer-$VARIANT.apk
\`\`\`
MANIFESTE
echo "Manifeste : ${OUT_DIR}/MANIFESTE-${VARIANT}.md"
