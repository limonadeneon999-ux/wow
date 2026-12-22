#!/usr/bin/env python3
"""Interroge OSV (base publique de vulnérabilités) pour les dépendances Maven.

Les coordonnées viennent de Gradle : ce qui est scanné est exactement ce qui est
embarqué dans l'APK release. Code de sortie 1 dès qu'une vulnérabilité connue
touche une version utilisée, pour bloquer la CI.
"""
import json
import re
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
API = "https://api.osv.dev/v1"
LIGNE = re.compile(r"[-+\\| ]+([A-Za-z0-9_.\-]+):([A-Za-z0-9_.\-]+):([^\s(]+)(?:\s*->\s*([^\s(]+))?")


def coordonnees(classpath: str) -> list[tuple[str, str, str]]:
    """Modules résolus (group, artefact, version finale), sans doublon."""
    vus = {}
    for ligne in classpath.splitlines():
        m = LIGNE.match(ligne)
        if not m:
            continue
        groupe, artefact, version, resolue = m.groups()
        if groupe in ("project", "Project"):
            continue
        vus[(groupe, artefact)] = resolue or version
    return sorted((g, a, v) for (g, a), v in vus.items())


def poster(chemin: str, charge: dict) -> dict:
    requete = urllib.request.Request(
        f"{API}/{chemin}",
        data=json.dumps(charge).encode(),
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(requete, timeout=60) as reponse:
        return json.loads(reponse.read())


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
    paquets = coordonnees(classpath)
    print(f"{len(paquets)} modules à vérifier auprès d'OSV")
    trouves = []
    for debut in range(0, len(paquets), 100):
        lot = paquets[debut : debut + 100]
        charge = {
            "queries": [
                {"package": {"name": f"{g}:{a}", "ecosystem": "Maven"}, "version": v} for g, a, v in lot
            ]
        }
        try:
            reponse = poster("querybatch", charge)
        except urllib.error.URLError as erreur:
            print(f"OSV injoignable : {erreur}", file=sys.stderr)
            return 2
        for (groupe, artefact, version), resultat in zip(lot, reponse.get("results", [])):
            for vuln in resultat.get("vulns", []) or []:
                trouves.append((f"{groupe}:{artefact}:{version}", vuln.get("id"), vuln.get("modified", "")))
    if not trouves:
        print("Aucune vulnérabilité connue d'OSV sur le classpath release.")
        return 0
    print(f"\n{len(trouves)} vulnérabilité(s) connue(s) :", file=sys.stderr)
    for module, identifiant, _ in trouves:
        print(f"  - {module} → {identifiant} (https://osv.dev/vulnerability/{identifiant})", file=sys.stderr)
    print("\nMettre à jour la dépendance concernée ou documenter l'exception justifiée.", file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())
