"""니다벨리르. 땅속의 드워프 도시. 도시(y150)에서 버려진 갱도, 멈춘 용광로, 놀 왕국 성벽, 빛나는 광맥, 놀 왕의 옥좌(y0) 차례로 내려간다. 파프니르의 보물굴은 갱도의 샛길에 숨어 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

DEEP = Mix("stone", 7, "andesite", 2.4, "tuff", 3, "granite", .8, "diorite", .5)
PAVE = Mix("polished_deepslate", 3, "deepslate_tiles", 3, "polished_tuff", 2, "tuff_bricks", 1)
WALL = Mix("deepslate_bricks", 5, "deepslate_tiles", 1.4, "cracked_deepslate_bricks", 1, "tuff_bricks", 1)
GOLD = Mix("gold_block", 6, "raw_gold_block", 2, "waxed_cut_copper", 1)
HOARD = Mix("gold_block", 7, "raw_gold_block", 4, "copper_block", .5, "emerald_block", .15, "barrel", .3)
CITY, CY = (0, -40), 150
MINE, MY = (262, 66), 100
FURN, FY = (236, 250), 92
GNOLL, GY = (56, 262), 60
VEIN, VY = (-215, 205), 20
KING, KY = (-262, -34), 0
FAF, FA = (222, -238), 80


class Cave:
    """세계의 일부를 잘라 파낸 굴. 바닥 높이는 w.H에 적는다."""
    def __init__(self, w, c, y, rx, rz, h, amp=0.0, seed=0, floor=None, wall=.16, flat_r=0, power=.5):
        x, z = c; self.c, self.y, self.w = c, y, w
        n = w.noise(46, 4, seed + 11) * wall + w.noise(15, 3, seed + 12) * wall * .35
        self.D = np.hypot((w.X - x) / rx, (w.Z - z) / rz) + n
        m = self.D < 1
        near = np.hypot(w.X - x, w.Z - z)
        F = y + (w.noise(38, 3, seed + 13) * amp + smooth(.82, 1.0, self.D) * 5) * smooth(flat_r, flat_r + 14, near)
        C = y + 3 + h * np.clip(1 - self.D ** 2, 0, 1) ** power * (1 + .22 * w.noise(30, 4, seed + 14))
        self.F, self.C = F, C
        F = np.floor(F)
        k0, k1 = int(F[m].min()) - w.ymin, min(w.b.shape[0] - 2, int(C[m].max()) + 1 - w.ymin)
        zz, xx = np.nonzero(m); b = (zz.min(), zz.max() + 1, xx.min(), xx.max() + 1); s = np.s_[b[0]:b[1], b[2]:b[3]]
        Y = (np.arange(k0, k1 + 1) + w.ymin)[:, None, None]
        v = w.b[k0:k1 + 1][(slice(None),) + s]
        v[(Y > F[s][None]) & (Y <= C[s][None]) & m[s][None]] = 0
        w.H[m] = F[m]; self.m = m
        if floor is not None: w.paint(m, floor)


def ceiling(w, x, z, y):
    k = y + 2 - w.ymin; i, j = int(x) + w.half, int(z) + w.half
    col = w.b[k:, j, i]; q = np.flatnonzero(col)
    return w.ymax if len(q) == 0 else y + 2 + int(q[0])


def drip(w, cave, gap, seed, block="dripstone_block", most=22, up=True, inside=None, lamp=None):
    """종유석과 석순."""
    g = bl.rng(seed); m = (cave.D < .93) & (cave.D > .2)
    if inside is not None: m &= inside
    for x, z in w.scatter(m, gap, seed):
        y = w.g(x, z); c = ceiling(w, x, z, y); L = min(most, (c - y) * g.uniform(.12, .5))
        if L < 3: continue
        w.tube([(x, c + 2, z, 1 + L * .11), (x + g.uniform(-1, 1), c - L, z + g.uniform(-1, 1), .3)], 1, block, rough=.2, seed=seed)
        if up and g.random() < .45: w.tube([(x, y - 1, z, 1 + L * .10), (x, y + L * .6, z, .3)], 1, block, rough=.2, seed=seed + 1)
        if lamp and g.random() < .5: q = int(c - L) - 1; w.box(x, q - 3, z, x, q, z, "iron_chain"); w.set(x, q - 4, z, lamp)


def tunnel(w, pts, r, floor, seed=0, prop=None, h=1.45):
    """(x, z, y)를 잇는 굴. 바닥은 완만하게 이어진다."""
    d, a = w.path_dist([p[:2] for p in pts])
    seg = [math.dist(p[:2], q[:2]) for p, q in zip(pts, pts[1:])]; t = np.concatenate([[0], np.cumsum(seg)]) / sum(seg)
    Fy = np.interp(a.ravel(), t, [p[2] for p in pts]).reshape(a.shape); rr = r * (1 + .18 * w.noise(11, 2, seed + 50))
    m = d < rr; F = np.floor(Fy + .5); C = F + 1.5 + r * h * np.sqrt(np.clip(1 - (d / rr) ** 2, 0, 1)) + .5
    zz, xx = np.nonzero(m); y0, y1 = int(F[m].min()), int(C[m].max()) + 1
    for y in range(y0, y1 + 1):
        v = w.b[y - w.ymin]; v[m & (y > F) & (y <= C)] = 0
    for k in range(4):      # 굴 바닥이 허공이면 메운다
        for y in range(y0 - k, y1 + 1):
            v = w.b[y - w.ymin]; q = m & (F - k == y) & (v == 0); v[q] = B("deepslate" if y < 40 else "stone")
    new = m & ((w.H < -60) | (np.abs(w.H - F) > .5)); w.H[m] = F[m]; w.paint(d < rr * .9, floor)
    if prop:
        run, step = 0, 14
        for (p, q), L in zip(zip(pts, pts[1:]), seg):
            ux, uz = (q[0] - p[0]) / L, (q[1] - p[1]) / L
            while run < L:
                x, z = p[0] + ux * run, p[1] + uz * run; y = w.g(x, z); s = r - 1
                A, C_ = (round(x - uz * s), round(z + ux * s)), (round(x + uz * s), round(z - ux * s)); top = y + int(r * 1.15) + 1
                for e in (A, C_): w.box(e[0], y - 1, e[1], e[0], top, e[1], prop)
                w.line((A[0], top + 1, A[1]), (C_[0], top + 1, C_[1]), prop); w.set(round(x), top, round(z), "lantern[hanging=true]")
                run += step
            run -= L
    return d


def dwarf_house(seed, W=11, L=13, h=5, roof="waxed_oxidized_cut_copper", kind="home", sign=None):
    s = bl.house(seed, W, L, h, "dark", roof, base=WALL, wall="deepslate_bricks" if seed % 2 else "tuff_bricks", kind=kind, chimney=False, steep=False, sign=sign)
    for x in (-(W // 2), W // 2):
        for z in (-(L // 2), L // 2): s.box(x, 1, z, x, h, z, "polished_deepslate"); s.set(x, h + 1, z, "chiseled_deepslate")
    for z in (L // 2,): s.set(0, 3, z, "chiseled_deepslate"); s.set(-1, 3, z, "polished_deepslate"); s.set(1, 3, z, "polished_deepslate")
    return s


def build():
    w = World("nidavellir", 768, -64, 256, "nidavellir")
    X, Z = w.X, w.Z
    for y in (150, 190, 230): B("deepslate")
    # 통째로 채운 돌. 아래로 갈수록 심층암이 된다
    H = np.full((768, 768), 254, np.float32)
    w.terrain(H, np.full(H.shape, B("bedrock"), np.uint16), np.full(H.shape, B("stone"), np.uint16), DEEP, 1)
    lut = np.arange(4096, dtype=np.uint16)
    for a, b in (("stone", "deepslate"), ("andesite", "cobbled_deepslate"), ("granite", "deepslate"), ("diorite", "tuff")): lut[B(a)] = B(b)
    edge = 52 + w.noise(60, 4, 3) * 16
    for y in range(-64, 90):
        v = w.b[y + 64]; m = y < edge; v[m] = lut[v[m]]
    w.b[0] = B("bedrock"); w.b[-1] = B("bedrock")
    w.H[:] = -64
    stone = Mix("tuff", 3, "stone", 3, "gravel", 1.4, "andesite", 1.4, "cobblestone", 1)
    dark = Mix("deepslate", 4, "cobbled_deepslate", 2, "tuff", 2, "gravel", 1)
    city = Cave(w, CITY, CY, 156, 128, 84, 0, 1, Mix("polished_tuff", 2, "tuff", 3, "tuff_bricks", 1.4, "stone", 1), wall=.10, power=.42)
    w.H[(city.D < 1) & (city.D > .8)] = np.floor(city.F)[(city.D < 1) & (city.D > .8)]
    mine = Cave(w, MINE, MY, 80, 96, 34, 6, 2, stone, wall=.2)
    furn = Cave(w, FURN, FY, 50, 48, 62, 0, 3, Mix("polished_blackstone", 1, "blackstone", 3, "deepslate_tiles", 2, "tuff", 1), wall=.1, power=.6)
    gnoll = Cave(w, GNOLL, GY, 116, 80, 50, 5, 4, Mix("coarse_dirt", 3, "tuff", 2, "gravel", 2, "packed_mud", 2, "deepslate", 1), wall=.16)
    vein = Cave(w, VEIN, VY, 108, 98, 62, 7, 5, Mix("deepslate", 3, "tuff", 2, "calcite", 1.4, "smooth_basalt", 2, "amethyst_block", .5), wall=.2)
    king = Cave(w, KING, KY, 62, 60, 44, 0, 6, Mix("deepslate", 3, "cobbled_deepslate", 2, "raw_iron_block", .5, "gravel", 1, "raw_copper_block", .5, "deepslate_tiles", 2), wall=.07, power=.55)
    faf = Cave(w, FAF, FA, 56, 54, 42, 0, 7, Mix("mossy_cobblestone", 2, "deepslate", 3, "gravel", 1, "tuff", 1.4, "moss_block", .6), wall=.07, power=.55)
    ways = [
        tunnel(w, [(126, -44, 150), (160, -50, 146), (200, -62, 134), (236, -52, 118), (256, -22, 104), (260, 6, 100)], 5, stone, 1, "dark_oak_log"),
        tunnel(w, [(264, 140, 100), (262, 176, 97), (246, 212, 92)], 5, stone, 2, "dark_oak_log"),
        tunnel(w, [(206, 272, 92), (206, 312, 84), (186, 340, 74), (150, 326, 64), (126, 300, 60)], 5, dark, 3, "stripped_spruce_log"),
        tunnel(w, [(-40, 262, 60), (-78, 280, 54), (-112, 268, 43), (-134, 244, 32), (-150, 222, 24)], 5, dark, 4),
        tunnel(w, [(-222, 128, 22), (-232, 88, 14), (-250, 50, 5), (-260, 16, 0)], 5.5, dark, 5, "stripped_spruce_log"),
        tunnel(w, [(312, 12, 100), (332, -30, 97), (338, -78, 93), (322, -128, 88), (292, -176, 82), (258, -212, 80)], 2.6, dark, 6),
    ]
    decorate(w, dict(city=city, mine=mine, furn=furn, gnoll=gnoll, vein=vein, king=king, faf=faf))
    for k, c in (("nidavellir_mine", mine), ("nidavellir_gnoll", gnoll), ("nidavellir_vein", vein), ("nidavellir_gnoll", king), ("nidavellir_fafnir", faf)): w.set_biome(k, c.D < 1.15, int(c.y) - 12, int(c.C[c.m].max()) + 6)
    w.areas["abandoned_mine"] = (186, 88, -26, 340, 140, 158); w.areas["gnoll_wall"] = (-52, 48, 188, 166, 112, 338); w.areas["glowing_vein"] = (-318, 6, 112, -112, 88, 300)
    w.points.update(arrival=(0, CY + 1, 62, 180), portal_midgard=(0, CY + 1, 74), underground_city=(0, CY + 1, 22), abandoned_mine=(262, w.g(262, 20) + 1, 20), gnoll_wall=(126, w.g(126, 300) + 1, 300), glowing_vein=(-150, w.g(-150, 222) + 1, 222))
    return w


def decorate(w, c):
    town(w, c["city"]); mines(w, c["mine"]); furnace(w, c["furn"]); gnolls(w, c["gnoll"]); veins(w, c["vein"]); throne(w, c["king"]); hoard(w, c["faf"])


def town(w, cave):
    y = CY; cx, cz = CITY; X, Z = w.X, w.Z
    # 도시를 가르는 용암 골짜기(z 30 부근)
    p = curve([(-170, 36), (-90, 26), (-30, 34), (30, 28), (90, 36), (170, 26)]); d, _ = w.path_dist(p); d = d + w.noise(18, 3, 71) * 4
    m = (d < 11) & (cave.D < 1.08)
    for q in range(y - 34, y + 1): v = w.b[q - w.ymin]; v[m & (d < 11 - (y - q) * .12)] = 0
    for q in (y - 35, y - 34): v = w.b[q - w.ymin]; v[m] = B("lava")
    v = w.b[y - 36 - w.ymin]; v[m] = B("magma_block")
    w.H[m] = y - 34
    rim = (d >= 11) & (d < 12.4) & (cave.D < .97); hole = np.abs(X) < 8
    w.paint((d >= 11) & (d < 15) & (cave.D < .97), PAVE)
    zz, xx = np.nonzero(rim & ~hole)
    for i, j in zip(xx - w.half, zz - w.half): w.set(i, w.g(i, j) + 1, j, "polished_deepslate_wall")
    # 큰 다리
    for z in range(12, 52):
        w.box(-7, y - 2, z, 7, y, z, PAVE); w.H[z + w.half, w.half - 7:w.half + 8] = y; w.box(-7, y + 1, z, 7, y + 3, z, "air")
        for x in (-7, 7): w.box(x, y + 1, z, x, y + 1, z, "deepslate_bricks"); w.set(x, y + 2, z, "polished_deepslate_slab")
        a = abs(z - 31) / 20
        w.box(-6, y - 3 - int(16 * a ** 2), z, 6, y - 3, z, WALL)
    for z in (13, 31, 49):
        for x in (-8, 8): w.box(x - 1, y - 6, z - 1, x + 1, y + 6, z + 1, "polished_deepslate"); w.set(x, y + 7, z, "gold_block"); w.set(x, y + 8, z, "lantern")
    # 도착 광장
    w.paint((w.dist(0, 62) < 24) & (d > 12), PAVE)
    bl.portal(8, WALL, "lime_stained_glass", "ochre_froglight", ("미드가르드",)).place(w, 0, y, 74, 2)
    for x in (-20, 20): bl.statue(26, Mix("polished_deepslate", 3, "deepslate_bricks", 1), "polished_blackstone", "hammer", "shroomlight").place(w, x, y, 62, 2)
    # 가운데 광장과 큰길
    w.paint(w.dist(0, -40) < 30, PAVE); w.paint(np.abs(w.dist(0, -40) - 29) < .9, "gold_block"); w.paint(np.abs(w.dist(0, -40) - 15) < .8, "chiseled_deepslate")
    w.paint((np.abs(X) < 6) & (Z > -40) & (Z < 14), PAVE); w.paint((np.abs(X) < 5) & (Z < -40) & (Z > -150) & (cave.D < .95), PAVE); w.paint((np.abs(Z + 44) < 5) & (cave.D < .97), PAVE)
    for s in (-1, 1): w.paint((np.abs(X - s * 6) < .7) & (Z > -14) & (Z < 14), "gold_block")
    bl.statue(34, Mix("polished_tuff", 3, "tuff_bricks", 2), "polished_blackstone", "hammer", "glowstone").place(w, 0, y, -40, 0)
    for i in range(8): a = i * .785 + .39; bl.brazier("polished_blackstone_brick").place(w, round(20 * math.cos(a)), y, round(-40 + 20 * math.sin(a)))
    # 천장까지 닿는 기둥 여섯. 속에 사람이 산다
    for x, z in ((-52, -84), (52, -84), (-58, -6), (58, -6), (-104, -48), (104, -78)):
        top = ceiling(w, x, z, y) + 4; w.cyl(x, z, 10, y - 2, top, WALL); w.cyl(x, z, 12, y - 1, y + 3, "polished_deepslate"); w.cyl(x, z, 12, top - 12, top, "polished_deepslate"); w.cyl(x, z, 12.4, y + 4, y + 4, "gold_block")
        for q in range(y + 10, top - 12, 9):
            w.cyl(x, z, 11, q - 3, q - 3, "chiseled_deepslate" if (q // 9) % 2 else "waxed_cut_copper")
            for a in range(8):
                px, pz = round(x + 10 * math.cos(a * .785)), round(z + 10 * math.sin(a * .785)); w.box(px, q, pz, px, q + 2, pz, "shroomlight" if (a + q) % 3 else "polished_deepslate"); ex, ez = round(x + 10.9 * math.cos(a * .785)), round(z + 10.9 * math.sin(a * .785)); w.box(ex, q, ez, ex, q + 2, ez, "orange_stained_glass" if (a + q) % 3 else "polished_deepslate")
    # 벽을 깎아 만든 집과 회랑
    for i in range(26):
        a = i * 2 * math.pi / 26 + .06
        for t in np.arange(1.05, .7, -.006):
            px, pz = cx + 156 * t * math.cos(a), cz + 128 * t * math.sin(a)
            if cave.D[int(pz) + w.half, int(px) + w.half] < .945: break
        if d[int(pz) + w.half, int(px) + w.half] < 22 or abs(pz + 44) < 10 and px > 0: continue
        h = 20 + i * 7 % 18; bl.tower(w, round(px), y, round(pz), 7, h, WALL, roof=("waxed_oxidized_cut_copper", "waxed_cut_copper", "deepslate_tiles")[i % 3], floors=6, window="orange_stained_glass_pane", floor="dark_oak_planks", door={0: 3, 1: 0, 2: 1, 3: 2}[round(math.degrees(a) / 90) % 4])
        for k in range(5, h, 6):
            for b in range(4): q = b * 1.571 + .785; w.box(round(px + 7 * math.cos(q)), y + k, round(pz + 7 * math.sin(q)), round(px + 7 * math.cos(q)), y + k + 1, round(pz + 7 * math.sin(q)), "shroomlight")
    # 가게와 집
    spots = [(-30, 0, 3, 11, 13, "shop", ("잡화점",)), (30, 2, 1, 11, 13, "books", ("스킬북 상점",)), (-38, -26, 3, 11, 13, "inn", ("드워프 주점",)), (38, -24, 1, 11, 13, "shop", ("화약과 광물",)),
             (-34, -64, 3, 11, 15, "home", None), (-22, -84, 0, 11, 13, "home", None), (22, -86, 0, 11, 13, "home", None), (34, -108, 1, 9, 13, "home", None), (-34, -112, 3, 9, 13, "home", None),
             (-74, -62, 0, 11, 13, "home", None), (-76, -28, 2, 11, 13, "home", None), (-88, 4, 2, 9, 11, "home", None), (-92, -84, 0, 11, 13, "home", None), (-112, -20, 3, 9, 11, "home", None), (-62, -112, 0, 9, 11, "home", None), (62, -116, 0, 9, 11, "home", None), (84, -110, 0, 9, 11, "home", None), (88, 6, 2, 9, 11, "home", None)]
    roofs = ("waxed_oxidized_cut_copper", "waxed_weathered_cut_copper", "waxed_cut_copper", "cobbled_deepslate")
    for i, (x, z, k, W, L, kind, sign) in enumerate(spots): dwarf_house(i, W, L, 5, roofs[i % 4], kind, sign).place(w, x, y, z, k)
    # 대장간 거리: 광장 동쪽 큰길. 쇳물이 길을 따라 흐른다
    for s in (-1, 1):
        w.box(34, y, -44 + s * 5, 96, y, -44 + s * 5, "orange_stained_glass"); w.box(34, y - 1, -44 + s * 5, 96, y - 1, -44 + s * 5, "shroomlight")
        for i in range(4):
            x, z = 46 + i * 15, -44 + s * 14
            w.box(x - 6, y - 1, z - 5, x + 6, y, z + 5, WALL); w.box(x - 6, y + 1, z - 5, x + 6, y + 8, z + 5, "air"); back = z + s * 5
            w.box(x - 6, y + 1, back, x + 6, y + 6, back, WALL); w.box(x - 6, y + 1, z - 5, x - 6, y + 6, z + 5, WALL); w.box(x + 6, y + 1, z - 5, x + 6, y + 6, z + 5, WALL); w.box(x - 7, y + 7, z - 6, x + 7, y + 7, z + 6, "polished_deepslate"); w.box(x - 5, y + 8, z - 4, x + 5, y + 8, z + 4, "waxed_cut_copper"); w.box(x - 3, y + 9, z - 2, x + 3, y + 9, z + 2, "waxed_cut_copper_slab")
            w.box(x - 2, y + 1, back - s, x + 2, y + 4, back - s * 2, "blackstone"); w.box(x - 1, y + 2, back - s * 2, x + 1, y + 3, back - s * 2, "air"); w.box(x - 1, y + 2, back - s, x + 1, y + 2, back - s, "lava"); w.box(x - 1, y + 5, back - s * 2, x + 1, y + 16, back, "blackstone"); w.set(x, y + 17, back - s, "campfire")
            w.set(x - 3, y + 1, z, "anvil[facing=north]"); w.set(x + 3, y + 1, z, "smithing_table"); w.set(x + 4, y + 1, z + s * 2, "grindstone[face=floor]"); w.set(x - 4, y + 1, z + s * 3, "blast_furnace[lit=true,facing=%s]" % ("north" if s > 0 else "south")); w.set(x - 5, y + 1, z - s * 2, "barrel[facing=up]"); w.set(x + 5, y + 1, z - s * 2, "water_cauldron[level=3]"); w.set(x, y + 6, z, "lantern[hanging=true]"); w.box(x - 5, y + 5, z - s * 5, x + 5, y + 6, z - s * 5, WALL)
    # 드워프 왕의 문
    gz = -150
    while cave.D[gz + w.half, w.half] > .95: gz += 1
    w.box(-24, y - 2, gz - 10, 24, y + 44, gz, WALL); w.box(-24, y + 1, gz + 1, 24, y + 40, gz + 10, "air")
    for s in (-1, 1): w.box(s * 13 - 2, y + 1, gz, s * 13 + 2, y + 38, gz + 2, "polished_deepslate"); w.box(s * 22 - 2, y + 1, gz, s * 22 + 2, y + 38, gz + 2, "polished_deepslate"); bl.statue(30, Mix("polished_deepslate", 2, "deepslate_bricks", 1), "polished_blackstone", "hammer", "shroomlight").place(w, s * 18, y, gz + 7, 0)
    w.box(-26, y + 38, gz - 2, 26, y + 41, gz + 3, "polished_deepslate"); w.box(-26, y + 42, gz - 2, 26, y + 42, gz + 3, "gold_block")
    w.shape(-10, y + 1, gz - 2, 10, y + 32, gz + 1, lambda X, Y, Z: (np.abs(X) <= 9) & (Y <= y + 20) | (np.hypot(X, Y - y - 20) <= 9), "waxed_cut_copper"); w.shape(-10, y + 1, gz + 1, 10, y + 32, gz + 1, lambda X, Y, Z: ((np.abs(np.abs(X) - 5) <= 1) & (Y <= y + 26)) | (X == 0) & (Y < y + 30) | ((Y - y) % 9 == 0) & (np.abs(X) <= 9) & (Y < y + 21), "gold_block", only="solid")
    w.points["dwarf_door"] = (0, y + 1, gz + 6)
    drip(w, cave, 24, 5, "dripstone_block", 26, up=False, lamp="lantern[hanging=true]")
    for x, z in w.scatter((cave.D < .9) & (d > 14), 15, 9):    # 거리의 등불
        if w.get(x, y + 1, z) == "air" and w.get(x, y + 4, z) == "air" and w.get(x, y, z) != "air": bl.stone_lamp("polished_deepslate_wall", "lantern", 3).place(w, x, y, z)
    # 벽에서 떨어지는 쇳물 둘
    for x, z in ((-128, 26), (130, 34)):
        c = ceiling(w, x, z, y)
        for q in range(y - 33, min(c, y + 44)): w.box(x, q, z, x + 1, q, z, "lava[level=8]")
    for q in (y + 7, y + 20, y + 36): bl.glow(w, cx - 140, q, cz - 116, cx + 140, cz + 116, 11, 14, lambda a, b: cave.D[b + w.half, a + w.half] < .9)
    w.points["smith_street"] = (68, y + 1, -44)


def mines(w, cave):
    """버려진 갱도. 갱목과 끊긴 철길, 드러난 광맥."""
    g = bl.rng(3); X, Z = w.X, w.Z
    ores = ("coal_ore", "iron_ore", "copper_ore", "raw_iron_block", "gold_ore")
    for i in range(80):      # 벽과 바닥의 광맥
        a = g.random() * 6.3; t = g.uniform(.6, 1.02); x, z = MINE[0] + 80 * t * math.cos(a), MINE[1] + 96 * t * math.sin(a); y = MY + g.uniform(-2, 24); w.ball(x, y, z, *g.uniform(2, 4.4, 3), Mix(ores[int(g.random() * 5)], 2, "stone", 1), only="solid", rough=.4, seed=i)
    rail = curve([(262, 0), (240, 34), (226, 80), (250, 116), (290, 96), (306, 52), (280, 30)]); d, _ = w.path_dist(rail)
    w.paint(d < 2.4, Mix("gravel", 4, "coarse_dirt", 2, "cobblestone", 1))
    for i in range(0, len(rail) - 1, 3):
        x, z = rail[i]; x1, z1 = rail[i + 1]; L = math.dist((x, z), (x1, z1)); ux, uz = (x1 - x) / L, (z1 - z) / L; y = w.g(x, z); s = 4
        A, C = (round(x - uz * s), round(z + ux * s)), (round(x + uz * s), round(z - ux * s))
        for e in (A, C): w.box(e[0], y - 2, e[1], e[0], y + 7, e[1], "dark_oak_log")
        w.line((A[0], y + 8, A[1]), (C[0], y + 8, C[1]), "dark_oak_planks"); w.set(round(x), y + 7, round(z), "lantern[hanging=true]") if i % 6 == 0 else None
    for i in range(3):       # 곧은 철길 토막과 광차
        x, z = ((230, 96), (292, 74), (262, 10))[i]; y = w.g(x, z)
        for t in range(-9, 10): q = w.g(x, z + t); w.set(x, q, z + t, "gravel"); w.set(x, q + 1, z + t, "rail[shape=north_south]") if w.get(x, q + 1, z + t) == "air" and t % 7 else None
        w.box(x - 3, y + 1, z - 1, x - 2, y + 2, z + 1, "raw_iron_block" if i else "raw_copper_block"); w.box(x + 2, y + 1, z - 1, x + 3, y + 1, z + 1, "barrel[facing=up]")
    for i, (x, z) in enumerate(((214, 50), (310, 110), (244, 140), (300, 6))):   # 발판 탑
        y = w.g(x, z)
        for k in range(4):
            w.box(x - 4, y + 5 + k * 5, z - 4, x + 4, y + 5 + k * 5, z + 4, "spruce_planks") if k < 3 else None; w.walls(x - 4, y + 6 + k * 5, z - 4, x + 4, y + 6 + k * 5, z + 4, "spruce_fence") if k < 3 else None
        for a in (-4, 4):
            for c in (-4, 4): w.box(x + a, y - 2, z + c, x + a, y + 17, z + c, "spruce_log")
        w.box(x, y + 1, z + 4, x, y + 15, z + 4, "ladder[facing=south]"); w.box(x, y + 1, z + 3, x, y + 15, z + 3, "spruce_planks"); w.box(x, y + 6, z + 4, x, y + 7, z + 4, "ladder[facing=south]"); w.set(x + 2, y + 6, z, "lantern")
    for x, z, r in ((268, 66, 11), (236, 14, 7)):  # 구덩이
        y = w.g(x, z)
        for k in range(8): w.cyl(x, z, r - k * 1.2, y - k, y + 1, "air"); w.cyl(x, z, r - k * 1.2, y - k - 1, y - k - 1, Mix("gravel", 2, "stone", 2, "coal_ore", .5, "iron_ore", .4), only="solid")
    for i, (x, z) in enumerate(w.scatter((cave.D < .86) & (d > 5) & (np.hypot(X - 268, Z - 66) > 15), 11, 4)):    # 버리고 간 광석 더미와 상자, 부러진 갱목
        y = w.g(x, z); t = i % 5
        if t == 0: w.ball(x, y, z, 3.4, 2.6, 3.4, Mix(("raw_iron_block", "raw_copper_block", "coal_block")[i % 3], 2, "gravel", 2, "cobblestone", 1), rough=.3, seed=i)
        elif t == 1: w.box(x - 1, y + 1, z, x, y + 1, z + 1, "barrel[facing=up]"); w.set(x, y + 2, z, "barrel[facing=up]"); w.set(x + 1, y + 1, z, "lantern")
        elif t == 2: w.tube([(x - 4, y + 1, z - 2, .6), (x + 4, y + 2.6, z + 2, .6)], .6, "dark_oak_log"); w.box(x + 3, y + 1, z - 2, x + 3, y + 5, z - 2, "dark_oak_log")
        elif t == 3: bl.cart("dark_oak").place(w, x, y, z, i % 4)
        else: c = ceiling(w, x, z, y); w.box(x, y + 1, z, x, c - 1, z, "dark_oak_log"); w.box(x - 2, c - 1, z, x + 2, c - 1, z, "dark_oak_log[axis=x]"); w.set(x + 1, c - 2, z, "lantern[hanging=true]")
    drip(w, cave, 15, 8, most=12); bl.glow(w, 190, MY + 8, -20, 336, 156, 8, 11, lambda a, b: cave.D[b + w.half, a + w.half] < .9)
    # 숨은 글: 샛길 가운데의 작은 방
    x, z, y = 338, -78, 93
    w.ball(x + 6, y + 3, z, 8, 5, 7, "air", rough=.1); w.box(x - 2, y - 2, z - 6, x + 13, y, z + 6, Mix("mossy_cobblestone", 2, "deepslate", 2, "tuff_bricks", 1)); w.box(x + 13, y + 1, z - 3, x + 14, y + 5, z + 3, "chiseled_deepslate"); w.box(x + 13, y + 2, z - 2, x + 13, y + 4, z + 2, Mix("chiseled_tuff", 2, "polished_deepslate", 1))
    w.set(x + 12, y + 1, z - 3, "candle[candles=3,lit=true]"); w.set(x + 12, y + 1, z + 3, "candle[candles=2,lit=true]"); w.set(x + 12, y + 3, z, "dark_oak_wall_sign[facing=west]", bl.sign_data("구덩이를", "여러 개 파라.", "피가 흘러가게", "")); w.points["hidden_writing"] = (x + 8, y + 1, z)
    # 샛길 입구를 가리는 거미줄과 무너진 갱목
    for k in range(4): w.set(311 + k % 2, w.g(311, 12) + 1 + k, 11 + k, "cobweb") if k > 1 else None
    w.tube([(306, 101, 18, .7), (315, 106, 8, .7)], 1, "dark_oak_log", only="air")


def furnace(w, cave):
    """멈춘 용광로. 물길 셋의 문을 돌리면 물이 쏟아진다."""
    x, z = FURN; y = FY; st = Mix("polished_blackstone_bricks", 4, "blackstone", 2, "cracked_polished_blackstone_bricks", 1); fz = z + 20
    top = ceiling(w, x, fz, y) + 3
    w.cyl(x, fz, 15, y - 2, y + 26, st, r1=11); w.cyl(x, fz, 11, y + 27, top, st, r1=6); w.cyl(x, fz, 17, y - 1, y + 2, "polished_blackstone")
    for q in (y + 8, y + 17, y + 26): w.cyl(x, fz, 15.4 - (q - y) * .13, q, q, "waxed_exposed_copper" if "waxed_exposed_copper" in BLOCKS else "waxed_cut_copper")
    w.shape(x - 8, y + 1, fz - 18, x + 8, y + 16, fz - 4, lambda X, Y, Z: (np.abs(X - x) <= 6) & (Y <= y + 7) | (np.hypot(X - x, Y - y - 7) <= 6), "air"); w.box(x - 6, y + 1, fz - 9, x + 6, y + 1, fz - 4, "magma_block"); w.box(x - 6, y + 2, fz - 6, x + 6, y + 3, fz - 4, "lava"); w.box(x - 6, y + 2, fz - 9, x + 6, y + 2, fz - 9, "polished_blackstone_brick_wall")
    for s in (-1, 1): w.tube([(x + s * 13, y + 8, fz, 3), (x + s * 24, y + 14, fz - 2, 2.6), (x + s * 28, y + 34, fz - 4, 2.4), (x + s * 26, y + 60, fz - 4, 2.4)], 2, Mix("waxed_weathered_cut_copper", 2, "waxed_oxidized_cut_copper", 2))
    for i, a in enumerate((3.4, 4.7, 6.0)):    # 물길과 물문
        px, pz = round(x + 38 * math.cos(a)), round(z + 34 * math.sin(a)); ux, uz = -math.cos(a), -math.sin(a)
        w.box(px - 3, y + 1, pz - 3, px + 3, y + 12, pz + 3, st); w.box(px - 1, y + 8, pz - 1, px + 1, y + 12, pz + 1, "water"); w.box(px - 2, y + 13, pz - 2, px + 2, y + 13, pz + 2, "waxed_cut_copper")
        for t in range(3, 22): qx, qz = round(px + ux * t), round(pz + uz * t); w.box(qx - 1, y, qz - 1, qx + 1, y, qz + 1, "polished_blackstone")
        for t in range(3, 21): qx, qz = round(px + ux * t), round(pz + uz * t); w.set(qx, y, qz, "light_blue_stained_glass"); w.set(qx, y - 1, qz, "sea_lantern")
        lx, lz = round(px + ux * 5 - uz * 4), round(pz + uz * 5 + ux * 4); w.box(lx, y + 1, lz, lx, y + 1, lz, "polished_blackstone_bricks"); w.set(lx, y + 2, lz, "lever[face=floor]"); w.points[f"sluice_{i + 1}"] = (lx, y + 2, lz)
    for i in range(6): a = i * 1.047 + .5; bl.brazier("polished_blackstone_brick").place(w, round(x + 30 * math.cos(a)), y, round(z - 4 + 28 * math.sin(a))) if math.sin(a) < .6 else None
    for i in range(5): px, pz = x - 24 + i * 5, z + 30 - (i % 2) * 3; w.box(px, y + 1, pz, px + 2, y + 2 + i % 2, pz + 2, "coal_block") if w.get(px, y, pz) != "air" else None
    drip(w, cave, 13, 10, "blackstone", 18, up=False); bl.glow(w, x - 36, y + 7, z - 34, x + 36, z + 34, 8, 12); bl.glow(w, x - 30, y + 26, z - 28, x + 30, z + 28, 12, 13)
    w.points["ember_nidavellir"] = (x, y + 1, z)


def gnolls(w, cave):
    """놀 왕국. 광석과 뼈로 쌓은 성벽이 굴을 가로지른다."""
    junk = Mix("cobbled_deepslate", 3, "raw_iron_block", 1.4, "raw_copper_block", 1.4, "packed_mud", 2, "spruce_wood", 1, "bone_block", .6); X, Z = w.X, w.Z; x0 = 84
    zs = np.flatnonzero(cave.m[:, x0 + w.half]) - w.half; mid = int((zs.min() + zs.max()) / 2) + 14
    for z in range(int(zs.min()) - 2, int(zs.max()) + 3):
        y = w.g(x0, z) if cave.m[min(767, z + w.half), x0 + w.half] else GY
        if abs(z - mid) <= 6: w.box(x0 - 4, y + 14, z, x0 + 4, y + 17, z, junk); continue
        h = 20 + int(4 * math.sin(z * .7) + 3 * math.sin(z * .23)); w.box(x0 - 3, y - 2, z, x0 + 3, y + h, z, junk); w.box(x0 + 4, y + h - 3, z, x0 + 6, y + h - 1, z, "stripped_spruce_wood") if z % 4 == 0 else None
        if z % 9 == 0: w.set(x0 + 4, y + 10, z, "red_wall_banner[facing=east]")
    for s in (-1, 1):
        z = mid + s * 10; y = w.g(x0, z); w.cyl(x0, z, 6, y - 2, y + 27, junk); w.cyl(x0, z, 7.4, y + 27, y + 30, "stripped_spruce_wood", inner=5); w.set(x0, y + 28, z, "campfire"); w.tube([(x0 + 6, y + 14, z - s * 2, 1.6), (x0 + 11, y + 20, z - s * 4, 1.2), (x0 + 11, y + 28, z - s * 6, .5)], 1, Mix("bone_block", 3, "calcite", 1))
        bl.brazier("polished_blackstone_brick").place(w, x0 + 14, w.g(x0 + 14, mid + s * 8), mid + s * 8)
    ok = cave.D < .82; g = bl.rng(5)
    for i, (x, z) in enumerate(w.scatter(ok & (X < x0 - 12) & (X > -50), 17, 3)):    # 놀 무리의 천막과 씹다 만 광석 더미
        y = w.g(x, z); t = i % 4
        if t < 2: bl.tent(("brown", "orange", "yellow")[i % 3], 4, 8).place(w, x, y, z, i % 4)
        elif t == 2: w.ball(x, y, z, 5, 5, 5, Mix("raw_iron_block", 2, "raw_copper_block", 2, "raw_gold_block", .5, "coal_block", 1), rough=.3, seed=i)
        else:
            w.set(x, y + 1, z, "campfire"); w.cyl(x, z, 4, y, y, Mix("coarse_dirt", 2, "gravel", 1))
            for a in range(4): w.set(round(x + 3 * math.cos(a * 1.571)), y + 1, round(z + 3 * math.sin(a * 1.571)), ("spruce_log[axis=x]", "bone_block", "barrel[facing=up]", "skeleton_skull")[a])
    for i, (x, z) in enumerate(((20, 262), (-20, 300), (30, 220))):       # 뼈 장대
        y = w.g(x, z); w.box(x, y - 1, z, x, y + 13, z, "stripped_spruce_log"); w.box(x - 3, y + 10, z, x + 3, y + 10, z, "bone_block[axis=x]"); w.set(x, y + 14, z, "skeleton_skull"); [w.set(x + s * 3, y + 9, z, "lantern[hanging=true]") for s in (-1, 1)]
    for i in range(50): a = g.random() * 6.3; t = g.uniform(.75, 1.02); w.ball(GNOLL[0] + 116 * t * math.cos(a), GY + g.uniform(0, 28), GNOLL[1] + 80 * t * math.sin(a), *g.uniform(2, 4, 3), Mix(("deepslate_iron_ore", "deepslate_copper_ore", "deepslate_gold_ore")[i % 3], 2, "deepslate", 1), only="solid", rough=.4, seed=i)
    drip(w, cave, 19, 11, most=18, inside=np.abs(X - x0) > 14); bl.glow(w, -50, GY + 9, 190, 164, 336, 8, 12, lambda a, b: cave.D[b + w.half, a + w.half] < .9)


def veins(w, cave):
    """빛나는 광맥. 수정 숲과 빛나는 물."""
    X, Z = w.X, w.Z; x, z = VEIN; n = w.noise(34, 3, 81); pool = (n > .28) & (cave.D < .8)
    w.paint(pool, "sea_lantern")
    zz, xx = np.nonzero(pool)
    for a, b in zip(xx - w.half, zz - w.half):
        y = w.g(a, b); w.set(a, y, b, "water") ; w.set(a, y - 1, b, "sea_lantern" if (a * 7 + b * 3) % 11 == 0 else "calcite")
    # 웅덩이는 가장 낮은 물높이로 맞춘다
    from scipy.ndimage import label
    lab, k = label(pool)
    for i in range(1, k + 1):
        q = lab == i; lo = int(w.H[q].min()); zz, xx = np.nonzero(q)
        for a, b in zip(xx - w.half, zz - w.half):
            y = w.g(a, b); w.box(a, lo + 1, b, a, y + 1, b, "air") if y > lo else None; w.set(a, lo, b, "water"); w.set(a, lo - 1, b, "sea_lantern" if (a * 7 + b * 3) % 11 == 0 else "calcite"); w.set(a, lo - 2, b, "calcite")
        w.H[q] = lo
    kinds = [bl.crystal(i, 9 + i * 2.6, (Mix("amethyst_block", 3, "purple_stained_glass", 1), Mix("light_blue_stained_glass", 2, "sea_lantern", 1), Mix("ochre_froglight", .5, "yellow_stained_glass", 1.4, "calcite", 1.6))[(0, 1, 0, 1, 2)[i % 5]], "amethyst_cluster[facing=up]" if i % 3 == 0 else None, .45, 1.6 + i * .16) for i in range(12)]
    way = w.path_dist([(-134, 244), (-150, 222), (-200, 190), (-220, 128)])[0]
    bl.sprinkle(w, kinds, w.scatter((cave.D < .9) & ~pool & (way > 6), 15, 3), 3)
    g = bl.rng(7)
    for i in range(7):       # 벽에서 튀어나온 큰 수정 기둥
        a = i * .9 + .4; px, pz = x + 96 * math.cos(a), z + 86 * math.sin(a); w.tube([(px, VY + 6 + i * 5, pz, 5), (px - 44 * math.cos(a + .3), VY + 26 + i * 4, pz - 44 * math.sin(a + .3), 1.6)], 3, (Mix("amethyst_block", 4, "purple_stained_glass", 1), Mix("light_blue_stained_glass", 3, "sea_lantern", 1, "light_blue_concrete", .6))[i % 2])
    for i in range(90): a = g.random() * 6.3; t = g.uniform(.6, 1.02); w.ball(x + 108 * t * math.cos(a), VY + g.uniform(-3, 50), z + 98 * t * math.sin(a), *g.uniform(1.6, 3.4, 3), Mix(("glowstone", "deepslate_diamond_ore", "deepslate_emerald_ore", "ochre_froglight", "deepslate_lapis_ore")[i % 5], 2, "deepslate", 1.4), only="solid", rough=.4, seed=i)
    w.grow((cave.D < .9) & ~pool & (way > 2), .05, Mix("small_amethyst_bud[facing=up]", 2, "amethyst_cluster[facing=up]", 1, "brown_mushroom", 1), None)
    drip(w, cave, 17, 12, "calcite", 20, up=False); bl.glow(w, x - 98, VY + 9, z - 90, x + 98, z + 90, 11, 12, lambda a, b: cave.D[b + w.half, a + w.half] < .9)


def throne(w, cave):
    """놀 왕의 옥좌. 버팀목 넷이 천장을 받치고 있다."""
    x, z = KING; y = KY; ore = Mix("raw_iron_block", 2, "raw_copper_block", 2, "raw_gold_block", 1, "deepslate_iron_ore", 1.4, "deepslate_gold_ore", 1.2, "deepslate_diamond_ore", .3); g = bl.rng(6)
    for i in range(40): a = g.random() * 6.3; w.ball(x + 58 * math.cos(a), y + g.uniform(2, 26), z + 56 * math.sin(a), *g.uniform(3, 6, 3), Mix("deepslate_iron_ore", 1, "deepslate_gold_ore", 1, "raw_copper_block", .6, "deepslate", 1.5), only="solid", rough=.4, seed=i)
    for i in range(4):
        a = i * 1.571 + .785; px, pz = round(x + 26 * math.cos(a)), round(z + 26 * math.sin(a)); c = ceiling(w, px, pz, y)
        w.box(px - 1, y - 1, pz - 1, px + 1, c + 1, pz + 1, "stripped_spruce_log"); w.box(px - 5, c - 3, pz - 1, px + 5, c - 2, pz + 1, "spruce_planks"); w.box(px - 1, c - 3, pz - 5, px + 1, c - 2, pz + 5, "spruce_planks")
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)): w.line((px + dx, c - 7, pz + dz), (px + dx * 5, c - 3, pz + dz * 5), "spruce_wood")
        w.cyl(px, pz, 4, y, y, "spruce_planks"); w.points[f"gnoll_prop_{i + 1}"] = (px + (3 if px < x else -3), y + 1, pz)
        px, pz = round(x + 38 * math.cos(a + .5)), round(z + 38 * math.sin(a + .5)); bl.brazier("polished_blackstone_brick").place(w, px, y, pz)
    # 북쪽의 옥좌
    w.shape(x - 18, y + 1, z - 52, x + 18, y + 12, z - 28, lambda X, Y, Z: np.hypot((X - x) / 17, (Z - z + 44) / 15) + (Y - y) / 12 < 1.05, ore, only="air")
    w.box(x - 4, y + 5, z - 46, x + 4, y + 6, z - 38, "polished_deepslate"); w.box(x - 2, y + 7, z - 43, x + 2, y + 8, z - 40, "raw_gold_block"); w.box(x - 3, y + 7, z - 45, x + 3, y + 18, z - 44, "polished_deepslate"); w.box(x - 1, y + 9, z - 43, x + 1, y + 9, z - 41, "brown_wool"); [w.tube([(x + s * 3, y + 16, z - 45, 1.4), (x + s * 9, y + 21, z - 43, 1), (x + s * 11, y + 27, z - 40, .5)], 1, "bone_block") for s in (-1, 1)]
    for i in range(6): w.box(x - 3, y + 1, z - 37 + i, x + 3, y + 6 - i, z - 37 + i, "polished_deepslate"); w.box(x - 3, y + 7 - i, z - 37 + i, x + 3, y + 9 - i, z - 37 + i, "air")
    # 드워프의 화약통을 쌓아 둔 자리
    px, pz = x + 30, z + 34; w.box(px - 3, y, pz - 3, px + 3, y, pz + 3, "spruce_planks"); [w.set(px + a, y + 1 + (a == b), pz + b, "barrel[facing=up]") for a in (-1, 0, 1) for b in (-1, 0, 1)]; w.points["powder_barrels"] = (px - 5, y + 1, pz - 4)
    drip(w, cave, 14, 13, "deepslate", 12, up=False); bl.glow(w, x - 48, y + 7, z - 46, x + 48, z + 46, 8, 13, lambda a, b: cave.D[b + w.half, a + w.half] < .9)
    w.points["boss_gnoll"] = (x, y + 1, z); w.points["gnoll_throne"] = (-258, y + 1, 18)


def hoard(w, cave):
    """파프니르의 보물굴. 구덩이 다섯과 독이 흐르는 물길."""
    x, z = FAF; y = FA
    for i in range(6):      # 보물 더미
        a = i * 1.047 + 2.6; r = 42 - (i % 2) * 3; px, pz = x + r * math.cos(a), z + r * math.sin(a)
        if math.hypot(px - 258, pz + 212) < 20: continue
        R, hh = 15 - i % 3 * 2, 11 - i % 3 * 2; w.shape(px - R, y, pz - R, px + R, y + hh, pz + R, lambda X, Y, Z: np.hypot(X - px, Z - pz) / R + (Y - y) / hh < 1, HOARD, only="air")
    for i in range(5):      # 구덩이
        a = i * 1.257 + .3; px, pz = round(x + 20 * math.cos(a)), round(z + 20 * math.sin(a)); w.cyl(px, pz, 4, y, y, "cobblestone"); w.cyl(px, pz, 2.6, y - 3, y, "air"); w.cyl(px, pz, 2.6, y - 4, y - 4, "coarse_dirt")
        w.box(px + 3, y - 3, pz, px + 3, y, pz, "cobblestone"); w.box(px + 2, y - 3, pz, px + 2, y, pz, "ladder[facing=west]"); w.points[f"fafnir_pit_{i + 1}"] = (px, y - 3, pz)
        for t in range(6, 15): qx, qz = round(x + t * math.cos(a)), round(z + t * math.sin(a)); w.set(qx, y, qz, "lime_stained_glass"); w.set(qx, y - 1, qz, "verdant_froglight")
    w.cyl(x, z, 6, y, y, "lime_stained_glass"); w.cyl(x, z, 6, y - 1, y - 1, Mix("verdant_froglight", 1, "moss_block", 1)); w.cyl(x, z, 3, y, y, "mossy_cobblestone")
    # 공포의 투구와 저주받은 검
    px, pz = x - 30, z - 24; w.box(px - 1, y + 1, pz - 1, px + 1, y + 11, pz + 1, "polished_blackstone"); w.set(px, y + 12, pz, "gold_block"); w.set(px, y + 13, pz, "lightning_rod")
    for i in range(12):
        a = i * .524; px, pz = round(x + 32 * math.cos(a)), round(z + 32 * math.sin(a))
        if w.get(px, y + 1, pz) == "air": w.set(px, y + 1, pz, ("bone_block[axis=x]", "skeleton_skull", "decorated_pot", "candle[candles=4,lit=true]")[i % 4])
    drip(w, cave, 12, 14, "mossy_cobblestone", 13, up=False); bl.glow(w, x - 44, y + 8, z - 42, x + 44, z + 42, 8, 13, lambda a, b: cave.D[b + w.half, a + w.half] < .9)
    w.points["boss_fafnir"] = (x + 9, y + 1, z + 9); w.points["fafnir_den"] = (258, y + 1, -212)


SHOTS = [
    ("01_city", (6, 172, 64), (0, 166, -40), {}), ("02_plaza", (30, 158, -14), (-14, 166, -60), {}), ("03_smith", (32, 156, -44), (90, 154, -46), {}), ("04_wide", (-96, 190, 8), (30, 158, -60), {}),
    ("05_mine", (246, 112, 4), (262, 106, 90), {"biome": "nidavellir_mine", "gain": 1.3}), ("06_furnace", (218, 106, 214), (238, 112, 268), {"gain": 1.3}), ("07_gnollwall", (142, 82, 288), (84, 74, 266), {"biome": "nidavellir_gnoll", "gain": 1.3}), ("08_gnolltown", (72, 88, 262), (0, 62, 262), {"biome": "nidavellir_gnoll", "gain": 1.3}),
    ("09_vein", (-140, 48, 240), (-230, 34, 190), {"biome": "nidavellir_vein"}), ("10_throne", (-256, 14, 6), (-262, 10, -80), {"biome": "nidavellir_gnoll", "gain": 1.3}), ("11_fafnir", (254, 96, -204), (214, 82, -246), {"biome": "nidavellir_fafnir", "gain": 1.3}), ("12_door", (0, 160, -100), (0, 172, -166), {}),
]
MAP = {"cut": 156}
