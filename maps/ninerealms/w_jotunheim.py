"""요툰헤임. 가운데의 큰 설산을 두고 북은 늑대 고개, 남은 산군의 골짜기, 동은 거인의 돌밭, 서는 무너진 산길과 우트가르드다. 산꼭대기에 흐룽그니르의 결투장이 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

CAMP = (200, 208)
TOP = 300                    # 결투장 높이
UT = (-412, -60)             # 우트가르드 가운데
UY = 100
ROCK = Mix("stone", 5, "andesite", 3, "tuff", 1.4, "cobblestone", 1)
BONE = Mix("bone_block", 4, "calcite", 1)


def polar(a, r): return r * math.cos(math.radians(a)), r * math.sin(math.radians(a))


def build():
    w = World("jotunheim", 1024, -64, 384, "jotunheim")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(180, 5, 1), w.noise(48, 4, 2), w.noise(88, 4, 3)
    ridge = w.noise(120, 5, 7, ridged=True); fine = w.noise(56, 5, 8, ridged=True)
    R = np.hypot(X, Z); A = np.degrees(np.arctan2(Z, X))
    H = 88 + n1 * 8 + n2 * 3.5
    # 네 땅 사이의 산줄기
    for a in (45, 135, -135, -45):
        q = np.abs((A - a + 180) % 360 - 180) * np.pi / 180 * R + n1 * 40 + n3 * 34
        H = H + (1 - smooth(20, 78, q)) * smooth(318, 380, R + n3 * 20) * (38 + 40 * np.clip(ridge + .3, 0, 1.3))
    # 바깥 산
    outer = np.maximum(smooth(452, 512, np.abs(X) + n1 * 26 + n3 * 24), smooth(456, 512, np.abs(Z) + n1 * 26 + n3 * 24))
    H = H + outer * (70 + 80 * np.clip(ridge + .3, 0, 1.4))
    # 북: 양쪽이 높은 고갯길. 구역의 경계는 크게 흔든다
    wx, wz = X + n3 * 52 + n1 * 34, Z + w.noise(80, 4, 15) * 52 - n1 * 34
    north = smooth(-268, -312, wz)
    H = H + north * (smooth(52, 128, np.abs(X + 26 * np.sin(Z / 42)) + n3 * 22) * (30 + 26 * np.clip(fine + .3, 0, 1.2)) + 10 * smooth(-280, -400, Z))
    # 동: 울퉁불퉁한 돌밭
    east = smooth(268, 312, wx) * (1 - smooth(190, 250, np.abs(wz)))
    H = H + east * w.noise(34, 3, 9) * 6
    south = smooth(268, 312, wz) * (1 - smooth(190, 250, np.abs(wx)))
    west = smooth(268, 312, -wx) * (1 - smooth(200, 260, np.abs(wz)))
    # 설산
    p = np.clip((236 - R - (n3 * 30 + n1 * 26) * smooth(50, 130, R)) / 196, 0, 1)
    peak = (TOP - 88) * p ** 1.22 + 26 * fine * np.clip(p * (1 - p) * 4, 0, 1)
    H = np.where(p > 0, np.maximum(H, H * (1 - p) + (88 + peak) * p + peak * (1 - p)), H)
    H = erode(H, 260000, 3)
    H = flat(w, H, 0, 0, 42, TOP, 12)
    H = flat(w, H, *CAMP, 34, 94, 24, wob=6)
    H = flat_box(w, H, UT[0] - 70, UT[1] - 74, UT[0] + 78, UT[1] + 74, UY, 16)
    # 산을 두 바퀴 가까이 도는 길
    spiral = [(188, 186)]
    n = 60
    for i in range(n + 1):
        t = i / n; spiral.append(polar(46 + 640 * t, 226 - 176 * t ** .94 + (13 * math.sin(t * 31) + 8 * math.sin(t * 53 + 1)) * math.sin(t * math.pi) ** .5))
    spiral = curve(spiral + [polar(46 + 660, 40)], 5)
    H, d0 = grade(w, H, spiral, 4, 9, sigma=10, steep=.4, ends=(94, TOP))
    ring = curve([polar(a, 262 + (11 * math.sin(a / 17) + 9 * math.sin(a / 7.3)) * math.sin(math.radians((a - 46) % 90) * 2)) for a in [46] + sorted(set(range(56, 400, 10)) - {86, 96, 176, 186, 266, 276, 356, 366} | {90, 180, 270, 360}) + [406]])
    H, d1 = grade(w, H, ring, 4, 13, steep=.4, ends=(94, 94))
    toS = curve([polar(90, 262), (16, 310), (-14, 352), (10, 398), (0, 424)])
    toN = curve([polar(270, 262), (-14, -310), (18, -352), (-10, -396), (6, -432)])
    toE = curve([polar(0, 262), (308, 14), (352, -12), (400, 10), (424, 0)])
    toW = curve([polar(180, 262), (-292, -26), (-318, -58), (-334, -60)])
    ds = [d0, d1]
    for q, e in ((toS, None), (toN, None), (toE, None), (toW, UY)):
        H, d = grade(w, H, q, 4, 13, ends=(None, e)); ds.append(d)
    H = flat(w, H, 0, 0, 40, TOP, 8)
    for x, z, r, y in ((0, 432, 26, None), (0, -440, 24, None)):
        H = flat(w, H, x, z, r, float(H[int(z * .985) + 512, x + 512]), 16)
    # 산군의 골짜기를 흐르는 개울
    brook = curve([(-120, 452), (-84, 410), (-96, 366), (-52, 336), (-60, 300), (-120, 286), (-190, 300)])
    lvl = 84
    bd, _ = w.path_dist(brook); bd = bd + n2 * 3
    H = np.where(bd < 26, lerp(np.minimum(H, lvl - 3.0), H, smooth(5, 26, bd)), H)
    road = np.minimum.reduce(ds)
    s = slope(H)
    snowline = 122 + n2 * 12 + n1 * 10 + south * 40 - north * 26
    snow = H > snowline
    top = layers(w, H, [
        (north > .5, Mix("snow_block", 4, "podzol", 1, "gravel", .6, "stone", .5)),
        (east > .5, Mix("grass_block", 7, "gravel", 1.4, "stone", .8, "coarse_dirt", 1.6)),
        ((east > .5) & (w.noise(18, 3, 21) > .3), Mix("stone", 3, "gravel", 2, "cobblestone", 1, "mossy_cobblestone", .8)),
        (west > .5, Mix("podzol", 2, "grass_block", 2.4, "gravel", 1.6, "coarse_dirt", 1.6, "snow_block", 1.2)),
        ((bd < 9) & (H < lvl + 1.5), Mix("gravel", 3, "stone", 1, "sand", 1, "mossy_cobblestone", .6)),
        (s > 1.05, Mix("stone", 6, "andesite", 3, "tuff", 1.6, "diorite", .7)),
        (snow & (s <= 1.55), Mix("snow_block", 9, "packed_ice", .4)),
        (snow & (s > 1.55), Mix("stone", 4, "andesite", 2, "packed_ice", 1.2, "snow_block", 1.4)),
        ((H > 220) & (s > 1.3) & (n2 > .1), Mix("packed_ice", 3, "blue_ice", 1, "snow_block", 2, "stone", 1)),
    ], "grass_block")
    sub = np.where(s > 1.05, B("stone"), np.where(snow, B("snow_block"), B("dirt"))).astype(np.uint16)
    guard = np.minimum.reduce([road, w.dist(0, 0) - 38, w.dist(*CAMP) - 30])
    amp = 6.5 * smooth(.7, 1.6, s) * smooth(7, 15, guard)
    w.terrain(H, top, sub, Mix("stone", 12, "andesite", 4, "tuff", 2, "diorite", 1.4), 3, amp)
    w.water(lvl, bd < 24, bottom=70); w.rescan()
    w.set_biome("jotunheim_wolf", north > .4); w.set_biome("jotunheim_tiger", south > .4); w.set_biome("jotunheim_giant", east > .4); w.set_biome("jotunheim_pass", west > .4)
    w.set_biome("jotunheim_peak", (R < 236) & (w.H > 130))
    path = Mix("gravel", 4, "cobblestone", 2, "coarse_dirt", 1.6, "dirt_path", 1.4, "andesite", 1)
    for q in (ring, toS, toE, toW): bl.road(w, q, 2.6, path)
    bl.road(w, toN, 2.6, Mix("gravel", 3, "snow_block", 2, "cobblestone", 1)); bl.road(w, spiral, 2.5, Mix("gravel", 3, "cobblestone", 2, "snow_block", 1.4, "andesite", 1))
    markers(w, spiral)
    # 개울 다리
    for a, b in (((-52, 262), (-70, 262)),): pass
    camp(w); duel(w); utgard(w); stones(w, east, road); tiger(w, south, road, bd); wolves(w, north, road); broken(w, west, road)
    # 숲
    w.rescan(); s = slope(w.H)
    far = np.minimum.reduce([road - 6, w.dist(*CAMP) - 46, w.dist(0, 0) - 50, np.maximum(np.abs(X - UT[0]) - 84, np.abs(Z - UT[1]) - 82), w.dist(0, 432) - 34, w.dist(0, -440) - 30, bd - 8])
    ok = (far > 0) & (s < .95)
    tops = w.b[np.clip(w.H.astype(int) - w.ymin, 0, 447), np.arange(1024)[:, None], np.arange(1024)[None]]
    ok &= np.isin(tops, [B(t) for t in ("grass_block", "podzol", "snow_block", "coarse_dirt", "gravel")])
    dens = w.noise(64, 3, 41); cold = w.H > snowline - 4
    big = [bl.spruce(i, 18 + i * 3, 4.6 + i % 3 * .5) for i in range(7)] + [bl.pine(i, 22 + i * 3, 5) for i in range(5)]
    white = [bl.spruce(30 + i, 15 + i * 3, 4.4, snow=True) for i in range(7)] + [bl.pine(40 + i, 20 + i * 2, 4.6, snow=True) for i in range(4)]
    bl.sprinkle(w, white, w.scatter(ok & cold & (w.H < 212) & (dens > -.1) & (R > 60), np.where(north > .4, 8.5, np.where(west > .4, 22, 9.5)), 1), 1)
    bl.sprinkle(w, big, w.scatter(ok & ~cold & (east < .4) & (south < .4) & (dens > -.2), np.where(west > .4, 19, 9), 2), 2)
    bl.sprinkle(w, big, w.scatter(ok & (east >= .4) & ~cold, 34, 3), 3)
    red = [bl.pine(60 + i, 16 + i * 2, 5, "stripped_spruce_log") for i in range(5)] + [bl.round_tree(70 + i, 10 + i, 4.6, "birch_log", ("birch_leaves", "azalea_leaves")[i % 2]) for i in range(4)]
    grove = (south > .5) & (w.noise(40, 3, 43) > .12)
    bl.sprinkle(w, red, w.scatter(ok & (south > .4) & ~grove, 12, 4), 4)
    g = bl.rng(6)
    for x, z in w.scatter(ok & grove, 2.6, 5):
        y = w.g(x, z); h = int(g.uniform(9, 16)); w.box(x, y + 1, z, x, y + h - 4, z, "bamboo[age=1,leaves=none,stage=1]"); w.box(x, y + h - 3, z, x, y + h - 2, z, "bamboo[age=1,leaves=small,stage=1]"); w.box(x, y + h - 1, z, x, y + h, z, "bamboo[age=1,leaves=large,stage=1]"); w.set(x, y, z, "podzol")
    bl.sprinkle(w, [bl.rock(i, 2 + i % 4, ROCK) for i in range(8)], w.scatter((far > 0) & (s < 1.1), 25, 6), 6, sink=1)
    w.rescan(); near = road > 3
    w.grow(near & (south > .3), .32, Mix("short_grass", 8, "fern", 3, "tall_grass", 1.4, "azure_bluet", .7, "pink_petals[flower_amount=2]", .7, "lily_of_the_valley", .4, "large_fern", .6), ["grass_block", "podzol"])
    w.grow(near & (south <= .3), .16, Mix("short_grass", 8, "fern", 3, "sweet_berry_bush[age=2]", .3, "cornflower", .3), ["grass_block", "podzol"])
    w.grow(near & (R > 44), .22, Mix("snow[layers=1]", 5, "snow[layers=2]", 3, "snow[layers=3]", 1), ["snow_block", "packed_ice"])
    w.areas["wolf_pass"] = (-140, 70, -455, 140, 200, -272); w.areas["tiger_valley"] = (-210, 70, 272, 210, 180, 450)
    w.areas["giant_stones"] = (272, 70, -200, 450, 180, 200); w.areas["broken_road"] = (-336, 70, -190, -268, 190, 190)
    gate = polar(46 + 660, 43)
    w.points.update(arrival=(200, 95, 224, 180), thor=(192, 95, 216), skadi=(214, 95, 212), portal_midgard=(200, 95, 238), utgard=(UT[0] + 86, UY + 1, UT[1]), duel_ring=(round(gate[0]), w.g(*gate) + 1, round(gate[1])))
    return w


def markers(w, spiral):
    """눈길을 알려 주는 돌무더기와 깃대."""
    for i in range(12, len(spiral) - 6, 16):
        (x, z), (x1, z1) = spiral[i], spiral[i + 1]; L = math.dist((x, z), (x1, z1)); px, pz = round(x - (z1 - z) / L * 5), round(z + (x1 - x) / L * 5)
        r = math.hypot(px, pz)
        if r < math.hypot(x, z): px, pz = round(2 * x - px), round(2 * z - pz)
        y = w.g(px, pz); w.box(px, y - 1, pz, px, y + 1, pz, "cobblestone"); w.box(px, y + 2, pz, px, y + 4, pz, "cobblestone_wall"); w.set(px, y + 5, pz, "lantern" if i % 32 else "campfire")


def camp(w):
    """토르의 야영지. 염소가 끄는 수레와 스카디의 오두막."""
    x, z = CAMP; y = 94
    w.paint(w.dist(x, z) < 29 + w.noise(9, 2, 60) * 5, Mix("coarse_dirt", 3, "gravel", 2, "dirt_path", 2, "podzol", 1))
    bl.portal(7, ROCK, "lime_stained_glass", "sea_lantern", ("미드가르드",)).place(w, x, y, z + 32, 2)
    w.set(x, y + 1, z, "campfire"); w.box(x - 1, y, z - 1, x + 1, y, z + 1, "cobblestone")
    for i in range(6):
        a = i * 1.047; px, pz = round(x + 5 * math.cos(a)), round(z + 5 * math.sin(a)); w.set(px, y + 1, pz, "spruce_log[axis=x]" if abs(math.sin(a)) > .5 else "spruce_log[axis=z]")
    for i, (dx, dz, k, c) in enumerate(((-18, -8, 1, "red"), (-20, 8, 1, "white"), (16, -14, 3, "blue"), (4, -20, 0, "brown"))): bl.tent(c, 4, 9).place(w, x + dx, w.g(x + dx, z + dz), z + dz, k)
    bl.house(5, 11, 13, 5, "spruce", "spruce", steep=True, sign=("스카디의 오두막",)).place(w, x + 26, w.g(x + 26, z + 6), z + 6, 1)
    bl.house(6, 9, 11, 4, "dark", "spruce", kind="shop", sign=("잡화점",)).place(w, x + 14, w.g(x + 14, z + 28), z + 28, 2)
    # 수레와 두 염소
    cx, cz = x - 10, z + 20
    w.box(cx - 2, y + 2, cz - 2, cx + 2, y + 2, cz + 3, "dark_oak_planks"); w.walls(cx - 2, y + 3, cz - 2, cx + 2, y + 3, cz + 3, "dark_oak_slab"); w.box(cx - 2, y + 3, cz + 3, cx + 2, y + 5, cz + 3, "dark_oak_planks"); w.set(cx, y + 6, cz + 3, "gold_block")
    for s in (-1, 1):
        for a in np.arange(0, 6.28, .5): w.set(cx + s * 3, round(y + 2.4 + 2 * math.sin(a)), round(cz + 2 * math.cos(a)), "stripped_dark_oak_log")
        gx = cx + s * 2; w.box(gx - 0, y + 2, cz - 9, gx, y + 3, cz - 6, "white_wool"); w.set(gx, y + 1, cz - 9, "quartz_pillar"); w.set(gx, y + 1, cz - 6, "quartz_pillar"); w.box(gx, y + 4, cz - 10, gx, y + 4, cz - 10, "white_wool"); w.set(gx, y + 5, cz - 10, "bone_block"); w.set(gx, y + 5, cz - 9, "bone_block[axis=z]")
    w.box(cx, y + 2, cz - 9, cx, y + 2, cz - 3, "stripped_dark_oak_log[axis=z]")
    for a in range(5): bl.brazier().place(w, round(x + 25 * math.cos(a * 1.256 + .6)), w.g(x + 25 * math.cos(a * 1.256 + .6), z + 25 * math.sin(a * 1.256 + .6)), round(z + 25 * math.sin(a * 1.256 + .6)))


def duel(w):
    """그료투나가르다르의 결투장. 돌 울타리 안에 세모난 돌 심장이 새겨져 있고, 진흙 거인이 반쯤 묻혀 있다."""
    y = TOP; st = Mix("stone_bricks", 3, "andesite", 3, "stone", 2, "cobblestone", 2, "packed_ice", .15)
    w.cyl(0, 0, 44, y + 1, y + 60, "air"); w.cyl(0, 0, 41, y - 3, y - 1, "stone", only="air")
    w.cyl(0, 0, 38, y, y, Mix("stone", 4, "andesite", 3, "gravel", 1.4, "polished_andesite", 1, "snow_block", .7))
    ga = math.radians((46 + 660) % 360)
    for i in range(72):
        a = i * math.pi / 36
        if abs((a - ga + math.pi) % (2 * math.pi) - math.pi) < .16: continue
        px, pz = 37.5 * math.cos(a), 37.5 * math.sin(a); h = 4 + (i * 7) % 5; w.cyl(px, pz, 2, y - 2, y + h, st)
        if i % 9 == 4: w.cyl(px, pz, 2.4, y - 2, y + 15, st); w.box(round(px) - 1, y + 16, round(pz) - 1, round(px) + 1, y + 17, round(pz) + 1, "chiseled_stone_bricks"); w.set(round(px), y + 18, round(pz), "campfire")
    # 모서리가 셋인 심장
    pts = [(24 * math.cos(-math.pi / 2 + k * 2.0944), 24 * math.sin(-math.pi / 2 + k * 2.0944)) for k in range(3)]
    for a, b in ((0, 1), (1, 2), (2, 0)):
        for q in (0, 1): w.line((round(pts[a][0]) + q, y, round(pts[a][1])), (round(pts[b][0]) + q, y, round(pts[b][1])), "red_nether_bricks")
    for k, (px, pz) in enumerate(pts):
        w.cyl(px, pz, 3, y, y, "polished_deepslate"); w.set(round(px), y, round(pz), "shroomlight"); w.points[f"heart_corner_{k + 1}"] = (round(px), y + 1, round(pz))
        q = -math.pi / 2 + k * 2.0944 + 1.047; gx, gz = round(28 * math.cos(q)), round(28 * math.sin(q)); w.box(gx - 1, y, gz - 1, gx + 1, y, gz + 1, "chiseled_tuff_bricks"); w.set(gx, y + 1, gz, "heavy_weighted_pressure_plate"); w.points[f"quake_plate_{k + 1}"] = (gx, y + 1, gz)
    # 진흙 거인 모쿠르칼피와 숫돌 조각
    a = ga + math.pi; px, pz = 46 * math.cos(a), 46 * math.sin(a); clay = Mix("clay", 4, "packed_mud", 3, "mud_bricks", 1)
    w.ball(px, y + 2, pz, 12, 14, 12, clay, rough=.1); w.ball(px - 4 * math.cos(a), y + 21, pz - 4 * math.sin(a), 6.5, 7, 6.5, clay)
    for s in (-1, 1):
        t = a + s * .3; w.tube([(px, y + 12, pz, 4), (44 * math.cos(t + s * .12), y + 9, 44 * math.sin(t + s * .12), 4), (33 * math.cos(t), y + 2, 33 * math.sin(t), 3.4)], 3, clay)
        ex, ez = px - 10 * math.cos(a) - s * 3 * math.sin(a), pz - 10 * math.sin(a) + s * 3 * math.cos(a); w.ball(ex, y + 22, ez, 1.3, 1.3, 1.3, "shroomlight")
    for i in range(9):
        q = i * .7 + .2; r = 14 + i % 3 * 6; bl.crystal(i, 4 + i % 3 * 2, Mix("smooth_stone", 2, "polished_diorite", 1), None, .5, 1).place(w, round(r * math.cos(q)), y + 1, round(r * math.sin(q))) if i % 2 else None
    w.box(-2, y + 1, 30, 2, y + 1, 32, "stone_bricks"); w.box(-1, y + 2, 31, 1, y + 2, 31, "polished_blackstone"); w.points["mare_altar"] = (0, y + 1, 28)
    w.points["boss_hrungnir"] = (0, y + 1, 0)


def utgard(w):
    """우트가르드. 고개를 젖혀야 꼭대기가 보이는 빈 성. 로키와 토르는 쇠창살 사이로 비집고 들어갔다."""
    x, z = UT; y = UY
    st = Mix("stone_bricks", 4, "andesite", 3, "cobblestone", 2, "tuff_bricks", 2, "packed_ice", .12, "mossy_stone_bricks", .7)
    dark = Mix("deepslate_bricks", 3, "polished_deepslate", 1, "cracked_deepslate_bricks", 1)
    x0, x1, z0, z1 = x - 66, x + 66, z - 68, z + 68
    w.box(x0, y + 1, z0, x1 + 12, y + 90, z1, "air"); w.box(x0, y - 8, z0, x1, y, z1, st); w.box(x0 + 6, y, z0 + 6, x1 - 6, y, z1 - 6, Mix("stone_bricks", 3, "cobblestone", 2, "gravel", 1, "snow_block", 1.4))
    w.walls(x0, y - 6, z0, x1, y + 44, z1, st, 6)
    for q in range(-64, 66, 8):
        for a in (x0, x1 - 5): w.box(a, y + 45, z + q, a + 5, y + 49, z + q + 3, st)
        for a in (z0, z1 - 5): w.box(x + q, y + 45, a, x + q + 3, y + 49, a + 5, st)
    for sx in (-1, 1):
        for sz in (-1, 1):
            px, pz = x + sx * 63, z + sz * 65; w.cyl(px, pz, 14, y - 8, y + 62, st, inner=10); w.cyl(px, pz, 15.5, y + 62, y + 66, dark, inner=10)
            for i in range(34): w.cyl(px, pz, 16 * (1 - i / 34), y + 67 + i, y + 67 + i, Mix("deepslate_tiles", 4, "snow_block", 1))
            for k in range(12, 60, 12): w.box(px - 1, y + k, pz + sz * 12, px + 1, y + k + 6, pz + sz * 15, "air"); w.box(px - 1, y + k, pz + sz * 11, px + 1, y + k + 6, pz + sz * 11, "light_blue_stained_glass")
    # 동쪽 문: 창살 사이가 사람보다 넓다
    w.shape(x1 - 7, y + 1, z - 18, x1 + 3, y + 36, z + 18, lambda X, Y, Z: (np.abs(Z - z) <= 14) & (Y <= y + 20) | (np.hypot(Z - z, Y - y - 20) <= 14), "air")
    for q in range(-14, 15, 4): w.box(x1 - 3, y + 1, z + q, x1 - 2, y + 20 + int(math.sqrt(max(0, 196 - q * q))), z + q, "polished_basalt")
    for k in (9, 18, 27): w.box(x1 - 3, y + k, z - 14 if k < 20 else z - 12, x1 - 2, y + k, z + 14 if k < 20 else z + 12, "polished_basalt[axis=z]")
    for s in (-1, 1): w.cyl(x1 + 2, z + s * 21, 6, y - 6, y + 52, dark); w.cyl(x1 + 2, z + s * 21, 7.5, y + 52, y + 56, st); w.set(x1 + 2, y + 57, z + s * 21, "campfire"); bl.statue(34, st, "polished_andesite", "hammer", "shroomlight").place(w, x1 + 12, y, z + s * 33, 3)
    w.box(x1, y, z - 14, x1 + 14, y, z + 14, Mix("stone_bricks", 3, "gravel", 2, "cobblestone", 2))
    # 큰 홀
    hx0, hx1, hz0, hz1 = x - 54, x + 26, z - 34, z + 34
    w.walls(hx0, y + 1, hz0, hx1, y + 34, hz1, dark, 3); w.box(hx0 + 3, y, hz0 + 3, hx1 - 3, y, hz1 - 3, Mix("spruce_planks", 3, "dark_oak_planks", 2))
    for i in range(38):
        r = 38 - i; yy = y + 35 + i // 1
        if yy > y + 62: break
        for s in (-1, 1): w.box(hx0 - 3, yy, z + s * r, hx1 + 3, yy + 1, z + s * r, Mix("deepslate_tiles", 5, "snow_block", 2))
        for a in (hx0, hx1): w.box(a, yy, z - r + 1, a, yy, z + r - 1, dark)
    w.box(hx0 - 3, y + 62, z - 11, hx1 + 3, y + 63, z + 11, Mix("deepslate_tiles", 5, "snow_block", 2))
    w.shape(hx1 - 4, y + 1, z - 12, hx1 + 2, y + 28, z + 12, lambda X, Y, Z: (np.abs(Z - z) <= 9) & (Y <= y + 16) | (np.hypot(Z - z, Y - y - 16) <= 9), "air")
    for a in range(hx0 + 12, hx1 - 6, 14):
        for s in (-1, 1): w.box(a - 1, y + 1, z + s * 22 - 1, a + 1, y + 44, z + s * 22 + 1, "dark_oak_wood"); w.box(a, y + 26, z - 22, a, y + 27, z + 22, "dark_oak_log[axis=z]")
        for k in (y + 12, y + 20): 
            for s in (-1, 1): w.box(a + 6, k, z + s * 33, a + 8, k + 5, z + s * 33, "light_blue_stained_glass"); w.box(a + 6, k, z + s * 34, a + 8, k + 5, z + s * 34, "air"); w.box(a + 6, k, z + s * 32, a + 8, k + 5, z + s * 32, "air")
    for s in (-1, 1):       # 거인의 긴 탁자와 걸상
        w.box(hx0 + 16, y + 7, z + s * 13 - 3, hx1 - 14, y + 7, z + s * 13 + 3, "spruce_planks")
        for a in range(hx0 + 18, hx1 - 14, 12): w.box(a, y + 1, z + s * 13 - 2, a + 1, y + 6, z + s * 13 - 1, "spruce_log"); w.box(a, y + 1, z + s * 13 + 1, a + 1, y + 6, z + s * 13 + 2, "spruce_log"); w.cyl(a + 5, z + s * 13, 2, y + 8, y + 8, "smooth_stone"); w.cyl(a + 9, z + s * 13, 1.4, y + 8, y + 11, "stripped_oak_wood")
        w.box(hx0 + 16, y + 4, z + s * 19 - 1, hx1 - 14, y + 4, z + s * 19 + 1, "dark_oak_planks"); [w.box(a, y + 1, z + s * 19, a, y + 3, z + s * 19, "dark_oak_log") for a in range(hx0 + 18, hx1 - 14, 10)]
    # 임금의 자리, 바다와 이어진 뿔잔, 늙은 잿빛 고양이
    w.box(hx0 + 3, y + 1, z - 12, hx0 + 13, y + 3, z + 12, dark); [w.box(hx0 + 14 + i, y + 1, z - 12, hx0 + 14 + i, y + 3 - i, z + 12, "deepslate_bricks") for i in range(3)]
    w.box(hx0 + 4, y + 4, z - 5, hx0 + 10, y + 9, z + 5, "dark_oak_wood"); w.box(hx0 + 4, y + 10, z - 5, hx0 + 5, y + 26, z + 5, "dark_oak_wood"); w.box(hx0 + 4, y + 10, z - 6, hx0 + 10, y + 13, z - 5, "dark_oak_wood"); w.box(hx0 + 4, y + 10, z + 5, hx0 + 10, y + 13, z + 6, "dark_oak_wood")
    w.tube([(hx0 + 18, y + 8, z - 28, 3), (hx0 + 28, y + 5, z - 29, 2.4), (hx0 + 40, y + 6, z - 29, 1.6), (hx0 + 50, y + 11, z - 29, .8)], 2, BONE); w.ball(hx0 + 16, y + 8.5, z - 28, 1.4, 2.2, 2.2, "blue_stained_glass")
    cx, cz = hx1 - 16, z + 27; fur = Mix("light_gray_wool", 3, "gray_wool", 1)
    w.ball(cx, y + 5, cz, 8, 4.6, 4, fur); w.ball(cx + 9, y + 8, cz, 3.4, 3.2, 3.2, fur); w.set(cx + 12, y + 9, cz - 1, "lime_concrete"); w.set(cx + 12, y + 9, cz + 1, "lime_concrete"); [w.box(cx + 8, y + 11, cz + s, cx + 9, y + 12, cz + s, fur) for s in (-2, 2)]; w.tube([(cx - 7, y + 4, cz, 1.4), (cx - 14, y + 2, cz - 1, 1.2), (cx - 18, y + 5, cz - 4, .9)], 1, fur); [w.box(cx + a, y + 1, cz + s, cx + a, y + 2, cz + s, fur) for a in (-5, 5) for s in (-2, 2)]
    # 화로 일곱: 하나만 진짜 불씨
    for i in range(7):
        a = hx0 + 20 + i * 8; w.box(a - 1, y + 1, z - 1, a + 1, y + 1, z + 1, "polished_blackstone_bricks"); w.set(a, y + 2, z, "magma_block" if i != 4 else "crying_obsidian"); w.set(a, y + 3, z, "campfire"); w.points[f"utgard_fire_{i + 1}"] = (a, y + 1, z + 3)
    w.points["ember_jotunheim"] = (hx0 + 20 + 32, y + 1, z - 3)
    bl.glow(w, hx0 + 8, y + 5, hz0 + 6, hx1 - 8, hz1 - 6, 7, 13); bl.glow(w, hx0 + 8, y + 17, hz0 + 6, hx1 - 8, hz1 - 6, 8, 13); bl.glow(w, hx0 + 8, y + 30, hz0 + 8, hx1 - 8, hz1 - 8, 12, 10)
    # 마당의 물건들
    for i, (dx, dz) in enumerate(((44, -44), (46, 40), (10, 52), (-20, -52))): bl.rock(i, 4, st).place(w, x + dx, y + 1, z + dz)
    w.tube([(x + 38, y + 1, z + 48, 1.4), (x + 6, y + 3, z + 58, 1.4)], 1, "spruce_wood"); w.box(x + 36, y + 1, z + 44, x + 44, y + 7, z + 52, "polished_andesite")
    for i in range(6): bl.brazier("deepslate_brick").place(w, x + 34 + i % 2 * 18, y, z - 24 + i // 2 * 24)


def stones(w, east, road):
    """거인의 돌밭."""
    ok = (east > .5) & (road > 9)
    bl.sprinkle(w, [bl.rock(i + 20, 4.5 + i % 5 * 1.8, Mix("stone", 4, "andesite", 3, "mossy_cobblestone", 1.4, "tuff", 1)) for i in range(9)], w.scatter(ok, 27, 21), 21, sink=2)
    g = bl.rng(3)
    for i, (x, z) in enumerate(((330, -90), (390, 90), (320, 120), (420, -80))):     # 고인돌
        y = w.g(x, z); w.box(x - 7, y - 3, z - 4, x - 4, y + 9, z + 4, ROCK); w.box(x + 4, y - 3, z - 4, x + 7, y + 9 + i % 2, z + 4, ROCK); w.ball(x, y + 12, z, 11, 3, 7, ROCK, rough=.12, seed=i)
    for i in range(7):       # 발자국
        x, z = 300 + i * 21, -150 + (i % 2) * 14 + i * 6; y = w.g(x, z); w.shape(x - 8, y - 2, z - 5, x + 8, y + 1, z + 5, lambda X, Y, Z: (((X - x) / 7) ** 2 + ((Z - z) / 3.4) ** 2 < 1), "air"); w.shape(x - 8, y - 3, z - 5, x + 8, y - 3, z + 5, lambda X, Y, Z: (((X - x) / 7) ** 2 + ((Z - z) / 3.4) ** 2 < 1), "mud")
    w.rescan()
    x, z = 424, 0; y = w.g(x, z)      # 돌심장 거인이 앉은 돌 고리와 땅에 꽂힌 큰 도끼
    w.cyl(x, z, 14, y, y, Mix("gravel", 2, "stone", 3, "andesite", 2)); w.cyl(x, z, 13, y + 1, y + 12, "air")
    for i in range(9): a = i * .698 + .35; bl.standing_stone(i, 9 + i % 4 * 2, ROCK, "chiseled_stone_bricks" if i % 3 == 0 else None, 3).place(w, round(x + 14 * math.cos(a)), y, round(z + 14 * math.sin(a)), i) if abs(a - math.pi) > .3 else None
    x, z = 356, 150; y = w.g(x, z); w.tube([(x, y - 3, z, 2.2), (x - 14, y + 38, z + 6, 1.8)], 2, "dark_oak_wood"); w.ball(x - 2, y + 5, z + 1, 11, 7, 2.4, Mix("polished_andesite", 3, "stone", 1)); w.points["stone_circle"] = (424, w.g(424, 0) + 1, 0)


def tiger(w, south, road, bd):
    """산군의 골짜기. 골짜기 끝에 산신각과 산군의 굴이 있다."""
    x, z = 0, 432; y = w.g(x, z)
    w.paint(w.dist(x, z) < 20 + w.noise(9, 2, 64) * 4, Mix("coarse_dirt", 2, "podzol", 2, "gravel", 1, "moss_block", 1.4))
    # 산신각: 기와지붕을 얹은 작은 집
    hx, hz = x + 14, z - 2; w.box(hx - 7, y - 2, hz - 6, hx + 7, y + 1, hz + 6, Mix("stone_bricks", 3, "andesite", 2)); w.box(hx - 5, y + 2, hz - 4, hx + 5, y + 6, hz + 4, "air"); w.walls(hx - 5, y + 2, hz - 4, hx + 5, y + 5, hz + 4, "white_terracotta")
    for a in (-5, 0, 5):
        for c in (-4, 4): w.box(hx + a, y + 2, hz + c, hx + a, y + 6, hz + c, "stripped_mangrove_log")
    w.box(hx - 6, y + 6, hz - 5, hx + 6, y + 6, hz + 5, "green_terracotta"); w.walls(hx - 6, y + 6, hz - 5, hx + 6, y + 6, hz + 5, "red_terracotta")
    for i in range(6):
        e = 9 - i - (i > 2); f = 8 - i
        for s in (-1, 1): w.box(hx - e, y + 7 + i, hz + s * f, hx + e, y + 7 + i, hz + s * f, "deepslate_tiles"); w.box(hx - e, y + 7 + i, hz + s * (f - 1), hx + e, y + 7 + i, hz + s * (f - 1), "deepslate_tiles")
        for s in (-1, 1): w.box(hx + s * e, y + 7 + i, hz - f + 1, hx + s * e, y + 7 + i, hz + f - 1, "deepslate_tiles")
    w.box(hx - 6, y + 12, hz - 2, hx + 6, y + 13, hz + 2, "deepslate_tiles"); [w.set(hx + a * 9, y + 8, hz + c * 8, "deepslate_tile_slab") for a in (-1, 1) for c in (-1, 1)]
    w.box(hx - 5, y + 2, hz - 1, hx - 5, y + 4, hz + 1, "air"); w.box(hx - 8, y + 1, hz - 2, hx - 8, y + 1, hz + 2, "stone_brick_stairs[facing=east]"); w.set(hx + 3, y + 2, hz, "red_wool"); w.set(hx + 3, y + 3, hz, "candle[candles=4,lit=true]"); w.set(hx, y + 5, hz, "lantern[hanging=true]")
    # 돌탑과 호랑이 상
    for i, (dx, dz) in enumerate(((-14, -14), (12, -20))):
        px, pz = x + dx, z + dz; q = w.g(px, pz)
        for k in range(5): r = 3 - k * .5; w.cyl(px, pz, r, q + 1 + k * 2, q + 1 + k * 2, "stone_bricks"); w.cyl(px, pz, r + .9, q + 2 + k * 2, q + 2 + k * 2, "polished_andesite")
        w.set(px, q + 12, pz, "lantern")
    fur = Mix("orange_terracotta", 3, "orange_concrete", 1); px, pz = x - 14, z + 4; q = w.g(px, pz)
    w.box(px - 5, q + 1, pz - 3, px + 5, q + 2, pz + 3, "polished_andesite")
    for dx in range(-4, 4): w.shape(px + dx, q + 5, pz - 2, px + dx, q + 9, pz + 2, lambda X, Y, Z: ((Y - q - 7) / 2.2) ** 2 + ((Z - pz) / 2) ** 2 <= 1, "black_concrete" if dx % 3 == 0 else fur)
    for a in (-3, 3):
        for c in (-1, 1): w.box(px + a, q + 3, pz + c, px + a, q + 6, pz + c, fur)
    w.ball(px + 5, q + 9.5, pz, 2.4, 2.4, 2.4, fur); w.box(px + 7, q + 9, pz - 1, px + 7, q + 9, pz + 1, "white_terracotta"); [w.set(px + 7, q + 10, pz + c, "yellow_concrete") for c in (-1, 1)]; [w.set(px + 5, q + 12, pz + c, fur) for c in (-2, 2)]; w.tube([(px - 4, q + 8, pz, .8), (px - 7, q + 11, pz, .7), (px - 6, q + 14, pz, .6)], 1, fur)
    for i, (a, b) in enumerate(((-120, 330), (110, 350), (90, 410))):    # 굴
        q = w.g(a, b); w.ball(a, q + 1, b, 11, 9, 10, Mix("stone", 4, "mossy_cobblestone", 2, "andesite", 2), rough=.25, seed=i); w.ball(a, q + 3, b - 3, 6, 4.4, 9, "air", rough=.12, seed=i); w.box(a - 5, q, b - 12, a + 5, q, b + 6, Mix("coarse_dirt", 2, "podzol", 1, "gravel", 1), only="solid"); w.set(a, q + 1, b, "bone_block"); w.set(a + 2, q + 1, b + 1, "skeleton_skull")
    w.points["tiger_shrine"] = (0, y + 1, 432)


def wolves(w, north, road):
    x, z = 0, -440; y = w.g(x, z)
    w.paint(w.dist(x, z) < 18, Mix("snow_block", 3, "gravel", 2, "bone_block", .3, "podzol", 1))
    for i in range(7): a = i * .9 + 2.2; bl.standing_stone(i, 7 + i % 3 * 3, Mix("stone", 3, "andesite", 2, "packed_ice", 1), "chiseled_stone_bricks" if i % 2 else None, 2).place(w, round(x + 18 * math.cos(a)), w.g(x + 18 * math.cos(a), z + 18 * math.sin(a)), round(z + 18 * math.sin(a)), i) if math.sin(a) < .5 else None
    # 하울링 바위: 바위 위의 늑대 상
    w.ball(x, y, z - 8, 9, 7, 7, ROCK, rough=.2); f = Mix("gray_wool", 2, "light_gray_wool", 3); q = y + 7
    for a in (-2, 2):
        for c in (-1, 1): w.box(x + c, q, z - 8 + a, x + c, q + 3, z - 8 + a, f)
    w.box(x - 1, q + 3, z - 11, x + 1, q + 5, z - 5, f); w.tube([(x, q + 5, z - 5, 1.6), (x, q + 9, z - 3, 1.3), (x, q + 12, z - 2, .7)], 1, f); w.tube([(x, q + 4, z - 11, 1), (x, q + 2, z - 15, .8)], 1, f)
    for i, (a, b) in enumerate(((-52, -310), (58, -330), (-60, -385), (50, -404))):
        q = w.g(a, b); s = -1 if a > 0 else 1; w.ball(a, q + 1, b, 10, 9, 10, Mix("stone", 4, "andesite", 2, "snow_block", 2), rough=.25, seed=i + 9); w.ball(a + s * 4, q + 2.8, b, 9, 4, 5, "air", rough=.12, seed=i); w.box(a - 8, q, b - 5, a + 12, q, b + 5, Mix("gravel", 2, "coarse_dirt", 2, "snow_block", 1), only="solid"); w.set(a, q + 1, b, "bone_block[axis=x]"); w.set(a + s, q + 1, b + 2, "skeleton_skull"); w.set(a - s * 2, q + 1, b, "bone_block")
    for i, (a, b) in enumerate(((-28, -330), (30, -370))): q = w.g(a, b); bl.tower(w, a, q, b, 5, 14, Mix("cobblestone", 3, "stone_bricks", 2, "snow_block", 1), crown="cobblestone", door=i, ladder=False); w.ball(a + 3, q + 16, b + 2, 6, 7, 6, "air", rough=.5, seed=i)
    w.points["wolf_rock"] = (0, y + 1, z + 6)


def broken(w, west, road):
    """무너진 산길. 거인이 쌓던 길이 끊기고 뒤집혀 있다."""
    st = Mix("stone_bricks", 3, "cracked_stone_bricks", 2, "andesite", 2, "mossy_stone_bricks", 1.4); g = bl.rng(8)
    for i, (x, z) in enumerate(((-284, 96), (-312, 60), (-300, -110), (-290, -150), (-320, 130))):
        y = w.g(x, z)
        if i % 2 == 0: bl.arch(w, x, y - 2, z, 12, 18, st, 5, "z" if i else "x"); w.ball(x + 4, y + 18, z + 4, 7, 6, 7, "air", rough=.4, seed=i)
        else: w.tube([(x - 8, y + 1, z - 6, 2.6), (x + 9, y + 2, z + 8, 2.4)], 2, st)
        bl.debris(w, x, z, 12, 40, Mix("cobblestone", 2, "stone_bricks", 2, "stone_brick_slab", 1, "andesite", 1), i)
    for i in range(16):
        z = -180 + i * 24; x = -300 + 18 * math.sin(i * 1.3); y = w.g(x, z)
        if road[int(z) + 512, int(x) + 512] > 6: w.box(round(x) - 3, y - 2, z - 3, round(x) + 3, y + int(g.uniform(0, 5)), z + 3, st)
    for i, (a, b) in enumerate(((-318, -180), (-290, 176), (-330, 20))):    # 곰 굴
        q = w.g(a, b); w.ball(a, q + 1, b, 10, 8, 9, Mix("stone", 4, "mossy_cobblestone", 2, "podzol", 1), rough=.25, seed=i + 30); w.ball(a + 4, q + 2.8, b, 9, 4, 4.6, "air", rough=.12, seed=i); w.box(a - 6, q, b - 5, a + 12, q, b + 5, Mix("podzol", 2, "coarse_dirt", 2), only="solid"); w.set(a, q + 1, b, "bone_block[axis=x]")


SHOTS = [
    ("01_camp", (240, 130, 262), (200, 96, 208), {}), ("02_mountain", (330, 190, 420), (0, 190, 0), {"fog": 1 / 1600}), ("03_duel", (-10, 338, 52), (0, 302, -4), {}), ("04_utgard", (-262, 150, -10), (-400, 128, -62), {}),
    ("05_hall", (-392, 116, -58), (-460, 112, -62), {"gain": 1.2}), ("06_stones", (296, 122, 40), (400, 98, -20), {"biome": "jotunheim_giant"}), ("07_tiger", (-46, 122, 384), (4, 96, 436), {"biome": "jotunheim_tiger"}), ("08_bamboo", (30, 100, 330), (-20, 92, 360), {"biome": "jotunheim_tiger"}),
    ("09_wolf", (34, 142, -372), (-4, 112, -446), {"biome": "jotunheim_wolf"}), ("10_broken", (-262, 130, 60), (-310, 96, 110), {"biome": "jotunheim_pass"}), ("11_path", (170, 190, 60), (60, 210, -30), {}), ("12_courtyard", (-352, 126, -8), (-420, 112, -70), {}),
]
