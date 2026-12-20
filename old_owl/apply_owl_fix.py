#!/usr/bin/env python3
import subprocess
import tempfile
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw

OUT_DIR = Path("app/src/main/res/drawable-nodpi")
ALPHA_THRESH = 15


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
    return img.crop(mask.getbbox())


def fade_edge(img: Image.Image, edge: str = "top", frac: float = 0.25) -> Image.Image:
    out = img.copy()
    w, h = out.size
    fade_h = max(4, int(h * frac))
    grad = Image.new("L", (w, h), 255)
    gdraw = ImageDraw.Draw(grad)
    for i in range(fade_h):
        val = int(255 * (i / fade_h))
        y = i if edge == "top" else (h - 1 - i)
        gdraw.line([(0, y), (w - 1, y)], fill=val)
    out.putalpha(ImageChops.multiply(out.getchannel("A"), grad))
    return out


body_front = Image.open(OUT_DIR / "owl_body_front.png").convert("RGBA")
body_3q = Image.open(OUT_DIR / "owl_body_3q.png").convert("RGBA")
head_front = Image.open(OUT_DIR / "owl_head_front.png").convert("RGBA")
talons_3q = Image.open(OUT_DIR / "owl_talons_perch_3q.png").convert("RGBA")

sheet = ensure_transparent(Path("owl_sheet_fix.png"))
sw, sh = sheet.size

# Re-slice 3/4 head (match front head height, soften bottom neck edge to blend cleanly)
raw_h3q = tight_crop(sheet.crop((0, 0, sw // 2, sh)))
h_scale = (head_front.height * 1.04) / raw_h3q.height
head_3q = fade_edge(
    raw_h3q.resize((round(raw_h3q.width * h_scale), round(raw_h3q.height * h_scale)), Image.Resampling.LANCZOS),
    edge="bottom", frac=0.16,
)
head_3q.save(OUT_DIR / "owl_head_3q.png")

# Re-slice compact front talons (drawn IN FRONT of tail, faded smoothly into white lower belly)
raw_tf = tight_crop(sheet.crop((sw // 2, 0, sw, sh)))
t_scale = (body_front.width * 0.62) / raw_tf.width
talons_front = fade_edge(
    raw_tf.resize((round(raw_tf.width * t_scale), round(raw_tf.height * t_scale)), Image.Resampling.LANCZOS),
    edge="top", frac=0.30,
)
talons_front.save(OUT_DIR / "owl_talons_front.png")

# (body, head, talons, neck, hip, head_anchor, talon_anchor, foot_contact, talons_in_front)
ANCHORS = {
    "front": (body_front, head_front, talons_front, (0.50, 0.16), (0.50, 0.74), (0.50, 0.82), (0.50, 0.12), (0.50, 0.88), True),
    "3q":    (body_3q,    head_3q,    talons_3q,    (0.60, 0.21), (0.62, 0.75), (0.52, 0.86), (0.42, 0.16), (0.50, 0.88), False),
}


def render_pose(key: str, flip_x: bool = False):
    body, head, talons, neck, hip, h_anc, t_anc, foot_c, in_front = ANCHORS[key]
    buf = Image.new("RGBA", (360, 420), (0, 0, 0, 0))
    bx, by = 180 - body.width // 2, 130
    tx = round(bx + body.width * hip[0] - talons.width * t_anc[0])
    ty = round(by + body.height * hip[1] - talons.height * t_anc[1])
    hx = round(bx + body.width * neck[0] - head.width * h_anc[0])
    hy = round(by + body.height * neck[1] - head.height * h_anc[1])
    if not in_front:
        buf.alpha_composite(talons, (tx, ty))
    buf.alpha_composite(body, (bx, by))
    if in_front:
        buf.alpha_composite(talons, (tx, ty))
    buf.alpha_composite(head, (hx, hy))
    fx, fy = tx + talons.width * foot_c[0], ty + talons.height * foot_c[1]
    if flip_x:
        buf = buf.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        fx = buf.width - fx
    return buf, (round(fx), round(fy))


preview = Image.new("RGBA", (1100, 460), (239, 227, 198, 255))
draw = ImageDraw.Draw(preview)
PERCH_Y = 395
draw.line([(40, PERCH_Y), (1060, PERCH_Y)], fill=(180, 70, 50, 180), width=2)

for label, key, flip, px in [("Front", "front", False, 200), ("3/4 Right", "3q", False, 550), ("3/4 Left", "3q", True, 900)]:
    im, (fx, fy) = render_pose(key, flip)
    preview.alpha_composite(im, (px - fx, PERCH_Y - fy))
    draw.ellipse([(px - 4, PERCH_Y - 4), (px + 4, PERCH_Y + 4)], fill=(180, 50, 40, 255))
    draw.text((px - 28, PERCH_Y + 14), label, fill=(60, 45, 30, 255))

preview.save("rig_preview.png")
print("Wrote updated rig_preview.png")
