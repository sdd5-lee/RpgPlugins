"""알브헤임. 남쪽 빛의 나루에서 멀어질수록 어두워진다. 호수 한가운데 섬에 볼룬드의 대장간이 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

SEA = 62
LAKE = (0, -120)
ISLE = (10, -150)
TEMPLE = (262, 40)
WHITE = Mix("smooth_quartz", 4, "quartz_bricks", 4, "calcite", 1.5, "white_concrete", 1)
TRIM = "chiseled_quartz_block"


def elf_tower(w, x, y, z, r=5, h=26, roof="light_blue", door=2, seed=0):
    bl.tower(w, x, y, z, r, h, WHITE, floors=7, window="light_blue_stained_glass_pane", floor="birch_planks", door=door, lamp="lantern")
    for i in range(int(r * 4)):
        t = i / (r * 4); rr = (r + 1.8) * (1 - t) ** 1.5 * (1 + .25 * math.sin(t * 3.1))
        w.cyl(x, z, rr, y + h + i, y + h + i, {"light_blue": "prismarine_bricks", "pink": "cherry_planks", "purple": "purpur_block", "gold": "waxed_cut_copper"}[roof], inner=max(-1, rr - 2) if rr > 2.6 else None)
    w.set(x, y + h + int(r * 4), z, "end_rod"); w.set(x, y + h + int(r * 4) + 1, z, "end_rod")
    for q in range(y + 6, y + h, 7): w.cyl(x, z, r + .8, q, q, "smooth_quartz_slab[type=top]", inner=r + .1, only="air")
    for a in range(8):
        px, pz = round(x + (r + 1) * math.cos(a * .785)), round(z + (r + 1) * math.sin(a * .785)); w.set(px, y + h - 1, pz, "end_rod[facing=down]") if w.get(px, y + h - 1, pz) == "air" else None


def elf_house(seed, W=11, L=13, h=5, roof="cherry", kind="home", sign=None):
    s = bl.house(seed, W, L, h, "birch", roof, base=WHITE, wall="smooth_quartz", kind=kind, chimney=False, steep=False, lamp="lantern", sign=sign)
    for x in (-(W // 2), W // 2):
        for z in (-(L // 2), L // 2): s.box(x, 1, z, x, h, z, "quartz_pillar"); s.set(x, h + 1, z, TRIM)
    return s


def pavilion(r=7, h=6, dome="pink"):
    s = Struct()
    R = r + 1
    for x in range(-R, R + 1):
        for z in range(-R, R + 1):
            d = math.hypot(x, z)
            if d <= r + .4: s.set(x, 0, z, "smooth_quartz" if d > r - 1 else "calcite" if (x + z) % 2 else "polished_diorite"); s.set(x, -1, z, "quartz_bricks"); s.set(x, -2, z, "quartz_bricks")
            for i in range(r):
                rr = r * math.cos(i / r * 1.45) + .4
                if rr - 1.3 < d <= rr: s.set(x, h + 1 + i, z, {"pink": "pink_stained_glass", "blue": "light_blue_stained_glass", "purple": "purple_stained_glass"}[dome] if i else "smooth_quartz")
    for a in range(8): s.box(round((r - .4) * math.cos(a * .785)), 1, round((r - .4) * math.sin(a * .785)), round((r - .4) * math.cos(a * .785)), h, round((r - .4) * math.sin(a * .785)), "quartz_pillar")
    s.set(0, h + r, 0, "sea_lantern"); s.set(0, h + r + 1, 0, "end_rod")
    return s


def build():
    w = World("alfheim", 768, -64, 320, "alfheim")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(140, 5, 1), w.noise(46, 4, 2), w.noise(80, 4, 3)
    ridge = w.noise(100, 5, 7, ridged=True)
    H = 72 + n1 * 7 + n2 * 3
    R = np.hypot(X, (Z + 20) * .95) + n1 * 40 + n3 * 34
    south = (1 - smooth(110, 200, np.abs(X + n1 * 40 + n3 * 26))) * smooth(170, 260, Z + n3 * 26)
    edge = smooth(285, 372, R) * (1 - south)
    H = H + edge * (44 + 62 * np.clip(ridge + .3, 0, 1.4))
    H = lerp(H, 46 + n2 * 3, smooth(268, 312, Z + n3 * 26 + n1 * 14) * (1 - edge) * south)
    # 거울 호수
    ld = np.hypot((X - LAKE[0]) / 1.18, Z - LAKE[1]) + n3 * 20 + n2 * 6
    lake = 1 - smooth(128, 156, ld)
    H = lerp(H, 53 + n2 * 3, lake)
    H = erode(H, 110000, 3, mask=np.clip(1 - lake, 0, 1))
    dusk = smooth(110, 190, X + n3 * 40 + n1 * 30) * smooth(-150, -60, Z + n3 * 20) * (1 - smooth(150, 220, Z + n3 * 26))
    # 섬과 징검다리 섬
    isl = [(ISLE[0], ISLE[1], 48, 70), (-138, -62, 25, 66), (-104, -110, 20, 66), (-66, -92, 19, 66), (-60, -148, 17, 67)]
    for x, z, r, y in isl: H = np.maximum(H, lerp(np.float32(50), y + n2 * 1.5, 1 - smooth(r, r + 13, w.dist(x, z) + n2 * 4)))
    H = flat(w, H, 0, 236, 46, 67, 26, wob=8)
    H = flat(w, H, *TEMPLE, 30, 76, 20)
    H = flat(w, H, ISLE[0], ISLE[1], 36, 71, 10)
    main = curve([(0, 196), (-10, 150), (12, 105), (-8, 66), (-40, 42)])
    H, dm = grade(w, H, main, 4, 12, ends=(67, 66), least=65)
    west = curve([(-40, 42), (-95, 22), (-140, -12), (-150, -40), (-138, -62)])
    H, dw = grade(w, H, west, 4, 11, ends=(66, 67), least=65)
    chain = [(-138, -62), (-104, -110), (-66, -92), (-60, -148), (-30, -152)]
    east = curve([(8, 110), (60, 92), (120, 104), (170, 74), (215, 58), (TEMPLE[0] - 26, TEMPLE[1])])
    H, de = grade(w, H, east, 4, 12, ends=(None, 76), least=65)
    s = slope(H)
    top = layers(w, H, [
        (dusk > .5, Mix("grass_block", 5, "podzol", 2, "moss_block", 1.4, "rooted_dirt", .6)),
        ((ld < 178) & (H > SEA - 1), Mix("grass_block", 3, "calcite", 1.4, "diorite", 1, "moss_block", 1)),
        (H < SEA + 1.4, Mix("sand", 3, "calcite", 1.6, "white_concrete_powder", 1.4, "diorite", .7)),
        (H < SEA - 1, Mix("calcite", 3, "sand", 2, "prismarine", 1, "amethyst_block", .4, "diorite", 1)),
        (s > .95, Mix("calcite", 5, "diorite", 3, "stone", 2, "andesite", 1.4, "amethyst_block", .5)),
        ((edge > .5) & (H > 126), Mix("snow_block", 3, "calcite", 2)),
    ], Mix("grass_block", 9, "moss_block", 1))
    sub = np.where((s > .95) | (H < SEA + 1), B("calcite"), B("dirt")).astype(np.uint16)
    roads = np.minimum.reduce([dm, dw, de, w.dist(0, 236) - 40, w.dist(*TEMPLE) - 28, w.dist(*ISLE) - 34])
    w.terrain(H, top, sub, Mix("stone", 6, "calcite", 3, "diorite", 3, "andesite", 1.5, "amethyst_block", .2), 3, 6 * smooth(.6, 1.5, s) * smooth(8, 18, roads))
    w.water(SEA, bottom=36)
    w.rescan()
    w.set_biome("alfheim_lake", (ld < 185) | ((X < -60) & (Z < 30) & (edge < .3)))
    w.set_biome("alfheim_dusk", dusk > .4)
    path = Mix("calcite", 3, "polished_diorite", 2, "smooth_quartz", 1.4, "gravel", .8, "grass_block", .6)
    for p, k in ((main, 2.6), (west, 2.3)): bl.road(w, p, k, path)
    bl.road(w, east, 2.3, Mix("calcite", 2, "gravel", 2, "podzol", 1, "cobblestone", 1))
    harbor(w)
    causeway(w, chain)
    forge(w)
    temple(w)
    # 숲
    near = np.minimum.reduce([dm, dw, de, w.dist(0, 236) - 48, w.dist(*TEMPLE) - 30, w.dist(*ISLE) - 40])
    s = slope(w.H); ok = (near > 7) & (s < .9) & (w.H > SEA)
    top_now = w.b[np.clip(w.H.astype(int) - w.ymin, 0, 383), np.arange(768)[:, None], np.arange(768)[None]]
    soil = np.isin(top_now, [B(t) for t in ("grass_block", "podzol", "moss_block", "rooted_dirt")])
    dens = w.noise(56, 3, 41)
    pl = Mix("pink_petals[flower_amount=4]", 1)
    light = [bl.round_tree(i, 8 + i % 4, 4.2, "cherry_log", "cherry_leaves", ry=.6) for i in range(5)] + [bl.round_tree(9 + i, 11 + i % 4, 3.2, "birch_log", ("birch_leaves", "pale_oak_leaves")[i % 2], ry=1.2) for i in range(6)] + [bl.round_tree(20 + i, 15 + i, 7, "cherry_log", "cherry_leaves", blobs=8, ry=.6) for i in range(3)] + [bl.round_tree(30 + i, 9, 4, "oak_log", "flowering_azalea_leaves") for i in range(2)]
    bl.sprinkle(w, light, w.scatter(ok & soil & (dusk < .35) & (edge < .7) & (dens > -.1), np.where(dens > .3, 8, 12)), 1)
    dark = [bl.round_tree(50 + i, 14 + i % 5 * 2, 6.4, "dark_oak_log", "dark_oak_leaves", blobs=7, vines=i % 2 == 0) for i in range(7)] + [bl.dead_tree(60 + i, 14 + i, "dark_oak_wood", True) for i in range(3)] + [bl.mushroom(70 + i, 8 + i, 5, "brown_mushroom_block", glow="shroomlight") for i in range(2)]
    bl.sprinkle(w, dark, w.scatter(ok & soil & (dusk >= .35) & (dens > -.75), 10.5), 2)
    bl.sprinkle(w, [bl.crystal(i, 6 + i * 1.7, Mix("amethyst_block", 3, "purple_stained_glass", 1), lean=.45, r=1.2 + i * .12) for i in range(8)], w.scatter(ok & (ld < 200) & (ld > 130), 17, 5), 3)
    bl.sprinkle(w, [bl.crystal(i + 9, 5 + i, Mix("light_blue_stained_glass", 1, "calcite", 1, "prismarine_bricks", 1), None, .4, 1.2) for i in range(5)], w.scatter(ok & (edge > .05) & (dusk < .3), 34, 6), 4)
    bl.sprinkle(w, [bl.rock(i, 1.8 + i % 3 * .7, Mix("calcite", 3, "diorite", 2, "moss_block", 1)) for i in range(6)], w.scatter(ok, 30, 7), 5, sink=1)
    w.rescan(); g = near > -3
    w.grow(g & (dusk < .4) & (w.noise(26, 2, 51) > .0), .42, Mix("pink_petals[flower_amount=4]", 6, "pink_petals[flower_amount=2]", 3, "short_grass", 5, "wildflowers[flower_amount=3]", 1.5), ["grass_block", "moss_block"])
    w.grow(g & (dusk < .4), .12, Mix("allium", 2, "white_tulip", 2, "pink_tulip", 2, "azure_bluet", 2, "lily_of_the_valley", 2, "short_grass", 5, "peony", .5, "lilac", .6), ["grass_block", "moss_block"])
    w.grow(g & (dusk >= .4), .2, Mix("fern", 4, "short_grass", 4, "large_fern", 1, "open_eyeblossom" if "open_eyeblossom" in BLOCKS else "allium", .6, "brown_mushroom", 1, "blue_orchid", 1, "torchflower", .2), ["grass_block", "podzol", "moss_block", "rooted_dirt"])
    for x, z in w.scatter((w.H < SEA) & (ld < 170) & (ld > 96), 8, 8):
        if w.get(x, SEA + 1, z) == "air" and w.get(x, SEA, z).startswith("water"): w.set(x, SEA + 1, z, "lily_pad")
    w.areas["dusk_forest"] = (115, 55, -120, 345, 140, 190)
    w.areas["mirror_lake"] = (-120, 55, -10, 130, 120, 100)
    w.areas["smith_road"] = (-190, 55, -190, -38, 120, 10)
    w.points.update(arrival=(0, 68, 240, 180), portal_midgard=(0, 68, 254), light_harbor=(0, 68, 230), freyr=(-12, 68, 226), volund_island=(-28, 72, -152))
    return w


def harbor(w):
    y = 67
    w.paint(w.dist(0, 236) < 30, Mix("polished_diorite", 3, "calcite", 3, "smooth_quartz", 2)); w.paint(np.abs(w.dist(0, 236) - 30) < .8, "quartz_bricks"); w.paint(np.abs(w.dist(0, 236) - 14) < .7, "chiseled_quartz_block")
    bl.portal(1, WHITE, "lime_stained_glass", "pearlescent_froglight", ("미드가르드",), "birch").place(w, 0, y, 254, 2)
    # 가운데 빛의 샘
    w.cyl(0, 222, 6, y, y + 1, "smooth_quartz"); w.cyl(0, 222, 5, y, y + 1, "water"); w.cyl(0, 222, 5, y - 1, y - 1, "pearlescent_froglight"); w.box(0, y, 222, 0, y + 6, 222, "quartz_pillar"); w.ball(0, y + 8, 222, 1.6, 1.6, 1.6, "sea_lantern")
    for x, z, k, r, kind, sign in ((-28, 214, 3, "cherry", "shop", ("잡화점",)), (30, 216, 1, "cherry", "books", ("스킬북 상점",)), (-36, 238, 3, "cherry", "inn", ("쉼터",)), (38, 240, 1, "cherry", "home", None), (-22, 194, 0, "cherry", "home", None), (24, 194, 0, "cherry", "home", None)):
        elf_house(z, 11, 13, 5, r, kind, sign).place(w, x, w.g(x, z), z, k)
    for x, z, r, h, c in ((-50, 222, 5, 34, "light_blue"), (52, 224, 5, 30, "purple"), (-18, 178, 4, 22, "gold"), (16, 176, 4, 24, "light_blue")): elf_tower(w, x, w.g(x, z), z, r, h, c, door=2)
    pavilion(6, 6).place(w, 24, y, 262)
    pavilion(6, 6, "blue").place(w, -24, y, 262)
    # 부두와 배
    for x in (-10, 10):
        for z in range(262, 322):
            for q in (-1, 0, 1): w.set(x + q, SEA + 1, z, "birch_planks"); w.box(x + q, SEA + 2, z, x + q, SEA + 5, z, "air")
            if z % 7 == 0:
                for q in (-2, 2): w.box(x + q, SEA - 14, z, x + q, SEA + 2, z, "quartz_pillar"); w.set(x + q, SEA + 3, z, "end_rod")
    for x in (-10, 10):
        for i in range(6): w.box(x - 1, y - i, 257 + i, x + 1, y - i, 257 + i, "smooth_quartz_stairs[facing=north]"); w.box(x - 1, y - i + 1, 257 + i, x + 1, y - i + 4, 257 + i, "air"); w.box(x - 1, SEA, 257 + i, x + 1, y - i - 1, 257 + i, "quartz_bricks")
    bl.ship(31, 9, "birch", ("pink_wool", "white_wool"), 19, shields=False).place(w, -22, SEA, 306); bl.ship(27, 7, "birch", ("light_blue_wool", "white_wool"), 17, shields=False).place(w, 23, SEA, 300)
    # 등대처럼 빛나는 수정
    for x in (-52, 50): bl.crystal(3, 24, Mix("amethyst_block", 2, "pink_stained_glass", 1, "pearlescent_froglight", 1), lean=.2, r=3).place(w, x, w.g(x, 256) - 1, 256)
    lamp = bl.stone_lamp("diorite_wall", "sea_lantern", 3)
    for a in range(10): lamp.place(w, round(26 * math.cos(a * .628)), y, round(236 + 26 * math.sin(a * .628))) if abs(math.cos(a * .628)) > .25 else None


def causeway(w, chain):
    """대장장이의 길. 섬과 섬을 잇는 흰 다리. 볼룬드가 떨군 깃털과 쇠붙이가 널려 있다."""
    for a, b in zip(chain, chain[1:]):
        L = math.dist(a, b); t = 17 / L
        p, q = (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t), (b[0] - (b[0] - a[0]) * t, b[1] - (b[1] - a[1]) * t)
        if L < 40: p, q = a, b
        bl.bridge(w, (p[0], max(w.g(*p), 66), p[1]), (q[0], max(w.g(*q), 66), q[1]), 7, deck="polished_diorite", side="diorite_wall", rise=3, pier="quartz_bricks", arch_block="smooth_quartz", lamp="sea_lantern", post="quartz_pillar")
    for i, (x, z) in enumerate(chain[:4]):
        y = w.g(x, z)
        if i == 1: pavilion(6, 6, "purple").place(w, x, y, z)
        elif i == 2: bl.statue(16, WHITE, "polished_diorite", "hammer").place(w, x, y, z, 1)
        elif i == 3: bl.ruin(pavilion(7, 6, "blue"), .6, 4).place(w, x, y, z)
        for a in range(6):
            px, pz = round(x + 11 * math.cos(a * 1.05 + i)), round(z + 11 * math.sin(a * 1.05 + i))
            bl.crystal(a + i, 5 + a % 3 * 2, "amethyst_block", lean=.4).place(w, px, w.g(px, pz) + 1, pz)
        for a in range(4): 
            px, pz = round(x + 7 * math.cos(a * 1.57 + .7)), round(z + 7 * math.sin(a * 1.57 + .7)); w.set(px, w.g(px, pz) + 1, pz, ("anvil[facing=north]", "iron_chain[axis=x]", "white_carpet", "lightning_rod[facing=east]")[a])


def forge(w):
    """볼룬드의 섬 대장간. 지붕이 반쯤 열린 둥근 방."""
    x, z = ISLE; y = 71
    st = Mix("polished_blackstone_bricks", 4, "deepslate_bricks", 3, "cracked_polished_blackstone_bricks", 1, "tuff_bricks", 1)
    w.cyl(x, z, 37, y - 14, y - 1, Mix("calcite", 2, "deepslate", 2, "stone", 2), only="air")
    w.cyl(x, z, 35, y, y, st); w.cyl(x, z, 35, y + 1, y + 40, "air")
    w.cyl(x, z, 35, y + 1, y + 17, st, inner=32.4)
    for i in range(16):
        a = i * math.pi / 8
        px, pz = x + 34 * math.cos(a), z + 34 * math.sin(a); w.cyl(px, pz, 2, y - 6, y + 21, "polished_blackstone_bricks"); w.set(round(px), y + 22, round(pz), "soul_lantern" if i % 2 else "lantern")
        if i % 2 == 0:
            for t in np.linspace(0, 1, 26):     # 부러진 지붕살
                if t < (.45 + .1 * (i % 5)): w.cyl(x + 34 * math.cos(a) * (1 - t * .8), z + 34 * math.sin(a) * (1 - t * .8), 1, round(y + 20 + 14 * math.sin(t * 1.5)), round(y + 21 + 14 * math.sin(t * 1.5)), "waxed_oxidized_cut_copper")
        else: w.shape(px - 3, y + 6, pz - 3, px + 3, y + 13, pz + 3, lambda X, Y, Z: False & (X > 0), "air")
    # 문은 서쪽
    w.shape(x - 40, y + 1, z - 6, x - 28, y + 12, z + 4, lambda X, Y, Z: (np.abs(Z - z + 1) <= 4) & (Y <= y + 6) | (np.hypot(Z - z + 1, Y - y - 6) <= 4), "air")
    w.box(x - 44, y - 2, z - 5, x - 33, y, z + 3, st); w.box(x - 46, y + 1, z - 5, x - 36, y + 8, z + 3, "air")
    # 용광로와 쇳물 길
    w.box(x + 18, y + 1, z - 7, x + 31, y + 12, z + 7, st); w.box(x + 18, y + 2, z - 3, x + 24, y + 7, z + 3, "air"); w.box(x + 20, y + 1, z - 3, x + 25, y + 1, z + 3, "lava"); w.cyl(x + 26, z, 4, y + 13, y + 34, st, inner=2.4)
    for r in (13, 26):
        for a in np.arange(0, 6.283, .5 / r):
            if abs(math.sin(a * 2)) > .2: w.set(round(x + r * math.cos(a)), y, round(z + r * math.sin(a)), "orange_stained_glass"); w.set(round(x + r * math.cos(a)), y - 1, round(z + r * math.sin(a)), "shroomlight")
    # 모루, 날개, 반지, 사슬 발사대
    w.cyl(x, z, 4, y, y, "chiseled_deepslate"); w.box(x - 1, y + 1, z, x + 1, y + 1, z, "polished_deepslate")
    for i in range(6):
        a = i * math.pi / 3 + .3; px, pz = round(x + 21 * math.cos(a)), round(z + 21 * math.sin(a))
        w.box(px - 1, y + 1, pz - 1, px + 1, y + 1, pz + 1, "polished_deepslate"); w.set(px, y + 2, pz, "dispenser[facing=up]"); w.set(px, y + 3, pz, "stone_pressure_plate"); w.points[f"volund_chain_{i + 1}"] = (px, y + 3, pz)
        q = a + .5; px, pz = round(x + 28 * math.cos(q)), round(z + 28 * math.sin(q))
        if w.get(px, y + 1, pz) == "air":
            t = i % 3
            if t == 0: w.set(px, y + 1, pz, "anvil[facing=north]")
            elif t == 1: w.box(px, y + 1, pz, px, y + 1, pz, "water_cauldron[level=3]")
            else: w.box(px, y + 1, pz, px, y + 5, pz, "iron_bars")
    for s in (-1, 1):       # 북쪽 벽의 쇠 날개
        for f in range(9):
            a = .25 + f * .16
            w.tube([(x + s * 2, y + 7, z - 31, .9), (x + s * (4 + 16 * math.cos(a)), y + 7 + 16 * math.sin(a), z - 31, .5)], 1, Mix("iron_block", 2, "smooth_quartz", 2, "waxed_weathered_cut_copper", 1))
    for i in range(8):
        a = i * .785 + .39; w.set(round(x + 30 * math.cos(a)), y + 1, round(z + 30 * math.sin(a)), "lantern")
    w.points["boss_volund"] = (x, y + 1, z)


def temple(w):
    """꺼진 거울 신전. 거울 여덟이 둘러서서 빛을 잇는다."""
    x, z = TEMPLE; y = 76
    st = Mix("quartz_bricks", 3, "smooth_quartz", 2, "calcite", 2, "diorite", 1.4, "mossy_cobblestone", .8)
    for i, r in enumerate((28, 25, 22)): w.cyl(x, z, r, y - 6, y + i, st); w.cyl(x, z, r, y + i + 1, y + 40, "air")
    y += 2
    for i in range(4):
        dx, dz = ((-1, 0), (1, 0), (0, 1), (0, -1))[i]
        for k in range(3):
            for q in range(-4, 5): px, pz = x + dx * (28 - k * 3) + dz * q, z + dz * (28 - k * 3) + dx * q; w.set(px, y - 2 + k, pz, "smooth_quartz_stairs[facing=%s]" % {(-1, 0): "east", (1, 0): "west", (0, 1): "north", (0, -1): "south"}[(dx, dz)])
    for i in range(16):
        a = i * math.pi / 8 + .196; px, pz = round(x + 20 * math.cos(a)), round(z + 20 * math.sin(a)); h = 13 if i % 5 else 6
        w.cyl(px, pz, 1.2, y + 1, y + h, "quartz_pillar")
        if h > 10: w.box(px - 2, y + h + 1, pz - 2, px + 2, y + h + 1, pz + 2, "smooth_quartz")
    w.shape(x - 23, y + 15, z - 23, x + 23, y + 17, z + 23, lambda X, Y, Z: (np.hypot(X - x, Z - z) < 22.5) & (np.hypot(X - x, Z - z) > 17.5) & (np.sin(np.arctan2(Z - z, X - x) * 5 + 1) > -.75), st)
    for i in range(8):
        a = i * math.pi / 4; px, pz = round(x + 14 * math.cos(a)), round(z + 14 * math.sin(a))
        tx, tz = (0, 1) if abs(math.cos(a)) > .7 else (1, 0)
        w.box(px - tx * 2, y + 1, pz - tz * 2, px + tx * 2, y + 7, pz + tz * 2, "waxed_oxidized_cut_copper"); w.box(px - tx, y + 2, pz - tz, px + tx, y + 6, pz + tz, "tinted_glass" if i % 2 else "light_blue_stained_glass")
        w.points[f"mirror_{i + 1}"] = (round(x + 11 * math.cos(a)), y + 1, round(z + 11 * math.sin(a)))
    w.cyl(x, z, 4, y + 1, y + 1, "chiseled_quartz_block"); w.cyl(x, z, 2, y + 2, y + 2, "smooth_quartz"); w.box(x, y + 3, z, x, y + 4, z, "crying_obsidian"); w.set(x, y + 5, z, "campfire")
    for i in range(8): a = i * .785 + .39; w.set(round(x + 8 * math.cos(a)), y + 1, round(z + 8 * math.sin(a)), "candle[candles=3,lit=true]")
    w.points["ember_alfheim"] = (x + 6, y + 1, z)


SHOTS = [
    ("01_harbor", (-60, 104, 292), (6, 74, 222), {}), ("02_square", (20, 78, 252), (-10, 74, 200), {}), ("03_lake", (30, 100, 70), (0, 70, -120), {"biome": "alfheim_lake"}), ("04_road", (-168, 98, -20), (-84, 68, -116), {"biome": "alfheim_lake"}),
    ("05_forge", (-36, 104, -170), (14, 74, -148), {"biome": "alfheim_lake"}), ("06_forge_in", (-12, 80, -138), (30, 78, -156), {}), ("07_dusk", (150, 100, 110), (240, 74, 60), {"biome": "alfheim_dusk"}), ("08_temple", (226, 98, 62), (264, 80, 38), {"biome": "alfheim_dusk"}),
    ("09_dusk_in", (172, 82, 78), (205, 78, 60), {"biome": "alfheim_dusk"}), ("10_meadow", (-24, 78, 130), (10, 74, 90), {}),
]
