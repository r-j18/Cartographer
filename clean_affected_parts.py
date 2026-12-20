#!/usr/bin/env python3
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

OUT_DIR = Path("app/src/main/res/drawable-nodpi")
TARGETS = [
    "owl_talons_front_b.png",
    "owl_talons_grab_a.png",
    "owl_talons_grab_b.png",
    "owl_talons_tucked_a.png",
    "owl_talons_tucked_b.png",
    "owl_wing_folded_l.png",
    "owl_wing_folded_r.png",
]


def connected_components(mask: np.ndarray):
    h, w = mask.shape
    visited = np.zeros((h, w), dtype=bool)
    comps = []
    for y in range(h):
        xs = np.where(mask[y] & ~visited[y])[0]
        for x in xs:
            stack = [(y, int(x))]
            visited[y, x] = True
            coords = []
            while stack:
                cy, cx = stack.pop()
                coords.append((cy, cx))
                for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
                    if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not visited[ny, nx]:
                        visited[ny, nx] = True
                        stack.append((ny, nx))
            comps.append(coords)
    return comps


def clean_sprite(path: Path) -> None:
    img = Image.open(path).convert("RGBA")
    arr = np.array(img, dtype=np.uint8)
    alpha = arr[:, :, 3]

    # Bridge tiny detached claw/feather gaps slightly, then keep only the main component
    bridge = Image.fromarray((alpha > 15).astype(np.uint8) * 255, mode="L").filter(
        ImageFilter.MaxFilter(5)
    )
    comps = connected_components(np.array(bridge) > 0)
    if not comps:
        return
    main_comp = max(comps, key=len)
    keep_bridge = np.zeros_like(alpha, dtype=bool)
    for y, x in main_comp:
        keep_bridge[y, x] = True

    keep_mask = Image.fromarray(keep_bridge.astype(np.uint8) * 255, mode="L").filter(
        ImageFilter.MaxFilter(5)
    )
    kept = np.array(keep_mask) > 0
    arr[~kept, 3] = 0

    # Trim outer empty margin while preserving original dimensions/padding cleanly
    ys, xs = np.where(arr[:, :, 3] > 10)
    if len(ys) > 0:
        cropped = Image.fromarray(arr, mode="RGBA").crop(
            (max(0, int(xs.min()) - 4), max(0, int(ys.min()) - 4),
             min(img.width, int(xs.max()) + 5), min(img.height, int(ys.max()) + 5))
        )
        cropped.save(path)
        print(f"Cleaned {path.name} -> {cropped.size}")


def main() -> None:
    for name in TARGETS:
        p = OUT_DIR / name
        if p.exists():
            clean_sprite(p)
        else:
            print(f"Missing: {p}")


if __name__ == "__main__":
    main()