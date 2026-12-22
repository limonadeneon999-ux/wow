#!/usr/bin/env python3
"""Convertit les captures produites par ScreenshotTest en WebP pour la documentation.

Les PNG restent dans app/build/screenshots ; seuls les WebP compressés entrent
dans docs/captures, pour ne pas alourdir le dépôt.
"""
import sys
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parent.parent
SOURCE = RACINE / "app" / "build" / "screenshots"
CIBLE = RACINE / "docs" / "captures"


def main() -> int:
    if not SOURCE.is_dir():
        print(f"Captures absentes ({SOURCE}) : lancer ScreenshotTest d'abord.", file=sys.stderr)
        return 1
    CIBLE.mkdir(parents=True, exist_ok=True)
    total = 0
    for png in sorted(SOURCE.glob("*.png")):
        image = Image.open(png).convert("RGB")
        image = image.resize((image.width // 2, image.height // 2), Image.LANCZOS)
        cible = CIBLE / f"{png.stem}.webp"
        image.save(cible, "WEBP", quality=88, method=6)
        total += 1
        print(f"{cible.relative_to(RACINE)} ({cible.stat().st_size // 1024} Ko)")
    print(f"{total} capture(s) converties.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
