#!/usr/bin/env python3
from pathlib import Path
from PIL import Image

SHEET_DIR = Path(".")
RAW_DIR = Path("raw_parts")
RAW_DIR.mkdir(parents=True, exist_ok=True)

SHEETS = {
    "owl_head.png": (3, 3, [
        ["owl_head_front_shut", "owl_head_3q_r_shut", "owl_head_3q_l_shut"],
        ["owl_head_front_open", "owl_head_3q_r_open", "owl_head_3q_l_open"],
        ["owl_head_front_blink", "owl_head_3q_r_blink", "owl_head_3q_l_blink"],
    ]),
    "owl_master_torso.png": (2, 3, [
        ["owl_ref_front", "owl_ref_3q_r", "owl_ref_3q_l"],
        ["owl_torso_front", "owl_torso_3q_r", "owl_torso_3q_l"],
    ]),
    "owl_talons.png": (2, 4, [
        ["owl_talons_front_a", "owl_talons_3q_r_a", "owl_talons_tucked_a", "owl_talons_grab_a"],
        ["owl_talons_front_b", "owl_talons_3q_r_b", "owl_talons_tucked_b", "owl_talons_grab_b"],
    ]),
    "owl_wings.png": (2, 3, [
        ["owl_wing_folded_l", "owl_wing_spread_r1", "owl_wing_mid_r1"],
        ["owl_wing_folded_r", "owl_wing_spread_r2", "owl_wing_mid_r2"],
    ]),
}


def main() -> None:
    for filename, (rows, cols, names) in SHEETS.items():
        src = SHEET_DIR / filename
        if not src.exists():
            print(f"SKIP (missing): {src}")
            continue

        img = Image.open(src).convert("RGBA")
        cell_w = img.width / cols
        cell_h = img.height / rows

        for r in range(rows):
            for c in range(cols):
                box = (
                    round(c * cell_w),
                    round(r * cell_h),
                    round((c + 1) * cell_w),
                    round((r + 1) * cell_h),
                )
                out_path = RAW_DIR / f"{names[r][c]}.png"
                img.crop(box).save(out_path)
                print(f"Saved {out_path}")


if __name__ == "__main__":
    main()