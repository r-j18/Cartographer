#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

BACKUP_DIR = Path("raw_parts/_backup_talons")
RAW_DIR = Path("raw_parts")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)

IVORY = np.array([247, 242, 231], dtype=np.uint8)  # #F7F2E7


def fix_all_talons(src: Path) -> Image.Image:
    rgba = Image.open(src).convert("RGBA")
    arr = np.array(rgba, dtype=np.uint8)
    h, w, _ = arr.shape
    rgb = arr[:, :, :3].astype(np.float32)

    # 1. Detect true dark ink / claws (low luminance or clear sepia tint)
    lum = rgb.mean(axis=2)
    sat = rgb.max(axis=2) - rgb.min(axis=2)
    ink = (lum < 135) | (sat > 22)

    # 2. Close small gaps in the outer contour so interior holes don't leak
    ink_closed = (
        np.array(
            Image.fromarray(ink.astype(np.uint8) * 255, "L")
            .filter(ImageFilter.MaxFilter(7))
            .filter(ImageFilter.MinFilter(3))
        )
        > 0
    )

    # 3. Flood-fill exterior background from all 4 borders
    visited = np.zeros((h, w), dtype=bool)
    outside = np.zeros((h, w), dtype=bool)
    stack = [
        *((0, x) for x in range(w) if not ink_closed[0, x]),
        *((h - 1, x) for x in range(w) if not ink_closed[h - 1, x]),
        *((y, 0) for y in range(h) if not ink_closed[y, 0]),
        *((y, w - 1) for y in range(h) if not ink_closed[y, w - 1]),
    ]
    while stack:
        y, x = stack.pop()
        if visited[y, x]:
            continue
        visited[y, x] = True
        if not ink_closed[y, x]:
            outside[y, x] = True
            for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                    stack.append((ny, nx))

    # 4. Also treat outer pixels that already had alpha == 0 in raw as outside
    outside |= arr[:, :, 3] == 0

    # 5. Solid silhouette = anything not outside (keeps inner leg gaps if open to border)
    solid_fg = ~outside

    out = arr.copy()
    out[outside, 3] = 0

    # Back any interior non-ink pixels (including checkerboard bleed) with solid ivory
    interior_fill = solid_fg & (~ink)
    out[interior_fill, :3] = IVORY
    out[solid_fg, 3] = 255

    img = Image.fromarray(out, "RGBA")
    bbox = img.getchannel("A").point(lambda a: 255 if a > 0 else 0).getbbox()
    return img.crop(bbox) if bbox else img


def main() -> None:
    src_dir = BACKUP_DIR if BACKUP_DIR.exists() else RAW_DIR
    files = sorted(src_dir.glob("owl_talons_*.png"))
    if not files:
        print(f"No owl_talons_*.png found in {src_dir}")
        return
    for src in files:
        out = fix_all_talons(src)
        dst = OUT_DIR / src.name
        out.save(dst)
        print(f"Fixed {dst.name} ({out.size})")


if __name__ == "__main__":
    main()