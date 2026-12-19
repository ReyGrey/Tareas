#!/usr/bin/env python3
"""Genera diablillo.bbmodel (Blockbench, formato free) para hellNaPc.

Uso: python3 tools/gen_diablillo.py  ->  escribe diablillo.bbmodel en la raiz del repo.
Unidades en pixeles de Blockbench (16 = 1 bloque). El frente del modelo mira a -Z (north).
"""
import base64
import json
import random
import struct
import uuid
import zlib
from pathlib import Path

TEX = 64
rng = random.Random(666)


def uid():
    return str(uuid.UUID(int=rng.getrandbits(128), version=4))


# ---------------------------------------------------------------- textura
def hex_rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


pixels = [[(0, 0, 0, 0)] * TEX for _ in range(TEX)]


def put(x, y, c):
    pixels[y][x] = c


COLORS = {
    "skin": "#B3261E",
    "skin_dark": "#7A1712",
    "belly": "#D9583B",
    "horn": "#E8DCC0",
    "horn_tip": "#3A3333",
    "hoof": "#1E1A1A",
    "wing": "#5A0F0F",
    "claw": "#2B2222",
}

# Cada muestra es un bloque de 8x8 con un poco de ruido; al bakear se reduce a 8x8.
swatch = {}
slot = 0
for name, h in COLORS.items():
    base = hex_rgb(h)
    sx, sy = 8 + (slot % 7) * 8, (slot // 7) * 8
    for y in range(8):
        for x in range(8):
            put(sx + x, sy + y, shade(base, rng.uniform(0.9, 1.08)))
    swatch[name] = [sx, sy, sx + 8, sy + 8]
    slot += 1

# Cara frontal de la cabeza (0,0)-(8,8)
skin, dark = hex_rgb(COLORS["skin"]), hex_rgb(COLORS["skin_dark"])
eye, pupil = hex_rgb("#FFD21F"), hex_rgb("#140808")
mouth, fang = hex_rgb("#2A0505"), hex_rgb("#F4F0E6")
for y in range(8):
    for x in range(8):
        put(x, y, shade(skin, rng.uniform(0.93, 1.05)))
for x in (1, 2, 5, 6):
    put(x, 2, dark)                      # cejas
for x, c in ((1, eye), (2, pupil), (5, pupil), (6, eye)):
    put(x, 3, c)                         # ojos
for x in range(2, 6):
    put(x, 5, mouth)                     # boca
put(2, 6, fang); put(5, 6, fang)         # colmillos
put(3, 6, mouth); put(4, 6, mouth)
swatch["face"] = [0, 0, 8, 8]

# Frente del torso (0,8)-(8,16): piel con barriga clara
belly = hex_rgb(COLORS["belly"])
for y in range(8):
    for x in range(8):
        c = belly if 2 <= x <= 5 and 2 <= y <= 6 else skin
        put(x, 8 + y, shade(c, rng.uniform(0.92, 1.05)))
swatch["chest"] = [0, 8, 8, 16]

# Ala (0,16)-(8,24): membrana con borde de hueso
wing = hex_rgb(COLORS["wing"])
for y in range(8):
    for x in range(8):
        c = dark if y == 0 or x in (0, 4) else wing
        put(x, 16 + y, shade(c, rng.uniform(0.9, 1.06)))
swatch["wing_face"] = [0, 16, 8, 24]


def png_bytes():
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in row) for row in pixels)

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", TEX, TEX, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9))
            + chunk(b"IEND", b""))


# ---------------------------------------------------------------- geometria
elements = []


def cube(name, frm, to, mat, front=None, origin=None, rotation=None):
    faces = {}
    for d in ("north", "east", "south", "west", "up", "down"):
        key = front if (d == "north" and front) else mat
        faces[d] = {"uv": swatch[key], "texture": 0}
    e = {
        "name": name, "box_uv": False, "rescale": False, "locked": False,
        "render_order": "default", "allow_mirror_modeling": True,
        "from": frm, "to": to, "autouv": 0, "color": 0,
        "origin": origin or [(frm[i] + to[i]) / 2 for i in range(3)],
        "faces": faces, "type": "cube", "uuid": uid(),
    }
    if rotation:
        e["rotation"] = rotation
    elements.append(e)
    return e["uuid"]


def group(name, origin, children):
    return {
        "name": name, "origin": origin, "color": 0, "uuid": uid(), "export": True,
        "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True,
        "autouv": 0, "children": children,
    }


def mirror(frm, to):
    return [-to[0], frm[1], frm[2]], [-frm[0], to[1], to[2]]


def side(s, frm, to):
    return (frm, to) if s == "l" else mirror(frm, to)


def sx(s, x):
    return x if s == "l" else -x


head = group("h_head", [0, 18, 0], [cube("head", [-4, 18, -4], [4, 26, 4], "skin", front="face")])
for s in ("l", "r"):
    f, t = side(s, [-4.5, 25.5, -1], [-2.5, 28, 1])
    base = cube(f"horn_{s}", f, t, "horn")
    f, t = side(s, [-5, 27.5, -0.5], [-4, 29.5, 0.5])
    tip = cube(f"horn_tip_{s}", f, t, "horn_tip",
               origin=[sx(s, -4.5), 27.5, 0], rotation=[0, 0, sx(s, 20)])
    head["children"] += [base, tip]

arms, wings = [], []
for s in ("l", "r"):
    f, t = side(s, [-5, 10.5, -1], [-3, 17.5, 1])
    a = cube(f"arm_{s}", f, t, "skin")
    f, t = side(s, [-5.25, 8.5, -1.25], [-2.75, 10.5, 1.25])
    c = cube(f"claw_{s}", f, t, "claw")
    arms.append(group(f"arm_{s}", [sx(s, -4), 17, 0], [a, c]))

    f, t = side(s, [-9, 12, 2], [-1.5, 18, 2.5])
    w = cube(f"wing_{s}", f, t, "wing", front="wing_face")
    for d in ("south",):
        elements[-1]["faces"][d]["uv"] = swatch["wing_face"]
    wings.append(group(f"wing_{s}", [sx(s, -1.5), 16, 2.25], [w]))

tail_tip = group("tail_tip", [0, 11, 7],
                 [cube("tail_tip", [-1.5, 9.5, 7], [1.5, 12.5, 8.5], "skin_dark")])
tail = group("tail", [0, 11, 2],
             [cube("tail", [-0.75, 10.25, 2], [0.75, 11.75, 7], "skin"), tail_tip])

body = group("body", [0, 10, 0],
             [cube("torso", [-3, 10, -2], [3, 18, 2], "skin", front="chest"),
              head, *arms, *wings, tail])

legs = []
for s in ("l", "r"):
    f, t = side(s, [-3, 2, -1.5], [0, 10, 1.5])
    leg = cube(f"leg_{s}", f, t, "skin_dark")
    f, t = side(s, [-3.25, 0, -1.75], [0.25, 2, 1.75])
    hoof = cube(f"hoof_{s}", f, t, "hoof")
    legs.append(group(f"leg_{s}", [sx(s, -1.5), 10, 0], [leg, hoof]))

root = group("diablillo", [0, 0, 0], [body, *legs])

bones = {}


def index(g):
    bones[g["name"]] = g["uuid"]
    for c in g["children"]:
        if isinstance(c, dict):
            index(c)


index(root)


# ---------------------------------------------------------------- animaciones
def kf(channel, t, x=0, y=0, z=0, interp="catmullrom"):
    return {"channel": channel, "data_points": [{"x": str(x), "y": str(y), "z": str(z)}],
            "time": t, "interpolation": interp, "uuid": uid(), "color": -1}


def anim(name, loop, length, tracks):
    animators = {}
    for bone, frames in tracks.items():
        animators[bones[bone]] = {"name": bone, "type": "bone", "keyframes": frames}
    return {"uuid": uid(), "name": name, "loop": loop, "override": False, "length": length,
            "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "",
            "start_delay": "", "loop_delay": "", "animators": animators}


def cycle(channel, length, values, axis):
    """Keyframes repartidos uniformemente; el ultimo valor repite el primero para cerrar el loop."""
    n = len(values)
    out = []
    for i, v in enumerate(values + [values[0]]):
        xyz = {"x": 0, "y": 0, "z": 0}
        xyz[axis] = v
        out.append(kf(channel, round(length * i / n, 4), **xyz))
    return out


idle = anim("idle", "loop", 2, {
    "body": cycle("position", 2, [0, 0.5], "y"),
    "h_head": cycle("rotation", 2, [0, -4, 0, 3], "x"),
    "arm_l": cycle("rotation", 2, [0, -5], "z"),
    "arm_r": cycle("rotation", 2, [0, 5], "z"),
    "wing_l": cycle("rotation", 2, [10, 30], "y"),
    "wing_r": cycle("rotation", 2, [-10, -30], "y"),
    "tail": cycle("rotation", 2, [-15, 0, 15, 0], "y"),
    "tail_tip": cycle("rotation", 2, [0, -10, 0, 10], "y"),
})

walk = anim("walk", "loop", 1, {
    "leg_l": cycle("rotation", 1, [30, 0, -30, 0], "x"),
    "leg_r": cycle("rotation", 1, [-30, 0, 30, 0], "x"),
    "arm_l": cycle("rotation", 1, [-25, 0, 25, 0], "x"),
    "arm_r": cycle("rotation", 1, [25, 0, -25, 0], "x"),
    "body": cycle("position", 1, [0, 0.6], "y"),
    "wing_l": cycle("rotation", 1, [5, 40], "y"),
    "wing_r": cycle("rotation", 1, [-5, -40], "y"),
    "tail": cycle("rotation", 1, [-20, 20], "y"),
})

attack = anim("attack", "once", 0.6, {
    "arm_r": [kf("rotation", 0), kf("rotation", 0.2, x=-120), kf("rotation", 0.35, x=30),
              kf("rotation", 0.6)],
    "body": [kf("rotation", 0), kf("rotation", 0.2, y=-15), kf("rotation", 0.35, y=10),
             kf("rotation", 0.6)],
    "h_head": [kf("rotation", 0), kf("rotation", 0.25, x=10), kf("rotation", 0.6)],
})

# ---------------------------------------------------------------- proyecto
model = {
    "meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
    "name": "diablillo",
    "model_identifier": "",
    "visible_box": [1, 2, 0],
    "variable_placeholders": "",
    "variable_placeholder_buttons": [],
    "timeline_setups": [],
    "unhandled_root_fields": {},
    "resolution": {"width": TEX, "height": TEX},
    "elements": elements,
    "outliner": [root],
    "textures": [{
        "path": "", "name": "diablillo.png", "folder": "", "namespace": "", "id": "0",
        "width": TEX, "height": TEX, "uv_width": TEX, "uv_height": TEX, "particle": False,
        "render_mode": "default", "render_sides": "auto", "frame_time": 1,
        "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False,
        "visible": True, "internal": True, "saved": False, "uuid": uid(),
        "source": "data:image/png;base64," + base64.b64encode(png_bytes()).decode(),
    }],
    "animations": [idle, walk, attack],
}

out = Path(__file__).resolve().parent.parent / "diablillo.bbmodel"
out.write_text(json.dumps(model, indent=1))
print(f"{out} -> {len(elements)} cubos, bones: {', '.join(bones)}")
