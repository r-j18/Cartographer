#!/usr/bin/env python3
"""Visual alignment verification renderer for the modular snowy owl rig.

Uses the exact same anchor math as Compose `withTransform`:
  translate(worldJointAnchor)
  rotate(degrees, pivot=Zero)
  scale(sx, sy, pivot=Zero)
  drawImage(bmp, topLeft = -partPivot * partSize)
Mirroring around perchPos.x flips the entire rig horizontally strictly around perchPos.x.

Outputs: tools/owl_rig_verify.png
"""

from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ASSET_DIR = Path("app/src/main/res/drawable-nodpi")
OUT_PATH = Path("tools/owl_rig_verify.png")
PARCHMENT = (0xEF, 0xE3, 0xC6, 255)

# =====================================================================
# RIG ANCHORS (Single Source of Truth -> ported verbatim to Kotlin)
# =====================================================================
# All bodyAnchor values are normalized (0..1) inside the active torso bitmap.
# All partPivot values are normalized (0..1) inside the part bitmap.
# partScale is multiplied by the base rigScale (torso is scale 1.0).
# zOrder: negative = behind torso, 0 = torso, positive = in front of torso.

RIG = {
    "front": {
        "torso": "owl_torso_front",
        "ref": "owl_ref_front",
        # Perch anchor: exact Y where claw tips touch perchPos.y (in torso heights from torso top)
        "foot_contact_y": 1.072,
        "head": {
            "body_anchor": (0.50, 0.095),
            "part_pivot": (0.50, 0.50),
            "scale": 1.92,
            "rot_deg": 0.0,
            "z": 10,
        },
        "talons_a": {
            "file": "owl_talons_front_a",
            "body_anchor": (0.34, 0.72),
            "part_pivot": (0.50, 0.12),
            "scale": 0.45,
            "rot_deg": 0.0,
            "z": 5,
        },
        "talons_b": {
            "file": "owl_talons_front_b",
            "body_anchor": (0.66, 0.72),
            "part_pivot": (0.50, 0.12),
            "scale": 0.45,
            "rot_deg": 0.0,
            "z": 5,
        },
        "shoulder_l": (0.17, 0.24),
        "shoulder_r": (0.83, 0.24),
    },
    "3q_r": {
        "torso": "owl_torso_3q_r",
        "ref": "owl_ref_3q_r",
        "foot_contact_y": 1.064,
        "head": {
            "body_anchor": (0.37, 0.095),
            "part_pivot": (0.52, 0.50),
            "scale": 1.90,
            "rot_deg": 0.0,
            "z": 10,
        },
        "talons_a": {
            "file": "owl_talons_3q_r_a",
            "body_anchor": (0.34, 0.72),
            "part_pivot": (0.54, 0.12),
            "scale": 0.44,
            "rot_deg": 0.0,
            "z": -3,  # far leg behind belly
        },
        "talons_b": {
            "file": "owl_talons_3q_r_b",
            "body_anchor": (0.58, 0.72),
            "part_pivot": (0.50, 0.12),
            "scale": 0.44,
            "rot_deg": 0.0,
            "z": 5,  # near leg in front of belly
        },
        "shoulder_l": (0.18, 0.23),
        "shoulder_r": (0.62, 0.25),
    },
    "3q_l": {
        "torso": "owl_torso_3q_l",
        "ref": "owl_ref_3q_l",
        "foot_contact_y": 1.064,
        "head": {
            "body_anchor": (0.63, 0.095),
            "part_pivot": (0.48, 0.50),
            "scale": 1.92,
            "rot_deg": 0.0,
            "z": 10,
        },
        "talons_a": {
            "file": "owl_talons_3q_r_b",
            "body_anchor": (0.42, 0.72),
            "part_pivot": (0.50, 0.12),
            "scale": 0.44,
            "rot_deg": 0.0,
            "flip_x": True,
            "z": 5,
        },
        "talons_b": {
            "file": "owl_talons_3q_r_a",
            "body_anchor": (0.66, 0.72),
            "part_pivot": (0.54, 0.12),
            "scale": 0.44,
            "rot_deg": 0.0,
            "flip_x": True,
            "z": -3,
        },
        "shoulder_l": (0.38, 0.25),
        "shoulder_r": (0.82, 0.23),
    },
    "wings": {
        "spread_r1": {"part_pivot": (0.12, 0.38), "scale": 0.88},
        "spread_r2": {"part_pivot": (0.88, 0.38), "scale": 0.88},  # already faces LEFT
        "mid_r1":    {"part_pivot": (0.16, 0.16), "scale": 0.86},
        "mid_r2":    {"part_pivot": (0.84, 0.16), "scale": 0.86},  # already faces LEFT
        "folded_l":  {"part_pivot": (0.68, 0.12), "scale": 0.72},
        "folded_r":  {"part_pivot": (0.32, 0.12), "scale": 0.72},
    },
    "talons_tucked": {
        "a": {"body_anchor": (0.36, 0.74), "part_pivot": (0.48, 0.14), "scale": 0.35},
        "b": {"body_anchor": (0.56, 0.74), "part_pivot": (0.48, 0.14), "scale": 0.35},
    },
    "talons_grab": {
        "a": {"body_anchor": (0.36, 0.72), "part_pivot": (0.44, 0.14), "scale": 0.38},
        "b": {"body_anchor": (0.56, 0.72), "part_pivot": (0.44, 0.14), "scale": 0.38},
        "carry_offset": (0.0, 0.29),  # normalized to torso (w, h) below hip anchor
    },
}

_CACHE = {}


def load_img(name: str) -> Image.Image:
    if name not in _CACHE:
        _CACHE[name] = Image.open(ASSET_DIR / f"{name}.png").convert("RGBA")
    return _CACHE[name]


def paste_transformed(
    canvas: Image.Image,
    part: Image.Image,
    world_pivot: tuple[float, float],
    part_pivot: tuple[float, float],
    scale_x: float,
    scale_y: float,
    rot_deg_cw: float = 0.0,
    opacity: float = 1.0,
):
    """Exact equivalent of Compose withTransform { translate(world_pivot); rotate(rot_deg_cw); scale(sx,sy); drawImage(-part_pivot*size) }."""
    w, h = part.size
    sw = max(1, int(round(w * abs(scale_x))))
    sh = max(1, int(round(h * abs(scale_y))))
    img = part.resize((sw, sh), Image.Resampling.LANCZOS)
    if scale_x < 0:
        img = img.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    if scale_y < 0:
        img = img.transpose(Image.Transpose.FLIP_TOP_BOTTOM)

    if opacity < 1.0:
        arr = np.array(img, dtype=np.float32)
        arr[:, :, 3] *= opacity
        img = Image.fromarray(arr.astype(np.uint8), mode="RGBA")

    # Local vector from pivot to image center
    px = (1.0 - part_pivot[0]) * sw if scale_x < 0 else part_pivot[0] * sw
    py = (1.0 - part_pivot[1]) * sh if scale_y < 0 else part_pivot[1] * sh
    dx_c = sw * 0.5 - px
    dy_c = sh * 0.5 - py

    # Rotate around pivot (clockwise positive in screen coords where Y is down -> PIL rotate is CCW)
    rad = np.deg2rad(rot_deg_cw)
    cos_a, sin_a = np.cos(rad), np.sin(rad)
    rdx = dx_c * cos_a - dy_c * sin_a
    rdy = dx_c * sin_a + dy_c * cos_a

    rotated = img.rotate(-rot_deg_cw, resample=Image.Resampling.BICUBIC, expand=True)
    rw, rh = rotated.size
    paste_x = int(round(world_pivot[0] + rdx - rw * 0.5))
    paste_y = int(round(world_pivot[1] + rdy - rh * 0.5))
    canvas.alpha_composite(rotated, dest=(paste_x, paste_y))


def draw_crosshair(draw: ImageDraw.ImageDraw, pos: tuple[float, float], color: tuple, r: int = 6):
    x, y = pos
    draw.line((x - r, y, x + r, y), fill=color, width=2)
    draw.line((x, y - r, x, y + r), fill=color, width=2)
    draw.ellipse((x - 2, y - 2, x + 2, y + 2), fill=color)


def make_scroll_placeholder(w: int = 110, h: int = 44) -> Image.Image:
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((10, 6, w - 10, h - 6), radius=8, fill=(235, 214, 168, 255), outline=(92, 68, 42, 255), width=3)
    d.ellipse((4, 4, 22, h - 4), fill=(210, 185, 134, 255), outline=(92, 68, 42, 255), width=3)
    d.ellipse((w - 22, 4, w - 4, h - 4), fill=(210, 185, 134, 255), outline=(92, 68, 42, 255), width=3)
    # Ribbon
    d.rectangle((w // 2 - 6, 4, w // 2 + 6, h - 4), fill=(158, 52, 48, 255), outline=(92, 32, 30, 255), width=2)
    return im


def assemble_owl(
    pose: str = "front",
    head_state: str = "open",
    rig_scale: float = 0.50,
    perch_pos: tuple[float, float] = (180, 320),
    facing_left: bool = False,
    body_scale_y: float = 1.0,
    torso_pitch_deg: float = 0.0,
    wing_mode: str | None = None,  # None, "spread", "mid", "folded"
    wing_deg: float = 0.0,
    talon_mode: str = "perch",  # "perch", "tucked", "grab"
    carrying: bool = False,
    draw_pivots: bool = True,
    opacity: float = 1.0,
    size: tuple[int, int] = (360, 380),
):
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    cfg = RIG[pose]
    torso = load_img(cfg["torso"])
    tw, th = torso.size[0] * rig_scale, torso.size[1] * rig_scale * body_scale_y

    # Unmirrored local space centered around perch_pos.x
    px, py = perch_pos
    torso_top_y = py - th * cfg["foot_contact_y"]
    torso_left_x = px - tw * 0.5

    def world_pt(anchor_xy):
        return (torso_left_x + tw * anchor_xy[0], torso_top_y + th * anchor_xy[1])

    draw_list = []
    pivots = []

    # Torso
    torso_pivot = world_pt((0.5, 0.5))
    draw_list.append((0, torso, torso_pivot, (0.5, 0.5), rig_scale, rig_scale * body_scale_y, torso_pitch_deg))

    # Head
    h_cfg = cfg["head"]
    head_name = f"owl_head_{pose}_{head_state}"
    head_img = load_img(head_name)
    h_wp = world_pt(h_cfg["body_anchor"])
    draw_list.append((h_cfg["z"], head_img, h_wp, h_cfg["part_pivot"], rig_scale * h_cfg["scale"], rig_scale * h_cfg["scale"], h_cfg["rot_deg"]))
    pivots.append(("neck", h_wp, (255, 60, 180, 255)))

    # Talons
    if talon_mode == "perch":
        for key in ("talons_a", "talons_b"):
            tc = cfg[key]
            t_img = load_img(tc["file"])
            t_wp = world_pt(tc["body_anchor"])
            sx = -rig_scale * tc["scale"] if tc.get("flip_x") else rig_scale * tc["scale"]
            sy = rig_scale * tc["scale"]
            draw_list.append((tc["z"], t_img, t_wp, tc["part_pivot"], sx, sy, tc["rot_deg"]))
            pivots.append((key, t_wp, (40, 160, 255, 255)))
    elif talon_mode == "tucked":
        for key, fname in (("a", "owl_talons_tucked_a"), ("b", "owl_talons_tucked_b")):
            tc = RIG["talons_tucked"][key]
            t_img = load_img(fname)
            t_wp = world_pt(tc["body_anchor"])
            draw_list.append((-2 if key == "a" else 4, t_img, t_wp, tc["part_pivot"], rig_scale * tc["scale"], rig_scale * tc["scale"], 0.0))
            pivots.append((f"tuck_{key}", t_wp, (40, 160, 255, 255)))
    elif talon_mode == "grab":
        for key, fname in (("a", "owl_talons_grab_a"), ("b", "owl_talons_grab_b")):
            tc = RIG["talons_grab"][key]
            t_img = load_img(fname)
            t_wp = world_pt(tc["body_anchor"])
            # Front claws in front of scroll, back claws behind scroll
            z = 6 if key == "b" else -2
            draw_list.append((z, t_img, t_wp, tc["part_pivot"], rig_scale * tc["scale"], rig_scale * tc["scale"], 0.0))
            pivots.append((f"grab_{key}", t_wp, (40, 160, 255, 255)))
        if carrying:
            scroll = make_scroll_placeholder()
            cx, cy = world_pt((0.48, 0.72 + RIG["talons_grab"]["carry_offset"][1]))
            draw_list.append((2, scroll, (cx, cy), (0.5, 0.5), rig_scale * 2.0, rig_scale * 2.0, 4.0))
            pivots.append(("carry", (cx, cy), (255, 165, 0, 255)))

    # Wings
    if wing_mode in ("spread", "mid"):
        w_key_near = f"{wing_mode}_r1"
        w_key_far = f"{wing_mode}_r2"
        wc_near = RIG["wings"][w_key_near]
        wc_far = RIG["wings"][w_key_far]
        sh_near = world_pt(cfg["shoulder_r"])
        sh_far = world_pt(cfg["shoulder_l"])
        # Far wing (r2 is already left-facing — NO horizontal flip!) behind torso
        draw_list.append((-10, load_img(f"owl_wing_{w_key_far}"), sh_far, wc_far["part_pivot"], rig_scale * wc_far["scale"], rig_scale * wc_far["scale"], -wing_deg))
        # Near wing (right) in front of torso
        draw_list.append((8, load_img(f"owl_wing_{w_key_near}"), sh_near, wc_near["part_pivot"], rig_scale * wc_near["scale"], rig_scale * wc_near["scale"], wing_deg))
        pivots.append(("sh_far", sh_far, (40, 200, 90, 255)))
        pivots.append(("sh_near", sh_near, (40, 200, 90, 255)))
    elif wing_mode == "folded":
        wc_l = RIG["wings"]["folded_l"]
        wc_r = RIG["wings"]["folded_r"]
        sh_l = world_pt(cfg["shoulder_l"])
        sh_r = world_pt(cfg["shoulder_r"])
        draw_list.append((3, load_img("owl_wing_folded_l"), sh_l, wc_l["part_pivot"], rig_scale * wc_l["scale"], rig_scale * wc_l["scale"], 0.0))
        draw_list.append((3, load_img("owl_wing_folded_r"), sh_r, wc_r["part_pivot"], rig_scale * wc_r["scale"], rig_scale * wc_r["scale"], 0.0))

    # Draw sorted by zOrder
    draw_list.sort(key=lambda item: item[0])
    for _, bmp, wp, pp, sx, sy, rot in draw_list:
        paste_transformed(layer, bmp, wp, pp, sx, sy, rot, opacity=1.0)

    # Whole-rig mirror strictly around perch_pos.x
    if facing_left:
        # Mirror horizontally around x = perch_pos[0]
        arr = np.array(layer)
        out = np.zeros_like(arr)
        w = arr.shape[1]
        xs = np.arange(w)
        src_xs = (2 * int(round(px)) - xs)
        valid = (src_xs >= 0) & (src_xs < w)
        out[:, xs[valid]] = arr[:, src_xs[valid]]
        layer = Image.fromarray(out, mode="RGBA")
        pivots = [(lbl, (2 * px - x, y), c) for lbl, (x, y), c in pivots]

    if opacity < 1.0:
        arr = np.array(layer, dtype=np.float32)
        arr[:, :, 3] *= opacity
        layer = Image.fromarray(arr.astype(np.uint8), mode="RGBA")

    if draw_pivots:
        d = ImageDraw.Draw(layer)
        for _, pt, color in pivots:
            draw_crosshair(d, pt, color, r=6)
        draw_crosshair(d, perch_pos, (220, 30, 30, 255), r=8)

    return layer


def draw_ref_on_perch(pose: str, rig_scale: float, perch_pos: tuple[float, float], size=(360, 380), opacity=1.0):
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    ref = load_img(RIG[pose]["ref"])
    rw, rh = int(round(ref.size[0] * rig_scale)), int(round(ref.size[1] * rig_scale))
    ref_s = ref.resize((rw, rh), Image.Resampling.LANCZOS)
    if opacity < 1.0:
        arr = np.array(ref_s, dtype=np.float32)
        arr[:, :, 3] *= opacity
        ref_s = Image.fromarray(arr.astype(np.uint8), mode="RGBA")
    x = int(round(perch_pos[0] - rw * 0.5))
    y = int(round(perch_pos[1] - rh))
    layer.alpha_composite(ref_s, dest=(x, y))
    return layer


def draw_cell_guides(draw: ImageDraw.ImageDraw, x0: int, y0: int, cw: int, ch: int, perch_y: int, center_x: int, label: str):
    draw.rectangle((x0, y0, x0 + cw - 1, y0 + ch - 1), outline=(185, 168, 138, 255), width=1)
    draw.line((x0 + 8, y0 + perch_y, x0 + cw - 8, y0 + perch_y), fill=(210, 50, 50, 180), width=1)
    draw.line((x0 + center_x, y0 + 24, x0 + center_x, y0 + ch - 8), fill=(190, 60, 60, 110), width=1)
    draw.text((x0 + 10, y0 + 8), label, fill=(68, 48, 32, 255))


def build_contact_sheet():
    cw, ch = 360, 390
    cols = 6
    rows = 3
    perch = (cw // 2, 338)
    s = 0.50

    sheet = Image.new("RGBA", (cw * cols, ch * rows), PARCHMENT)
    draw = ImageDraw.Draw(sheet)

    # Row 1: Ground-Truth Check (ref vs rig vs 50% overlay for front, 3q_r, 3q_l)
    r1_specs = [
        ("front: rig vs ref", "front", "side"),
        ("front: 50% overlay", "front", "overlay"),
        ("3q_r: rig vs ref", "3q_r", "side"),
        ("3q_r: 50% overlay", "3q_r", "overlay"),
        ("3q_l: rig vs ref", "3q_l", "side"),
        ("3q_l: 50% overlay", "3q_l", "overlay"),
    ]
    for i, (lbl, pose, mode) in enumerate(r1_specs):
        x0, y0 = i * cw, 0
        draw_cell_guides(draw, x0, y0, cw, ch, perch[1], perch[0], lbl)
        if mode == "side":
            ref_img = draw_ref_on_perch(pose, s, perch, (cw, ch))
            rig_img = assemble_owl(pose=pose, rig_scale=s, perch_pos=perch, size=(cw, ch))
            # Shift ref left and rig right slightly inside cell
            ref_shifted = Image.new("RGBA", (cw, ch), (0, 0, 0, 0))
            rig_shifted = Image.new("RGBA", (cw, ch), (0, 0, 0, 0))
            ref_shifted.alpha_composite(ref_img, (-88, 0))
            rig_shifted.alpha_composite(rig_img, (88, 0))
            sheet.alpha_composite(ref_shifted, (x0, y0))
            sheet.alpha_composite(rig_shifted, (x0, y0))
        else:
            ref_img = draw_ref_on_perch(pose, s, perch, (cw, ch), opacity=0.55)
            rig_img = assemble_owl(pose=pose, rig_scale=s, perch_pos=perch, size=(cw, ch), opacity=0.65)
            sheet.alpha_composite(ref_img, (x0, y0))
            sheet.alpha_composite(rig_img, (x0, y0))

    # Row 2: Blink & Flip Stability
    r2_specs = [
        ("front_open", "front", "open", False),
        ("front_blink", "front", "blink", False),
        ("3q_r_open", "3q_r", "open", False),
        ("3q_r_blink", "3q_r", "blink", False),
        ("3q_l_open", "3q_l", "open", False),
        ("3q_r FLIPPED (perch.x)", "3q_r", "open", True),
    ]
    for i, (lbl, pose, hstate, flip) in enumerate(r2_specs):
        x0, y0 = i * cw, ch
        draw_cell_guides(draw, x0, y0, cw, ch, perch[1], perch[0], lbl)
        img = assemble_owl(pose=pose, head_state=hstate, rig_scale=s, perch_pos=perch, facing_left=flip, size=(cw, ch))
        sheet.alpha_composite(img, (x0, y0))

    # Row 3: Motion & Extremes
    fly_perch = (cw // 2, 300)
    r3_specs = [
        ("takeoff crouch", dict(pose="3q_r", rig_scale=s * 0.72, perch_pos=perch, body_scale_y=0.90, talon_mode="perch", wing_mode="mid", wing_deg=-12)),
        ("fly wing-up (+35)", dict(pose="3q_r", rig_scale=s * 0.70, perch_pos=fly_perch, wing_mode="spread", wing_deg=-35, talon_mode="tucked", torso_pitch_deg=-6)),
        ("fly wing-mid (0)", dict(pose="3q_r", rig_scale=s * 0.70, perch_pos=fly_perch, wing_mode="mid", wing_deg=0, talon_mode="tucked", torso_pitch_deg=-4)),
        ("fly wing-down (-35)", dict(pose="3q_r", rig_scale=s * 0.70, perch_pos=fly_perch, wing_mode="spread", wing_deg=35, talon_mode="tucked", torso_pitch_deg=-2)),
        ("landing flare", dict(pose="3q_r", rig_scale=s * 0.72, perch_pos=perch, wing_mode="spread", wing_deg=-22, talon_mode="grab", torso_pitch_deg=8)),
        ("carrying + scroll", dict(pose="3q_r", rig_scale=s * 0.70, perch_pos=fly_perch, wing_mode="spread", wing_deg=-18, talon_mode="grab", carrying=True, torso_pitch_deg=-4)),
    ]
    for i, (lbl, kwargs) in enumerate(r3_specs):
        x0, y0 = i * cw, ch * 2
        draw_cell_guides(draw, x0, y0, cw, ch, kwargs["perch_pos"][1], kwargs["perch_pos"][0], lbl)
        img = assemble_owl(**kwargs, size=(cw, ch))
        sheet.alpha_composite(img, (x0, y0))

    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT_PATH)
    print(f"Wrote verification contact sheet: {OUT_PATH} ({sheet.size[0]}x{sheet.size[1]})")


if __name__ == "__main__":
    build_contact_sheet()
