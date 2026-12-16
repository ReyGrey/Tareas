"""Ampliacion de salas: inserta N cortes en una sala sin estirar el arte.

Dentro de la franja insertada:
- suelo: se repite la columna del corte (los caminos continuan rectos),
- interior sobre el suelo: aire (se decora despues),
- paredes atravesadas por el corte: perfil "tipico" de esa pared (moda por altura y capa),
  asi no se estiran nubes, caras ni letreros,
- borde superior y techo de vidrio: copia en espejo del tramo anterior (rayas continuas),
- fuera de la sala: aire.
"""
import numpy as np


def _mode_along(a, axis):
    """Moda de enteros a lo largo de un eje (a pequeño)."""
    a = np.moveaxis(a, axis, -1)
    flat = a.reshape(-1, a.shape[-1])
    out = np.empty(flat.shape[0], a.dtype)
    for i, row in enumerate(flat):
        vals, cnt = np.unique(row, return_counts=True)
        out[i] = vals[cnt.argmax()]
    return out.reshape(a.shape[:-1])


class Room:
    """Caja de una sala en coordenadas del volumen. Paredes incluidas en [x0,x1] y [z0,z1]."""

    def __init__(self, x0, x1, z0, z1, y_floor, y_rim, band=8):
        self.x0, self.x1, self.z0, self.z1 = x0, x1, z0, z1
        self.y_floor = y_floor  # nivel minimo del suelo (bedrock)
        self.y_rim = y_rim      # desde aqui hacia arriba: borde/techo (se copia en espejo)
        self.band = band

    def shifted(self, axis, cut, n):
        r = Room(self.x0, self.x1, self.z0, self.z1, self.y_floor, self.y_rim, self.band)
        if axis == "x":
            if r.x0 >= cut: r.x0 += n
            if r.x1 >= cut: r.x1 += n
        else:
            if r.z0 >= cut: r.z0 += n
            if r.z1 >= cut: r.z1 += n
        return r


def insert(s, room, axis, cut, n, span=None, air_ids=()):
    """Inserta `n` cortes en `cut` a lo largo de `axis` ('x' o 'z').

    span: (a, b) rango de la otra coordenada donde se aplica la insercion (el resto no se mueve
    y se rellena con aire al final). None = todo.
    Devuelve el nuevo volumen (y actualiza s.vol y las posiciones de block entities).
    """
    v = s.vol
    H, L, W = v.shape
    AIR = s.id("air")
    if axis == "z":  # trabajar siempre como si fuera x: transponer (y, x, z)
        v = v.transpose(0, 2, 1)
        x0, x1, z0, z1 = room.z0, room.z1, room.x0, room.x1
    else:
        x0, x1, z0, z1 = room.x0, room.x1, room.z0, room.z1
    H, L2, W2 = v.shape  # (y, "z", "x")
    a, b = span if span else (0, L2)
    band = room.band

    # ---- tramo generado: (H, b-a, n)
    cutcol = v[:, a:b, cut]                       # (H, rows)
    gen = np.repeat(cutcol[:, :, None], n, axis=2)

    rows = np.arange(a, b)
    in_room = (rows >= z0) & (rows <= z1)
    interior = (rows >= z0 + band) & (rows <= z1 - band)
    wall_lo = (rows >= z0) & (rows < z0 + band)
    wall_hi = (rows > z1 - band) & (rows <= z1)

    # suelo: primer aire por encima del nivel de suelo en la columna del corte
    air_mask = np.zeros(len(s.palette) + 16, bool)
    for i in air_ids:
        air_mask[i] = True
    air_mask[AIR] = True
    yy = np.arange(H)[:, None]
    col_air = air_mask[cutcol]
    above = col_air & (yy > room.y_floor)
    floor_top = np.where(above.any(0), above.argmax(0) - 1, room.y_floor)   # por fila

    # interior: suelo liso de pasto (columna mas comun del corte entre las de altura minima)
    it = np.nonzero(interior)[0]
    if len(it):
        base_h = np.bincount(floor_top[it] - room.y_floor).argmax() + room.y_floor
        cand = [i for i in it if floor_top[i] == base_h]
        cols = {}
        for i in cand:
            key = tuple(cutcol[room.y_floor:base_h + 1, i])
            cols[key] = cols.get(key, 0) + 1
        ref = np.array(max(cols, key=cols.get), v.dtype)
        gen[:room.y_rim, it, :] = AIR
        # filas donde el suelo forma una superficie ancha (>= 9 filas seguidas con la misma
        # altura): se conserva la columna real del corte (escenario, caminos, rio).
        ft = floor_top.copy()
        keep = np.zeros(len(rows), bool)
        i = 0
        while i < len(rows):
            j = i
            while j + 1 < len(rows) and ft[j + 1] == ft[i]:
                j += 1
            if j - i + 1 >= 9 and interior[i:j + 1].all():
                keep[i:j + 1] = True
            i = j + 1
        # no conservar filas cuyo bloque superior es pasto/arbusto (evita franjas estiradas)
        names = [s.palette[cutcol[ft[k], k]].split("[")[0].replace("minecraft:", "") for k in range(len(rows))]
        greenish = np.array([("green" in nm) or ("lime" in nm) or ("leaves" in nm) or ("moss" in nm) for nm in names])
        keep &= ~greenish
        for i in it:
            if keep[i]:
                gen[room.y_floor:ft[i] + 1, i, :] = cutcol[room.y_floor:ft[i] + 1, i][:, None]
            else:
                gen[room.y_floor:base_h + 1, i, :] = ref[:, None]
                floor_top[i] = base_h
    # fuera de la sala -> aire (evita barras por cosas finas atravesadas por el corte)
    gen[:, ~in_room, :] = AIR

    # paredes atravesadas: perfil tipico (moda a lo largo de la pared, solo la parte de la sala)
    xs = np.arange(x0 + band, x1 - band)
    for wmask in (wall_lo, wall_hi):
        idx = np.nonzero(wmask)[0]
        if len(idx) == 0:
            continue
        seg = v[:room.y_rim, a + idx][:, :, xs]          # (y, capas, largo)
        prof = _mode_along(seg, 2)                          # (y, capas)
        gen[:room.y_rim, idx, :] = prof[:, :, None]

    # borde/techo: espejo del tramo anterior
    src = np.arange(cut - 1, cut - 1 - n, -1)
    src = np.clip(src, 0, W2 - 1)
    rim = v[room.y_rim:, a:b][:, :, src]
    rm = in_room[None, :, None]
    gen[room.y_rim:] = np.where(rm, rim, gen[room.y_rim:])

    # ---- ensamblar
    new = np.full((H, L2, W2 + n), AIR, v.dtype)
    new[:, :, :W2] = v                                   # por defecto: sin mover
    new[:, a:b, cut + n:] = v[:, a:b, cut:]
    new[:, a:b, cut:cut + n] = gen
    if span:  # filas fuera del rango: no se mueven, cola de aire
        new[:, :a, W2:] = AIR
        new[:, b:, W2:] = AIR

    # block entities
    for e in s.block_entities:
        px, py, pz = (int(t) for t in e["Pos"])
        X, Z = (px, pz) if axis == "x" else (pz, px)
        if X >= cut and a <= Z < b:
            X += n
            px, pz = (X, Z) if axis == "x" else (Z, X)
            e["Pos"] = type(e["Pos"])([type(e["Pos"][0])(px), type(e["Pos"][0])(py), type(e["Pos"][0])(pz)])

    if axis == "z":
        new = new.transpose(0, 2, 1)
    s.vol = np.ascontiguousarray(new)
    return s.vol
