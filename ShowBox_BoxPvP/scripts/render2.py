"""Render mejorado de un .schem (Sponge v2/v3).

- Isometrica con cubos reales (cara superior en rombo + 2 caras laterales), 4 angulos.
- Vidrio y agua translucidos (mezcla alfa sobre lo que hay detras).
- Variacion de color por bloque, bordes de bloque y luz segun altura.
- Planta 2D con relieve (hillshade) y vidrio translucido.

Uso: python render2.py ShowBox.schem carpeta_salida [--k 2]
"""
import sys
import time
import numpy as np
import nbtlib
from PIL import Image, ImageDraw

from colors import color_for

args = [a for a in sys.argv[1:] if not a.startswith("--")]
SRC = args[0] if args else "ShowBox.schem"
OUT = args[1] if len(args) > 1 else "."
K = int(sys.argv[sys.argv.index("--k") + 1]) if "--k" in sys.argv else 2
BG_TOP, BG_BOTTOM = np.array((38, 44, 58)), np.array((14, 15, 20))

t0 = time.time()


def log(msg):
    print(f"[{time.time() - t0:6.1f}s] {msg}", flush=True)


# ------------------------------------------------------------------ carga
log("Cargando schematic")
s = nbtlib.load(SRC)
s = s.get("Schematic", s)
W, H, L = int(s["Width"]), int(s["Height"]), int(s["Length"])
blocks = s["Blocks"] if "Blocks" in s else s  # v3 o v2
palette = {int(v): k for k, v in blocks["Palette"].items()}
data = blocks["Data"] if "Data" in blocks else s["BlockData"]

npal = max(palette) + 1
pal_rgb = np.zeros((npal, 3), np.float32)
pal_kind = np.zeros(npal, np.uint8)  # 0 nada, 1 opaco, 2 translucido
pal_alpha = np.zeros(npal, np.float32)
for i, name in palette.items():
    n = name.split("[")[0].replace("minecraft:", "")
    c = color_for(name)
    if c is None:
        continue
    pal_rgb[i] = c
    if "glass" in n:
        pal_kind[i], pal_alpha[i] = 2, (0.22 if n in ("glass", "glass_pane") else 0.45)
    elif n == "water":
        pal_kind[i], pal_alpha[i] = 2, 0.65
    else:
        pal_kind[i] = 1

log("Decodificando bloques")
d = np.asarray(data, dtype=np.int8).view(np.uint8)
ends = np.nonzero(d < 128)[0]
starts = np.concatenate(([0], ends[:-1] + 1))
vals = (d[starts] & 127).astype(np.uint32)
for j in (1, 2):
    m = (ends - starts) >= j
    vals[m] |= (d[starts[m] + j] & 127).astype(np.uint32) << (7 * j)
vol = vals.astype(np.uint16).reshape(H, L, W)  # (y, z, x)
del d, ends, starts, vals

kind = pal_kind[vol]
opaque = kind == 1
trans = kind == 2
del kind


def surface(mask, blockers):
    """Voxeles de `mask` con algun vecino que no sea `blockers`."""
    pad = np.pad(blockers, 1, constant_values=False)
    exp = np.zeros_like(mask)
    for dy, dz, dx in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
        exp |= ~pad[1 + dy:1 + dy + H, 1 + dz:1 + dz + L, 1 + dx:1 + dx + W]
    return exp & mask


log("Buscando superficies")
op_y, op_z, op_x = np.nonzero(surface(opaque, opaque))
tr_y, tr_z, tr_x = np.nonzero(surface(trans, trans | opaque))
op_id = vol[op_y, op_z, op_x]
tr_id = vol[tr_y, tr_z, tr_x]
log(f"  opacos: {len(op_x):,}  translucidos: {len(tr_x):,}")


def jitter(x, y, z, amp=0.07):
    h = (x.astype(np.int64) * 73856093) ^ (y.astype(np.int64) * 19349663) ^ (z.astype(np.int64) * 83492791)
    return 1.0 + amp * ((h % 1001) / 500.0 - 1.0)


# ------------------------------------------------------------------ sprite isometrico
def cube_template(k):
    """Mascara de un cubo isometrico 4k x 4k: 1 = arriba, 2 = izquierda, 3 = derecha; borde aparte."""
    w = h = 4 * k
    face = np.zeros((h, w), np.uint8)
    edge = np.zeros((h, w), bool)
    cx = 2 * k
    for py in range(h):
        for px in range(w):
            fx = px + 0.5 - cx
            fy = py + 0.5
            if fy <= 2 * k:  # zona del rombo superior
                if abs(fx) / (2 * k) + abs(fy - k) / k <= 1.0:
                    face[py, px] = 1
                    edge[py, px] = abs(fx) / (2 * k) + abs(fy - k) / k > 1.0 - 1.2 / (2 * k)
                    continue
            # caras laterales: entre la linea inferior del rombo y la misma desplazada 2k hacia abajo
            top_line = k + (1 - abs(fx) / (2 * k)) * k
            if top_line < fy <= top_line + 2 * k and abs(fx) <= 2 * k:
                face[py, px] = 2 if fx < 0 else 3
                edge[py, px] = (fy > top_line + 2 * k - 1) or abs(fx) > 2 * k - 1 or abs(fx) < 0.6
    return face, edge


FACE, EDGE = cube_template(K)
TPL = [(oy, ox, FACE[oy, ox], EDGE[oy, ox]) for oy, ox in zip(*np.nonzero(FACE))]
FACE_SHADE = {1: 1.0, 2: 0.80, 3: 0.62}


def project(x, y, z):
    sx = (x.astype(np.int64) - z) * 2 * K
    sy = (x.astype(np.int64) + z) * K - y.astype(np.int64) * 2 * K
    depth = x.astype(np.int64) + z + y
    return sx, sy, depth


def splat(sx, sy, depth, rgb, Wimg, Himg, shaded=True):
    """Pinta cubos con z-buffer. Devuelve (color, zbuffer)."""
    img = np.zeros((Himg * Wimg, 3), np.float32)
    zb = np.full(Himg * Wimg, -1, np.int64)
    order = np.argsort(-depth, kind="stable")  # cercanos primero
    sx, sy, depth, rgb = sx[order], sy[order], depth[order], rgb[order]
    for oy, ox, f, e in TPL:
        p = (sy + oy) * Wimg + (sx + ox)
        ps, first = np.unique(p, return_index=True)  # primero = mas cercano
        dz = depth[first]
        upd = dz > zb[ps]
        if not upd.any():
            continue
        ps, first = ps[upd], first[upd]
        zb[ps] = dz[upd]
        img[ps] = rgb[first] * ((FACE_SHADE[f] * (0.86 if e else 1.0)) if shaded else 1.0)
    return img, zb


def rotate(x, z, view):
    if view == 0:
        return x, z
    if view == 1:
        return z, (W - 1) - x
    if view == 2:
        return (W - 1) - x, (L - 1) - z
    return (L - 1) - z, x


def base_color(ids, x, y, z):
    light = (0.82 + 0.18 * (y / H))[:, None]
    return pal_rgb[ids] * jitter(x, y, z)[:, None] * light


def background(Himg, Wimg):
    t = np.linspace(0, 1, Himg)[:, None, None]
    return np.broadcast_to(BG_TOP * (1 - t) + BG_BOTTOM * t, (Himg, Wimg, 3)).reshape(-1, 3).astype(np.float32)


def crop(img, mask, margin=20):
    ys, xs = np.nonzero(mask)
    return img[max(0, ys.min() - margin):ys.max() + margin, max(0, xs.min() - margin):xs.max() + margin]


def save(arr, name, preview_w=2400):
    im = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8))
    im.save(f"{OUT}/{name}.png", optimize=True)
    if im.width > preview_w:
        r = preview_w / im.width
        im.resize((preview_w, int(im.height * r)), Image.LANCZOS).save(f"{OUT}/{name}_preview.png", optimize=True)
    log(f"  guardado {name}.png ({im.width}x{im.height})")


ANGLE_NAMES = ["sureste", "noreste", "noroeste", "suroeste"]
op_rgb = base_color(op_id, op_x, op_y, op_z)
tr_rgb = base_color(tr_id, tr_x, tr_y, tr_z)
tr_a = pal_alpha[tr_id]

for view in range(4):
    for with_glass in (True, False):
        tag = f"iso_{ANGLE_NAMES[view]}" + ("" if with_glass else "_sin_vidrio")
        log(f"Isometrica {tag}")
        ox_, oz_ = rotate(op_x, op_z, view)
        tx_, tz_ = rotate(tr_x, tr_z, view)
        osx, osy, od = project(ox_, op_y, oz_)
        tsx, tsy, td = project(tx_, tr_y, tz_)
        allx = np.concatenate([osx, tsx])
        ally = np.concatenate([osy, tsy])
        minx, miny = allx.min(), ally.min()
        Wimg = int(allx.max() - minx) + 4 * K + 1
        Himg = int(ally.max() - miny) + 4 * K + 1
        img, zb = splat(osx - minx, osy - miny, od, op_rgb, Wimg, Himg)
        bg = background(Himg, Wimg)
        filled = zb >= 0
        out = np.where(filled[:, None], img, bg)
        if with_glass and len(tsx):
            gimg, gzb = splat(tsx - minx, tsy - miny, td, tr_rgb * 1.0, Wimg, Himg)
            # alfa por pixel: rasterizamos alfa como un canal de color
            aimg, _ = splat(tsx - minx, tsy - miny, td, np.repeat(tr_a[:, None], 3, 1), Wimg, Himg, shaded=False)
            alpha = aimg[:, 0]
            front = gzb > zb
            a = (alpha * front)[:, None]
            out = out * (1 - a) + gimg * a
            filled |= front
        out = out.reshape(Himg, Wimg, 3)
        save(crop(out, filled.reshape(Himg, Wimg)), tag)

# ------------------------------------------------------------------ planta 2D
log("Planta 2D")
SCALE = 3


def top_view(include_glass):
    m = opaque | (trans if include_glass else False)
    flip = m[::-1]
    has = flip.any(0)
    y = (H - 1) - flip.argmax(0)  # (z, x)
    zz, xx = np.indices((L, W))
    ids = vol[y, zz, xx]
    rgb = pal_rgb[ids] * jitter(xx, y, zz)[..., None]
    # relieve: luz desde el noroeste
    hy = y.astype(np.float32)
    gx = np.gradient(hy, axis=1)
    gz = np.gradient(hy, axis=0)
    shade = np.clip(1.0 + 0.10 * (-gx - gz), 0.6, 1.25)
    hn = (hy - hy[has].min()) / max(1.0, np.ptp(hy[has]))
    rgb = rgb * (shade * (0.75 + 0.25 * hn))[..., None]
    if not include_glass:
        return rgb, has
    # vidrio translucido por encima del opaco
    oflip = opaque[::-1]
    oy = (H - 1) - oflip.argmax(0)
    ohas = oflip.any(0)
    base = pal_rgb[vol[oy, zz, xx]] * jitter(xx, oy, zz)[..., None]
    gshade = (0.75 + 0.25 * (oy - oy[ohas].min()) / max(1, np.ptp(oy[ohas])))
    base = base * gshade[..., None]
    is_t = pal_kind[ids] == 2
    a = (pal_alpha[ids] * is_t)[..., None]
    rgb = np.where(is_t[..., None], base * (1 - a) + pal_rgb[ids] * a, rgb)
    return rgb, has | ohas


for g in (True, False):
    rgb, has = top_view(g)
    bg = np.array((20, 22, 28), np.float32)
    img = np.where(has[..., None], rgb, bg)
    img = np.repeat(np.repeat(img, SCALE, 0), SCALE, 1)
    # rejilla cada 16 bloques (chunks) muy sutil
    img[::16 * SCALE] *= 0.9
    img[:, ::16 * SCALE] *= 0.9
    save(crop(img, np.repeat(np.repeat(has, SCALE, 0), SCALE, 1), 10),
         "planta_2d" + ("" if g else "_sin_vidrio"))

log("Listo")
