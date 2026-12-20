#!/usr/bin/env python3
import shutil
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

RAW_DIR = Path("raw_parts")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
BACKUP_DIR = Path("raw_parts/_backup_talons")
BACKUP_DIR.mkdir(parents=True, exist_ok=True)
OUT_DIR.mkdir(parents=True, exist_ok=True)

IVORY = np.array([247, 242, 231], dtype=np.uint8)  # #F7F2E7
TARGETS = sorted(RAW_DIR.glob("owl_talons_*.png"))


def fix_talon(src: Path, tol: int = 14) -> Image.Image:
    rgba = Image.open(src).convert("RGBA")
    arr = np.array(rgba, dtype=np.uint8)
    h, w, _ = arr.shape

    # Sample background from border pixels
    border_rgb = np.concatenate([
        arr[0, :, :3], arr[-1, :, :3], arr[:, 0, :3], arr[:, -1, :3]
    ], axis=0)
    bg = np.median(border_rgb.astype(np.float32), axis=0)
    dist = np.linalg.norm(arr[:, :, :3].astype(np.float32) - bg, axis=2)

    # Close small gaps in ink/claws, then flood-fill outside from the border
    ink = (dist > tol).astype(np.uint8) * 255
    closed = np.array(
        Image.fromarray(ink, mode="L")
        .filter(ImageFilter.MaxFilter(7))
        .filter(ImageFilter.MinFilter(5))
    ) > 0

    # Flood-fill from all 4 borders through non-ink pixels (preserves inner leg gaps)
    visited = np.zeros((h, w), dtype=bool)
    outside = np.zeros((h, w), dtype=bool)
    stack = []
    for x in range(w):
        if not closed[0, x]:
            stack.append((0, x))
        if not closed[h - 1, x]:
            stack.append((h - 1, x))
    for y in range(h):
        if not closed[y, 0]:
            stack.append((y, 0))
        if not closed[y, w - 1]:
            stack.append((y, w - 1))

    while stack:
        y, x = stack.pop()
        if visited[y, x]:
            continue
        visited[y, x] = True
        if not closed[y, x]:
            outside[y, x] = True
            for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                    stack.append((ny, nx))

    # Seal tiny enclosed pockets inside the leg/foot shafts (e.g., between toes/feathers)
    solid_fg = ~outside
    out = arr.copy()
    out[outside, 3] = 0

    # Back light interior pixels inside the silhouette with ivory so no checkerboard shows
    light_inside = solid_fg & (dist <= tol)
    out[light_inside, :3] = IVORY
    out[solid_fg, 3] = 255

    # Keep dark claws/ink crisp
    out[closed, 3] = 255

    img = Image.fromarray(out, "RGBA")
    bbox = img.getchannel("A").point(lambda a: 255 if a > 0 else 0).getbbox()
    return img.crop(bbox) if bbox else img


def main() -> None:
    if not TARGETS:
        print("No owl_talons_*.png found in raw_parts/")
        return
    for src in TARGETS:
        shutil.copy2(src, BACKUP_DIR / src.name)
        dst = OUT_DIR / src.name
        fixed = fix_talon(src)
        fixed.save(dst)
        print(f"Fixed {dst.name} ({fixed.size})")


if __name__ == "__main__":
    main()