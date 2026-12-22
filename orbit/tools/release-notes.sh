#!/usr/bin/env bash
# Régénère docs/HISTORIQUE-VERSIONS.md depuis l'historique Git réel du dossier orbit/.
# Usage : tools/release-notes.sh [nombre_de_commits]
set -eu
racine="$(cd "$(dirname "$0")/.." && pwd)"
profondeur="${1:-400}"
git -C "$racine" log --no-merges --pretty=format:'%h%x09%ad%x09%s' --date=short -n "$profondeur" -- . |
  python3 "$racine/tools/release-notes.py"
