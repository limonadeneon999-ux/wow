#!/usr/bin/env bash
# Vérifie qu'un APK livré est réellement installable (structure + signature).
# minSdk 26 : la signature v1 (JAR) n'est pas obligatoire, v2/v3 suffit.
set -u

APK="${1:-../dist/ORBIT-Pedometer-debug.apk}"

if [ ! -f "$APK" ]; then
  echo "ERREUR : fichier absent : $APK" >&2
  exit 1
fi

fail() { echo "ERREUR : $1" >&2; exit 1; }

python3 - "$APK" <<'PY' || exit 1
import sys, zipfile
path = sys.argv[1]
if not zipfile.is_zipfile(path):
    print("ERREUR : ce n'est pas une archive ZIP valide", file=sys.stderr)
    sys.exit(1)
with zipfile.ZipFile(path) as archive:
    names = set(archive.namelist())
    required = ["AndroidManifest.xml", "classes.dex"]
    missing = [name for name in required if name not in names]
    if missing:
        print("ERREUR : éléments manquants : " + ", ".join(missing), file=sys.stderr)
        sys.exit(1)
    v1 = [n for n in names if n.startswith("META-INF/") and n.endswith((".RSA", ".DSA", ".EC"))]
with open(path, "rb") as handle:
    blob = handle.read()
has_v2_block = b"APK Sig Block 42" in blob
if not v1 and not has_v2_block:
    print("ERREUR : aucune signature (ni v1, ni bloc v2/v3) détectée", file=sys.stderr)
    sys.exit(1)
scheme = "v1" if v1 else "bloc APK Signing Block (v2/v3)"
print("Archive OK : %d entrées, signature %s" % (len(names), scheme))
PY

SIZE=$(wc -c < "$APK" | tr -d ' ')
echo "Taille : $SIZE octets"
echo "SHA-256 : $(sha256sum "$APK" | cut -d' ' -f1)"

if command -v apksigner >/dev/null 2>&1; then
  apksigner verify --verbose "$APK" | head -5 || fail "apksigner refuse l'APK"
elif [ -n "${ANDROID_HOME:-}" ] && ls "$ANDROID_HOME"/build-tools/*/apksigner >/dev/null 2>&1; then
  APKSIGNER=$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
  "$APKSIGNER" verify --verbose "$APK" | head -5 || fail "apksigner refuse l'APK"
else
  echo "apksigner absent : vérification cryptographique non exécutée."
fi

echo "Vérification terminée."
