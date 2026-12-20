#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

RAW_DIR = Path("raw_parts")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)

IVORY = np.array([247, 242, 231], dtype=np.uint8)  # #F7F2E7
TARGETS = sorted(list(RAW_DIR.glob("owl_head_*.png")) + list(RAW_DIR.glob("owl_talons_*.png")))


def restore_from_raw(src: Path, tol: int = 14) -> Image.Image:
    arr = np.array(Image.open(src).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape

    # Border-only flood fill (4-connected)
    border_rgb = np.concatenate([arr[0, :, :3], arr[-1, :, :3], arr[:, 0, :3], arr[:, -1, :3]], axis=0)
    bg = np.median(border_rgb.astype(np.float32), axis=0)
    dist = np.linalg.norm(arr[:, :, :3].astype(np.float32) - bg, axis=2)

    visited = np.zeros((h, w), dtype=bool)
    bg_mask = np.zeros((h, w), dtype=bool)
    stack = [
        *((0, x) for x in range(w) if dist[0, x] <= tol),
        *((h - 1, x) for x in range(w) if dist[h - 1, x] <= tol),
        *((y, 0) for y in range(h) if dist[y, 0] <= tol),
        *((y, w - 1) for y in range(h) if dist[y, w - 1] <= tol),
    ]
    while stack:
        y, x = stack.pop()
        if visited[y, x]:
            continue
        visited[y, x] = True
        if dist[y, x] <= tol:
            bg_mask[y, x] = True
            for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                    stack.append((ny, nx))

    # Solid interior fill: close ink gaps, then fill everything not connected to the border
    ink = (dist > tol).astype(np.uint8) * 255
    closed = np.array(Image.fromarray(ink, "L").filter(ImageFilter.MaxFilter(7))) > 0

    out = arr.copy()
    out[bg_mask, :3] = 0
    out[bg_mask, 3] = 0

    # Keep all ink/eyes/beak/claws at full opacity, and back interior light feathers with ivory
    interior_light = (~bg_mask) & (~closed)
    out[interior_light, :3] = IVORY
    out[interior_light, 3] = 255
    out[closed, 3] = 255

    img = Image.fromarray(out, "RGBA")
    bbox = img.getchannel("A").point(lambda a: 255 if a > 0 else 0).getbbox()
    return img.crop(bbox) if bbox else img


def main() -> None:
    if not TARGETS:
        print("No owl_head_*.png or owl_talons_*.png found in raw_parts/")
        return
    for src in TARGETS:
        dst = OUT_DIR / src.name
        restore_from_raw(src).save(dst)
        print(f"Restored {dst.name}")


if __name__ == "__main__":
    main()