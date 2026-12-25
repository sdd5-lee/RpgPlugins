"""아스가르드. 구름 위에 뜬 섬. 남쪽 헤임달의 문에서 무지개다리를 건너 신들의 광장, 발할라, 황금 전당, 세계수로 간다. 싸움이 없는 곳이다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

Y = 120
GATE = (0, 322)
WALL_C, WALL_R = (0, -20), 172
WHITE = Mix("quartz_bricks", 5, "smooth_quartz", 3, "calcite", 1.4, "polished_diorite", 1)
SHIELD = Mix("gold_block", 5, "raw_gold_block", 1, "waxed_cut_copper", 1.4, "yellow_terracotta", .5)
PAVE = Mix("polished_diorite", 4, "smooth_quartz", 2, "calcite", 2.4, "smooth_stone", .7)
POND = (86, 92)
BOW = ("red", "orange", "yellow", "lime", "light_blue", "blue", "purple")


def build():
    w = World("asgard", 768, -64, 320, "asgard")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(120, 5, 1), w.noise(40, 4, 2), w.noise(70, 4, 3)
    spike = w.noise(22, 4, 5, ridged=True)
    H = np.full(X.shape, -999, np.float32); low = np.full(X.shape, 999, np.float32)
    isles = [(0, -10, 222, Y, 104, 30), (GATE[0], GATE[1], 40, Y + 4, 34, 6), (-296, 60, 40, 134, 34, 9), (292, 96, 34, 110, 30, 8), (280, -210, 42, 142, 40, 10), (-268, -236, 44, 128, 40, 10), (132, 304, 20, 100, 20, 5), (-140, 292, 24, 138, 22, 6), (330, -40, 18, 160, 18, 5), (-344, -90, 20, 104, 20, 5)]
    for x, z, r, y, deep, wob in isles:
        d = (w.dist(x, z) + n1 * wob + n3 * wob * .7 + n2 * wob * .2) / r; m = d < 1
        top = y + n2 * min(3, r * .06) * smooth(1, .7, d) - smooth(.93, 1.0, d) * 3
        H = np.where(m, np.maximum(H, top), H); low = np.where(m, np.minimum(low, y - 5 - deep * np.clip(1 - d ** 2, 0, 1) ** .62 * (.62 + .5 * np.clip(spike + .4, 0, 1.3))), low)
    land = H > -900
    main = land & (w.dist(0, -10) < 262)
    H = np.where(main, flat(w, H, 0, 8, 46, Y, 20), H); H = np.where(main, flat_box(w, H, -46, -192, 46, -66, Y + 6, 14), H)
    H = np.where(main, flat_box(w, H, -8, 40, 8, 215, Y, 14), H); H = np.where(main, flat(w, H, -104, 0, 30, Y + 2, 14), H); H = np.where(main, flat(w, H, 106, 0, 32, Y + 1, 14), H); H = np.where(main, flat(w, H, 100, -106, 26, Y + 4, 14), H)
    H = np.where(main & (np.abs(w.dist(*WALL_C) - WALL_R) < 9), Y, H)
    H = np.where(land & (w.dist(*GATE) < 34), Y + 4, H)
    # 광장과 전당을 잇는 길
    roads = [curve([(-40, 4), (-74, 2)]), curve([(40, 4), (74, 0)]), curve([(24, -26), (60, -60), (84, -86)]), curve([(-26, -24), (-56, -58), (-78, -80)]), curve([(-30, 30), (-60, 62), (-84, 80)]), curve([(30, 30), (46, 52), (60, 70)])]
    rd = np.full(X.shape, 999, np.float32)
    for p in roads:
        H2, d = grade(w, np.where(land, H, Y), p, 4, 10); H = np.where(main, H2, H); rd = np.minimum(rd, d)
    H = np.where(main, flat(w, H, 0, 8, 40, Y, 12), H)
    pond = main & (w.dist(*POND) + n2 * 6 < 26); H = np.where(pond, Y - 5, H)
    HH = np.where(land, H, -64)
    s = slope(np.where(land, H, Y))
    top = layers(w, HH, [((n2 > .5), Mix("grass_block", 3, "moss_block", 2)), ((s > .95), Mix("calcite", 3, "stone", 2, "diorite", 2))], "grass_block")
    top[pond] = B("sand")
    w.terrain(HH, top, np.full(X.shape, B("dirt"), np.uint16), Mix("stone", 6, "calcite", 3, "diorite", 2, "andesite", 2, "amethyst_block", .15), 3)
    L = np.where(land, low + w.noise(9, 3, 6) * 2, 999)
    for y in range(-64, 170): v = w.b[y + 64]; v[y < L] = 0
    w.water(Y - 1, pond, bottom=Y - 6); w.rescan()
    hang = w.noise(30, 3, 9)
    w.set_biome("asgard_bifrost", (Z > 200) & (np.abs(X) < 80))
    main_road(w, roads, land)
    bifrost(w); wall(w, land); plaza(w); valhalla(w); forge(w); temple(w); silver_tower(w); worldtree(w); orchard(w); pondside(w); isles_deco(w, isles); clouds(w)
    # 나무와 꽃
    w.rescan(); tops = w.b[np.clip(w.H.astype(int) + 64, 0, 383), np.arange(768)[:, None], np.arange(768)[None]]
    far = np.minimum.reduce([rd - 5, w.dist(0, 8) - 62, np.maximum(np.abs(X) - 52, np.abs(Z + 128) - 70), w.dist(-104, 0) - 38, w.dist(106, 0) - 42, w.dist(100, -106) - 34, w.dist(-104, -108) - 26, w.dist(-96, 92) - 36, w.dist(*POND) - 32, np.abs(X) - 12 + (Z < 40) * 99, np.where((Z > 138) & (Z < 200), np.abs(X) - 30, 99), np.where((Z < -30) & (Z > -70), np.abs(X) - 40, 99), np.abs(w.dist(*WALL_C) - WALL_R) - 9])
    ok = main & (far > 0) & (s < .9) & np.isin(tops, [B("grass_block"), B("moss_block")])
    trees = [bl.round_tree(i, 8 + i % 4, 4.4, "birch_log", "oak_leaves", ry=.8) for i in range(5)] + [bl.round_tree(10 + i, 12 + i % 3, 3.4, "birch_log", "birch_leaves", ry=1.3) for i in range(5)] + [bl.round_tree(20 + i, 9, 4.6, "cherry_log", "cherry_leaves", ry=.6) for i in range(2)]
    bl.sprinkle(w, trees, w.scatter(ok & (n3 > -.3), 12, 1), 1)
    w.rescan(); g = land & (rd > 3)
    w.grow(g, .24, Mix("short_grass", 9, "fern", 1, "oxeye_daisy", .8, "dandelion", .8, "azure_bluet", .8, "white_tulip", .5, "wildflowers[flower_amount=3]", 1), ["grass_block", "moss_block"])
    # 섬 밑으로 늘어진 덩굴
    k = 0
    zz, xx = np.nonzero(land & (hang > .35))
    r = bl.rng(5)
    for i in r.permutation(len(zz))[:5200]:
        x, z = int(xx[i]) - w.half, int(zz[i]) - w.half; col = np.flatnonzero(w.b[:, zz[i], xx[i]]); y = int(col[0]) - 64
        if y < 20: continue
        n = int(r.uniform(2, 9))
        for q in range(1, n): w.set(x, y - q, z, "cave_vines_plant[berries=%s]" % ("true" if r.random() < .12 else "false")) if q < n - 1 else w.set(x, y - q, z, "cave_vines[berries=true]")
    w.points.update(arrival=(0, Y + 5, 316, 180), portal_midgard=(0, Y + 5, 340), heimdall=(14, Y + 5, 312), asgard_wall=(0, Y + 1, 146), valhalla_gate=(0, Y + 7, -62), god_plaza=(0, Y + 1, 30))
    return w


def main_road(w, roads, land):
    for p in roads: bl.road(w, p, 3.4, PAVE)
    w.paint(land & (np.abs(w.X) < 6) & (w.Z > 40) & (w.Z < 218), PAVE); w.paint(land & (np.abs(np.abs(w.X) - 6) < .6) & (w.Z > 40) & (w.Z < 214), "gold_block")
    for z in range(60, 146, 14):
        for x in (-10, 10): y = w.g(x, z); w.box(x, y + 1, z, x, y + 5, z, "quartz_pillar"); w.set(x, y + 6, z, "gold_block"); w.set(x, y + 7, z, "lantern"); w.box(x - 1, y, z - 1, x + 1, y, z + 1, "chiseled_quartz_block")


def bifrost(w):
    """무지개다리와 히민뵤르그."""
    x, z = GATE; y = Y + 4
    w.paint(w.dist(x, z) < 26, PAVE); w.paint(np.abs(w.dist(x, z) - 26) < .9, "gold_block"); w.paint(np.abs(w.dist(x, z) - 12) < .7, "gold_block")
    # 일곱 빛깔. 밑에 빛을 깔아 어두워도 보인다
    z0, z1 = 294, 194
    for zz in range(z1, z0 + 1):
        t = (z0 - zz) / (z0 - z1); q = Y + 4 * (1 - t) + 9 * math.sin(t * math.pi); f = math.floor(q)
        for i, c in enumerate(BOW):
            for a in (0, 1) if i != 3 else (0,):
                px = (i - 3) * 2 + (a if i > 3 else -a if i < 3 else 0); px = px - (1 if i > 3 else -1 if i < 3 else 0)
                w.set(px, f, zz, f"{c}_stained_glass"); w.set(px, f - 1, zz, "sea_lantern" if (zz + i) % 2 else f"{c}_stained_glass"); w.box(px, f + 1, zz, px, f + 5, zz, "air")
        for sx in (-8, 8): w.box(sx, f - 1, zz, sx, f, zz, "smooth_quartz"); w.set(sx, f + 1, zz, "diorite_wall" if zz % 9 else "gold_block"); w.set(sx, f + 2, zz, "end_rod") if zz % 9 == 0 else None
    # 헤임달의 문: 금빛 천구
    for a in range(12):
        q = a * .524 + .26; px, pz = round(x + 20 * math.cos(q)), round(z + 20 * math.sin(q))
        if abs(px - x) < 8: continue
        w.box(px - 1, y + 1, pz - 1, px + 1, y + 14, pz + 1, "quartz_pillar"); w.box(px - 2, y + 1, pz - 2, px + 2, y + 1, pz + 2, "chiseled_quartz_block"); w.box(px - 2, y + 15, pz - 2, px + 2, y + 15, pz + 2, "gold_block")
    w.cyl(x, z, 23, y + 16, y + 17, WHITE, inner=17); w.ball(x, y + 17, z, 20, 14, 20, SHIELD, shell=.09)
    w.shape(x - 21, y + 1, z - 21, x + 21, y + 15, z + 21, lambda X, YY, Z: np.hypot(X - x, Z - z) < 17.5, "air")
    w.cyl(x, z, 5, y + 30, y + 32, "air"); w.box(x, y + 24, z, x, y + 31, z, "iron_chain"); w.ball(x, y + 22, z, 2.4, 2.4, 2.4, "pearlescent_froglight")
    bl.portal(9, WHITE, "lime_stained_glass", "sea_lantern", ("미드가르드",), "birch").place(w, x, y, z + 18, 2)
    bl.statue(24, WHITE, "gold_block", "sword", None).place(w, x - 26, y, z - 10, 2); w.tube([(x + 20, y + 3, z - 22, .6), (x + 24, y + 6, z - 24, 1), (x + 29, y + 13, z - 22, 2.6)], 1, "gold_block")
    for q in (-12, 12): w.box(x + q, y + 1, z - 14, x + q, y + 3, z - 14, "quartz_pillar") or w.set(x + q, y + 4, z - 14, "lantern")


def wall(w, land):
    """거인 석공이 쌓은 성벽. 문 옆의 한 군데가 끝내 덜 쌓인 채로 남아 있다."""
    cx, cz = WALL_C; st = Mix("polished_diorite", 5, "calcite", 3, "quartz_bricks", 2, "diorite", 1, "smooth_stone", 1); d = w.dist(cx, cz); A = np.arctan2(w.Z - cz, w.X - cx)
    ring = np.abs(d - WALL_R) <= 3.4
    unfinished = 1 - smooth(.12, .3, np.abs(A - 1.95)); top = Y + 24 - unfinished * (13 + 7 * np.sin(A * 60))
    for y in range(Y - 14, Y + 28):
        v = w.b[y + 64]; m = ring & (y <= top); v[m] = st.pick(int(m.sum()))
        if y == Y + 9 or y == Y + 21: m = m & (np.abs(d - WALL_R) > 2.4); v[m] = B("gold_block")
        if y in (Y + 25, Y + 26): m = (np.abs(np.abs(d - WALL_R) - 3) <= .5) & (top > y - 2) & ((np.floor(A * WALL_R / (3 if y == Y + 26 else 1)) % 2 == 0) | (y == Y + 25)); v[m] = st.pick(int(m.sum()))
    low = ring & ~land
    for y in range(Y - 14, Y - 1): v = w.b[y + 64]; m = low & (y > Y - 14 + np.abs(d - WALL_R) * 3); v[m] = B("diorite")
    for i in range(12):
        a = i * math.pi / 6 + math.pi / 12 + (.0 if i else 0); x, z = cx + WALL_R * math.cos(a), cz + WALL_R * math.sin(a); tall = 38 + (i % 3) * 4
        w.cyl(x, z, 8, Y - 16, Y + tall, st); w.cyl(x, z, 9.4, Y + tall, Y + tall + 1, "gold_block"); w.cyl(x, z, 9, Y + tall + 2, Y + tall + 4, st, inner=7)
        for k in range(22): w.cyl(x, z, 8.4 * (1 - k / 22), Y + tall + 3 + k, Y + tall + 3 + k, SHIELD)
        w.set(round(x), Y + tall + 26, round(z), "lightning_rod")
        for q in range(Y + 8, Y + tall - 4, 10):
            for b in range(4): t = b * 1.571; px, pz = round(x + 8.2 * math.cos(t)), round(z + 8.2 * math.sin(t)); w.box(px, q, pz, px, q + 3, pz, "yellow_stained_glass"); w.box(round(x + 7 * math.cos(t)), q, round(z + 7 * math.sin(t)), round(x + 7 * math.cos(t)), q + 3, round(z + 7 * math.sin(t)), "glowstone")
    # 덜 쌓인 자리에 놓인 돌덩이와 석공의 말 스바딜파리
    for i, (a, r) in enumerate(((1.86, 186), (1.98, 188), (2.08, 160), (1.9, 158))): px, pz = cx + r * math.cos(a), cz + r * math.sin(a); y = w.g(px, pz); w.box(round(px) - 3, y, round(pz) - 2, round(px) + 3, y + 5, round(pz) + 2, st) if y > 60 else None
    # 남문
    z = cz + WALL_R
    w.box(-22, Y - 10, z - 6, 22, Y + 34, z + 6, st); w.box(-23, Y + 34, z - 7, 23, Y + 36, z + 7, "gold_block"); w.box(-20, Y + 37, z - 5, 20, Y + 38, z + 5, WHITE)
    for i in range(12): w.box(-18 + i * 1.5, Y + 39 + i, z - 4, 18 - i * 1.5, Y + 39 + i, z + 4, SHIELD)
    w.shape(-10, Y + 1, z - 8, 10, Y + 26, z + 8, lambda X, YY, Z: (np.abs(X) <= 7) & (YY <= Y + 14) | (np.hypot(X, YY - Y - 14) <= 7), "air"); w.box(-7, Y, z - 8, 7, Y, z + 8, PAVE)
    for s in (-1, 1): bl.statue(27, WHITE, "gold_block", "spear").place(w, s * 16, Y, z + 11, 0); w.box(s * 12 - 1, Y + 14, z + 7, s * 12 + 1, Y + 28, z + 7, "yellow_wool"); w.box(s * 12, Y + 14, z + 7, s * 12, Y + 28, z + 7, "white_wool")


def hall(W, L, h, roof=SHIELD, tiers=3, fn=None):
    """금 방패로 지붕을 인 신들의 전당. 문은 남쪽."""
    s = Struct(); a, b = W // 2, L // 2
    s.box(-a - 3, -3, -b - 3, a + 3, 0, b + 3, WHITE); s.box(-a - 1, 1, -b - 1, a + 1, h + W, b + 1, "air"); s.walls(-a, 1, -b, a, h, b, WHITE); s.walls(-a, 1, -b, a, 2, b, "polished_andesite"); s.box(-a + 1, 0, -b + 1, a - 1, 0, b - 1, PAVE)
    for z in range(-b, b + 1, 6):
        for x in (-a, a):
            q = 1 if x > 0 else -1; s.box(x, 1, z, x, h, z, "quartz_pillar"); s.box(x + q, 1, z, x + q, h, z, "quartz_pillar"); s.set(x + q, h, z, "gold_block"); s.set(x + q, 1, z, "gold_block")
            if z + 3 < b: s.box(x, 4, z + 2, x, h - 3, z + 4, "yellow_stained_glass"); s.set(x, h - 2, z + 3, "yellow_stained_glass")
    y, r = h + 1, a + 2
    for t in range(tiers):
        n = max(3, (a - 3) // tiers + 1); zz = b + 2 - t * 4
        for i in range(n):
            s.box(-r, y, -zz, -r + 1, y, zz, roof); s.box(r - 1, y, -zz, r, y, zz, roof)
            for z in (-zz + 2, zz - 2): s.box(-r + 2, y, z, r - 2, y, z + (4 if z < 0 else -4), WHITE)
            y += 1; r -= 1
        if t < tiers - 1:
            r -= 1
            for q in range(4):
                s.walls(-r, y, -zz + 4, r, y, zz - 4, WHITE if q in (0, 3) else Mix("yellow_stained_glass", 3, "quartz_bricks", 1)); y += 1
            for z in (-zz + 4, zz - 4): s.box(-r, y - 4, z, r, y - 1, z, WHITE)
            r += 2
    zz = b + 2 - (tiers - 1) * 4
    s.box(-r, y, -zz, r, y, zz, roof); s.box(-r + 1, y + 1, -zz - 1, r - 1, y + 1, zz + 1, "gold_block") if r > 1 else None
    for d in (-1, 1): s.line((0, y + 1, d * zz), (0, y + 7, d * (zz + 5)), "gold_block", r=.6)
    # 문
    k = max(3, W // 9); H = min(h - 1, k * 2 + 5)
    s.box(-k - 1, 1, b - 1, k + 1, H + 1, b + 1, "gold_block"); s.box(-k, 1, b - 1, k, H, b + 1, "air")
    for x in (-k - 4, k + 4): s.box(x - 1, 0, b + 5, x + 1, h - 1, b + 7, "quartz_pillar"); s.box(x - 1, h, b + 5, x + 1, h, b + 7, "gold_block")
    s.box(-k - 6, h + 1, b + 2, k + 6, h + 2, b + 8, WHITE)
    for i in range(k + 6): s.box(-k - 6 + i, h + 3 + i // 2, b + 2, k + 6 - i, h + 3 + i // 2, b + 8, roof)
    s.box(-k - 6, 0, b + 1, k + 6, 0, b + 9, PAVE); s.box(-k - 6, -3, b + 1, k + 6, -1, b + 9, WHITE)
    for z in range(-b + 9, b - 5, 10):
        for x in (-a + 5, a - 5) if W > 20 else (): s.box(x, 1, z, x, h + 1, z, "quartz_pillar"); s.set(x, h + 1, z, "gold_block"); s.set(x, 5, z + 1, "wall_torch[facing=south]")
        s.box(0, h - 1, z + 5, 0, h + 5, z + 5, "iron_chain"); s.box(-1, h - 2, z + 5, 1, h - 2, z + 5, "glowstone"); s.box(0, h - 2, z + 4, 0, h - 2, z + 6, "glowstone")
    if fn: fn(s, a, b, h)
    return s


def valhalla(w):
    """발할라. 방패로 지붕을 이고 창자루로 서까래를 삼았다."""
    def inside(s, a, b, h):
        for x in (-a + 11, a - 11):
            s.box(x - 1, 2, -b + 16, x + 1, 2, b - 12, "birch_planks"); s.box(x - 1, 3, -b + 16, x + 1, 3, b - 12, "air")
            for z in range(-b + 17, b - 12, 3):
                s.set(x, 1, z, "birch_log"); s.set(x + (z % 3 - 1), 3, z, ("lantern", "cake", "candle[candles=3,lit=true]", "decorated_pot")[z // 3 % 4])
                for q, f in ((-3, "west"), (3, "east")): s.set(x + q, 1, z, f"birch_stairs[facing={f}]")
        for z in range(-b + 18, b - 14, 8): s.box(-1, 1, z, 1, 1, z + 4, "polished_blackstone_bricks"); s.box(0, 2, z + 1, 0, 2, z + 3, "campfire")
        s.box(-a + 5, 1, -b + 1, a - 5, 2, -b + 10, WHITE); s.box(-a + 5, 1, -b + 11, a - 5, 1, -b + 11, "quartz_stairs[facing=north]"); s.box(-a + 6, 2, -b + 10, a - 6, 2, -b + 10, "quartz_stairs[facing=north]")
        s.box(-3, 3, -b + 2, 3, 4, -b + 6, "gold_block"); s.box(-3, 5, -b + 2, 3, 15, -b + 3, "gold_block"); s.box(-1, 5, -b + 4, 1, 5, -b + 5, "blue_wool"); s.box(-2, 13, -b + 3, 2, 14, -b + 3, "lapis_block")
        for d in (-1, 1): s.box(d * 6, 3, -b + 4, d * 6, 6, -b + 4, "quartz_pillar"); s.set(d * 6, 7, -b + 4, "black_wool"); s.set(d * 6, 8, -b + 5, "black_concrete"); s.ball(d * 8, 4, -b + 8, 1.7, Mix("light_gray_wool", 2, "gray_wool", 1))
    y = Y + 6
    s = hall(55, 101, 20, tiers=4, fn=inside); s.place(w, 0, y, -128, 0)
    # 앞 계단과 방패벽, 문 위의 늑대와 독수리
    for i in range(6): w.box(-24, y - i, -66 + i * 2, 24, y - i, -65 + i * 2, PAVE); w.box(-24, y - i + 1, -66 + i * 2, 24, y + 8, -65 + i * 2, "air"); w.box(-24, Y - 4, -66 + i * 2, 24, y - i - 1, -65 + i * 2, WHITE); w.box(-24, y - i, -64 + i * 2, 24, y - i, -64 + i * 2, "quartz_stairs[facing=north]") if i < 5 else None
    for x in range(-24, 25, 6):
        if abs(x) > 12: w.cyl(x, -76, 0, y + 6, y + 6, "gold_block"); w.box(x - 1, y + 5, -76, x + 1, y + 8, -76, SHIELD)
    w.ball(0, y + 32, -68, 5, 4, 3, Mix("brown_terracotta", 2, "gold_block", 1)); [w.tube([(0, y + 33, -68, 2), (d * 9, y + 38, -68, 1.6), (d * 16, y + 34, -68, .7)], 1, Mix("brown_terracotta", 2, "gold_block", 1)) for d in (-1, 1)]
    for d in (-1, 1): bl.statue(30, WHITE, "gold_block", "sword").place(w, d * 33, w.g(d * 33, -60), -60, 0); w.box(d * 20 - 1, y + 1, -70, d * 20 + 1, y + 1, -70, "polished_blackstone"); w.set(d * 20, y + 2, -70, "campfire")
    bl.glow(w, -22, y + 6, -174, 22, -82, 10, 12); bl.glow(w, -18, y + 17, -170, 18, -84, 12, 12)
    w.points["odin"] = (0, y + 4, -170)


def plaza(w):
    x, z = 0, 8
    w.paint(w.dist(x, z) < 41, PAVE)
    for r in (41, 27, 13): w.paint(np.abs(w.dist(x, z) - r) < .8, "gold_block")
    for i in range(8): a = i * .785; bl.road(w, [(x + 13 * math.cos(a), z + 13 * math.sin(a)), (x + 27 * math.cos(a), z + 27 * math.sin(a))], .7, "chiseled_quartz_block")
    w.cyl(x, z, 9, Y, Y + 1, WHITE); w.cyl(x, z, 8, Y + 1, Y + 1, "water"); w.cyl(x, z, 8, Y, Y, "sea_lantern"); w.cyl(x, z, 3, Y, Y + 3, WHITE); w.cyl(x, z, 2, Y + 3, Y + 3, "water")
    w.tube([(x, Y + 4, z, 1), (x, Y + 18, z, .8)], 1, "gold_block"); [w.cyl(x, z, r, q, q, "gold_block", inner=r - 1) for r, q in ((4, Y + 8), (5, Y + 12), (3, Y + 16))]; w.ball(x, Y + 20, z, 2.4, 2.4, 2.4, "pearlescent_froglight")
    shops = [(-34, -20, 3, "shop", ("신들의 상점",)), (34, -20, 1, "books", ("스킬북 상점",)), (-36, 34, 3, "inn", ("이둔의 쉼터",)), (36, 34, 1, "shop", ("창고",))]
    for i, (dx, dz, k, kind, sign) in enumerate(shops):
        s = bl.house(i, 13, 15, 6, "birch", "waxed_cut_copper", base=WHITE, wall="smooth_quartz", kind=kind, chimney=False, sign=sign)
        for a in (-6, 6):
            for c in (-7, 7): s.box(a, 1, c, a, 6, c, "quartz_pillar"); s.set(a, 7, c, "gold_block")
        s.place(w, x + dx + (14 if dx > 0 else -14), w.g(x + dx * 1.35, z + dz), z + dz, k)
    # 창고 앞의 상자들: 서버 창고 플러그인 자리
    for i in range(3): w.set(38, Y + 1, z + 28 + i * 3, "ender_chest[facing=west]") if w.get(38, Y + 1, z + 28 + i * 3) == "air" else None
    for i in range(12): a = i * .524 + .26; px, pz = round(x + 34 * math.cos(a)), round(z + 34 * math.sin(a)); w.box(px, Y + 1, pz, px, Y + 4, pz, "quartz_pillar"); w.set(px, Y + 5, pz, "gold_block"); w.set(px, Y + 6, pz, "lantern")
    for i in range(4): a = i * 1.571 + .785; bl.stall(("yellow", "light_blue", "white", "pink")[i], "white", "birch").place(w, round(x + 20 * math.cos(a)), Y, round(z + 20 * math.sin(a)), i)
    w.points["storage"] = (36, Y + 1, z + 31); w.points["god_shop"] = (-34, Y + 1, z - 14)


def forge(w):
    """신화 대장간. 드워프 형제가 묠니르와 궁니르를 벼리던 곳을 옮겨 왔다."""
    x, z = 106, 0; y = Y + 1; st = Mix("polished_blackstone_bricks", 3, "deepslate_bricks", 2, "polished_deepslate", 1)
    w.cyl(x, z, 29, y - 5, y, WHITE); w.cyl(x, z, 29, y + 1, y + 44, "air"); w.cyl(x, z, 25, y, y, st)
    for i in range(16):
        a = i * math.pi / 8 + .196; px, pz = round(x + 25 * math.cos(a)), round(z + 25 * math.sin(a))
        w.box(px - 1, y + 1, pz - 1, px + 1, y + 13, pz + 1, "quartz_pillar"); w.box(px - 2, y + 14, pz - 2, px + 2, y + 14, pz + 2, "gold_block"); w.box(px - 2, y + 1, pz - 2, px + 2, y + 1, pz + 2, "chiseled_quartz_block")
    w.cyl(x, z, 28, y + 15, y + 17, WHITE, inner=20)
    for i in range(16): w.cyl(x, z, 28 - i * 1.4, y + 18 + i, y + 18 + i, SHIELD, inner=25.4 - i * 1.4)
    # 가운데 별빛 모루와 네 용광로
    w.cyl(x, z, 6, y + 1, y + 1, "polished_deepslate"); w.cyl(x, z, 4, y + 2, y + 2, "gold_block"); w.box(x - 2, y + 3, z - 1, x + 2, y + 3, z + 1, "iron_block"); w.box(x - 1, y + 4, z, x + 1, y + 4, z, "iron_block"); w.box(x - 3, y + 5, z - 1, x + 3, y + 5, z + 1, "iron_block"); w.set(x, y + 1, z + 7, "smithing_table"); w.set(x - 2, y + 1, z + 7, "anvil[facing=north]"); w.set(x + 2, y + 1, z + 7, "enchanting_table")
    for i in range(4):
        a = i * 1.571 + .785; px, pz = round(x + 17 * math.cos(a)), round(z + 17 * math.sin(a)); w.cyl(px, pz, 4, y + 1, y + 7, st); w.cyl(px, pz, 2, y + 8, y + 22, st); q = a + math.pi; w.ball(px + 3 * math.cos(q), y + 3, pz + 3 * math.sin(q), 2.2, 2.2, 2.2, "air"); w.cyl(px + math.cos(q), pz + math.sin(q), 1.6, y + 1, y + 1, "lava"); w.set(px, y + 23, pz, "campfire")
        for t in range(6, 14): w.set(round(x + t * math.cos(a)), y, round(z + t * math.sin(a)), "orange_stained_glass"); w.set(round(x + t * math.cos(a)), y - 1, round(z + t * math.sin(a)), "shroomlight")
    bl.glow(w, x - 20, y + 9, z - 20, x + 20, z + 20, 9, 13); w.points["myth_forge"] = (x - 8, y + 1, z + 8)


def temple(w):
    """시험의 신전. 전직과 초월을 하는 곳. 다섯 직업의 석상이 둘러선다."""
    x, z = -104, 0; y = Y + 2
    for i, r in enumerate((30, 27, 24)): w.cyl(x, z, r, y - 6, y + i, WHITE); w.cyl(x, z, r, y + i + 1, y + 40, "air")
    y += 2; w.cyl(x, z, 22, y, y, PAVE); w.cyl(x, z, 14, y, y, "gold_block", inner=13); w.cyl(x, z, 5, y, y, "sea_lantern")
    for k in range(3):
        for q in range(-5, 6): w.set(x + 30 - k * 3 + 0, y - 2 + k, z + q, "smooth_quartz_stairs[facing=west]"); w.box(x + 31 - k * 3, y - 1 + k, z + q, x + 33 - k * 3, y + 6, z + q, "air") if k == 0 else None
    for i in range(14):
        a = i * 2 * math.pi / 14 + .22; px, pz = round(x + 21 * math.cos(a)), round(z + 21 * math.sin(a)); w.box(px, y + 1, pz, px, y + 13, pz, "quartz_pillar"); w.box(px - 1, y + 14, pz - 1, px + 1, y + 14, pz + 1, "gold_block"); w.box(px - 1, y + 1, pz - 1, px + 1, y + 1, pz + 1, "smooth_quartz")
    w.cyl(x, z, 23, y + 15, y + 16, WHITE, inner=17); w.ball(x, y + 16, z, 21, 13, 21, Mix("white_stained_glass", 3, "yellow_stained_glass", 1, "smooth_quartz", 1.4), shell=.09); w.shape(x - 22, y + 1, z - 22, x + 22, y + 14, z + 22, lambda X, YY, Z: np.hypot(X - x, Z - z) < 19, "air")
    w.cyl(x, z, 4, y + 1, y + 1, WHITE); w.box(x - 1, y + 2, z - 1, x + 1, y + 2, z + 1, "gold_block"); w.set(x, y + 3, z, "beacon")
    for i, (weapon, c) in enumerate((("sword", "red_concrete"), ("spear", "green_concrete"), ("hammer", "yellow_concrete"), ("spear", "blue_concrete"), ("sword", "purple_concrete"))):
        a = math.pi + (i - 2) * .72; px, pz = round(x + 14 * math.cos(a)), round(z + 14 * math.sin(a)); bl.statue(12, WHITE, c, weapon).place(w, px, y, pz, 3)
    bl.glow(w, x - 16, y + 6, z - 16, x + 16, z + 16, 8, 13); w.points["trial_temple"] = (x + 12, y + 1, z)


def silver_tower(w):
    """발라스캴프. 은으로 지붕을 인 오딘의 높은 자리 흘리드스캴프가 꼭대기에 있다."""
    x, z = 100, -106; y = Y + 4; silver = Mix("iron_block", 3, "polished_diorite", 1, "light_gray_concrete", .6)
    w.cyl(x, z, 22, y - 6, y, WHITE); w.cyl(x, z, 22, y + 1, y + 10, "air")
    bl.tower(w, x, y, z, 11, 74, WHITE, floors=12, window="light_blue_stained_glass", floor="birch_planks", door=2, lamp="lantern")
    for q in range(y + 12, y + 74, 12): w.cyl(x, z, 12.4, q, q, "gold_block", inner=11.4)
    w.cyl(x, z, 17, y + 74, y + 76, WHITE)
    for i in range(12): a = i * .524; w.box(round(x + 15 * math.cos(a)), y + 77, round(z + 15 * math.sin(a)), round(x + 15 * math.cos(a)), y + 84, round(z + 15 * math.sin(a)), "quartz_pillar")
    for i in range(30): w.cyl(x, z, 18 * (1 - i / 30) ** 1.15, y + 85 + i, y + 85 + i, silver, inner=max(-1, 18 * (1 - i / 30) ** 1.15 - 2.4) if i < 24 else None)
    w.box(x - 2, y + 77, z - 3, x + 2, y + 78, z, "gold_block"); w.box(x - 2, y + 79, z - 3, x + 2, y + 84, z - 3, "gold_block"); w.set(x, y + 117, z, "lightning_rod")
    for a in range(4): q = a * 1.571 + .785; px, pz = round(x + 18 * math.cos(q)), round(z + 18 * math.sin(q)); w.cyl(px, pz, 3, y - 4, y + 28, WHITE); w.cyl(px, pz, 4, y + 28, y + 28, "gold_block"); [w.cyl(px, pz, 4 * (1 - i / 11), y + 29 + i, y + 29 + i, silver) for i in range(11)]
    # 속의 사다리가 꼭대기까지 이어지게 천장을 뚫는다
    w.set(x - 9, y + 75, z, "ladder[facing=east]"); w.set(x - 9, y + 76, z, "ladder[facing=east]")
    w.points["hlidskjalf"] = (x, y + 1, z + 15)


def worldtree(w):
    """세계수와 우르드의 샘."""
    x, z = -104, -108; y = w.g(x, z)
    w.paint(w.dist(x, z) < 34, Mix("grass_block", 4, "moss_block", 4, "podzol", 1))
    bl.giant_tree(w, x, y, z, h=128, r=66, trunk=11, log="oak_wood", leaf="oak_leaves", seed=8, roots=10, root_len=30, levels=3, lamps="lantern[hanging=true]", hang_kind=None)
    px, pz = x + 34, z + 22; q = w.g(px, pz); w.cyl(px, pz, 9, q - 4, q, Mix("mossy_stone_bricks", 2, "calcite", 1, "mossy_cobblestone", 1)); w.cyl(px, pz, 7, q - 3, q, "water"); w.cyl(px, pz, 7, q - 4, q - 4, "pearlescent_froglight")
    for i in range(3): a = i * 2.09 + .4; bl.statue(11, WHITE, "polished_diorite", None).place(w, round(px + 12 * math.cos(a)), w.g(px + 12 * math.cos(a), pz + 12 * math.sin(a)), round(pz + 12 * math.sin(a)), i)
    w.points["world_tree"] = (-76, w.g(-76, -78) + 1, -78)


def orchard(w):
    """이둔의 사과밭."""
    x, z = -96, 92; ap = [bl.round_tree(i, 7, 4, "oak_log", "oak_leaves") for i in range(4)]; g = bl.rng(4)
    for i, s in enumerate(ap):
        for k in [k for k, v in list(s.d.items()) if "leaves" in str(v)]:
            if g.random() < .09: s.d[k] = "gold_block" if g.random() < .7 else "ochre_froglight"
    for i in range(-2, 3):
        for j in range(-2, 3):
            px, pz = x + i * 12, z + j * 12
            if math.hypot(i, j) < 2.6 and (i or j): ap[(i + j) % 4].place(w, px, w.g(px, pz) + 1, pz, (i * 3 + j) % 4, only="air")
    y = w.g(x, z); w.cyl(x, z, 5, y, y, PAVE); w.cyl(x, z, 2, y + 1, y + 1, WHITE); w.set(x, y + 2, z, "decorated_pot"); [w.set(x + a, y + 1, z + c, "lantern") for a, c in ((4, 0), (-4, 0), (0, 4), (0, -4))]
    w.points["idun"] = (x + 4, y + 1, z + 3)


def pondside(w):
    x, z = POND
    for i in range(7): a = i * .9; bl.willow(i, 8, 5, "birch_log", "birch_leaves").place(w, round(x + 32 * math.cos(a)), w.g(x + 32 * math.cos(a), z + 32 * math.sin(a)) + 1, round(z + 32 * math.sin(a))) if w.g(x + 32 * math.cos(a), z + 32 * math.sin(a)) > 100 else None
    y = Y; w.box(x - 28, y, z - 1, x - 8, y, z + 1, "birch_planks"); w.box(x - 28, y + 1, z - 1, x - 8, y + 4, z + 1, "air"); w.set(x - 10, y + 1, z - 1, "lantern"); w.set(x - 10, y + 1, z + 1, "lantern")
    for px, pz in w.scatter(w.dist(x, z) < 22, 5, 5):
        if w.get(px, Y - 1, pz).startswith("water"): w.set(px, Y, pz, "lily_pad")


def isles_deco(w, isles):
    for i, (x, z, r, y, _, _) in enumerate(isles[2:]):
        g = w.g(x, z)
        if g < 60: continue
        if r > 30:
            bl.ruin(hall(15, 25, 9, tiers=2), .75, i).place(w, x, g, z, i % 4) if i % 2 else bl.giant_tree(w, x, g, z, h=34, r=22, trunk=3.4, seed=i, roots=6, root_len=10, levels=2, leaf=("cherry_leaves", "oak_leaves")[i // 2 % 2], log=("cherry_wood", "oak_wood")[i // 2 % 2])
        else: bl.round_tree(90 + i, 12, 6, "birch_log", "oak_leaves", blobs=7).place(w, x, g + 1, z)


def clouds(w):
    g = bl.rng(12); c = Mix("white_stained_glass", 2, "snow_block", 1)
    for i in range(46):
        a, r = g.random() * 6.283, g.uniform(60, 370); x, z = r * math.cos(a), r * math.sin(a); y = g.uniform(-6, 40) if r < 250 else g.uniform(10, 92)
        for k in range(5): w.ball(x + g.uniform(-16, 16), y + g.uniform(-1.6, 1.6), z + g.uniform(-9, 9), g.uniform(8, 17), g.uniform(2, 4.4), g.uniform(6, 11), "white_stained_glass", only="air", rough=.3, seed=i * 9 + k)
        w.ball(x, y, z, 10, 2.4, 7, "snow_block", only=("white_stained_glass",), rough=.3, seed=i)


SHOTS = [
    ("01_far", (190, 210, 372), (0, 118, 60), {"fog": 1 / 1800}), ("02_bifrost", (-46, 152, 316), (4, 126, 230), {"biome": "asgard_bifrost"}), ("03_gate", (-20, 136, 196), (4, 138, 146), {}), ("04_plaza", (50, 152, 60), (-8, 126, -6), {}),
    ("05_valhalla", (-26, 142, -8), (4, 142, -84), {}), ("06_valhalla_in", (0, 134, -90), (0, 134, -170), {"gain": 1.1}), ("07_forge", (70, 142, 34), (108, 128, -2), {}), ("08_temple", (-64, 144, 34), (-106, 130, -2), {}),
    ("09_tree", (-20, 176, 0), (-104, 176, -108), {}), ("10_orchard", (-60, 134, 70), (-100, 124, 96), {}), ("11_under", (260, 60, 260), (0, 84, 0), {"fog": 1 / 1800}), ("12_tower", (52, 140, -60), (100, 172, -106), {}),
]
