#!/usr/bin/env python3
"""Audit and normalize modular snowy owl assets in app/src/main/res/drawable-nodpi/.

Usage:
  python3 tools/audit_owl_assets.py --dry-run   # Audit only, no modifications
  python3 tools/audit_owl_assets.py             # Backup to tools/owl_backup/, clean specks <20px, trim with 4px margin
"""

import argparse
import os
import shutil
from collections import deque
from pathlib import Path
import numpy as np
from PIL import Image

ASSET_DIR = Path("app/src/main/res/drawable-nodpi")
BACKUP_DIR = Path("tools/owl_backup")

EXPECTED_FILES = [
    # Heads
    "owl_head_front_open.png", "owl_head_front_blink.png", "owl_head_front_shut.png",
    "owl_head_3q_r_open.png", "owl_head_3q_r_blink.png", "owl_head_3q_r_shut.png",
    "owl_head_3q_l_open.png", "owl_head_3q_l_blink.png", "owl_head_3q_l_shut.png",
    # Torsos & Refs
    "owl_torso_front.png", "owl_torso_3q_r.png", "owl_torso_3q_l.png",
    "owl_ref_front.png", "owl_ref_3q_r.png", "owl_ref_3q_l.png",
    # Talons
    "owl_talons_front_a.png", "owl_talons_front_b.png",
    "owl_talons_3q_r_a.png", "owl_talons_3q_r_b.png",
    "owl_talons_tucked_a.png", "owl_talons_tucked_b.png",
    "owl_talons_grab_a.png", "owl_talons_grab_b.png",
    # Wings
    "owl_wing_folded_l.png", "owl_wing_folded_r.png",
    "owl_wing_spread_r1.png", "owl_wing_spread_r2.png",
    "owl_wing_mid_r1.png", "owl_wing_mid_r2.png",
]

HEAD_GROUPS = {
    "front": ["owl_head_front_open.png", "owl_head_front_blink.png", "owl_head_front_shut.png"],
    "3q_r": ["owl_head_3q_r_open.png", "owl_head_3q_r_blink.png", "owl_head_3q_r_shut.png"],
    "3q_l": ["owl_head_3q_l_open.png", "owl_head_3q_l_blink.png", "owl_head_3q_l_shut.png"],
}

ALPHA_THRESH = 10
SPECK_MAX_PX = 20
SAFE_MARGIN = 4


def alpha_bbox(alpha: np.ndarray, thresh: int = ALPHA_THRESH):
    ys, xs = np.where(alpha > thresh)
    if len(xs) == 0:
        return None
    return int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1


def find_islands(alpha: np.ndarray, thresh: int = ALPHA_THRESH):
    """Return list of (area, ys_xs_pixels) for 8-connected components with alpha > thresh."""
    mask = alpha > thresh
    h, w = mask.shape
    visited = np.zeros_like(mask, dtype=bool)
    islands = []
    # Fast BFS over foreground pixels
    ys, xs = np.where(mask)
    if len(xs) == 0:
        return []
    for sy, sx in zip(ys, xs):
        if visited[sy, sx]:
            continue
        q = deque([(int(sy), int(sx))])
        visited[sy, sx] = True
        pixels = []
        while q:
            y, x = q.popleft()
            pixels.append((y, x))
            for dy in (-1, 0, 1):
                ny = y + dy
                if ny < 0 or ny >= h:
                    continue
                for dx in (-1, 0, 1):
                    if dy == 0 and dx == 0:
                        continue
                    nx = x + dx
                    if 0 <= nx < w and mask[ny, nx] and not visited[ny, nx]:
                        visited[ny, nx] = True
                        q.append((ny, nx))
        islands.append((len(pixels), pixels))
    islands.sort(key=lambda t: -t[0])
    return islands


def align_head_to_base(base_arr: np.ndarray, target_arr: np.ndarray):
    """If target_arr differs slightly in canvas size from base_arr, place it at the offset maximizing alpha IoU."""
    bh, bw = base_arr.shape[:2]
    th, tw = target_arr.shape[:2]
    if (bh, bw) == (th, tw):
        return target_arr, (0, 0), 1.0
    base_mask = base_arr[:, :, 3] > ALPHA_THRESH
    targ_mask = target_arr[:, :, 3] > ALPHA_THRESH
    best = (-1.0, 0, 0)
    max_dx = abs(bw - tw)
    max_dy = abs(bh - th)
    for dy in range(0, max_dy + 1):
        for dx in range(0, max_dx + 1):
            canvas_mask = np.zeros_like(base_mask)
            y0, x0 = min(dy, bh), min(dx, bw)
            h_copy = min(th, bh - y0)
            w_copy = min(tw, bw - x0)
            canvas_mask[y0:y0 + h_copy, x0:x0 + w_copy] = targ_mask[:h_copy, :w_copy]
            inter = np.logical_and(base_mask, canvas_mask).sum()
            union = np.logical_or(base_mask, canvas_mask).sum()
            iou = inter / union if union else 0.0
            if iou > best[0]:
                best = (iou, dx, dy)
    iou, dx, dy = best
    out = np.zeros_like(base_arr)
    h_copy = min(th, bh - dy)
    w_copy = min(tw, bw - dx)
    out[dy:dy + h_copy, dx:dx + w_copy] = target_arr[:h_copy, :w_copy]
    return out, (dx, dy), iou


def check_head_alignment(group_name: str, files: list[str], source_dir: Path):
    print(f"\n--- Head Alignment Check: {group_name} ---")
    arrs = {}
    bboxes = {}
    for f in files:
        im = Image.open(source_dir / f).convert("RGBA")
        arr = np.array(im)
        arrs[f] = arr
        bboxes[f] = alpha_bbox(arr[:, :, 3])
        print(f"  {f:28s} size={im.size}  bbox(a>{ALPHA_THRESH})={bboxes[f]}")

    sizes = {arr.shape[:2] for arr in arrs.values()}
    if len(sizes) > 1:
        print(f"  NOTE: mismatched canvas sizes in {group_name}: {sizes} (will align by best IoU)")

    base_f = files[0]
    base_arr = arrs[base_f]
    base_mask = base_arr[:, :, 3] > ALPHA_THRESH
    bx0, by0, bx1, by1 = bboxes[base_f]
    for f in files[1:]:
        aligned, (odx, ody), _ = align_head_to_base(base_arr, arrs[f])
        m = aligned[:, :, 3] > ALPHA_THRESH
        inter = np.logical_and(base_mask, m).sum()
        union = np.logical_or(base_mask, m).sum()
        iou = inter / union if union else 0.0
        fx0, fy0, fx1, fy1 = alpha_bbox(aligned[:, :, 3])
        dx = (fx0 - bx0, fx1 - bx1)
        dy = (fy0 - by0, fy1 - by1)
        print(f"  {base_f} vs {f}: offset=({odx},{ody}) IoU={iou:.5f}  dx(L,R)={dx}  dy(T,B)={dy}")


def estimate_ref_proportions(source_dir: Path):
    print("\n--- Reference Silhouette & Part Proportions ---")
    refs = ["owl_ref_front.png", "owl_ref_3q_r.png", "owl_ref_3q_l.png"]
    torsos = ["owl_torso_front.png", "owl_torso_3q_r.png", "owl_torso_3q_l.png"]
    heads = ["owl_head_front_open.png", "owl_head_3q_r_open.png", "owl_head_3q_l_open.png"]
    for ref_f, torso_f, head_f in zip(refs, torsos, heads):
        r_im = Image.open(source_dir / ref_f).convert("RGBA")
        t_im = Image.open(source_dir / torso_f).convert("RGBA")
        h_im = Image.open(source_dir / head_f).convert("RGBA")
        rb = alpha_bbox(np.array(r_im)[:, :, 3])
        tb = alpha_bbox(np.array(t_im)[:, :, 3])
        hb = alpha_bbox(np.array(h_im)[:, :, 3])
        rw, rh = rb[2] - rb[0], rb[3] - rb[1]
        tw, th = tb[2] - tb[0], tb[3] - tb[1]
        hw, hh = hb[2] - hb[0], hb[3] - hb[1]
        print(f"  {ref_f:22s}: tight={rw}x{rh} (canvas {r_im.size})")
        print(f"    {torso_f:24s}: tight={tw}x{th}  ratio_to_ref_h={th/rh:.3f}  ratio_to_ref_w={tw/rw:.3f}")
        print(f"    {head_f:24s}: tight={hw}x{hh}  ratio_to_ref_h={hh/rh:.3f}  ratio_to_ref_w={hw/rw:.3f}  head_h/torso_h={hh/th:.3f}  head_w/torso_w={hw/tw:.3f}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true", help="Inspect without modifying files")
    parser.add_argument("--from-backup", action="store_true", help="Re-read from tools/owl_backup/")
    args = parser.parse_args()

    actual_files = sorted(f.name for f in ASSET_DIR.glob("owl_*.png"))
    missing = sorted(set(EXPECTED_FILES) - set(actual_files))
    extra = sorted(set(actual_files) - set(EXPECTED_FILES))

    print("=== Owl Asset Inventory ===")
    print(f"Expected: {len(EXPECTED_FILES)}, Found: {len(actual_files)}")
    if missing:
        print(f"MISSING ({len(missing)}): {missing}")
    if extra:
        print(f"EXTRA ({len(extra)}): {extra}")

    source_dir = BACKUP_DIR if (args.from_backup and BACKUP_DIR.exists()) else ASSET_DIR
    print(f"\nReading from: {source_dir}")
    print(f"\n{'Filename':28s} {'Canvas':>11s} {'Tight BBox':>22s} {'Tight WxH':>10s} {'Pads (L,T,R,B)':>20s} {'Islands(<20px)':>15s}")
    print("-" * 112)

    file_stats = {}
    for fname in EXPECTED_FILES:
        p = source_dir / fname
        if not p.exists():
            continue
        im = Image.open(p).convert("RGBA")
        arr = np.array(im)
        h, w = arr.shape[:2]
        bbox = alpha_bbox(arr[:, :, 3])
        if bbox is None:
            print(f"{fname:28s} {w:4d}x{h:<4d}   EMPTY")
            continue
        x0, y0, x1, y1 = bbox
        pads = (x0, y0, w - x1, h - y1)
        islands = find_islands(arr[:, :, 3])
        specks = [isl for isl in islands if isl[0] < SPECK_MAX_PX]
        speck_px = sum(s[0] for s in specks)
        print(f"{fname:28s} {w:4d}x{h:<4d}  ({x0:4d},{y0:4d},{x1:4d},{y1:4d})  {x1-x0:4d}x{y1-y0:<4d}  {str(pads):>20s}  {len(specks):2d} ({speck_px}px)")
        file_stats[fname] = (arr, bbox, islands, specks)

    # Head alignment checks
    for gname, gfiles in HEAD_GROUPS.items():
        if all((source_dir / f).exists() for f in gfiles):
            check_head_alignment(gname, gfiles, source_dir)

    # Proportions check
    estimate_ref_proportions(source_dir)

    if args.dry_run:
        print("\n[dry-run] No files were modified.")
        return

    # Backup originals once if not already backed up
    BACKUP_DIR.mkdir(parents=True, exist_ok=True)
    backed_up = 0
    for fname in EXPECTED_FILES:
        src = ASSET_DIR / fname
        dst = BACKUP_DIR / fname
        if src.exists() and not dst.exists():
            shutil.copy2(src, dst)
            backed_up += 1
    if backed_up:
        print(f"\nBacked up {backed_up} original files to {BACKUP_DIR}/")
    else:
        print(f"\nBackup already exists in {BACKUP_DIR}/ (skipping overwrite).")

    # Compute union crop bboxes for head groups so all 3 eye states share identical canvas & alignment
    head_union_crops = {}
    aligned_heads = {}
    for gname, gfiles in HEAD_GROUPS.items():
        base_f = gfiles[0]
        base_arr, _, _, base_specks = file_stats[base_f]
        base_cleaned = base_arr.copy()
        for _, pixels in base_specks:
            for py, px in pixels:
                base_cleaned[py, px, 3] = 0
        xs0, ys0, xs1, ys1 = [], [], [], []
        h_ref, w_ref = base_cleaned.shape[:2]
        for f in gfiles:
            arr, _, _, specks = file_stats[f]
            cleaned = arr.copy()
            for _, pixels in specks:
                for py, px in pixels:
                    cleaned[py, px, 3] = 0
            if f != base_f:
                cleaned, (odx, ody), iou = align_head_to_base(base_cleaned, cleaned)
                if (odx, ody) != (0, 0) or cleaned.shape != arr.shape:
                    print(f"  Aligned {f} to {base_f}: shift=({odx},{ody}) size={arr.shape[1]}x{arr.shape[0]}->{cleaned.shape[1]}x{cleaned.shape[0]} IoU={iou:.5f}")
            aligned_heads[f] = cleaned
            cb = alpha_bbox(cleaned[:, :, 3])
            xs0.append(cb[0]); ys0.append(cb[1]); xs1.append(cb[2]); ys1.append(cb[3])
        ux0 = max(0, min(xs0) - SAFE_MARGIN)
        uy0 = max(0, min(ys0) - SAFE_MARGIN)
        ux1 = min(w_ref, max(xs1) + SAFE_MARGIN)
        uy1 = min(h_ref, max(ys1) + SAFE_MARGIN)
        for f in gfiles:
            head_union_crops[f] = (ux0, uy0, ux1, uy1)
        print(f"Head group '{gname}' union crop (margin={SAFE_MARGIN}px): {(ux0, uy0, ux1, uy1)} -> {ux1-ux0}x{uy1-uy0}")

    # Clean specks < 20px and crop tightly with SAFE_MARGIN
    print("\nNormalizing files:")
    for fname in EXPECTED_FILES:
        if fname not in file_stats:
            continue
        arr, _, islands, specks = file_stats[fname]
        if fname in aligned_heads:
            cleaned = aligned_heads[fname]
            removed_px = sum(c for c, _ in specks)
        else:
            cleaned = arr.copy()
            removed_px = 0
            for count, pixels in specks:
                removed_px += count
                for py, px in pixels:
                    cleaned[py, px, 3] = 0

        if fname in head_union_crops:
            x0, y0, x1, y1 = head_union_crops[fname]
        else:
            cb = alpha_bbox(cleaned[:, :, 3])
            h, w = cleaned.shape[:2]
            x0 = max(0, cb[0] - SAFE_MARGIN)
            y0 = max(0, cb[1] - SAFE_MARGIN)
            x1 = min(w, cb[2] + SAFE_MARGIN)
            y1 = min(h, cb[3] + SAFE_MARGIN)

        cropped = cleaned[y0:y1, x0:x1]
        out_im = Image.fromarray(cropped, mode="RGBA")
        out_im.save(ASSET_DIR / fname, optimize=True)
        print(f"  {fname:28s} {arr.shape[1]:4d}x{arr.shape[0]:<4d} -> {out_im.size[0]:4d}x{out_im.size[1]:<4d}  (specks removed: {len(specks)} / {removed_px}px)")


if __name__ == "__main__":
    main()
