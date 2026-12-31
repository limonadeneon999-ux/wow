#!/usr/bin/env python3
"""Génère les fonds d'écran Nothing-style pour Pixel 8 Pro (1344x2992).

Palette imposée :
  #000000 noir AMOLED | #141517 anthracite | #1E2022 cartes | #FFFFFF texte | #D71921 rouge accent

Usage :
  pip install pillow
  python3 gen_wallpapers.py            # écrit les PNG dans ce dossier
  python3 gen_wallpapers.py --scale 2  # rendu supersamplé (plus lent, bords plus doux)

Les images sont déterministes (graine fixe) : relancer le script redonne les mêmes fichiers.
"""

from __future__ import annotations

import argparse
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

W, H = 1344, 2992  # Pixel 8 Pro

BLACK = (0x00, 0x00, 0x00)
ANTHRACITE = (0x14, 0x15, 0x17)
CARD = (0x1E, 0x20, 0x22)
WHITE = (0xFF, 0xFF, 0xFF)
RED = (0xD7, 0x19, 0x21)

OUT = Path(__file__).parent


def _lerp(a: tuple[int, int, int], b: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))  # type: ignore[return-value]


def dot_matrix(img: Image.Image, pitch: int, radius: float, color: tuple[int, int, int], alpha: int, scale: int = 1) -> None:
    """Grille de points façon NDot, composée via un masque pour préserver le noir pur."""
    mask = Image.new("L", img.size, 0)
    d = ImageDraw.Draw(mask)
    r = radius * scale
    step = pitch * scale
    for y in range(0, img.size[1] + step, step):
        for x in range(0, img.size[0] + step, step):
            d.ellipse((x - r, y - r, x + r, y + r), fill=alpha)
    img.paste(Image.composite(Image.new("RGB", img.size, color), img, mask), (0, 0))


def add_glow(img: Image.Image, center: tuple[int, int], radius: int, color: tuple[int, int, int], strength: float) -> None:
    """Halo radial doux, additif, sans jamais dépasser le blanc."""
    w, h = img.size
    mask = Image.new("L", (w, h), 0)
    md = ImageDraw.Draw(mask)
    steps = 40
    for i in range(steps, 0, -1):
        t = i / steps
        rr = radius * t
        md.ellipse(
            (center[0] - rr, center[1] - rr, center[0] + rr, center[1] + rr),
            fill=round(255 * (1 - t) ** 2 * strength),
        )
    mask = mask.filter(ImageFilter.GaussianBlur(radius // 3))
    img.paste(Image.composite(Image.new("RGB", (w, h), color), img, mask), (0, 0))


def add_grain(img: Image.Image, sigma: float = 3.0, strength: float = 0.05) -> None:
    noise = Image.effect_noise(img.size, sigma).convert("RGB")
    img.paste(Image.blend(img, noise, strength), (0, 0))


def vignette(img: Image.Image, strength: float = 0.55) -> None:
    w, h = img.size
    mask = Image.new("L", (w, h), 0)
    md = ImageDraw.Draw(mask)
    md.ellipse((-w * 0.25, -h * 0.15, w * 1.25, h * 1.15), fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(w // 5))
    img.paste(Image.composite(img, Image.new("RGB", (w, h), BLACK), mask), (0, 0))
    if strength < 1:
        img.paste(Image.blend(Image.new("RGB", (w, h), BLACK), img, strength), (0, 0))


def hairline_grid(img: Image.Image, pitch: int, color: tuple[int, int, int], alpha: int) -> None:
    mask = Image.new("L", img.size, 0)
    d = ImageDraw.Draw(mask)
    for x in range(0, img.size[0], pitch):
        d.line((x, 0, x, img.size[1]), fill=alpha)
    for y in range(0, img.size[1], pitch):
        d.line((0, y, img.size[0], y), fill=alpha)
    img.paste(Image.composite(Image.new("RGB", img.size, color), img, mask), (0, 0))


def save(img: Image.Image, name: str) -> None:
    path = OUT / name
    img.save(path, "PNG", optimize=True)
    print(f"  {name:38s} {path.stat().st_size / 1024:7.1f} Ko")


def build(scale: int) -> None:
    size = (W * scale, H * scale)
    print(f"Rendu {W}x{H} (supersampling x{scale})")

    # 1. Noir AMOLED pur + matrice de points discrète. Zones noires = 0,0,0 exact.
    img = Image.new("RGB", size, BLACK)
    dot_matrix(img, pitch=34, radius=1.15, color=ANTHRACITE, alpha=255, scale=scale)
    add_glow(img, (size[0] // 2, int(size[1] * 0.28)), int(size[0] * 0.9), (0x0A, 0x0A, 0x0C), 0.85)
    if scale > 1:
        img = img.resize((W, H), Image.LANCZOS)
    save(img, "nothing-01-black-dotmatrix.png")

    # 2. Anthracite + grille hairline + halo haut-gauche.
    img = Image.new("RGB", size, ANTHRACITE)
    hairline_grid(img, pitch=56, color=(0x23, 0x26, 0x2A), alpha=170)
    add_glow(img, (int(size[0] * 0.22), int(size[1] * 0.12)), int(size[0] * 1.1), (0x2A, 0x2D, 0x31), 0.8)
    add_glow(img, (int(size[0] * 0.9), int(size[1] * 0.92)), int(size[0] * 0.8), (0x0C, 0x0C, 0x0E), 0.9)
    vignette(img, 0.75)
    if scale > 1:
        img = img.resize((W, H), Image.LANCZOS)
    add_grain(img, 3.0, 0.04)
    save(img, "nothing-02-anthracite-matrix.png")

    # 3. Verre dépoli : nappes floutées + grain + points très discrets.
    img = Image.new("RGB", size, (0x0B, 0x0C, 0x0D))
    blobs = [
        (0.20, 0.18, 0.75, (0x2C, 0x2F, 0x33), 1.0),
        (0.85, 0.34, 0.65, (0x33, 0x36, 0x3A), 0.7),
        (0.55, 0.72, 0.85, (0x10, 0x11, 0x13), 1.0),
        (0.12, 0.88, 0.55, (0x2A, 0x2C, 0x30), 0.6),
    ]
    for cx, cy, rad, col, stg in blobs:
        add_glow(img, (int(size[0] * cx), int(size[1] * cy)), int(size[0] * rad), col, stg)
    img = img.filter(ImageFilter.GaussianBlur(size[0] // 22))
    dot_matrix(img, pitch=30, radius=1.0, color=WHITE, alpha=16, scale=1)
    vignette(img, 0.7)
    if scale > 1:
        img = img.resize((W, H), Image.LANCZOS)
    add_grain(img, 4.5, 0.06)
    save(img, "nothing-03-frosted-glass.png")

    # 4. Lock screen : motif NDot circulaire + un seul point rouge (accent unique).
    img = Image.new("RGB", size, BLACK)
    layer = Image.new("RGB", size, BLACK)
    d = ImageDraw.Draw(layer)
    cx, cy = int(size[0] * 0.5), int(size[1] * 0.66)
    for ring, (rad, pitch, dot_r, col) in enumerate(
        [(0.30, 26, 1.8, (0x2A, 0x2D, 0x30)), (0.42, 30, 1.3, CARD), (0.54, 34, 1.0, (0x16, 0x17, 0x19))]
    ):
        r_px = size[0] * rad
        count = max(12, int(2 * math.pi * r_px / (pitch * scale)))
        for i in range(count):
            a = 2 * math.pi * i / count
            x = cx + r_px * math.cos(a)
            y = cy + r_px * math.sin(a)
            rr = dot_r * scale
            d.ellipse((x - rr, y - rr, x + rr, y + rr), fill=col)
    img.paste(layer, (0, 0))
    add_glow(img, (int(size[0] * 0.5), int(size[1] * 0.66)), int(size[0] * 0.55), (0x08, 0x08, 0x09), 0.9)
    red_x, red_y = int(size[0] * 0.5), int(size[1] * 0.66) - int(size[0] * 0.30)
    dr = 7 * scale
    d2 = ImageDraw.Draw(img)
    d2.ellipse((red_x - dr, red_y - dr, red_x + dr, red_y + dr), fill=RED)
    if scale > 1:
        img = img.resize((W, H), Image.LANCZOS)
    save(img, "nothing-04-lockscreen-rings.png")

    # 5. Matrice dense + filet rouge vertical : variante « accent » pour l'écran d'accueil.
    img = Image.new("RGB", size, BLACK)
    dot_matrix(img, pitch=22, radius=0.9, color=(0x16, 0x17, 0x19), alpha=255, scale=scale)
    add_glow(img, (int(size[0] * 0.5), int(size[1] * 0.05)), int(size[0] * 0.7), (0x0A, 0x0A, 0x0B), 0.9)
    if scale > 1:
        img = img.resize((W, H), Image.LANCZOS)
    d3 = ImageDraw.Draw(img)
    x = int(W * 0.5) - 1
    d3.rectangle((x, int(H * 0.06), x + 2, int(H * 0.06) + int(H * 0.10)), fill=RED)
    save(img, "nothing-05-black-dense-red-accent.png")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--scale", type=int, default=2, choices=[1, 2, 3])
    build(ap.parse_args().scale)


if __name__ == "__main__":
    random.seed(0)
    main()
