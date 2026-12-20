#!/usr/bin/env python3
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)


def remove_bg(src: Path, tol: int = 12) -> Image.Image:
    rgba = Image.open(src).convert("RGBA")
    arr = np.array(rgba, dtype=np.uint8)
    h, w, _ = arr.shape

    corners = np.array([
        arr[0, 0, :3], arr[0, w - 1, :3],
        arr[h - 1, 0, :3], arr[h - 1, w - 1, :3],
    ], dtype=np.float32)
    bg = np.median(corners, axis=0)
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

    # Feather the outer alpha edge by 1px to avoid jagged cutouts
    alpha = np.where(bg_mask, 0, 255).astype(np.uint8)
    alpha_img = Image.fromarray(alpha, mode="L").filter(ImageFilter.GaussianBlur(radius=0.6))
    arr[:, :, 3] = np.minimum(arr[:, :, 3], np.array(alpha_img))

    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getchannel("A").point(lambda a: 255 if a > 10 else 0).getbbox()
    return out.crop(bbox) if bbox else out


def main() -> None:
    in_dir = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("raw_parts")
    for src in sorted(in_dir.glob("*.png")):
        cleaned = remove_bg(src)
        dst = OUT_DIR / src.name
        cleaned.save(dst)
        print(f"Saved {dst} ({cleaned.size})")


if __name__ == "__main__":
    main()