"""Lectura/escritura de Sponge Schematic v3 (WorldEdit/FAWE) con numpy.

El volumen se maneja como un array (y, z, x) de indices a una lista de estados de bloque.
"""
import numpy as np
import nbtlib
from nbtlib import Compound, Int, Short, IntArray, ByteArray, List, String, Long


class Schem:
    def __init__(self, vol, palette, block_entities, data_version, offset, metadata=None):
        self.vol = vol                  # np.uint16 (H, L, W)
        self.palette = list(palette)    # indice -> "minecraft:x[props]"
        self.index = {n: i for i, n in enumerate(self.palette)}
        self.block_entities = block_entities  # lista de Compound con Pos absoluta en el volumen
        self.data_version = data_version
        self.offset = offset
        self.metadata = metadata

    # --------------------------------------------------------------- utilidades
    @property
    def shape(self):
        return self.vol.shape

    def id(self, name):
        """Devuelve (y crea si hace falta) el indice de un estado de bloque."""
        if ":" not in name:
            name = "minecraft:" + name
        i = self.index.get(name)
        if i is None:
            i = len(self.palette)
            self.palette.append(name)
            self.index[name] = i
        return i

    def name_of(self, i):
        return self.palette[i]

    def base_mask(self, pred):
        """Mascara booleana sobre la paleta segun un predicado del nombre base."""
        return np.array([pred(n.split("[")[0].replace("minecraft:", "")) for n in self.palette])

    # --------------------------------------------------------------- IO
    @classmethod
    def load(cls, path):
        root = nbtlib.load(path)
        s = root["Schematic"]
        W, H, L = int(s["Width"]), int(s["Height"]), int(s["Length"])
        b = s["Blocks"]
        pal = {int(v): k for k, v in b["Palette"].items()}
        palette = [pal.get(i, "minecraft:air") for i in range(max(pal) + 1)]
        d = np.asarray(b["Data"], dtype=np.int8).view(np.uint8)
        ends = np.nonzero(d < 128)[0]
        starts = np.concatenate(([0], ends[:-1] + 1))
        vals = (d[starts] & 127).astype(np.uint32)
        for j in (1, 2):
            m = (ends - starts) >= j
            vals[m] |= (d[starts[m] + j] & 127).astype(np.uint32) << (7 * j)
        vol = vals.astype(np.uint16).reshape(H, L, W)
        bes = list(b.get("BlockEntities", []))
        return cls(vol, palette, bes, int(s["DataVersion"]), [int(v) for v in s["Offset"]], s.get("Metadata"))

    def save(self, path):
        vol = self.vol
        H, L, W = vol.shape
        # compactar paleta a los estados usados
        used = np.unique(vol)
        remap = np.zeros(len(self.palette), np.uint32)
        remap[used] = np.arange(len(used))
        flat = remap[vol.ravel()]
        # codificar varints
        n1 = flat < 0x80
        n2 = (flat >= 0x80) & (flat < 0x4000)
        n3 = flat >= 0x4000
        lens = np.where(n1, 1, np.where(n2, 2, 3))
        pos = np.concatenate(([0], np.cumsum(lens)[:-1]))
        out = np.zeros(int(lens.sum()), np.uint8)
        out[pos] = (flat & 0x7F) | np.where(lens > 1, 0x80, 0)
        m = lens >= 2
        out[pos[m] + 1] = ((flat[m] >> 7) & 0x7F) | np.where(lens[m] > 2, 0x80, 0)
        m = lens >= 3
        out[pos[m] + 2] = (flat[m] >> 14) & 0x7F
        palette = Compound({self.palette[old]: Int(new) for new, old in enumerate(used)})

        # solo conservar block entities cuyo bloque sigue existiendo y coincide en tipo
        bes = []
        for e in self.block_entities:
            x, y, z = (int(v) for v in e["Pos"])
            if not (0 <= x < W and 0 <= y < H and 0 <= z < L):
                continue
            name = self.palette[vol[y, z, x]]
            if name.split("[")[0] in ("minecraft:air",):
                continue
            bes.append(e)

        meta = self.metadata if self.metadata is not None else Compound({})
        s = Compound({
            "Version": Int(3),
            "DataVersion": Int(self.data_version),
            "Metadata": meta,
            "Width": Short(W),
            "Height": Short(H),
            "Length": Short(L),
            "Offset": IntArray(self.offset),
            "Blocks": Compound({
                "Palette": palette,
                "Data": ByteArray(out.view(np.int8)),
                "BlockEntities": List[Compound](bes),
            }),
        })
        nbtlib.File({"Schematic": s}, root_name="").save(path, gzipped=True)
