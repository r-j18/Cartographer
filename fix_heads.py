#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

SRC = Path("owl_head.png")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)

UNIT = 240
TARGET_H = UNIT * 0.44
PAD = 8

NAMES = [
    ["owl_head_front_shut", "owl_head_3q_r_shut", "owl_head_3q_l_shut"],
    ["owl_head_front_open", "owl_head_3q_r_open", "owl_head_3q_l_open"],
    ["owl_head_front_blink", "owl_head_3q_r_blink", "owl_head_3q_l_blink"],
]


def extract_head(cell: Image.Image) -> Image.Image:
    rgba = cell.convert("RGBA")
    arr = np.array(rgba, dtype=np.uint8)
    h, w, _ = arr.shape

    # Sample outer background from corners
    corners = np.array([
        arr[0, 0, :3], arr[0, w - 1, :3],
        arr[h - 1, 0, :3], arr[h - 1, w - 1, :3],
    ], dtype=np.float32)
    bg = np.median(corners, axis=0)
    rgb = arr[:, :, :3].astype(np.float32)

    # Mark definite non-background ink/color pixels
    dist = np.linalg.norm(rgb - bg, axis=2)
    ink = (dist > 14).astype(np.uint8) * 255

    # Seal gaps in the lower white neck outline by closing + filling per row
    ink_img = Image.fromarray(ink, mode="L")
    closed = ink_img.filter(ImageFilter.MaxFilter(7)).filter(ImageFilter.MinFilter(5))
    closed_arr = np.array(closed) > 0

    # Fill horizontally between the leftmost and rightmost outline pixel on each row
    fg_mask = np.zeros((h, w), dtype=bool)
    for y in range(h):
        xs = np.where(closed_arr[y])[0]
        if len(xs) >= 2:
            fg_mask[y, xs[0]:xs[-1] + 1] = True

    out = arr.copy()
    out[~fg_mask, 3] = 0
    out[fg_mask, 3] = 255
    return Image.fromarray(out, mode="RGBA")


def trim_and_scale(img: Image.Image) -> Image.Image:
    alpha = np.array(img.getchannel("A"))
    ys, xs = np.where(alpha > 10)
    if len(ys) == 0:
        return img
    cropped = img.crop((int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1))
    scale = TARGET_H / max(cropped.height, 1)
    nw = max(1, round(cropped.width * scale))
    nh = max(1, round(cropped.height * scale))
    resized = cropped.resize((nw, nh), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (nw + PAD * 2, nh + PAD * 2), (0, 0, 0, 0))
    canvas.paste(resized, (PAD, PAD), resized)
    return canvas


def main() -> None:
    img = Image.open(SRC).convert("RGBA")
    rows, cols = 3, 3
    cw, ch = img.width / cols, img.height / rows
    for r in range(rows):
        for c in range(cols):
            box = (round(c * cw), round(r * ch), round((c + 1) * cw), round((r + 1) * ch))
            out = trim_and_scale(extract_head(img.crop(box)))
            path = OUT_DIR / f"{NAMES[r][c]}.png"
            out.save(path)
            print(f"Fixed {path} ({out.width}x{out.height})")


if __name__ == "__main__":
    main()