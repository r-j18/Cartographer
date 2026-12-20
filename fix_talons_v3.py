#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

BACKUP_DIR = Path("raw_parts/_backup_talons")
RAW_DIR = Path("raw_parts")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)

IVORY = np.array([247, 242, 231], dtype=np.uint8)  # #F7F2E7


def fix_talon(src: Path) -> Image.Image:
    arr = np.array(Image.open(src).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape
    rgb = arr[:, :, :3].astype(np.float32)

    # 1. Sample outer sheet color from corners (avoids baked-in interior holes)
    corners = np.array([
        arr[0, 0, :3], arr[0, w - 1, :3],
        arr[h - 1, 0, :3], arr[h - 1, w - 1, :3],
    ], dtype=np.float32)
    bg = np.median(corners, axis=0)
    bg_dist = np.linalg.norm(rgb - bg, axis=2)

    # 2. Ink / claw mask (dark sepia or colored pixels)
    lum = rgb.mean(axis=2)
    sat = rgb.max(axis=2) - rgb.min(axis=2)
    ink = (lum < 150) | (sat > 20) | (bg_dist > 35)

    # 3. Close small outline gaps so interior holes don't leak
    ink_closed = (
        np.array(
            Image.fromarray(ink.astype(np.uint8) * 255, "L")
            .filter(ImageFilter.MaxFilter(9))
            .filter(ImageFilter.MinFilter(5))
        )
        > 0
    )

    # 4. Flood-fill exterior from left/right/bottom borders (top is open to torso)
    visited = np.zeros((h, w), dtype=bool)
    outside = np.zeros((h, w), dtype=bool)
    stack = [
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

    # 5. Build solid talon body mask by closing horizontally between left/right ink per row
    body_mask = np.zeros((h, w), dtype=bool)
    for y in range(h):
        xs = np.where(ink_closed[y])[0]
        if len(xs) >= 2:
            body_mask[y, xs[0]:xs[-1] + 1] = True
    body_mask &= ~outside
    body_mask |= ink

    out = arr.copy()
    out[outside, 3] = 0

    # Replace any semi-transparent or gray-checkerboard pixels inside the talon with #F7F2E7
    needs_ivory = body_mask & ((arr[:, :, 3] < 245) | ((sat < 16) & (lum > 110) & ~ink))
    out[needs_ivory, :3] = IVORY
    out[body_mask, 3] = 255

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
        out = fix_talon(src)
        dst = OUT_DIR / src.name
        out.save(dst)
        print(f"Fixed {dst.name} ({out.size})")


if __name__ == "__main__":
    main()