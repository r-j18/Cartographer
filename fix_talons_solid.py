#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

RAW_DIR = Path("raw_parts/_backup_talons")
FALLBACK_DIR = Path("raw_parts")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)

IVORY = np.array([247, 242, 231], dtype=np.uint8)
TARGETS = [
    "owl_talons_3q_r_a.png",
    "owl_talons_3q_r_b.png",
    "owl_talons_front_a.png",
]


def clean_talon_solid(src: Path) -> Image.Image:
    arr = np.array(Image.open(src).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape
    rgb = arr[:, :, :3].astype(np.float32)

    # Outer border flood-fill on near-neutral background
    border = np.concatenate([arr[0, :, :3], arr[-1, :, :3], arr[:, 0, :3], arr[:, -1, :3]], axis=0)
    bg = np.median(border.astype(np.float32), axis=0)
    dist = np.linalg.norm(rgb - bg, axis=2)

    visited = np.zeros((h, w), dtype=bool)
    outside = np.zeros((h, w), dtype=bool)
    stack = [
        *((0, x) for x in range(w) if dist[0, x] <= 28),
        *((h - 1, x) for x in range(w) if dist[h - 1, x] <= 28),
        *((y, 0) for y in range(h) if dist[y, 0] <= 28),
        *((y, w - 1) for y in range(h) if dist[y, w - 1] <= 28),
    ]
    while stack:
        y, x = stack.pop()
        if visited[y, x]:
            continue
        visited[y, x] = True
        if dist[y, x] <= 28:
            outside[y, x] = True
            for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                    stack.append((ny, nx))

    # Close thin gaps in the leg silhouette so interior holes stay opaque
    fg = ~outside
    fg_closed = np.array(
        Image.fromarray(fg.astype(np.uint8) * 255, "L")
        .filter(ImageFilter.MaxFilter(5))
        .filter(ImageFilter.MinFilter(5))
    ) > 0

    out = arr.copy()
    out[outside, 3] = 0

    # Replace low-saturation mid-gray checkerboard bleed inside the leg with ivory,
    # while keeping dark sepia outlines/claws (low luminance) untouched
    lum = rgb.mean(axis=2)
    sat = rgb.max(axis=2) - rgb.min(axis=2)
    checker_bleed = fg_closed & (arr[:, :, 3] < 250) & (sat < 18) & (lum > 95)
    out[checker_bleed, :3] = IVORY
    out[fg_closed, 3] = 255

    img = Image.fromarray(out, "RGBA")
    bbox = img.getchannel("A").point(lambda a: 255 if a > 0 else 0).getbbox()
    return img.crop(bbox) if bbox else img


def main() -> None:
    for name in TARGETS:
        src = RAW_DIR / name if (RAW_DIR / name).exists() else FALLBACK_DIR / name
        if not src.exists():
            print(f"Missing {name}")
            continue
        out = clean_talon_solid(src)
        out.save(OUT_DIR / name)
        print(f"Saved {OUT_DIR / name} ({out.size})")


if __name__ == "__main__":
    main()