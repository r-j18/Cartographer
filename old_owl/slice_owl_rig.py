#!/usr/bin/env python3
import subprocess
import tempfile
from pathlib import Path
from PIL import Image

OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)
PAD = 8
MAX_SIDE = 320
ALPHA_THRESH = 15


def ensure_transparent(src: Path) -> Image.Image:
    img = Image.open(src).convert("RGBA")
    if img.getpixel((0, 0))[3] < ALPHA_THRESH:
        return img
    with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as tmp:
        tmp_path = Path(tmp.name)
    try:
        subprocess.run([
            "magick", str(src),
            "-alpha", "set",
            "-bordercolor", "white", "-border", "2",
            "-fuzz", "8%", "-fill", "none", "-draw", "color 0,0 floodfill",
            "-shave", "2x2",
            str(tmp_path),
        ], check=True)
        return Image.open(tmp_path).convert("RGBA")
    finally:
        tmp_path.unlink(missing_ok=True)


def save_tight(crop: Image.Image, name: str):
    # Crop strictly by alpha so (255,255,255,0) transparent pixels don't pad height
    alpha_mask = crop.getchannel("A").point(lambda a: 255 if a > ALPHA_THRESH else 0)
    bbox = alpha_mask.getbbox()
    if not bbox:
        raise ValueError(f"Empty crop for {name}")
    tight = crop.crop(bbox)
    scale = min(1.0, (MAX_SIDE - 2 * PAD) / max(tight.width, tight.height))
    nw, nh = max(1, round(tight.width * scale)), max(1, round(tight.height * scale))
    resized = tight.resize((nw, nh), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (nw + 2 * PAD, nh + 2 * PAD), (0, 0, 0, 0))
    canvas.paste(resized, (PAD, PAD), resized)
    canvas.save(OUT_DIR / name)
    print(f"Saved {OUT_DIR / name} ({canvas.width}x{canvas.height})")


def slice_row(src: Path, names: list[str]):
    img = ensure_transparent(src)
    alpha = img.getchannel("A")
    w, h = img.size

    # Find active columns
    active = [alpha.crop((x, 0, x + 1, h)).getextrema()[1] > ALPHA_THRESH for x in range(w)]
    raw_spans, start = [], None
    for x, ink in enumerate(active):
        if ink and start is None:
            start = x
        elif not ink and start is not None:
            raw_spans.append((start, x))
            start = None
    if start is not None:
        raw_spans.append((start, w))

    # Merge spans separated by tiny gaps (e.g. stray feather tips)
    gap_limit = max(12, w // 80)
    merged = []
    for s0, s1 in raw_spans:
        if merged and s0 - merged[-1][1] <= gap_limit:
            merged[-1] = (merged[-1][0], s1)
        else:
            merged.append((s0, s1))

    # Score each span by opaque pixel count to drop tiny watermarks/specks
    scored = []
    for x0, x1 in merged:
        sub_a = alpha.crop((x0, 0, x1, h))
        ink_px = sum(1 for p in sub_a.getdata() if p > ALPHA_THRESH)
        scored.append((x0, x1, ink_px))

    max_ink = max(s[2] for s in scored) if scored else 0
    spans = []
    for x0, x1, ink_px in scored:
        if ink_px >= max_ink * 0.12:
            spans.append((x0, x1))
        else:
            print(f"  Ignored small span in {src.name}: x={x0}..{x1} ({ink_px} px)")

    if len(spans) != len(names):
        raise ValueError(f"{src}: expected {len(names)} parts, found {len(spans)} -> {scored}")

    for (x0, x1), name in zip(spans, names):
        save_tight(img.crop((x0, 0, x1, h)), name)


def slice_grid_2x2(src: Path, names: list[str]):
    img = ensure_transparent(src)
    w, h = img.size
    mx, my = w // 2, h // 2
    quads = [(0, 0, mx, my), (mx, 0, w, my), (0, my, mx, h), (mx, my, w, h)]
    for box, name in zip(quads, names):
        save_tight(img.crop(box), name)


slice_grid_2x2(Path("owl_sheet_body.png"), [
    "owl_torso.png",
    "owl_wing_folded.png",
    "owl_wing_near.png",
    "owl_wing_far.png",
])

slice_row(Path("owl_sheet_heads.png"), [
    "owl_head_front.png",
    "owl_head_3q.png",
    "owl_head_side.png",
    "owl_head_side_blink.png",
])

slice_row(Path("owl_sheet_talons.png"), [
    "owl_head_front_blink.png",
    "owl_talons_tucked.png",
    "owl_talons_open.png",
    "owl_talons_clenched.png",
])
