#!/usr/bin/env bash
# Construit le zip installable du module de police.
# Le zip doit avoir module.prop À LA RACINE, puis system/ et customize.sh.
#
# Usage : ./build.sh [nom-de-sortie.zip]

set -uo pipefail
cd "$(dirname "$0")" || exit 1

OUT="${1:-../font-nothingos.zip}"

COUNT=$(find system/fonts -type f \( -name '*.ttf' -o -name '*.otf' \) 2>/dev/null | wc -l | tr -d ' ')
if [ "$COUNT" -eq 0 ]; then
  echo "Erreur: aucun fichier .ttf/.otf dans system/fonts/." >&2
  echo "Copie tes polices en conservant les noms de fichiers du système (voir README.md §2)." >&2
  exit 1
fi

if [ -f system/etc/fonts.xml ]; then
  echo "ATTENTION: system/etc/fonts.xml est présent — risque de bootloop accru."
  printf 'Continuer ? [oui/non] '
  read -r ANSWER
  [ "$ANSWER" = "oui" ] || { echo "Annulé."; exit 1; }
fi

rm -f "$OUT"

if command -v zip >/dev/null 2>&1; then
  zip -r -X "$OUT" module.prop customize.sh system \
    -x '*.DS_Store' -x '*/.gitkeep' >/dev/null || { echo "Erreur: zip a échoué" >&2; exit 1; }
elif command -v python3 >/dev/null 2>&1; then
  python3 - "$OUT" <<'PY' || { echo "Erreur: création du zip impossible" >&2; exit 1; }
import pathlib, sys, zipfile
out = pathlib.Path(sys.argv[1])
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    z.write("module.prop", "module.prop")
    z.write("customize.sh", "customize.sh")
    for p in sorted(pathlib.Path("system").rglob("*")):
        if p.is_file() and p.name not in {".gitkeep", ".DS_Store"}:
            z.write(p, p.as_posix())
PY
else
  echo "Erreur: ni 'zip' ni 'python3' disponibles" >&2
  exit 1
fi

echo "Module construit : $OUT"
echo "Contenu :"
if command -v unzip >/dev/null 2>&1; then
  unzip -l "$OUT" | sed 's/^/  /'
else
  python3 -c "import sys,zipfile; [print('  '+i.filename, i.file_size) for i in zipfile.ZipFile(sys.argv[1]).infolist()]" "$OUT"
fi
echo
echo "Installation : Magisk > Modules > Installer depuis le stockage > ce zip, puis redémarrer."
