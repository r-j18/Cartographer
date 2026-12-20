#!/usr/bin/env python3
import math
import re
import subprocess
import tempfile
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFilter

OUT_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_DIR.mkdir(parents=True, exist_ok=True)
ALPHA_THRESH = 15
UNIT = 240  # Reference height of owl_body_front

BODY_ANCHORS = {
    "owl_body_front": {
        "neck": (0.50, 0.13), "hip": (0.50, 0.80),
    },
    "owl_body_3q": {
        "neck": (0.62, 0.13), "hip": (0.62, 0.75),
    },
    "owl_body_takeoff": {
        "neck": (0.80, 0.21), "hip": (0.57, 0.77),
        "shoulder_near": (0.60, 0.38), "shoulder_far": (0.65, 0.30),
    },
    "owl_body_fly": {
        "neck": (0.89, 0.36), "hip": (0.48, 0.76),
        "shoulder_near": (0.63, 0.32), "shoulder_far": (0.66, 0.28),
    },
}

PART_ANCHORS = {
    "owl_head_front":       (0.50, 0.82),
    "owl_head_front_blink": (0.50, 0.82),
    "owl_head_3q":          (0.46, 0.82),
    "owl_head_side":        (0.36, 0.68),
    "owl_head_side_blink":  (0.36, 0.68),
    "owl_wing_near":        (0.91, 0.34),
    "owl_wing_far":         (0.09, 0.34),
    "owl_talons_front":     (0.50, 0.16),
    "owl_talons_perch_3q":  (0.42, 0.16),
    "owl_talons_tucked":    (0.68, 0.22),
    "owl_talons_open":      (0.44, 0.14),
    "owl_talons_clenched":  (0.50, 0.14),
}

# Where the toes touch the perch inside each perched talon PNG (0..1)
FOOT_CONTACTS = {
    "owl_talons_front":    (0.50, 0.88),
    "owl_talons_perch_3q": (0.56, 0.86),
}


def ensure_transparent(src: Path) -> Image.Image:
    img = Image.open(src).convert("RGBA")
    if img.getpixel((0, 0))[3] < ALPHA_THRESH:
        return img
    with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as tmp:
        tmp_path = Path(tmp.name)
    try:
        subprocess.run([
            "magick", str(src), "-alpha", "set",
            "-bordercolor", "white", "-border", "2",
            "-fuzz", "8%", "-fill", "none", "-draw", "color 0,0 floodfill",
            "-shave", "2x2", str(tmp_path),
        ], check=True)
        return Image.open(tmp_path).convert("RGBA")
    finally:
        tmp_path.unlink(missing_ok=True)


def tight_crop(img: Image.Image) -> Image.Image:
    mask = img.getchannel("A").point(lambda a: 255 if a > ALPHA_THRESH else 0)
    bbox = mask.getbbox()
    if not bbox:
        raise ValueError("Empty crop")
    return img.crop(bbox)


def feather_top_edge(img: Image.Image, frac: float = 0.22) -> Image.Image:
    out = img.copy()
    w, h = out.size
    fade_h = max(4, int(h * frac))
    a = out.getchannel("A")
    grad = Image.new("L", (w, h), 255)
    gdraw = ImageDraw.Draw(grad)
    for y in range(fade_h):
        gdraw.line([(0, y), (w - 1, y)], fill=int(255 * (y / fade_h)))
    out.putalpha(ImageChops.multiply(a, grad))
    return out


def extract_components(src: Path, count: int) -> list[Image.Image]:
    img = ensure_transparent(src)
    w, h = img.size
    alpha = img.getchannel("A")
    raw = alpha.point(lambda a: 255 if a > ALPHA_THRESH else 0).tobytes()
    parent, runs = [], []

    def find(i: int) -> int:
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    def union(a: int, b: int):
        ra, rb = find(a), find(b)
        if ra != rb:
            parent[rb] = ra

    prev_runs = []
    for y in range(h):
        row = raw[y * w:(y + 1) * w]
        curr_runs = []
        for m in re.finditer(b"\xff+", row):
            rid = len(parent)
            parent.append(rid)
            x0, x1 = m.start(), m.end()
            runs.append((y, x0, x1))
            curr_runs.append((rid, x0, x1))
            for prid, px0, px1 in prev_runs:
                if px1 < x0:
                    continue
                if px0 > x1:
                    break
                union(rid, prid)
        prev_runs = curr_runs

    groups = {}
    for rid, seg in enumerate(runs):
        groups.setdefault(find(rid), []).append(seg)

    comps = []
    for segs in groups.values():
        area = sum(x1 - x0 for _, x0, x1 in segs)
        box = (
            min(x0 for _, x0, _ in segs), min(y for y, _, _ in segs),
            max(x1 for _, _, x1 in segs), max(y for y, _, _ in segs) + 1,
        )
        comps.append((area, box, segs))

    comps.sort(key=lambda c: c[0], reverse=True)
    major = sorted(comps[:count], key=lambda c: (c[1][0] + c[1][2]) / 2)

    results = []
    for _, (min_x, min_y, max_x, max_y), segs in major:
        x0, y0 = max(0, min_x - 2), max(0, min_y - 2)
        x1, y1 = min(w, max_x + 2), min(h, max_y + 2)
        crop = img.crop((x0, y0, x1, y1)).copy()
        cmask = Image.new("L", crop.size, 0)
        cdraw = ImageDraw.Draw(cmask)
        for y, sx0, sx1 in segs:
            cdraw.line([(sx0 - x0, y - y0), (sx1 - 1 - x0, y - y0)], fill=255)
        cmask = cmask.filter(ImageFilter.MaxFilter(3))
        crop.putalpha(ImageChops.darker(crop.getchannel("A"), cmask))
        results.append(tight_crop(crop))
    return results


def resize_by(img: Image.Image, scale: float) -> Image.Image:
    return img.resize(
        (max(1, round(img.width * scale)), max(1, round(img.height * scale))),
        Image.Resampling.LANCZOS,
    )


parts: dict[str, Image.Image] = {}

# 1. Bodies
raw_bodies = extract_components(Path("owl_sheet_turnaround.png"), 4)
body_scale = UNIT / raw_bodies[0].height
for name, raw in zip(["owl_body_front", "owl_body_3q", "owl_body_takeoff", "owl_body_fly"], raw_bodies):
    parts[name] = resize_by(raw, body_scale)

# 2. Heads
raw_heads = extract_components(Path("owl_sheet_heads.png"), 4)
head_scale = (UNIT * 0.42) / raw_heads[0].height
for name, raw in zip(["owl_head_front", "owl_head_3q", "owl_head_side", "owl_head_side_blink"], raw_heads):
    parts[name] = resize_by(raw, head_scale)

# 3. Front blink + Flight/Grab Talons
raw_talons = extract_components(Path("owl_sheet_talons.png"), 4)
parts["owl_head_front_blink"] = resize_by(raw_talons[0], (UNIT * 0.42) / raw_talons[0].height)
for name, raw, frac in [
    ("owl_talons_tucked",   raw_talons[1], 0.30),
    ("owl_talons_open",     raw_talons[2], 0.30),
    ("owl_talons_clenched", raw_talons[3], 0.27),
]:
    parts[name] = feather_top_edge(resize_by(raw, (UNIT * frac) / max(raw.width, raw.height)))

# 4. New Perched Talons (Front + 3/4)
perch_sheet = ensure_transparent(Path("owl_sheet_perch_talons.png"))
pw, ph = perch_sheet.size
raw_front_t = tight_crop(perch_sheet.crop((0, 0, pw // 2, ph)))
raw_3q_t = tight_crop(perch_sheet.crop((pw // 2, 0, pw, ph)))
parts["owl_talons_front"] = feather_top_edge(resize_by(raw_front_t, (UNIT * 0.26) / max(raw_front_t.width, raw_front_t.height)), 0.24)
parts["owl_talons_perch_3q"] = feather_top_edge(resize_by(raw_3q_t, (UNIT * 0.28) / max(raw_3q_t.width, raw_3q_t.height)), 0.20)

# 5. Spread Wings
wing_sheet = ensure_transparent(Path("owl_sheet_body.png"))
ww, wh = wing_sheet.size
raw_near = tight_crop(wing_sheet.crop((0, wh // 2, ww // 2, wh))).transpose(Image.Transpose.FLIP_LEFT_RIGHT)
raw_far = tight_crop(wing_sheet.crop((ww // 2, wh // 2, ww, wh)))
fly_w = parts["owl_body_fly"].width
parts["owl_wing_near"] = resize_by(raw_near, (fly_w * 0.95) / raw_near.width)
parts["owl_wing_far"] = resize_by(raw_far, (fly_w * 0.85) / raw_far.width)

for name, im in parts.items():
    im.save(OUT_DIR / f"{name}.png")
    print(f"Saved {name}.png ({im.width}x{im.height})")


def paste_rotated(canvas, child, parent_xy, parent_wh, p_anchor, c_anchor, deg_cw=0.0):
    px = parent_xy[0] + parent_wh[0] * p_anchor[0]
    py = parent_xy[1] + parent_wh[1] * p_anchor[1]
    w, h = child.size
    dx = w * c_anchor[0] - w / 2.0
    dy = h * c_anchor[1] - h / 2.0
    rad = math.radians(deg_cw)
    rx = dx * math.cos(rad) - dy * math.sin(rad)
    ry = dx * math.sin(rad) + dy * math.cos(rad)
    rot = child.rotate(-deg_cw, resample=Image.Resampling.BICUBIC, expand=True)
    rw, rh = rot.size
    canvas.alpha_composite(rot, (round(px - (rw / 2.0 + rx)), round(py - (rh / 2.0 + ry))))


def render_perched(b_key, h_key, t_key, talons_in_front, flip_x=False) -> tuple[Image.Image, tuple[int, int]]:
    """Render onto a local buffer and return (img, foot_contact_xy) to verify perch lock."""
    buf = Image.new("RGBA", (360, 420), (0, 0, 0, 0))
    body, talons = parts[b_key], parts[t_key]
    ba = BODY_ANCHORS[b_key]
    bx, by = 180 - body.width // 2, 130
    if not talons_in_front:
        paste_rotated(buf, talons, (bx, by), body.size, ba["hip"], PART_ANCHORS[t_key])
    buf.alpha_composite(body, (bx, by))
    if talons_in_front:
        paste_rotated(buf, talons, (bx, by), body.size, ba["hip"], PART_ANCHORS[t_key])
    paste_rotated(buf, parts[h_key], (bx, by), body.size, ba["neck"], PART_ANCHORS[h_key])

    hip_x = bx + body.width * ba["hip"][0]
    hip_y = by + body.height * ba["hip"][1]
    tx = hip_x - talons.width * PART_ANCHORS[t_key][0]
    ty = hip_y - talons.height * PART_ANCHORS[t_key][1]
    fc = FOOT_CONTACTS[t_key]
    fx, fy = tx + talons.width * fc[0], ty + talons.height * fc[1]

    if flip_x:
        buf = buf.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        fx = buf.width - fx
    return buf, (round(fx), round(fy))


# Preview Front, 3/4 Right, and 3/4 Left pinned to a red perch marker line
preview = Image.new("RGBA", (1100, 460), (239, 227, 198, 255))
draw = ImageDraw.Draw(preview)
PERCH_Y = 395
draw.line([(40, PERCH_Y), (1060, PERCH_Y)], fill=(180, 70, 50, 180), width=2)

for label, b_key, h_key, t_key, front_t, flip, px in [
    ("Front",     "owl_body_front", "owl_head_front", "owl_talons_front",    True,  False, 200),
    ("3/4 Right", "owl_body_3q",    "owl_head_3q",    "owl_talons_perch_3q", False, False, 550),
    ("3/4 Left",  "owl_body_3q",    "owl_head_3q",    "owl_talons_perch_3q", False, True,  900),
]:
    pose_img, (fx, fy) = render_perched(b_key, h_key, t_key, front_t, flip)
    preview.alpha_composite(pose_img, (px - fx, PERCH_Y - fy))
    draw.ellipse([(px - 4, PERCH_Y - 4), (px + 4, PERCH_Y + 4)], fill=(180, 50, 40, 255))
    draw.text((px - 28, PERCH_Y + 14), label, fill=(60, 45, 30, 255))

preview.save("rig_preview.png")
print("Wrote rig_preview.png (Front + 3/4 Right + 3/4 Left perch-lock check)")
