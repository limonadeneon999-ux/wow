#!/usr/bin/env python3
"""Generate every VOID icon from a single vector description.

The mark is a crescent: a luminous ring with a bite taken out of it, plus a
dot falling into the gap. It reads as a void at 16 px and as a product mark at
1024 px. Everything is rendered at 4x and downsampled, so edges stay clean.

Run: python3 VOID/Scripts/generate-icons.py
"""

from __future__ import annotations

import os
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCALE = 4

VIOLET = (139, 124, 255)
CYAN = (91, 225, 255)
TILE_TOP = (22, 22, 30)
TILE_BOTTOM = (5, 5, 10)


def vertical_gradient(size: int, top: tuple[int, int, int], bottom: tuple[int, int, int]) -> Image.Image:
    gradient = Image.new("RGB", (1, size))
    for y in range(size):
        t = y / max(1, size - 1)
        gradient.putpixel(
            (0, y),
            tuple(round(top[i] + (bottom[i] - top[i]) * t) for i in range(3)),
        )
    return gradient.resize((size, size))


def radial_glow(size: int, color: tuple[int, int, int], radius: float, center: tuple[float, float]) -> Image.Image:
    glow = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(glow)
    steps = 24
    for step in range(steps, 0, -1):
        r = radius * step / steps
        alpha = int(120 * (1 - step / steps) ** 1.6)
        draw.ellipse(
            [center[0] - r, center[1] - r, center[0] + r, center[1] + r],
            fill=alpha,
        )
    glow = glow.filter(ImageFilter.GaussianBlur(size * 0.05))
    layer = Image.new("RGB", (size, size), color)
    return layer, glow


def rounded_mask(size: int, radius_ratio: float) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, size - 1, size - 1], radius=int(size * radius_ratio), fill=255
    )
    return mask


def crescent(size: int, thickness: float = 0.21) -> Image.Image:
    """Return an RGBA crescent + dot glyph filling the canvas."""
    glyph = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    outer_r = size * 0.34
    inner_r = outer_r - size * thickness * 0.55
    cx, cy = size / 2, size / 2
    offset = size * 0.09

    ring_mask = Image.new("L", (size, size), 0)
    ring_draw = ImageDraw.Draw(ring_mask)
    ring_draw.ellipse([cx - outer_r, cy - outer_r, cx + outer_r, cy + outer_r], fill=255)
    ring_draw.ellipse(
        [cx - inner_r + offset, cy - inner_r - offset, cx + inner_r + offset, cy + inner_r - offset],
        fill=0,
    )

    gradient = vertical_gradient(size, VIOLET, CYAN)
    glyph.paste(gradient, (0, 0), ring_mask)

    dot_r = size * 0.045
    dot_x, dot_y = cx + outer_r * 0.55, cy - outer_r * 0.62
    dot_mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(dot_mask).ellipse([dot_x - dot_r, dot_y - dot_r, dot_x + dot_r, dot_y + dot_r], fill=255)
    glyph.paste(Image.new("RGBA", (size, size), CYAN + (255,)), (0, 0), dot_mask)

    return glyph


def app_icon(size: int) -> Image.Image:
    canvas = size * SCALE
    tile_size = int(canvas * 0.82)
    pad = (canvas - tile_size) // 2

    tile = vertical_gradient(tile_size, TILE_TOP, TILE_BOTTOM).convert("RGBA")
    glow_layer, glow_alpha = radial_glow(
        tile_size, VIOLET, tile_size * 0.62, (tile_size * 0.42, tile_size * 0.62)
    )
    tile = Image.composite(glow_layer, tile, glow_alpha.point(lambda v: int(v * 0.55)))

    tile_mask = rounded_mask(tile_size, 0.225)
    tile.putalpha(tile_mask)

    glyph = crescent(int(tile_size * 0.92))
    tile.alpha_composite(glyph, (int(tile_size * 0.04), int(tile_size * 0.04)))

    canvas_image = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    canvas_image.alpha_composite(tile, (pad, pad))
    return canvas_image.resize((size, size), Image.LANCZOS)


def glyph_icon(size: int, color: tuple[int, int, int] = (0, 0, 0)) -> Image.Image:
    """Monochrome template glyph for the Safari toolbar."""
    canvas = size * SCALE
    glyph = crescent(canvas)
    solid = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    alpha = glyph.split()[-1]
    solid.paste(Image.new("RGBA", (canvas, canvas), color + (255,)), (0, 0), alpha)
    return solid.resize((size, size), Image.LANCZOS)


def write(image: Image.Image, *parts: str) -> None:
    path = os.path.join(ROOT, *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    image.save(path, "PNG")
    print("wrote", os.path.relpath(path, ROOT))


def main() -> None:
    app_dir = ("Resources", "Assets.xcassets", "AppIcon.appiconset")
    for size in (16, 32, 64, 128, 256, 512, 1024):
        write(app_icon(size), *app_dir, f"icon_{size}.png")

    extension_images = ("SafariExtension", "Resources", "images")
    for size in (48, 64, 96, 128, 256, 512):
        write(app_icon(size), *extension_images, f"icon-{size}.png")
    for size in (16, 19, 32, 38):
        write(glyph_icon(size), *extension_images, f"toolbar-{size}.png")

    write(app_icon(1024), "Documentation", "assets", "void-icon-1024.png")


if __name__ == "__main__":
    main()
