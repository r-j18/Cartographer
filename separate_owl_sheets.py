#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

SHEET_DIR = Path(".")
OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)

UNIT = 240
PAD = 8

SHEETS = {
    "owl_head.png": {
        "grid": (3, 3),
        "names": [
            ["owl_head_front_shut", "owl_head_3q_r_shut", "owl_head_3q_l_shut"],
            ["owl_head_front_open", "owl_head_3q_r_open", "owl_head_3q_l_open"],
            ["owl_head_front_blink", "owl_head_3q_r_blink", "owl_head_3q_l_blink"],
        ],
        "target_h": UNIT * 0.44,
    },
    "owl_master_torso.png": {
        "grid": (2, 3),
        "names": [
            ["owl_ref_front", "owl_ref_3q_r", "owl_ref_3q_l"],
            ["owl_torso_front", "owl_torso_3q_r", "owl_torso_3q_l"],
        ],
        "target_h": UNIT * 0.62,
    },
    "owl_talons.png": {
        "grid": (2, 4),
        "names": [
            ["owl_talons_front_a", "owl_talons_3q_r_a", "owl_talons_tucked_a", "owl_talons_grab_a"],
            ["owl_talons_front_b", "owl_talons_3q_r_b", "owl_talons_tucked_b", "owl_talons_grab_b"],
        ],
        "target_h": UNIT * 0.34,
    },
    "owl_wings.png": {
        "grid": (2, 3),
        "names": [
            ["owl_wing_folded_l", "owl_wing_spread_r1", "owl_wing_mid_r1"],
            ["owl_wing_folded_r", "owl_wing_spread_r2", "owl_wing_mid_r2"],
        ],
        "target_h": UNIT * 0.56,
    },
}


def extract_solid_sprite(cell: Image.Image, tol: int = 10) -> Image.Image:
    rgba = cell.convert("RGBA")
    arr = np.array(rgba, dtype=np.uint8)
    h, w, _ = arr.shape

    # Sample background from the 4 corners (median avoids a single noisy corner)
    corners = np.array([
        arr[0, 0, :3], arr[0, w - 1, :3],
        arr[h - 1, 0, :3], arr[h - 1, w - 1, :3],
    ], dtype=np.float32)
    bg = np.median(corners, axis=0)

    rgb = arr[:, :, :3].astype(np.float32)
    dist = np.linalg.norm(rgb - bg, axis=2)

    # Flood-fill ONLY from outer edges so interior white feathers stay untouched
    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    stack = []

    for x in range(w):
        if dist[0, x] <= tol:
            stack.append((0, x))
        if dist[h - 1, x] <= tol:
            stack.append((h - 1, x))
    for y in range(h):
        if dist[y, 0] <= tol:
            stack.append((y, 0))
        if dist[y, w - 1] <= tol:
            stack.append((y, w - 1))

    while stack:
        y, x = stack.pop()
        if visited[y, x]:
            continue
        visited[y, x] = True
        if dist[y, x] <= tol:
            bg_mask[y, x] = True
            if y > 0 and not visited[y - 1, x]:
                stack.append((y - 1, x))
            if y + 1 < h and not visited[y + 1, x]:
                stack.append((y + 1, x))
            if x > 0 and not visited[y, x - 1]:
                stack.append((y, x - 1))
            if x + 1 < w and not visited[y, x + 1]:
                stack.append((y, x + 1))

    # Build a solid silhouette mask (close small gaps inside the owl)
    fg = Image.fromarray((~bg_mask).astype(np.uint8) * 255, mode="L")
    fg_closed = fg.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.MinFilter(5))
    fg_arr = np.array(fg_closed) > 0

    # Restore ivory-white plumage inside the silhouette where bg_mask ate into it
    ivory = np.array([247, 242, 231], dtype=np.uint8)  # matches #F7F2E7 parchment/snowy wash
    out = arr.copy()
    out[bg_mask, 3] = 0
    hole_pixels = bg_mask & fg_arr
    out[hole_pixels, :3] = ivory
    out[hole_pixels, 3] = 255

    return Image.fromarray(out, mode="RGBA")


def trim_and_scale(img: Image.Image, target_h: float) -> Image.Image:
    alpha = np.array(img.getchannel("A"))
    ys, xs = np.where(alpha > 10)
    if len(ys) == 0:
        return img
    cropped = img.crop((int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1))
    scale = target_h / max(cropped.height, 1)
    nw = max(1, round(cropped.width * scale))
    nh = max(1, round(cropped.height * scale))
    resized = cropped.resize((nw, nh), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (nw + PAD * 2, nh + PAD * 2), (0, 0, 0, 0))
    canvas.paste(resized, (PAD, PAD), resized)
    return canvas


def main() -> None:
    for filename, cfg in SHEETS.items():
        src = SHEET_DIR / filename
        if not src.exists():
            print(f"SKIP (missing): {src}")
            continue

        img = Image.open(src).convert("RGBA")
        rows, cols = cfg["grid"]
        cell_w = img.width / cols
        cell_h = img.height / rows

        for r in range(rows):
            for c in range(cols):
                name = cfg["names"][r][c]
                box = (
                    round(c * cell_w),
                    round(r * cell_h),
                    round((c + 1) * cell_w),
                    round((r + 1) * cell_h),
                )
                cell = img.crop(box)
                cleaned = extract_solid_sprite(cell, tol=10)
                out = trim_and_scale(cleaned, cfg["target_h"])
                out_path = OUT_DIR / f"{name}.png"
                out.save(out_path)
                print(f"Saved {out_path} ({out.width}x{out.height})")


if __name__ == "__main__":
    main()
