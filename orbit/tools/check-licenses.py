#!/usr/bin/env python3
"""Vérifie que chaque dépendance du classpath release a une licence connue.

La liste des modules vient de Gradle, pas d'une liste écrite à la main : un
nouveau module non déclaré dans docs/licenses/tiers.json fait échouer le script.
"""
import json
import re
import subprocess
import sys
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
REGLES = RACINE / "docs" / "licenses" / "tiers.json"

COORD = re.compile(r"[-+\\| ]+([A-Za-z0-9_.\-]+):([A-Za-z0-9_.\-]+)(?::([^\s(]+))?")


def modules(classpath: str) -> list[tuple[str, str]]:
    vus = set()
    for ligne in classpath.splitlines():
        m = COORD.match(ligne)
        if not m:
            continue
        groupe, artefact = m.group(1), m.group(2)
        if groupe in ("project", "Project"):
            continue
        vus.add((groupe, artefact))
    return sorted(vus)


def main() -> int:
    if len(sys.argv) > 1:
        classpath = Path(sys.argv[1]).read_text()
    else:
        classpath = subprocess.run(
            ["./gradlew", ":app:dependencies", "--configuration", "releaseRuntimeClasspath", "--console=plain"],
            cwd=RACINE,
            capture_output=True,
            text=True,
            check=True,
        ).stdout
    regles = json.loads(REGLES.read_text())["regles"]
    inconnus = []
    licences = {}
    for groupe, artefact in modules(classpath):
        cle = f"{groupe}:{artefact}"
        regle = next((r for r in regles if cle.startswith(r["prefixe"])), None)
        if regle is None:
            inconnus.append(cle)
        else:
            licences.setdefault(regle["licence"], 0)
            licences[regle["licence"]] += 1
    for licence, nombre in sorted(licences.items()):
        print(f"{licence:16} {nombre:4} modules")
    if inconnus:
        print("\nModules sans licence déclarée :", file=sys.stderr)
        for cle in inconnus:
            print(f"  - {cle}", file=sys.stderr)
        print(
            "\nAjouter la licence vérifiée dans docs/licenses/tiers.json avant de fusionner.",
            file=sys.stderr,
        )
        return 1
    print("\nToutes les dépendances release ont une licence déclarée.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
