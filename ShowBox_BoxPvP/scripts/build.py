"""Construye ShowBox_BoxPvP.schem a partir de ShowBox.schem.

Pasos:
  1. Ampliar sala grande (spawn) y sala chica (crates/mina).
  2. Sala nueva: Arena PvP + 4 minas, conectada por un tunel a la sala chica.
  3. Decoracion de las zonas nuevas (arboles, faroles, bancos, flores, nubes, colinas).
  4. Personajes nuevos (pixel-art) con su nombre en los huecos de las paredes.

Uso: python build.py ShowBox.schem salida.schem
"""
import sys
import time
import numpy as np

from schem_io import Schem
from expand import Room, insert

SRC = sys.argv[1] if len(sys.argv) > 1 else "../Tareas/ShowBox.schem"
DST = sys.argv[2] if len(sys.argv) > 2 else "ShowBox_BoxPvP.schem"
t0 = time.time()


def log(m):
    print(f"[{time.time() - t0:6.1f}s] {m}", flush=True)


log("Cargando")
s = Schem.load(SRC)
air_ids = [i for i, n in enumerate(s.palette) if n.split("[")[0] in
           ("minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:light")]

# ---------------------------------------------------------------- 1. ampliar
BIG = Room(199, 469, 204, 475, y_floor=51, y_rim=246)
SMALL = Room(242, 427, 476, 629, y_floor=176, y_rim=270)
NZ_BIG, NX_BIG, NZ_SMALL, NX_SMALL = 64, 64, 40, 20


def lift_object(y0, y1, z0, z1, x0, x1, colmask):
    """Saca un objeto (para que los cortes no lo partan). Devuelve (bloque, mascara 3D, origen)."""
    AIR = s.id("air")
    box = s.vol[y0:y1, z0:z1, x0:x1].copy()
    m = np.broadcast_to(colmask[None], box.shape) & ~np.isin(box, air_ids)
    s.vol[y0:y1, z0:z1, x0:x1][m] = AIR
    return box, m, (y0, z0, x0)


def drop_object(obj, dy=0, dz=0, dx=0):
    box, m, (y0, z0, x0) = obj
    tgt = s.vol[y0 + dy:y0 + dy + box.shape[0], z0 + dz:z0 + dz + box.shape[1], x0 + dx:x0 + dx + box.shape[2]]
    tgt[m] = box[m]


# figura roja del suelo (sala grande): la cruzan los dos cortes
fig_cols = np.load("fig_mask.npy")               # (z 330..469, x 270..399)
figure = lift_object(53, 61, 330, 330 + fig_cols.shape[0], 270, 270 + fig_cols.shape[1], fig_cols)

log("Ampliando sala grande en Z (+%d)" % NZ_BIG)
insert(s, BIG, "z", 377, NZ_BIG, air_ids=air_ids)
BIG = BIG.shifted("z", 377, NZ_BIG)
SMALL = SMALL.shifted("z", 377, NZ_BIG)

log("Ampliando sala grande en X (+%d)" % NX_BIG)
insert(s, BIG, "x", 369, NX_BIG, span=(0, SMALL.z0), air_ids=air_ids)
BIG = BIG.shifted("x", 369, NX_BIG)
# la figura (centro z~403 >= 377, x~333 < 369) se mueve entera igual que su entorno:
# +NZ_BIG en z, sin cambio en x (queda en la misma posicion respecto a la charca y las plataformas)
drop_object(figure, dz=NZ_BIG)

cz = 572 + NZ_BIG
log("Ampliando sala chica en Z (+%d)" % NZ_SMALL)
insert(s, SMALL, "z", cz, NZ_SMALL, air_ids=air_ids)
SMALL = SMALL.shifted("z", cz, NZ_SMALL)

H, L, W = s.vol.shape
for cx in (389, 258):
    log("Ampliando sala chica en X en x=%d (+%d)" % (cx, NX_SMALL))
    insert(s, SMALL, "x", cx, NX_SMALL, span=(SMALL.z0, s.vol.shape[1]), air_ids=air_ids)
    SMALL = SMALL.shifted("x", cx, NX_SMALL)

print("BIG", vars(BIG))
print("SMALL", vars(SMALL))
print("shape", s.vol.shape)

if "--solo-ampliar" in sys.argv:
    s.save(DST)
    log("Guardado " + DST)
    sys.exit(0)

# ================================================================ utilidades de construccion
from art import CHARACTERS, COLORS, grid, outlined, text_rows

V = s.vol
H, L, W = V.shape
rng = np.random.default_rng(7)
AIR = s.id("air")
AIRS = np.array(air_ids + [AIR])


def B(name):
    return s.id(name)


LEAVES = {k: B(f"{k}_leaves[distance=7,persistent=true,waterlogged=false]") for k in ("oak", "birch", "spruce", "azalea")}
LOG = {k: B(f"{k}_log[axis=y]") for k in ("oak", "birch", "spruce")}
LANTERN = B("lantern[hanging=false,waterlogged=false]")
LIGHT = B("light[level=15,waterlogged=false]")
GRASS_TOPS = ["lime_concrete_powder", "lime_wool", "green_concrete_powder", "lime_concrete"]
FLOWERS = ["poppy", "dandelion", "cornflower", "oxeye_daisy", "allium", "azure_bluet", "short_grass", "short_grass", "short_grass"]


def put(y, z, x, bid, only_air=True):
    if 0 <= y < H and 0 <= z < L and 0 <= x < W:
        if not only_air or V[y, z, x] in AIRS:
            V[y, z, x] = bid


def box(y0, y1, z0, z1, x0, x1, bid):
    V[y0:y1 + 1, z0:z1 + 1, x0:x1 + 1] = bid


def blob(cy, cz, cx, ry, rz, rx, bid, only_air=True, jag=0.25):
    for y in range(int(cy - ry), int(cy + ry) + 1):
        for z in range(int(cz - rz), int(cz + rz) + 1):
            for x in range(int(cx - rx), int(cx + rx) + 1):
                d = ((y - cy) / ry) ** 2 + ((z - cz) / rz) ** 2 + ((x - cx) / rx) ** 2
                if d <= 1 - jag * rng.random():
                    put(y, z, x, bid, only_air)


def oak_tree(y, z, x, kind="oak"):
    h = int(rng.integers(5, 8))
    for i in range(h):
        put(y + i, z, x, LOG[kind], only_air=False)
    blob(y + h, z, x, 3, 3.5, 3.5, LEAVES[kind])
    blob(y + h + 2, z, x, 2, 2.5, 2.5, LEAVES[kind])


def spruce_tree(y, z, x):
    h = int(rng.integers(9, 13))
    for i in range(h):
        put(y + i, z, x, LOG["spruce"], only_air=False)
    for i in range(2, h + 2):
        r = max(0.6, (h + 2 - i) * 0.42)
        if i % 2 == 0:
            r += 0.6
        for dz in range(-int(r), int(r) + 1):
            for dx in range(-int(r), int(r) + 1):
                if dz * dz + dx * dx <= r * r + 0.3 and (dz or dx or i >= h):
                    put(y + i, z + dz, x + dx, LEAVES["spruce"])


def bush(y, z, x):
    blob(y + 1, z, x, 1.6, 2.4, 2.4, LEAVES[rng.choice(["oak", "azalea"])])


def lamp_post(y, z, x):
    post = B("dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]")
    for i in range(4):
        put(y + i, z, x, post, only_air=False)
    put(y + 4, z, x, LANTERN, only_air=False)


def bench(y, z, x, along_x=True):
    st = B("spruce_stairs[facing=%s,half=bottom,shape=straight,waterlogged=false]" % ("north" if along_x else "west"))
    for i in range(-1, 2):
        put(y, z + (0 if along_x else i), x + (i if along_x else 0), st, only_air=False)


def flowers(y, z, x):
    for _ in range(int(rng.integers(4, 9))):
        put(y, z + int(rng.integers(-2, 3)), x + int(rng.integers(-2, 3)), B(str(rng.choice(FLOWERS))))


def rock(y, z, x):
    blob(y, z, x, 2.2, rng.uniform(2, 3.5), rng.uniform(2, 3.5), B(str(rng.choice(["andesite", "stone", "cobblestone", "tuff"]))), jag=0.35)


grass_ids = np.array([i for i, n in enumerate(s.palette) if n.split("[")[0].replace("minecraft:", "") in GRASS_TOPS])


def surface_top(y_lo, y_hi, z0, z1, x0, x1):
    sub = V[y_lo:y_hi, z0:z1, x0:x1]
    solid = ~np.isin(sub, AIRS)
    f = solid[::-1]
    has = f.any(0)
    top = np.where(has, y_hi - 1 - f.argmax(0), -1)
    zz, xx = np.indices(top.shape)
    tb = sub[np.clip(top - y_lo, 0, None), zz, xx]
    return top, tb


def decorate(region, y_lo, y_hi, spacing=8, weights=None):
    """region: lista de rectangulos (z0,z1,x0,x1). Coloca decoracion sobre pasto liso."""
    weights = weights or {"oak": 3, "birch": 1, "spruce": 2, "bush": 3, "lamp": 2, "bench": 1, "flowers": 3}
    kinds = list(weights)
    p = np.array([weights[k] for k in kinds], float)
    p /= p.sum()
    placed = []
    for (z0, z1, x0, x1) in region:
        top, tb = surface_top(y_lo, y_hi, z0, z1, x0, x1)
        ok = np.isin(tb, grass_ids) & (top >= 0)
        # superficie plana alrededor (3x3)
        cand = list(zip(*np.nonzero(ok)))
        rng.shuffle(cand)
        for (dz, dx) in cand[: max(1, len(cand) // 6)]:
            z, x = z0 + dz, x0 + dx
            y = int(top[dz, dx]) + 1
            if any(abs(z - a) < spacing and abs(x - b) < spacing for a, b in placed):
                continue
            nb = top[max(0, dz - 2):dz + 3, max(0, dx - 2):dx + 3]
            if nb.max() != nb.min():
                continue
            if not np.isin(V[y:y + 12, z, x], AIRS).all():
                continue
            k = rng.choice(kinds, p=p)
            if k == "oak":
                oak_tree(y, z, x)
            elif k == "birch":
                oak_tree(y, z, x, "birch")
            elif k == "spruce":
                spruce_tree(y, z, x)
            elif k == "bush":
                bush(y, z, x)
            elif k == "lamp":
                lamp_post(y, z, x)
            elif k == "bench":
                bench(y, z, x, bool(rng.integers(0, 2)))
            elif k == "flowers":
                flowers(y, z, x)
            placed.append((z, x))
    return len(placed)


def paint(rows, origin, u_axis, v_up=True, scale=1, depth_axis=None, depth=1, colors=None, fg=None):
    """Pinta un grid en un plano vertical.
    origin=(y,z,x) esquina inferior izquierda; u_axis=(dz,dx) direccion de las columnas.
    depth_axis=(dz,dx) hacia el interior de la sala; depth = grosor."""
    colors = colors or COLORS
    y0, z0, x0 = origin
    h = len(rows)
    for r, row in enumerate(rows):
        for c, ch in enumerate(row):
            if ch == ".":
                continue
            bid = B(colors.get(ch, fg or "white_concrete"))
            for sy in range(scale):
                for su in range(scale):
                    yy = y0 + (h - 1 - r) * scale + sy
                    uu = c * scale + su
                    for d in range(depth):
                        zz = z0 + u_axis[0] * uu + (depth_axis[0] * d if depth_axis else 0)
                        xx = x0 + u_axis[1] * uu + (depth_axis[1] * d if depth_axis else 0)
                        put(yy, zz, xx, bid, only_air=False)


# ================================================================ 2. ARENA PVP + MINAS
AX0, AX1, AZ0, AZ1 = 500, 712, 600, 812   # caja exterior
FLOOR_Y = 176                            # bedrock
GROUND = 180                             # nivel del pasto (igual que la sala chica)
WALL_TOP = 285
RIM0, RIM1 = 278, 285
GLASS_Y = 286
T = 3                                    # grosor de pared
log("Construyendo Arena PvP")

zz, xx = np.mgrid[AZ0:AZ1 + 1, AX0:AX1 + 1]
inside = (zz >= AZ0 + T) & (zz <= AZ1 - T) & (xx >= AX0 + T) & (xx <= AX1 - T)

# suelo con colinas suaves
hn = (np.sin(xx / 17.0) + np.sin(zz / 23.0 + 1.3) + 0.6 * np.sin((xx + zz) / 11.0)) / 2.6
hill = np.clip(np.round(hn * 3), 0, 3).astype(int)
cxm, czm = (AX0 + AX1) / 2, (AZ0 + AZ1) / 2
dist_c = np.hypot(xx - cxm, zz - czm)
hill = np.where(dist_c < 22, 0, hill)            # centro plano (zona de combate)
tunnel_zone = (np.abs(zz - 651) < 18) & (xx < AX0 + 30)
hill = np.where(tunnel_zone, 0, hill)

grass_pick = rng.choice([B(n) for n in GRASS_TOPS[:3]], size=zz.shape, p=[0.5, 0.3, 0.2])
for (z_, x_), _ in np.ndenumerate(zz):
    pass
Z_, X_ = zz - AZ0, xx - AX0
box(FLOOR_Y, FLOOR_Y, AZ0, AZ1, AX0, AX1, B("bedrock"))
for z in range(AZ0, AZ1 + 1):
    for x in range(AX0, AX1 + 1):
        top = GROUND + hill[z - AZ0, x - AX0]
        V[FLOOR_Y + 1:top, z, x] = B("brown_concrete_powder")
        V[top, z, x] = grass_pick[z - AZ0, x - AX0]

# paredes: cielo pintado + colinas + nubes en la cara interior
SKY, SKY2 = B("light_blue_concrete"), B("light_blue_concrete_powder")
HILL1, HILL2 = B("green_concrete_powder"), B("lime_concrete_powder")
CLOUD, CLOUD2 = B("white_concrete"), B("white_concrete_powder")
walls = [  # (nombre, eje u (dz,dx), origen u, largo, hacia dentro (dz,dx), coordenada fija)
    ("N", (0, 1), AX0, AX1 - AX0 + 1, (1, 0), ("z", AZ0)),
    ("S", (0, 1), AX0, AX1 - AX0 + 1, (-1, 0), ("z", AZ1)),
    ("W", (1, 0), AZ0, AZ1 - AZ0 + 1, (0, 1), ("x", AX0)),
    ("E", (1, 0), AZ0, AZ1 - AZ0 + 1, (0, -1), ("x", AX1)),
]
for name, u, u0, n, inn, (fa, fv) in walls:
    us = np.arange(n)
    h1 = GROUND + 18 + (9 * np.sin(us / 19.0 + len(name)) + 5 * np.sin(us / 7.3)).astype(int)
    h2 = GROUND + 10 + (6 * np.sin(us / 13.0 + 2) + 3 * np.sin(us / 5.1)).astype(int)
    for k in range(T):
        f = fv + (k if inn[0] + inn[1] > 0 else -k)
        for i in us:
            if fa == "z":
                col = V[:, f, u0 + i]
            else:
                col = V[:, u0 + i, f]
            col[FLOOR_Y:WALL_TOP + 1] = SKY if k < T - 1 else SKY2
            col[FLOOR_Y:h1[i]] = HILL1
            col[FLOOR_Y:h2[i]] = HILL2
            col[RIM0:RIM1 + 1] = B("cyan_concrete")
            if (i // 14) % 5 == 0:
                col[RIM0:RIM1 + 1] = B("white_concrete")
    # nubes (1 bloque hacia dentro sobre la cara interior)
    for c in range(n // 30):
        cu = int(rng.integers(10, n - 10))
        cy = int(rng.integers(GROUND + 40, RIM0 - 8))
        for _ in range(4):
            du, dy = rng.integers(-7, 8), rng.integers(-2, 3)
            ru, ry = rng.uniform(3, 6), rng.uniform(2, 3.5)
            for a in range(int(-ru), int(ru) + 1):
                for b in range(int(-ry), int(ry) + 1):
                    if (a / ru) ** 2 + (b / ry) ** 2 <= 1:
                        uu = cu + du + a
                        if not (3 <= uu < n - 3):
                            continue
                        yy = cy + dy + b
                        fd = fv + (T if inn[0] + inn[1] > 0 else -T)
                        for d in (T - 1, T):
                            fdd = fv + (d if inn[0] + inn[1] > 0 else -d)
                            if fa == "z":
                                V[yy, fdd, u0 + uu] = CLOUD if d == T else CLOUD2
                            else:
                                V[yy, u0 + uu, fdd] = CLOUD if d == T else CLOUD2

# techo de vidrio con rayas onduladas (como el original)
wave = np.sin(xx / 9.0) + np.sin(zz / 13.0 + 0.7) + 0.7 * np.sin((xx - zz) / 21.0)
glass = np.where(np.sin(wave * 2.2) > 0, B("blue_stained_glass"), B("white_stained_glass"))
V[GLASS_Y, AZ0:AZ1 + 1, AX0:AX1 + 1] = glass

# --- minas (4 esquinas)
MINES = [
    ("CARBON", ["coal_ore", "coal_ore", "iron_ore", "stone", "stone"], AZ0 + 26, AX0 + 26),
    ("ORO", ["gold_ore", "gold_ore", "redstone_ore", "stone", "granite"], AZ0 + 26, AX1 - 26 - 16),
    ("DIAMANTE", ["diamond_ore", "lapis_ore", "deepslate", "deepslate"], AZ1 - 26 - 16, AX0 + 26),
    ("ESMERALDA", ["emerald_ore", "emerald_ore", "deepslate_emerald_ore", "deepslate", "ancient_debris"], AZ1 - 26 - 16, AX1 - 26 - 16),
]
MS, MD = 17, 10   # tamaño y profundidad
for label, ores, mz, mx in MINES:
    log(f"  Mina {label}")
    ids = [B(o) for o in ores]
    # pozo bajo el suelo: paredes de bedrock, relleno de minerales
    box(GROUND - MD - 1, GROUND + 3, mz - 3, mz + MS + 2, mx - 3, mx + MS + 2, AIR)
    box(GROUND - MD - 1, GROUND, mz - 1, mz + MS, mx - 1, mx + MS, B("bedrock"))
    fill = rng.choice(ids, size=(MD + 1, MS, MS))
    V[GROUND - MD:GROUND + 1, mz:mz + MS, mx:mx + MS] = fill
    # borde y anillo
    for z in range(mz - 3, mz + MS + 3):
        for x in range(mx - 3, mx + MS + 3):
            if not (mz - 1 <= z <= mz + MS and mx - 1 <= x <= mx + MS):
                V[FLOOR_Y, z, x] = B("bedrock")
                V[FLOOR_Y + 1:GROUND, z, x] = B("brown_concrete_powder")
            if not (mz <= z < mz + MS and mx <= x < mx + MS):
                ring = (z in (mz - 1, mz + MS) or x in (mx - 1, mx + MS))
                V[GROUND, z, x] = B("polished_deepslate") if ring else B("smooth_stone")
    # postes de esquina con farol
    for z, x in ((mz - 2, mx - 2), (mz - 2, mx + MS + 1), (mz + MS + 1, mx - 2), (mz + MS + 1, mx + MS + 1)):
        for i in range(1, 4):
            V[GROUND + i, z, x] = B("polished_deepslate_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]")
        V[GROUND + 4, z, x] = LANTERN
    # cartel con el nombre (detras de la mina, mirando al centro)
    txt = outlined(text_rows(label, "W"), "K")
    tw = len(txt[0])
    north_side = mz < czm
    bz = mz - 5 if north_side else mz + MS + 4
    bx0 = mx + MS // 2 - tw // 2
    for i in range(0, 12):
        V[GROUND + i, bz, bx0 - 1] = B("dark_oak_log[axis=y]")
        V[GROUND + i, bz, bx0 + tw] = B("dark_oak_log[axis=y]")
    box(GROUND + 3, GROUND + 3 + len(txt) + 1, bz, bz, bx0, bx0 + tw - 1, B("cyan_concrete"))
    if north_side:
        paint(txt, (GROUND + 4, bz + 1, bx0), (0, 1))
    else:
        paint(txt, (GROUND + 4, bz - 1, bx0 + tw - 1), (0, -1))

# --- centro: colina de combate con anillo de piedra
log("  Centro de la arena")
for z in range(int(czm) - 22, int(czm) + 23):
    for x in range(int(cxm) - 22, int(cxm) + 23):
        d = np.hypot(z - czm, x - cxm)
        if d < 20:
            h = int(np.clip((20 - d) / 4, 0, 4))
            V[GROUND + 1:GROUND + 1 + h, z, x] = B("brown_concrete_powder")
            V[GROUND + h, z, x] = B("lime_concrete_powder") if d > 6 else B("polished_andesite")
        elif d < 21.5:
            V[GROUND, z, x] = B("stone_bricks")
# letras PVP en el suelo del centro (vistas desde arriba)
pv = text_rows("PVP", "R")
for r, row in enumerate(pv):
    for c, ch in enumerate(row):
        if ch != ".":
            for a in range(2):
                for b in range(2):
                    V[GROUND + 4, int(czm) - 7 + r * 2 + a, int(cxm) - 17 + c * 2 + b] = B("red_concrete")

# --- caminos de tierra: centro -> cada mina y centro -> tunel
log("  Caminos")
PATH = [B("coarse_dirt"), B("brown_concrete_powder"), B("dirt_path")]
targets = [(mz + MS // 2, mx + MS // 2) for _, _, mz, mx in MINES] + [(651, AX0 + T)]
for tz, tx in targets:
    n = int(max(abs(tz - czm), abs(tx - cxm)))
    for i in range(n + 1):
        t = i / n
        pz = czm + (tz - czm) * t + 4 * np.sin(t * 6.0)
        px = cxm + (tx - cxm) * t + 4 * np.cos(t * 5.0)
        for dz in range(-2, 3):
            for dx in range(-2, 3):
                if dz * dz + dx * dx > 5:
                    continue
                z, x = int(pz) + dz, int(px) + dx
                if not (AZ0 + T <= z <= AZ1 - T and AX0 + T <= x <= AX1 - T):
                    continue
                if np.hypot(z - czm, x - cxm) < 21.5:
                    continue
                top = GROUND + hill[z - AZ0, x - AX0]
                if V[top, z, x] in grass_ids or V[top, z, x] in PATH:
                    V[top, z, x] = PATH[int(rng.integers(0, 3))]

# --- cobertura: rocas, arbustos y arboles repartidos (lejos del centro y de las minas)
log("  Cobertura y arboles")
mine_boxes = [(mz - 8, mz + MS + 8, mx - 8, mx + MS + 8) for _, _, mz, mx in MINES]
placed = []
tries = 0
while len(placed) < 70 and tries < 5000:
    tries += 1
    z = int(rng.integers(AZ0 + 10, AZ1 - 10))
    x = int(rng.integers(AX0 + 10, AX1 - 10))
    if np.hypot(z - czm, x - cxm) < 28 or any(a <= z <= b and c <= x <= d for a, b, c, d in mine_boxes):
        continue
    if abs(z - 651) < 10 and x < AX0 + 25:
        continue
    if any(abs(z - a) < 11 and abs(x - b) < 11 for a, b in placed):
        continue
    y = GROUND + hill[z - AZ0, x - AX0] + 1
    k = rng.choice(["oak", "spruce", "rock", "bush", "birch"], p=[0.25, 0.25, 0.2, 0.2, 0.1])
    {"oak": lambda: oak_tree(y, z, x), "birch": lambda: oak_tree(y, z, x, "birch"),
     "spruce": lambda: spruce_tree(y, z, x), "rock": lambda: rock(y, z, x), "bush": lambda: bush(y, z, x)}[k]()
    placed.append((z, x))

# --- luz (bloques light invisibles) para que no salgan mobs
for z in range(AZ0 + 8, AZ1 - 6, 12):
    for x in range(AX0 + 8, AX1 - 6, 12):
        top = GROUND + hill[z - AZ0, x - AX0]
        for y in (top + 4, top + 20):
            put(y, z, x, LIGHT)

# --- personajes nuevos en las 4 paredes + nombres
log("  Personajes nuevos")
chars = [("MUERTE", "N"), ("MAELLARD", "E"), ("CJ", "S"), ("STARLA", "W")]
for (cname, wall) in chars:
    art = outlined(grid(CHARACTERS[cname]))
    sc = 3
    aw, ah = len(art[0]) * sc, len(art) * sc
    name_rows = outlined(text_rows(cname if cname != "MAELLARD" else "MAELLARD", "Y"))
    nw = len(name_rows[0]) * 2
    ybase = GROUND + 26
    if wall in ("N", "S"):
        zf = AZ0 + T if wall == "N" else AZ1 - T
        din = (1, 0) if wall == "N" else (-1, 0)
        # en la pared sur se lee de derecha a izquierda desde dentro -> invertir u
        if wall == "N":
            u, ustart = (0, 1), int(cxm) - aw // 2
            nstart = int(cxm) - nw // 2
        else:
            u, ustart = (0, -1), int(cxm) + aw // 2
            nstart = int(cxm) + nw // 2
        paint(art, (ybase, zf, ustart), u, scale=sc, depth_axis=din, depth=1)
        paint(name_rows, (ybase - 20, zf, nstart), u, scale=2, depth_axis=din, depth=1)
    else:
        czc = czm + (30 if wall == "W" else 0)
        xf = AX0 + T if wall == "W" else AX1 - T
        din = (0, 1) if wall == "W" else (0, -1)
        if wall == "E":
            u, ustart, nstart = (1, 0), int(czc) - aw // 2, int(czc) - nw // 2
        else:
            u, ustart, nstart = (-1, 0), int(czc) + aw // 2, int(czc) + nw // 2
        paint(art, (ybase, ustart, xf), u, scale=sc, depth_axis=din, depth=1)
        paint(name_rows, (ybase - 20, nstart, xf), u, scale=2, depth_axis=din, depth=1)
# titulo "ARENA PVP" sobre la pared norte, encima de Muerte
title = outlined(text_rows("ARENA PVP", "R"))
TITLE = title

# ================================================================ 3. TUNEL sala chica -> arena
log("Tunel")
TZ0, TZ1 = 645, 657
TY = 180      # suelo
TX0, TX1 = SMALL.x1 - SMALL.band, AX0 + T + 1
for x in range(TX0 - 1, TX1 + 1):
    outside = SMALL.x1 - 1 < x < AX0
    V[TY + 1:TY + 9, TZ0 + 1:TZ1, x] = AIR
    V[TY, TZ0 + 1:TZ1, x] = B("stone_bricks")
    V[TY, (TZ0 + TZ1) // 2, x] = B("polished_andesite")
    if outside:
        V[FLOOR_Y:TY, TZ0:TZ1 + 1, x] = B("brown_concrete_powder")
        V[FLOOR_Y, TZ0:TZ1 + 1, x] = B("bedrock")
        V[TY:TY + 10, TZ0, x] = B("cyan_concrete")
        V[TY:TY + 10, TZ1, x] = B("cyan_concrete")
        V[TY + 9, TZ0:TZ1 + 1, x] = B("cyan_concrete")
        V[TY + 8, TZ0 + 1:TZ1, x] = B("light_blue_stained_glass") if x % 4 else B("sea_lantern")
# marco de entrada en ambas salas
for xf in (TX0, AX0 + T):
    for y in range(TY, TY + 10):
        V[y, TZ0, xf] = B("white_concrete")
        V[y, TZ1, xf] = B("white_concrete")
    V[TY + 9, TZ0:TZ1 + 1, xf] = B("white_concrete")
# titulo "ARENA PVP" sobre la entrada (pared oeste de la arena, se lee desde dentro: u = -z)
tw = len(TITLE[0])
paint(TITLE, (TY + 12, (TZ0 + TZ1) // 2 + tw // 2, AX0 + T), (-1, 0), scale=1, depth_axis=(0, 1), depth=1)
# letrero sobre la entrada (dentro de la sala chica)
lbl = outlined(text_rows("PVP", "R"))
paint(lbl, (TY + 11, (TZ0 + TZ1) // 2 - len(lbl[0]), TX0 - 1), (1, 0), scale=2, depth_axis=(0, -1), depth=1)

# ================================================================ 4. DECORACION zonas ampliadas
log("Decorando zonas ampliadas")
big_strips = [(377, 377 + NZ_BIG, BIG.x0 + BIG.band + 2, BIG.x1 - BIG.band - 2),
              (BIG.z0 + BIG.band + 2, BIG.z1 - BIG.band - 2, 369, 369 + NX_BIG)]
W_DECO = {"oak": 2, "birch": 1, "spruce": 1, "bush": 1, "lamp": 3, "bench": 2, "flowers": 4}
n1 = decorate(big_strips, 52, 240, spacing=15, weights=W_DECO)
small_strips = [(cz, cz + NZ_SMALL, SMALL.x0 + SMALL.band + 2, SMALL.x1 - SMALL.band - 2),
                (SMALL.z0 + SMALL.band + 2, SMALL.z1 - SMALL.band - 2, 258, 258 + NX_SMALL),
                (SMALL.z0 + SMALL.band + 2, SMALL.z1 - SMALL.band - 2, 409, 409 + NX_SMALL)]
n2 = decorate(small_strips, 177, 265, spacing=13, weights=W_DECO)
log(f"  objetos: sala grande {n1}, sala chica {n2}")

# luz en zonas ampliadas
for (z0, z1, x0, x1), (ylo, yhi) in [(r, (52, 240)) for r in big_strips] + [(r, (177, 265)) for r in small_strips]:
    top, _ = surface_top(ylo, yhi, z0, z1, x0, x1)
    for z in range(z0 + 4, z1, 12):
        for x in range(x0 + 4, x1, 12):
            t = top[z - z0, x - x0]
            if t > 0:
                put(int(t) + 4, z, x, LIGHT)

s.vol = V
log("Guardando " + DST)
s.save(DST)
log("Listo. Tamano final: %d x %d x %d (ancho x alto x largo)" % (W, H, L))
