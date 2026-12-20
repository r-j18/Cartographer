#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

RAW_DIR = Path("raw_parts")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)

IVORY = np.array([247, 242, 231], dtype=np.uint8)  # #F7F2E7


def back_sprite(src: Path, tol: int = 16) -> Image.Image:
    rgba = Image.open(src).convert("RGBA")
    arr = np.array(rgba, dtype=np.uint8)
    h, w, _ = arr.shape

    corners = np.array([
        arr[0, 0, :3], arr[0, w - 1, :3],
        arr[h - 1, 0, :3], arr[h - 1, w - 1, :3],
    ], dtype=np.float32)
    bg = np.median(corners, axis=0)
    dist = np.linalg.norm(arr[:, :, :3].astype(np.float32) - bg, axis=2)

    # Outer edge flood-fill only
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

    # Keep outer background transparent; fill interior feather gaps with solid #F7F2E7
    out = arr.copy()
    out[bg_mask, 3] = 0

    fg = ~bg_mask
    # Feather the outer 1px edge so ink borders stay crisp
    alpha_img = Image.fromarray(fg.astype(np.uint8) * 255, mode="L").filter(
        ImageFilter.GaussianBlur(radius=0.5)
    )
    out[:, :, 3] = np.minimum(out[:, :, 3], np.array(alpha_img))

    # Any near-white pixel inside the silhouette gets backed so holes never show
    light_interior = fg & (np.linalg.norm(arr[:, :, :3].astype(np.float32) - bg, axis=2) <= tol)
    out[light_interior, :3] = IVORY
    out[light_interior, 3] = 255

    img = Image.fromarray(out, mode="RGBA")
    bbox = img.getchannel("A").point(lambda a: 255 if a > 10 else 0).getbbox()
    return img.crop(bbox) if bbox else img


def main() -> None:
    for src in sorted(RAW_DIR.glob("*.png")):
        cleaned = back_sprite(src)
        dst = OUT_DIR / src.name
        cleaned.save(dst)
        print(f"Saved {dst} ({cleaned.size})")


if __name__ == "__main__":
    main()