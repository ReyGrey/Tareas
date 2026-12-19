"""Pixel-art de personajes nuevos y fuente 5x7 para letreros."""

# Paleta de letras -> bloque
COLORS = {
    "K": "black_concrete", "W": "white_concrete", "w": "light_gray_concrete", "G": "gray_concrete",
    "R": "red_concrete", "r": "red_terracotta", "P": "pink_concrete", "B": "brown_concrete",
    "b": "brown_terracotta", "Y": "yellow_concrete", "g": "lime_terracotta", "L": "lime_concrete",
    "O": "orange_concrete", "C": "cyan_concrete", "S": "light_blue_concrete", "M": "magenta_concrete",
}

MUERTE = """
......KKKKKKKK......
....KKKKKKKKKKKK....
...KKKKKKKKKKKKKK...
..KKKKKWWWWWWKKKKK..
..KKKKWWWWWWWWKKKK..
.KKKKWWWWWWWWWWKKKK.
.KKKWWWWWWWWWWWWKKK.
.KKKWWKKKWWKKKWWKKK.
.KKKWKKKKWWKKKKWKKK.
.KKKWKKKKWWKKKKWKKK.
.KKKWWKKWWWWKKWWKKK.
.KKKWWWWWKKWWWWWKKK.
.KKKKWWWWKKWWWWKKKK.
.KKKKWWWWWWWWWWKKKK.
.KKKKKWKWKWKWKKKKKK.
.KKKKKWWWWWWWWKKKKK.
.KKKKKKWWWWWWKKKKKK.
KKKKKKKKKKKKKKKKKKKK
KKKKKKKKKKKKKKKKKKKK
KKKKKKKKKKKKKKKKKKKK
"""

MAELLARD = """
......KKKKKKKKKK......
......KKKKKKKKKK......
......KKKKKKKKKK......
......KKKKKKKKKK......
......rrrrrrrrrr......
....KKKKKKKKKKKKKK....
.....WWWWWWWWWWWW.....
...WWWWWWWWWWWWWWWW...
..WWWWWWWWWWWWWWWWWW..
.WWWWWWWWWWWWWWWWWWWW.
.WWWWKKWWWWWWYYYYWWWW.
.WWWWKKWWWWWWYKKYWWWW.
.WWWWWWWWWWWWYYYYWWWW.
.WWWWWWWWPPWWWWWYWWWW.
.WWWWWWWWPPWWWWWWYWWW.
.WWWwwwwwwwwwwwwwWYWW.
.WWwwwwwwwwwwwwwwwwYW.
.WWWwwwwWWWWwwwwWWWYW.
..WWWWWWWKKWWWWWWWWY..
..WWWWWWWWWWWWWWWWWW..
...WWWWWWWWWWWWWWWW...
.....WWWWWWWWWWWW.....
"""

CJ = """
.......WWWW..........
.....WWWWWWWW...WWW..
....WWWWWWWWWWWWWWWW.
..WWWWWWWWWWWWWWWWWWW
.WWWWWWWWWWWWWWWWWWWW
WWWWWKKWWWWWWWKKWWWWW
WWWWWWKKWWWWWKKWWWWWW
WWWWWWKKKWWWKKKWWWWWW
WWWWWWKKKWWWKKKWWWWWW
WWWWWWWWWWWWWWWWWWWWW
WWWWWWWWKKKKKWWWWWWWW
WWWWWWWKWWWWWKWWWWWWW
.WWWWWWWWWWWWWWWWWWW.
..WWWW.WWWWWWW.WWWW..
...WW...WWWWW...WW...
"""

STARLA = """
.....BBBBBBBBB.......
...BBBBBBBBBBBBB.....
..BBBBBBBBBBBBBBB....
.BBBBBBBBBBBBBBBBB...
.BBBBggggggggBBBBB...
BBBBggggggggggBBBBB..
BBBgggggggggggggBBB..
BBBggKKggggKKgggBBB..
BBBggWKggggWKgggBBB..
BBBgggggggggggggBBB..
BBBggggggLgggggggBB..
BBBgggggggggggggBBB..
.BBggggRRRRRggggBB...
.BBgggggRRRgggggBB...
..BBgggggggggggBB....
...BBgggggggggBB.....
.....ggggggggg.......
"""

CHARACTERS = {"MUERTE": MUERTE, "MAELLARD": MAELLARD, "CJ": CJ, "STARLA": STARLA}

FONT = {
    "A": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "B": ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
    "C": [".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."],
    "D": ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
    "E": ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
    "H": ["#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "I": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"],
    "J": ["..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##.."],
    "L": ["#....", "#....", "#....", "#....", "#....", "#....", "#####"],
    "M": ["#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"],
    "N": ["#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"],
    "O": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "P": ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
    "R": ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
    "S": [".####", "#....", "#....", ".###.", "....#", "....#", "####."],
    "T": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
    "U": ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "V": ["#...#", "#...#", "#...#", ".#.#.", ".#.#.", ".#.#.", "..#.."],
    "Y": ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."],
    " ": [".....", ".....", ".....", ".....", ".....", ".....", "....."],
}


def grid(art):
    rows = [r for r in art.strip("\n").split("\n")]
    w = max(len(r) for r in rows)
    return [r.ljust(w, ".") for r in rows]


def outlined(rows, ch="K"):
    """Agrega un contorno de 1 pixel alrededor de lo no transparente."""
    h, w = len(rows), len(rows[0])
    out = [["."] * (w + 2) for _ in range(h + 2)]
    for y in range(h):
        for x in range(w):
            if rows[y][x] != ".":
                out[y + 1][x + 1] = rows[y][x]
    res = [r[:] for r in out]
    for y in range(h + 2):
        for x in range(w + 2):
            if out[y][x] == ".":
                for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    yy, xx = y + dy, x + dx
                    if 0 <= yy < h + 2 and 0 <= xx < w + 2 and out[yy][xx] != ".":
                        res[y][x] = ch
                        break
    return ["".join(r) for r in res]


def text_rows(text, fg="W"):
    rows = [""] * 7
    for i, c in enumerate(text.upper()):
        g = FONT.get(c, FONT[" "])
        for y in range(7):
            rows[y] += g[y].replace("#", fg) + ("." if i < len(text) - 1 else "")
    return rows
