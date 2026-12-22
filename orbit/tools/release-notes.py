#!/usr/bin/env python3
"""Écrit docs/HISTORIQUE-VERSIONS.md depuis `git log` (entrée sur stdin).

Chaque version livrée (sujet « ORBIT x.y.z ») ouvre une section ; les autres
commits ORBIT sont rattachés à la version qui les suit dans l'historique.
"""
import re
import sys
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
SORTIE = RACINE / "docs" / "HISTORIQUE-VERSIONS.md"
MOTIF = re.compile(r"ORBIT (\d+\.\d+\.\d+)")


def main() -> int:
    versions: list[tuple[str, list[str]]] = []
    anterieurs: list[str] = []
    for ligne in sys.stdin.read().splitlines():
        if not ligne.strip():
            continue
        sha, date, sujet = ligne.split("\t", 2)
        if sujet.lower().startswith(("mémo", "memo")):
            continue
        entree = f"- {sujet} (`{sha}`, {date})"
        correspondance = MOTIF.search(sujet)
        if correspondance:
            version = correspondance.group(1)
            if versions and versions[-1][0] == version:
                versions[-1][1].append(entree)
            else:
                versions.append((version, [entree]))
        elif versions:
            versions[-1][1].append(entree)
        else:
            anterieurs.append(entree)

    lignes = [
        "# Historique des versions d'ORBIT",
        "",
        "Document généré par `tools/release-notes.sh` depuis l'historique Git du",
        "dossier `orbit/` ; ne pas éditer à la main.",
        "",
    ]
    for version, entrees in versions:
        lignes += [f"## ORBIT {version}", ""] + entrees + [""]
    if anterieurs:
        lignes += ["## Commits antérieurs au premier numéro de version", ""] + anterieurs + [""]
    SORTIE.write_text("\n".join(lignes))
    print(f"Écrit {SORTIE} ({len(versions)} versions)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
