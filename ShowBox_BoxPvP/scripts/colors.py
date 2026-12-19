"""Colores aproximados por tipo de bloque."""

DYES = {
    "white": (233, 236, 236), "light_gray": (142, 142, 134), "gray": (62, 68, 71),
    "black": (20, 21, 25), "brown": (114, 71, 40), "red": (160, 39, 34),
    "orange": (240, 118, 19), "yellow": (248, 197, 39), "lime": (112, 185, 25),
    "green": (84, 109, 27), "cyan": (21, 137, 145), "light_blue": (58, 175, 217),
    "blue": (53, 57, 157), "purple": (121, 42, 172), "magenta": (189, 68, 179),
    "pink": (237, 141, 172),
}
MATERIALS = [  # (palabra clave, color) - se usa la primera coincidencia
    ("water", (63, 118, 228)), ("blue_ice", (116, 167, 253)), ("packed_ice", (141, 180, 250)),
    ("ice", (145, 183, 253)), ("snow", (249, 254, 254)), ("glowstone", (171, 131, 84)),
    ("sea_lantern", (172, 199, 190)), ("shroomlight", (240, 146, 70)), ("froglight", (245, 225, 160)),
    ("lantern", (106, 91, 83)), ("beacon", (117, 220, 215)), ("bedrock", (85, 85, 85)),
    ("barrier", None), ("light", None), ("tripwire", None), ("cobweb", None), ("fire", (220, 120, 30)),
    ("azalea_leaves", (90, 117, 45)), ("mangrove_leaves", (80, 130, 40)),
    ("birch_leaves", (128, 167, 85)), ("spruce_leaves", (60, 95, 60)),
    ("leaves", (60, 120, 30)), ("grass_block", (95, 159, 53)), ("fern", (80, 130, 50)),
    ("moss", (89, 109, 45)), ("mycelium", (111, 99, 105)), ("podzol", (91, 63, 24)),
    ("mud_brick", (137, 103, 79)), ("packed_mud", (142, 106, 79)), ("mud", (60, 57, 60)),
    ("mangrove_roots", (70, 59, 45)), ("rooted_dirt", (144, 103, 76)), ("coarse_dirt", (119, 85, 59)),
    ("dirt", (134, 96, 67)), ("red_sand", (190, 102, 33)), ("sandstone", (216, 203, 155)),
    ("sand", (219, 207, 163)), ("gravel", (131, 127, 126)), ("clay", (160, 166, 179)),
    ("terracotta", (152, 94, 67)), ("blackstone", (42, 36, 41)), ("deepslate", (80, 80, 82)),
    ("tuff", (108, 109, 102)), ("calcite", (223, 224, 220)), ("andesite", (136, 136, 136)),
    ("diorite", (188, 188, 188)), ("granite", (149, 103, 85)), ("basalt", (80, 81, 86)),
    ("end_stone", (219, 222, 158)), ("purpur", (169, 125, 169)), ("prismarine_bricks", (99, 171, 158)),
    ("dark_prismarine", (51, 91, 75)), ("prismarine", (99, 156, 151)), ("quartz", (235, 229, 222)),
    ("red_nether", (69, 7, 9)), ("nether_brick", (44, 21, 26)), ("nether_wart", (114, 2, 2)),
    ("netherrack", (97, 38, 38)), ("soul_sand", (81, 62, 50)), ("magma", (142, 63, 31)),
    ("obsidian", (15, 10, 24)), ("bricks", (150, 97, 83)), ("mossy", (110, 118, 94)),
    ("cobblestone", (127, 127, 127)), ("smooth_stone", (158, 158, 158)), ("stone", (125, 125, 125)),
    ("coal", (30, 30, 30)), ("iron", (200, 200, 200)), ("gold", (246, 208, 61)),
    ("diamond", (98, 237, 228)), ("emerald", (42, 203, 87)), ("lapis", (30, 67, 140)),
    ("redstone", (175, 24, 5)), ("amethyst", (133, 97, 191)), ("copper", (110, 160, 130)),
    ("netherite", (66, 61, 63)), ("sculk", (12, 30, 36)), ("slime", (111, 192, 91)),
    ("sponge", (195, 192, 74)), ("bone", (209, 206, 179)), ("glass", (200, 220, 230)),
    ("bamboo", (190, 170, 80)), ("scaffolding", (170, 132, 73)), ("mushroom_stem", (203, 196, 185)),
    ("brown_mushroom", (149, 111, 81)), ("beehive", (182, 146, 94)), ("bookshelf", (117, 94, 59)),
    ("crimson", (101, 48, 70)), ("warped", (43, 104, 99)), ("cherry", (226, 178, 172)),
    ("mangrove", (117, 54, 48)), ("dark_oak", (66, 43, 20)), ("spruce", (114, 84, 48)),
    ("birch", (192, 175, 121)), ("jungle", (160, 115, 80)), ("acacia", (168, 90, 50)),
    ("oak", (162, 130, 78)), ("furnace", (110, 110, 110)), ("barrel", (140, 105, 60)),
    ("chest", (40, 50, 55)), ("hopper", (70, 70, 72)), ("cauldron", (70, 70, 72)),
]
SKIP_PREFIX = ("air", "cave_air", "void_air")


def color_for(name):
    n = name.split("[")[0].replace("minecraft:", "")
    if n in SKIP_PREFIX:
        return None
    for dye in sorted(DYES, key=len, reverse=True):
        if n.startswith(dye + "_"):
            return DYES[dye]
    for key, col in MATERIALS:
        if key in n:
            return col
    return (128, 128, 128)
