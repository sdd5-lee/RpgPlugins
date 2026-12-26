"""아스가르드. 디자인 v7 72~76쪽. 구름 위에 뜬 섬. 무지개다리, 분수 광장, 시험장 옆 우회로, 발할라의 차례로 간다. 시험장 말고는 싸움이 없다.
동쪽은 창고와 상점과 사과밭, 서쪽은 신화 대장간과 전직관이다. 북동쪽 헤임달의 망루 옆에 덜 쌓은 성벽이 있고, 발할라의 뒤에는 잔치방이 숨어 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *

Y = 120
GATE = (0, 296)             # 도착하는 섬
FOUNT, RING = (0, 84), (0, 0)
VF, VB = -54, -144          # 발할라의 앞벽과 뒷벽
TREE, WATCH, FORGE, TEMPLE, STORE, SHOP, ORCH = (-118, -92), (124, -96), (-106, 72), (-98, 8), (96, 34), (92, 92), (128, -22)
WHITE, TRIM, ROAD, CURB, WOOD, PLANK, GOLD = "quartz_bricks", "smooth_quartz", "polished_diorite", "smooth_quartz", "dark_oak_log", "spruce_planks", "gold_block"
BOW = ("red", "orange", "yellow", "lime", "light_blue", "blue", "purple")


def build():
    w = World("asgard", 768, -64, 320, "asgard"); X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(120, 5, 1), w.noise(40, 4, 2), w.noise(18, 3, 3); spike = w.noise(22, 4, 5, ridged=True)
    H = np.full(X.shape, -999, np.float32); low = np.full(X.shape, 999, np.float32)
    isles = [(0, -8, 204, Y, 96, 16), (*GATE, 30, Y + 3, 30, 4), (-270, 60, 34, 134, 30, 8), (268, 100, 30, 112, 28, 7), (270, -190, 36, 140, 34, 9), (-262, -220, 38, 128, 36, 9), (130, 292, 18, 104, 18, 5), (-140, 284, 22, 138, 20, 6)]
    for i, (x, z, r, y, deep, wob) in enumerate(isles):
        d = (w.dist(x, z) + n2 * wob * .6 + n3 * wob * .2) / r; m = d < 1
        top_ = y + (n2 * 2.4 + n1 * 1.5 if i == 0 else n2) - smooth(.95, 1.0, d) * 3; H = np.where(m, np.maximum(H, top_), H); low = np.where(m, np.minimum(low, y - 8 - deep * np.clip(1 - d ** 2, 0, 1) ** .62 * (.62 + .5 * np.clip(spike + .4, 0, 1.3))), low)
    land = H > -900; main = land & (w.dist(0, -8) < 240); Hm = np.where(land, H, Y).astype(np.float32)
    # 북쪽 가장자리의 눈 덮인 봉우리
    for x, z, r, h in ((-70, -176, 30, 44), (-38, -192, 20, 26), (66, -178, 30, 50), (98, -156, 22, 30), (34, -196, 18, 24)): q = np.clip(1 - w.dist(x, z) / r - n3 * .12, 0, 1); Hm = Hm + h * q ** 1.15 + 8 * spike * q * (1 - q) * 4
    for x, z, r, y in ((*FOUNT, 27, Y), (*RING, 34, Y), (*TREE, 30, Y + 4), (*WATCH, 17, Y + 14), (*FORGE, 24, Y + 2), (*TEMPLE, 24, Y + 2), (*STORE, 21, Y + 1), (*SHOP, 19, Y), (*ORCH, 26, Y + 2)): Hm = flat(w, Hm, x, z, r, y, 11)
    Hm = flat_box(w, Hm, -38, VB - 40, 38, -30, Y, 8); Hm = flat_box(w, Hm, -9, 100, 9, 200, Y, 8); Hm = flat(w, Hm, *GATE, 24, Y + 3, 4)
    R = {}
    for k, pts, e in (("s", [(0, 196), (0, 112)], (Y, Y)), ("m1", [(0, 60), (0, 26)], (Y, Y)), ("nw", [(-28, -8), (-54, -26), (-84, -58), (-98, -72)], (Y, Y + 4)), ("ne", [(28, -8), (56, -26), (90, -56), (108, -82)], (Y, Y + 14)), ("w1", [(-24, 84), (-54, 82), (-80, 76)], (Y, Y + 2)), ("w2", [(-28, 4), (-52, 8), (-74, 8)], (Y, Y + 2)), ("e1", [(28, 4), (52, 20), (74, 32)], (Y, Y + 1)), ("e2", [(24, 84), (50, 88), (72, 92)], (Y, Y)), ("e3", [(54, 20), (78, 2), (104, -14)], (None, Y + 2)),
                       ("rim", [(12, 168), (62, 156), (112, 122), (150, 70), (164, 10), (158, -50), (140, -90)], (Y, Y + 14)), ("rim2", [(-12, 168), (-62, 156), (-112, 124), (-150, 74), (-164, 14), (-158, -46), (-146, -80)], (Y, Y + 4))):
        c = curve(pts); Hm, d = grade(w, Hm, c, 3.6, 7, ends=e, sigma=10); R[k] = (c, d)
    road = np.minimum.reduce([v[1] for v in R.values()]); Hm = flat(w, Hm, *FOUNT, 25, Y, 3); Hm = flat(w, Hm, *RING, 31, Y, 3); H = np.where(land, Hm, -64)
    s = slope(Hm); snow = Hm > Y + 22 + n3 * 4
    top = layers(w, H, [(s > 1.0, "stone"), (snow & (s < 1.7), "snow_block")], "grass_block"); sub = np.where(s > 1.0, B("stone"), B("dirt")).astype(np.uint16)
    w.terrain(H, top, sub, Mix("stone", 1), 3); shade_rock(w, "stone", "andesite", "calcite", -20, 220, 3, 14)
    L = np.where(land, low + w.noise(9, 3, 6) * 2, 999)
    for y in range(-64, 190): v = w.b[y + 64]; v[y < L] = 0
    w.b[:60 + 64 - 40][:, ~land] = 0; w.rescan()
    for k in R: pave(w, R[k][1], 3.0 if k in ("s", "m1") else 2.4, ROAD, CURB, ["grass_block", "stone", "dirt", "andesite", "calcite", "snow_block"])
    w.set_biome("asgard_bifrost", (Z > 180) & (np.abs(X) < 90))
    bifrost(w); southgate(w); fountain(w); ring(w); valhalla(w); feast(w); worldtree(w); watch(w, land); forge(w); temple(w); houses(w); orchard(w); isles_deco(w, isles); streams(w, land, main)
    w.rescan(); dress(w, land, main, road, s); clouds(w)
    post = Struct(); post.box(0, 0, 0, 0, 0, 0, WHITE); post.box(0, 1, 0, 0, 3, 0, "quartz_pillar"); post.set(0, 4, 0, GOLD); post.set(0, 5, 0, "lantern")
    for k in R: lamps(w, R[k][0], post, 22, 4.8, skip=lambda a, b: w.dist(*FOUNT)[int(b) + 384, int(a) + 384] < 28 or w.dist(*RING)[int(b) + 384, int(a) + 384] < 33)
    w.points.update(arrival=(0, Y + 4, 290, 180), portal_midgard=(0, Y + 4, 312), asgard_wall=(150, w.g(150, -64) + 1, -64), valhalla_gate=(0, Y + 1, -36), god_plaza=(0, Y + 1, 104))
    return w


def roof_shields(s, half, y0, z0, z1, base, face="yellow_terracotta", gap=8):
    """45도 지붕에 지름 7칸의 방패를 비늘처럼 얹는다. 한 줄 건너 반 칸씩 어긋나고, 방패는 한 칸 튀어나온다. 가운데는 쇠."""
    for i in range(half + 1):
        for sg in (-1, 1):
            x = sg * (half - i)
            for z in range(z0, z1 + 1): s.set(x, y0 + i, z, base); s.set(x, y0 + i - 1, z, base)
    for r in range((half - 2) // 7 + 1):
        c = r * 7 + 3
        for zc in range(z0 + 3 - (r % 2) * gap // 2, z1 + 4, gap):
            for dz in range(-3, 4):
                for di in range(-3, 4):
                    d, z, i = math.hypot(dz, di), zc + dz, c + di
                    if d > 3.3 or not (z0 <= z <= z1) or not (0 <= i < half): continue
                    for sg in (-1, 1): s.set(sg * (half - i), y0 + i + 1, z, "iron_block" if d < .5 else face)
    return y0 + half


def spear(s, x0, y0, z0, x1, y1, z1):
    """창. 자루는 나무, 끝은 쇠."""
    s.line((x0, y0, z0), (x1, y1, z1), "stripped_dark_oak_wood"); n = math.dist((x0, y0, z0), (x1, y1, z1)); u = [(b - a) / n for a, b in zip((x0, y0, z0), (x1, y1, z1))]
    for k in range(1, 4): s.set(round(x1 + u[0] * k), round(y1 + u[1] * k), round(z1 + u[2] * k), "iron_block")
    s.set(x1, y1, z1, GOLD)


def disk(s, x, y, z, r, a="blue_concrete", b="yellow_concrete", axis="z"):
    """네 쪽으로 나눈 둥근 방패."""
    for i in range(-r, r + 1):
        for j in range(-r, r + 1):
            d = math.hypot(i, j)
            if d > r + .3: continue
            blk = "iron_block" if d < 1 else "stripped_dark_oak_wood" if d > r - .7 else a if (i >= 0) == (j > 0) else b
            s.set(x + i if axis == "z" else x, y + j, z if axis == "z" else z + i, blk)


def bifrost(w):
    """무지개다리와 도착하는 섬."""
    x, z = GATE; y = Y + 3; d = w.dist(x, z); w.paint(d < 21, ROAD); w.paint(np.abs(d - 21) < .7, GOLD); w.paint(np.abs(d - 11) < .6, TRIM); z0, z1 = 276, 190
    for zz in range(z1, z0 + 1):
        t = (z0 - zz) / (z0 - z1); q = Y + 3 * (1 - t) + 9 * math.sin(t * math.pi); f = math.floor(q + .01)
        for px in range(-7, 8):
            c = BOW[min(6, (px + 7) * 7 // 15)]; w.set(px, f, zz, f"{c}_stained_glass"); w.set(px, f - 1, zz, "sea_lantern" if (zz + px) % 2 else f"{c}_stained_glass"); w.box(px, f + 1, zz, px, f + 6, zz, "air")
        for sx in (-8, 8): w.box(sx, f - 1, zz, sx, f + 1, zz, TRIM); w.set(sx, f + 2, zz, "lantern" if zz % 12 == 0 else "air")
    bl.portal(9, WHITE, "lime_stained_glass", "sea_lantern", ("미드가르드",), "birch").place(w, x, y, z + 16, 2)
    for i in range(8): a = i * math.pi / 4 + .39; px, pz = round(x + 18 * math.cos(a)), round(z + 18 * math.sin(a)); w.box(px, y + 1, pz, px, y + 7, pz, "quartz_pillar"); w.box(px - 1, y + 8, pz - 1, px + 1, y + 8, pz + 1, GOLD); w.set(px, y + 9, pz, "campfire")
    w.points["heimdall"] = (9, y + 1, 284)


def southgate(w):
    """섬의 남문. 흰 돌 탑 둘 사이에 나무 박공."""
    z = 176; s = Struct()
    for sg in (-1, 1):
        s.box(sg * 9, -4, -4, sg * 15, 17, 4, WHITE); s.box(sg * 8, 1, -5, sg * 16, 1, 5, TRIM); s.box(sg * 8, 18, -5, sg * 16, 18, 5, GOLD); s.box(sg * 10, 19, -3, sg * 14, 20, 3, WHITE); s.set(sg * 12, 21, 0, "campfire"); s.box(sg * 11, 5, 5, sg * 13, 13, 5, "blue_wool"); s.box(sg * 12, 6, 5, sg * 12, 12, 5, "yellow_wool"); s.box(sg * 11, 5, -5, sg * 13, 13, -5, "blue_wool"); s.box(sg * 12, 6, -5, sg * 12, 12, -5, "yellow_wool")
        s.box(sg * 8, 1, -3, sg * 8, 13, 3, WOOD)
    s.box(-8, 12, -3, 8, 13, 3, f"{WOOD}[axis=x]"); s.box(-8, 14, -2, 8, 15, 2, PLANK)
    for i in range(0, 12): s.box(-(11 - i), 14 + i, -2, 11 - i, 14 + i, 2, PLANK); [s.box(sg * (12 - i), 14 + i, -4, sg * (12 - i), 15 + i, 4, "yellow_terracotta") for sg in (-1, 1)]; [s.box(sg * (12 - i), 14 + i, d, sg * (12 - i), 15 + i, d, "dark_oak_wood") for sg in (-1, 1) for d in (-5, 5)]
    s.box(0, 26, -5, 0, 27, 5, GOLD); disk(s, 0, 18, 3, 3); disk(s, 0, 18, -3, 3); s.place(w, 0, Y, z, 0)


def fountain(w):
    """분수 광장."""
    x, z = FOUNT; d = w.dist(x, z); w.paint(d < 24.5, ROAD); [w.paint(np.abs(d - r) < .6, b) for r, b in ((24, CURB), (17, GOLD))]
    A = np.arctan2(w.Z - z, w.X - x); w.paint((d < 16) & (d > 9) & (np.abs(np.sin(A * 4)) < .13), GOLD); w.cyl(x, z, 8, Y, Y + 1, WHITE); w.cyl(x, z, 7, Y + 1, Y + 1, "water"); w.cyl(x, z, 7, Y, Y, "sea_lantern"); w.cyl(x, z, 8, Y + 2, Y + 2, TRIM, inner=7)
    w.cyl(x, z, 4, Y + 1, Y + 4, WHITE); w.cyl(x, z, 3, Y + 4, Y + 4, "water"); w.cyl(x, z, 4, Y + 5, Y + 5, GOLD, inner=3); w.cyl(x, z, 1, Y + 4, Y + 8, "quartz_pillar"); w.box(x, Y + 9, z, x, Y + 9, z, "sea_lantern"); w.box(x - 1, Y + 8, z - 1, x + 1, Y + 8, z + 1, GOLD)
    for a, c in ((5, 0), (-5, 0), (0, 5), (0, -5)): w.box(x + a, Y + 2, z + c, x + a, Y + 5, z + c, "water[level=8]", only="air"); 
    for i in range(12): a = i * .5236 + .26; px, pz = round(x + 21 * math.cos(a)), round(z + 21 * math.sin(a)); w.box(px, Y + 1, pz, px, Y + 1, pz, WHITE); w.set(px, Y + 2, pz, "potted_oxeye_daisy" if i % 2 else "lantern")


def ring(w):
    """초월 시험장. 지름 41칸. 바닥은 매끄러운 돌, 테두리는 석영과 금. 양옆으로 폭 7칸의 우회로가 돈다."""
    d = w.dist(*RING); X, Z = w.X, w.Z; fill(w, d < 31, Y - 2, Y, "stone"); fill(w, d < 31, Y + 1, Y + 40, "air"); w.H[d < 31] = Y; w.paint(d < 20.8, "smooth_stone"); w.paint((d >= 18.6) & (d < 19.7), GOLD); w.paint((d >= 19.7) & (d < 21), TRIM)
    w.paint((d >= 21) & (d < 30), ROAD); w.paint((d >= 29.4) & (d < 30.6), CURB); A = np.arctan2(Z, X)
    rail = (d >= 21) & (d < 22.2) & (np.abs(X) > 4); fill(w, rail, Y + 1, Y + 1, WHITE); fill(w, rail & (np.floor(A * 24) % 3 == 0), Y + 2, Y + 2, TRIM)
    for i in range(8): a = i * math.pi / 4 + .39; px, pz = round(21.7 * math.cos(a)), round(21.7 * math.sin(a)); w.box(px, Y + 1, pz, px, Y + 3, pz, WHITE); w.set(px, Y + 4, pz, GOLD); w.set(px, Y + 5, pz, "lantern")
    for sx in (-1, 1):
        for z in (-30, 34, 48, 112, 126, 140, 154):
            x = sx * (36 if -30 <= z <= 34 else 16); y = w.g(x, z); w.box(x - 2, y, z - 2, x + 2, y + 1, z + 2, WHITE); w.box(x - 1, y + 1, z - 1, x + 1, y + 1, z + 1, "grass_block")
            for a in (-1, 0, 1):
                for b in (-1, 0, 1): w.set(x + a, y + 2, z + b, ("dandelion", "oxeye_daisy", "cornflower")[(a + b + z) % 3])
            w.box(x, y + 2, z, x, y + 12, z, "stripped_dark_oak_wood"); w.set(x, y + 13, z, GOLD); w.box(x, y + 6, z + 1, x, y + 11, z + 3, "blue_wool"); w.box(x, y + 7, z + 2, x, y + 10, z + 2, "yellow_wool")
    w.paint((np.abs(X) < 4.5) & (Z < -29) & (Z > VF + 6), ROAD); w.paint((np.abs(np.abs(X) - 5) < .6) & (Z < -30) & (Z > VF + 6), CURB)      # 발할라의 계단까지
    w.points["trial_1"] = (0, Y + 1, 17); w.points["bypass_w"] = (-26, Y + 1, 0); w.points["bypass_e"] = (26, Y + 1, 0)


ANIMAL = {        # 서문 위의 평면 그림: 독수리와 늑대
    "eagle": [".....##....", "....###....", "##...#...##", "####.#.####", ".#########.", "..#######..", "....###....", "...#.#.#..."],
    "wolf": [".........#.", "#.......###", "#.......###", ".########..", ".########..", ".##...##...", ".#.....#..."]}


def valhalla(w):
    """발할라. 51x91x35칸. 방패 비늘 지붕, 창 서까래, 기둥 사이마다 문."""
    s = Struct(); B0 = 4; L = VF - VB; h = 7; R = 25; e = B0 + h
    s.box(-R - 3, -4, -L - 3, R + 3, B0, 3, WHITE); s.box(-R - 3, B0, -L - 3, R + 3, B0, 3, TRIM); s.box(-R + 1, B0, -L + 1, R - 1, B0, -1, PLANK); s.box(-R - 4, -3, -L - 4, R + 4, 0, 4, "stone"); s.box(-R - 3, 1, 3, R + 3, 1, 3, "stone_bricks")
    s.box(-R, B0 + 1, -L, R, 36, 0, "air")
    for z in range(0, -L - 1, -1):          # 옆벽: 기둥과 문
        k = -z % 7
        for x in (-R, R):
            if k == 0: s.box(x, B0 + 1, z, x, e, z, WOOD); s.box(x + (1 if x > 0 else -1), B0 + 1, z, x + (1 if x > 0 else -1), e - 1, z, WOOD); s.set(x + (1 if x > 0 else -1), B0 + 1, z, WHITE)
            elif k in (3, 4): s.box(x, B0 + 1, z, x, B0 + 4, z, "air"); s.box(x, B0 + 5, z, x, e, z, PLANK)
            else: s.box(x, B0 + 1, z, x, e, z, PLANK); s.set(x, B0 + 4, z, "yellow_stained_glass")
            s.set(x, e, z, f"{WOOD}[axis=z]")
    top = roof_shields(s, R + 3, e - 2, -L - 3, 3, "dark_oak_planks")
    for z in (0, -L):
        d = 1 if z == 0 else -1
        for i in range(R + 1): s.box(-(R - i), e + i, z, R - i, e + i, z, PLANK)
        s.box(-R, B0 + 1, z, R, e, z, PLANK)
        for x in (-25, -19, -13, -6, 6, 13, 19, 25): s.box(x, B0 + 1, z + d, x, e + (R - abs(x)), z + d, WOOD); s.set(x, B0 + 1, z + d, WHITE)
        for yy, r in ((e, 25), (e + 9, 16), (e + 16, 9)): s.box(-r, yy, z + d, r, yy, z + d, f"{WOOD}[axis=x]")
        for x in (-16, 16): s.box(x - 1, B0 + 3, z, x + 1, B0 + 7, z, "orange_stained_glass"); s.box(x - 1, B0 + 3, z - d, x + 1, B0 + 7, z - d, "ochre_froglight")
        disk(s, 0, e + 13, z + d, 4); disk(s, -11, e + 5, z + d, 2); disk(s, 11, e + 5, z + d, 2)
        for i in range(R + 4): [s.box(sg * (R + 3 - i), e - 2 + i, z + d * 4, sg * (R + 3 - i), e + i, z + d * 4, "stripped_dark_oak_wood") for sg in (-1, 1)]
        for i in range(-1, 8): [s.box(sg * i, top + i, z + d * 4, sg * i, top + i + 1, z + d * 4, "stripped_dark_oak_wood") for sg in (-1, 1)]
        for sg in (-1, 1): s.set(sg * 8, top + 9, z + d * 4, GOLD); s.set(sg * 7, top + 9, z + d * 4, GOLD)
    s.box(-5, B0 + 1, 0, 5, B0 + 9, 1, "air"); s.box(-6, B0 + 10, 1, 6, B0 + 11, 1, "stripped_dark_oak_wood"); [s.set(x, B0 + 10, 2, GOLD) for x in range(-6, 7, 3)]
    for z in range(-4, -L, -10): [spear(s, sg * -3, top - 2, z, sg * 5, top + 6, z) for sg in (-1, 1)]
    for z in range(-7, -L + 6, -7):         # 처마의 엇갈린 창
        for sg in (-1, 1): spear(s, sg * (R + 5), B0 + 3, z - 2, sg * (R + 5), e + 3, z + 2); spear(s, sg * (R + 5), B0 + 3, z + 2, sg * (R + 5), e + 3, z - 2)
    # 앞 계단
    for i in range(B0): s.box(-7, -3, 4 + i, 7, B0 - 1 - i, 4 + i, WHITE); s.box(-6, B0 - i, 4 + i, 6, B0 - i, 4 + i, "quartz_stairs[facing=north]"); s.box(-6, B0 - i + 1, 4 + i, 6, B0 + 6, 4 + i, "air"); [s.box(sg * 7, 1, 4 + i, sg * 7, B0 - i + 1, 4 + i, TRIM) for sg in (-1, 1)]
    for sg in (-1, 1): s.box(sg * 8, 0, 6, sg * 9, 4, 7, WHITE); s.set(sg * 8, 5, 6, "campfire")
    # 서문: 튀어나온 박공에 독수리와 늑대
    m = -L // 2; s.box(-R - 6, -3, m - 6, -R, B0, m + 6, WHITE); s.box(-R - 6, B0 + 1, m - 6, -R, e + 6, m + 6, "air"); s.box(-R - 5, B0 + 1, m - 6, -R - 5, B0 + 14, m + 6, PLANK); s.box(-R - 5, B0 + 14, m - 6, -R - 5, B0 + 17, m + 6, PLANK)
    for i in range(8): s.box(-R - 5, B0 + 17 + i, m - 6 + i, -R - 5, B0 + 17 + i, m + 6 - i, PLANK) if i < 7 else None; [s.box(-R - 6, B0 + 16 + i, m + sg * (7 - i), -R - 3 + 16 + i - 5, B0 + 17 + i, m + sg * (7 - i), "yellow_terracotta") for sg in (-1, 1)]
    for z in (m - 6, m + 6): s.box(-R - 4, B0 + 1, z, -R, B0 + 6, z, PLANK); [s.box(-R - 4, yy, z, -R - 3 + yy - B0 - 5, yy, z, PLANK) for yy in range(B0 + 7, B0 + 17)]; s.box(-R - 6, B0 + 1, z, -R - 6, B0 + 16, z, WOOD)
    s.box(-R - 5, B0 + 1, m - 2, -R - 5, B0 + 5, m + 2, "air"); s.box(-R - 1, B0 + 1, m - 2, -R, B0 + 5, m + 2, "air")
    for name, y0, col in (("wolf", B0 + 6, "gray_concrete"), ("eagle", B0 + 14, "white_concrete")):
        for r, row in enumerate(ANIMAL[name]):
            for c, ch in enumerate(row):
                if ch == "#": s.set(-R - 5, y0 + len(ANIMAL[name]) - 1 - r, m - 5 + c, col)
    for i in range(B0): s.box(-R - 7 - i, -3, m - 3, -R - 7 - i, B0 - 1 - i, m + 3, WHITE); s.box(-R - 7 - i, B0 - i, m - 3, -R - 7 - i, B0 - i, m + 3, "quartz_stairs[facing=east]")
    # 안쪽: 두 줄의 기둥, 긴 화덕, 식탁, 북쪽의 높은 자리
    for z in range(-7, -L + 6, -14):
        for x in (-13, 13): s.box(x, B0 + 1, z, x + (1 if x < 0 else -1), e + R - 13, z, WOOD); s.set(x, B0 + 6, z + 1, "wall_torch[facing=south]"); s.box(x, B0 + 9, z, x + (1 if x < 0 else -1), B0 + 9, z, GOLD)
        s.box(-24, e, z, 24, e, z, f"{WOOD}[axis=x]"); s.box(-13, e + 11, z, 13, e + 11, z, f"{WOOD}[axis=x]"); s.box(0, e - 2, z, 0, e + 10, z, "iron_chain"); s.box(-1, e - 3, z, 1, e - 3, z, "glowstone")
        for x in (-19, 19): s.set(x, e - 1, z, "lantern[hanging=true]")
    for z0 in (-14, -34, -54): s.box(-1, B0, z0 - 9, 1, B0, z0, "cobbled_deepslate"); [s.set(0, B0 + 1, z, "campfire") for z in range(z0 - 8, z0, 3)]
    for x in (-7, 7, -19, 19):
        z0, z1 = -74, -10; s.box(x - 1, B0 + 2, z0, x + 1, B0 + 2, z1, "stripped_spruce_wood"); [s.box(x, B0 + 1, z, x, B0 + 1, z, WOOD) for z in range(z0, z1 + 1, 6)]
        for z in range(z0 + 1, z1, 3): s.set(x + (z % 3 - 1), B0 + 3, z, ("lantern", "cake", "candle[candles=3,lit=true]", "decorated_pot")[z // 3 % 4]); s.set(x - 3, B0 + 1, z, "spruce_stairs[facing=west]"); s.set(x + 3, B0 + 1, z, "spruce_stairs[facing=east]")
        s.box(x - 3, B0 + 1, -42, x + 3, B0 + 3, -38, "air")
    s.box(-12, B0 + 1, -88, 12, B0 + 2, -80, WHITE); s.box(-12, B0 + 1, -79, 12, B0 + 1, -79, "quartz_stairs[facing=north]"); s.box(-11, B0 + 2, -80, 11, B0 + 2, -80, "quartz_stairs[facing=north]"); s.box(-3, B0 + 3, -87, 3, B0 + 4, -84, GOLD); s.box(-3, B0 + 5, -87, 3, B0 + 14, -86, "stripped_dark_oak_wood"); s.box(-2, B0 + 6, -85, 2, B0 + 12, -85, "blue_wool"); s.box(-4, B0 + 5, -87, -4, B0 + 15, -86, GOLD); s.box(4, B0 + 5, -87, 4, B0 + 15, -86, GOLD)
    for sg in (-1, 1): s.ball(sg * 8, B0 + 4, -83, 1.7, "light_gray_wool" if sg < 0 else "gray_wool"); s.set(sg * 8, B0 + 5, -81, "gray_wool"); s.box(sg * 5, B0 + 3, -86, sg * 5, B0 + 8, -86, WOOD); s.set(sg * 5, B0 + 9, -86, "black_wool"); s.set(sg * 5, B0 + 10, -85, "black_concrete")
    # 자리 뒤의 숨은 문: 휘장 뒤로 잔치방에 간다
    s.box(8, B0 + 1, -L, 10, B0 + 4, -L, "air"); s.box(7, B0 + 1, -L + 1, 11, B0 + 5, -L + 1, "blue_wool"); s.box(8, B0 + 1, -L + 1, 8, B0 + 3, -L + 1, "air")
    s.place(w, 0, Y, VF, 0); bl.glow(w, -21, Y + B0 + 5, VB + 4, 21, VF - 4, 8, 14); bl.glow(w, -11, Y + B0 + 14, VB + 4, 11, VF - 4, 7, 14); bl.glow(w, -5, Y + B0 + 24, VB + 4, 5, VF - 4, 7, 14)
    w.points["odin"] = (0, Y + B0 + 3, VB + 9); w.points["hlidskjalf"] = (0, Y + B0 + 3, VB + 10); w.points["valhalla_hall"] = (0, Y + B0 + 1, VF - 3)


def feast(w):
    """히든: 발할라의 숨은 잔치방. 싸우지 않는 곳. 식탁 사이는 5칸, 북벽에 조리대와 솥, 남쪽에 악사 자리, 늑대 두 마리, 지붕 위에 염소 우리."""
    s = Struct(); a, L, h = 23, 27, 9; W0 = "stripped_oak_wood"
    s.box(-a - 1, -4, -L, a + 1, 0, 0, WHITE); s.box(-a + 1, 0, -L + 1, a - 1, 0, -1, "oak_planks"); s.walls(-a + 3, 0, -L + 4, a - 3, 0, -4, "yellow_concrete"); s.box(-a, 1, -L, a, h + 12, 0, "air"); s.walls(-a, 1, -L, a, h, 0, PLANK)
    for x in range(-a, a + 1):
        for z in (0, -L):
            if (x + a) % 9 in (0, 1): s.box(x, 1, z, x, h, z, WOOD); s.set(x, 6, z, GOLD)
            elif 3 <= (x + a) % 9 <= 7: s.box(x, 3, z, x, 5, z, "yellow_stained_glass")
    for z in range(-L, 1):
        for x in (-a, a):
            if (-z) % 9 in (0, 1): s.box(x, 1, z, x, h, z, WOOD)
    # 지붕: 앞뒤로 기운 맞배에 방패. 가운데는 염소 우리가 놓일 만큼 평평하다
    for i in range(9):
        for z in (-L - 2 + i, 2 - i): s.box(-a - 2, h + i, z, a + 2, h + i, z, "dark_oak_planks"); [s.set(x, h + i + 1, z, "yellow_terracotta") for x in range(-a - 2, a + 3) if math.hypot((x + (0 if (i // 4) % 2 else 3)) % 7 - 3, (i % 4) - 1.5) < 2.7]
    for i in range(9): [s.box(x, h + i, -L + max(0, i - 2) + 1, x, h + i, -max(0, i - 2) - 1, PLANK) for x in (-a, a)]
    s.box(-a - 2, h + 9, -L + 7, a + 2, h + 9, -7, "grass_block"); s.walls(-a - 2, h + 10, -L + 7, a + 2, h + 10, -7, "dark_oak_fence"); s.box(a - 6, h + 10, -L + 9, a - 3, h + 12, -L + 12, "hay_block"); s.box(-4, h + 10, -13, -2, h + 10, -13, "water_cauldron[level=3]")
    for x, z in ((-14, -12), (8, -15)): s.box(x, h + 11, z, x + 2, h + 12, z, "white_wool"); s.set(x - 1, h + 12, z, "white_wool"); s.set(x - 1, h + 13, z, "white_wool"); s.set(x, h + 14, z, "bone_block"); s.set(x, h + 10, z, "light_gray_wool"); s.set(x + 2, h + 10, z, "light_gray_wool")
    for x in (-18, -6, 6, 18): [s.box(x, h - 1, z, x, h - 1, z, f"{WOOD}[axis=z]") for z in range(-L + 1, 0)]; [s.set(x, h - 2, z, "lantern[hanging=true]") for z in (-6, -13, -20)]
    for x in (-9, 9):       # 식탁 둘씩, 사이 5칸
        for z in (-10, -17): s.box(x - 7, 2, z, x + 7, 2, z + 1, "stripped_spruce_wood"); [s.set(x + q, 1, z, "spruce_log") for q in (-6, 0, 6)]; [s.set(x + q, 3, z + (q % 2), ("cake", "lantern", "decorated_pot", "candle[candles=2,lit=true]")[(q + 7) // 3 % 4]) for q in range(-6, 7, 3)]; [(s.set(x + q, 1, z - 1, "spruce_stairs[facing=south]"), s.set(x + q, 1, z + 2, "spruce_stairs[facing=north]")) for q in range(-6, 7, 2)]
    s.box(-16, 1, -L + 1, -6, 1, -L + 2, "smooth_stone"); s.set(-14, 2, -L + 1, "smoker[facing=south,lit=true]"); s.set(-11, 2, -L + 1, "barrel[facing=up]"); s.box(3, 1, -L + 1, 7, 1, -L + 4, "cobblestone"); s.set(5, 2, -L + 2, "campfire"); s.box(3, 2, -L + 1, 3, 5, -L + 1, WOOD); s.box(7, 2, -L + 1, 7, 5, -L + 1, WOOD); s.box(3, 5, -L + 2, 7, 5, -L + 2, "iron_chain[axis=x]"); s.box(4, 3, -L + 3, 6, 4, -L + 4, "iron_block") if False else s.set(5, 4, -L + 2, "cauldron")
    s.ball(11, 2, -L + 3, 1.6, "brown_wool"); s.set(11, 2, -L + 5, "pink_terracotta"); s.set(10, 2, -L + 5, "bone_block"); s.set(12, 2, -L + 5, "bone_block")       # 멧돼지 세흐림니르
    s.box(-5, 1, -4, 5, 1, -1, "spruce_planks"); [s.set(x, 2, -3, b) for x, b in ((-4, "note_block"), (-1, "spruce_stairs[facing=south]"), (2, "note_block"), (4, "jukebox"))]
    for x, c in ((-19, "light_gray_wool"), (19, "gray_wool")): s.box(x - 1, 1, -14, x + 1, 1, -11, "red_carpet"); s.ball(x, 2, -13, 1.6, c); s.set(x, 3, -11, c); s.set(x, 4, -11, c)
    s.box(8, 1, 0, 10, 4, 0, "air"); s.place(w, 0, Y + 4, VB - 8, 0)
    w.box(6, Y + 1, VB - 7, 12, Y + 4, VB - 1, WHITE); w.box(8, Y + 5, VB - 8, 10, Y + 8, VB, "air"); w.box(7, Y + 5, VB - 7, 7, Y + 9, VB - 4, PLANK); w.box(11, Y + 5, VB - 7, 11, Y + 9, VB - 4, PLANK); w.box(7, Y + 9, VB - 7, 11, Y + 9, VB - 4, PLANK); w.points["hidden_feast"] = (9, Y + 5, VB - 12)


def worldtree(w):
    """황금 잎의 세계수와 우르드의 샘. 해자처럼 물이 둘러 흐른다."""
    x, z = TREE; y = Y + 4; d = w.dist(x, z) + w.noise(14, 2, 21) * 2; m = (d > 21) & (d < 26); fill(w, m, y, y + 4, "air"); fill(w, m, y - 1, y, "water"); fill(w, m, y - 2, y - 2, "calcite"); w.paint(((d > 20) & (d <= 21)) | ((d >= 26) & (d < 27)), "stone")
    bl.giant_tree(w, x, y, z, h=84, r=46, trunk=8, log="oak_wood", leaf="yellow_poplar_leaves", seed=8, roots=8, root_len=17, levels=3, lamps="lantern[hanging=true]", hang_kind=None)
    a = math.atan2(-72 - z, -98 - x); [w.box(round(x + r * math.cos(a) + q * math.sin(a)), y, round(z + r * math.sin(a) - q * math.cos(a)), round(x + r * math.cos(a) + q * math.sin(a)), y, round(z + r * math.sin(a) - q * math.cos(a)), "smooth_quartz") for r in np.arange(18, 29, .5) for q in np.arange(-2.5, 2.6, .5)]
    for i in range(3): t = a + .8 + i * .5; bl.statue(9, "calcite", TRIM, None).place(w, round(x + 32 * math.cos(t)), w.g(x + 32 * math.cos(t), z + 32 * math.sin(t)), round(z + 32 * math.sin(t)), 3) if False else None
    w.points["world_tree"] = (-97, y + 1, -70)


def watch(w, land):
    """히민뵤르그. 헤임달의 망루와, 거인 석공이 끝내 다 쌓지 못한 성벽."""
    x, z = WATCH; y = Y + 14; w.cyl(x, z, 12, y - 10, y, WHITE); w.cyl(x, z, 12, y, y, TRIM)
    w.cyl(x, z, 6, y + 1, y + 26, WHITE, inner=4); w.cyl(x, z, 6.6, y + 1, y + 2, "stone_bricks", inner=5.6); w.cyl(x, z, 9, y + 26, y + 26, WHITE); w.cyl(x, z, 4, y + 26, y + 26, PLANK); w.cyl(x, z, 9, y + 27, y + 27, "dark_oak_fence", inner=8.2)
    for i in range(8): t = i * math.pi / 4; px, pz = round(x + 7 * math.cos(t)), round(z + 7 * math.sin(t)); w.box(px, y + 27, pz, px, y + 33, pz, WOOD)
    for i in range(11): w.cyl(x, z, 11 - i, y + 33 + i, y + 33 + i, "yellow_terracotta" if i % 3 else GOLD, inner=max(-1, 9.4 - i))
    for sg in (-1, 1): [w.set(x + sg * k, y + 43 + k, z, "stripped_dark_oak_wood") for k in range(6)]
    for q in range(0, 52):       # 안쪽의 나선 계단
        t = q * .30; yy = y + 1 + q / 2
        for r in (1.6, 2.4, 3.2, 3.9):
            for u in (0, .12, .24): w.set(round(x + r * math.cos(t + u)), math.floor(yy), round(z + r * math.sin(t + u)), "smooth_quartz_slab[type=%s]" % ("bottom" if q % 2 == 0 else "top"))
    t0 = 51 * .30
    for a in range(-4, 5):
        for b in range(-4, 5):
            if 1.2 < math.hypot(a, b) < 4.3 and (math.atan2(b, a) - t0 - .3) % 6.283 > 3.9: w.box(x + a, y + 24, z + b, x + a, y + 26, z + b, "air")
    w.box(x, y + 1, z, x, y + 26, z, "quartz_pillar"); w.box(x - 7, y + 1, z + 0, x - 4, y + 4, z + 2, "air"); [w.set(x + 1, q, z, "wall_torch[facing=east]") for q in range(y + 5, y + 25, 6)]
    w.tube([(x + 6, y + 30, z, .7), (x + 10, y + 31, z, 1), (x + 15, y + 34, z, 1.8)], 1, GOLD); w.points["heimdall_watch"] = (x, y + 27, z + 6)
    # 성벽: 동쪽 가장자리. 북쪽은 다 쌓았고 남쪽으로 갈수록 덜 쌓였다
    A = np.degrees(np.arctan2(w.Z + 8, w.X)); r = w.dist(0, -8); wall = land & (np.abs(r - 183) < 2.6) & (A > -62) & (A < 4); hgt = np.clip((-4 - A) * 1.1, 0, 20); step = np.floor(hgt / 2 + w.noise(7, 1, 5) * 1.2) * 2; road_gap = 0
    H = w.H.copy(); m = wall & (step > 0); fill(w, m, H - 2, Y + 8 + step, "stone_bricks"); fill(w, m & (step >= 19), Y + 8 + step, Y + 8 + step, GOLD); m2 = m & (np.abs(r - 183) > 1.6) & (step >= 19) & (np.floor(A * 2) % 2 == 0); fill(w, m2, Y + 9 + step, Y + 10 + step, "stone_bricks")
    for i, a in enumerate((-6, 2, 8, 13)): px, pz = 172 * math.cos(math.radians(a)), -8 + 172 * math.sin(math.radians(a)); g = w.g(px, pz); w.box(round(px) - 2, g, round(pz) - 1, round(px) + 2, g + 2 + i % 2, round(pz) + 2, "stone_bricks")
    px, pz = 168, 14; g = w.g(px, pz); w.box(px - 1, g + 2, pz - 3, px + 1, g + 5, pz + 4, "gray_wool"); w.box(px, g + 5, pz + 5, px, g + 9, pz + 6, "gray_wool"); w.box(px, g + 8, pz + 7, px, g + 9, pz + 9, "gray_wool"); w.box(px, g + 9, pz + 4, px, g + 10, pz + 4, "white_wool"); [w.box(px + a, g + 1, pz + b, px + a, g + 2, pz + b, "gray_wool") for a in (-1, 1) for b in (-3, 4)]; w.box(px, g + 2, pz - 4, px, g + 5, pz - 4, "white_wool")      # 석공의 말 스바딜파리


def forge(w):
    """신화 대장간. 굴뚝 둘과 열린 앞마당."""
    x, z = FORGE; y = Y + 2; w.paint(w.dist(x, z) < 22, ROAD); w.paint(np.abs(w.dist(x, z) - 22) < .7, CURB)
    s, top = ha.longhall(23, 25, 7, PLANK, WOOD, WOOD, "yellow_terracotta", None, "dark_oak_wood", "smooth_stone", WHITE, up=1, step=5, eave=2, over=2, glass="orange_stained_glass", horns=4, front_open=13, ridge_cap=GOLD, base_h=1); disk(s, 0, 15, 1, 3); s.place(w, x - 4, y - 1, z + 0, 3)
    for c in (-8, 8): w.box(x - 26, y, z + c - 2, x - 22, y + 30, z + c + 2, "stone_bricks"); w.box(x - 27, y + 30, z + c - 3, x - 21, y + 30, z + c + 3, TRIM); w.set(x - 24, y + 31, z + c, "campfire[signal_fire=true]"); w.box(x - 22, y + 1, z + c - 1, x - 21, y + 4, z + c + 1, "air"); w.box(x - 23, y + 1, z + c - 1, x - 23, y + 3, z + c + 1, "shroomlight"); w.box(x - 22, y + 1, z + c - 1, x - 22, y + 1, z + c + 1, "magma_block")
    w.box(x - 12, y + 1, z - 1, x - 10, y + 1, z + 1, "polished_deepslate"); w.box(x - 13, y + 2, z, x - 9, y + 2, z, "iron_block"); w.set(x - 11, y + 1, z + 6, "smithing_table"); w.set(x - 11, y + 1, z - 6, "blast_furnace[facing=east,lit=true]")
    for a, c in ((8, -10), (8, 10), (12, 0)): w.set(x + a, y + 1, z + c, "anvil[facing=north]"); w.box(x + a, y, z + c, x + a, y, z + c, "polished_deepslate")
    for c in (-14, 14): w.box(x + 4, y + 1, z + c, x + 16, y + 1, z + c, "dark_oak_fence")
    no.viking_sword(w, x + 16, y + 1, z - 12, L=16, lean=.1, blade=2) if False else None
    w.points["myth_forge"] = (x + 5, y + 1, z)


def temple(w):
    """전직관. 다섯 직업의 석상이 둘러선 흰 돌의 둥근 전당."""
    x, z = TEMPLE; y = Y + 2; w.cyl(x, z, 21, y - 4, y, WHITE); w.cyl(x, z, 21, y + 1, y + 30, "air"); w.cyl(x, z, 19, y, y, ROAD); w.cyl(x, z, 12, y, y, GOLD, inner=11.2); w.cyl(x, z, 4, y, y, "sea_lantern")
    for i in range(12):
        t = i * math.pi / 6 + .26; px, pz = round(x + 18 * math.cos(t)), round(z + 18 * math.sin(t)); w.box(px, y + 1, pz, px, y + 11, pz, WOOD); w.box(px - 1, y + 1, pz - 1, px + 1, y + 2, pz + 1, WHITE); w.box(px - 1, y + 11, pz - 1, px + 1, y + 11, pz + 1, GOLD)
    w.cyl(x, z, 20, y + 12, y + 12, "stripped_dark_oak_wood", inner=17)
    for i in range(12): w.cyl(x, z, 21 - i * 1.3, y + 13 + i, y + 13 + i, "yellow_terracotta" if i % 4 else GOLD, inner=19 - i * 1.3)
    for i, (weapon, c) in enumerate((("sword", "red_concrete"), ("spear", "green_concrete"), ("hammer", "yellow_concrete"), ("spear", "blue_concrete"), ("sword", "purple_concrete"))): t = math.pi + (i - 2) * .62; bl.statue(10, "calcite", c, weapon).place(w, round(x + 13 * math.cos(t)), y, round(z + 13 * math.sin(t)), 3)
    bl.glow(w, x - 14, y + 8, z - 14, x + 14, z + 14, 8, 13); w.points["trial_temple"] = (x + 8, y + 1, z)


def houses(w):
    """동쪽의 창고와 상점. 흰 돌 밑단, 나무 기둥, 금빛 지붕, 넓은 유리창."""
    for (x, z), W_, L_, name, g in ((STORE, 17, 27, "storage", "yellow_stained_glass"), (SHOP, 15, 23, "god_shop", "light_blue_stained_glass")):
        y = Y + (1 if name == "storage" else 0); w.paint(np.maximum(np.abs(w.X - x) - 4, np.abs(w.Z - z)) < 13, ROAD)
        s, top = ha.longhall(W_, L_, 7, WHITE, WOOD, WOOD, "yellow_terracotta", None, "dark_oak_wood", PLANK, WHITE, up=1, step=5, eave=2, over=2, glass=g, horns=4, front_open=5, ridge_cap=GOLD); disk(s, 0, 14, 1, 3)
        for q in range(-5, -L_ + 3, -5):
            for a in (-1, 1): s.set(a * (W_ // 2 - 1), 2, q, "chest[facing=%s]" % ("east" if a < 0 else "west")) if name == "storage" else s.set(a * (W_ // 2 - 2), 2, q, ("barrel[facing=up]", "decorated_pot", "bookshelf")[-q // 5 % 3])
            s.set(0, 8, q, "lantern[hanging=true]"); s.box(-W_ // 2 + 2, 9, q, W_ // 2 - 1, 9, q, f"{WOOD}[axis=x]")
        s.place(w, x - 12, y - 1, z, 1); w.box(x - 14, y, z - 2, x - 12, y, z + 2, "quartz_stairs[facing=east]") if False else None
        [w.set(x - 6, y + 1, z + c, "ender_chest[facing=west]") for c in (-3, 3)] if name == "storage" else None
        w.points[name] = (x - 8, y + 1, z)


def orchard(w):
    """이둔의 황금 사과밭."""
    x, z = ORCH; g = bl.rng(4); ap = [bl.round_tree(i, 6, 3.4, "oak_log", "oak_leaves") for i in range(4)]
    for s in ap:
        for k in [k for k, v in list(s.d.items()) if "leaves" in str(v)]:
            if g.random() < .16: s.d[k] = GOLD
    for i in range(-2, 3):
        for j in range(-2, 3):
            if math.hypot(i, j) < 2.6 and (i or j): px, pz = x + i * 9, z + j * 9; ap[(i + j) % 4].place(w, px, w.g(px, pz) + 1, pz, (i * 3 + j) % 4, only="air")
    for t in np.arange(0, 6.283, .03):
        px, pz = round(x + 25 * math.cos(t)), round(z + 25 * math.sin(t))
        if abs(t - 2.8) < .16: continue
        w.set(px, w.g(px, pz) + 1, pz, "spruce_fence")
    y = w.g(x, z); w.cyl(x, z, 3, y, y, ROAD); w.set(x, y + 1, z, "decorated_pot"); w.points["idun"] = (x - 3, y + 1, z + 1)


def streams(w, land, main):
    """섬의 가장자리에서 떨어지는 물."""
    w.rescan()
    for a in (22, 48, 70, 112, 138, 160, 188, 236, 262, 292, 330):
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a)); r = next((q for q in range(230, 120, -1) if w.g(q * c, -8 + q * s) > 60), None)
        if r is None: continue
        pts = [(q * c + 2.4 * math.sin(q * .16) * -s, -8 + q * s + 2.4 * math.sin(q * .16) * c) for q in range(r - 26, r + 1)]
        for x, z in pts:
            for i in (-1, 0, 1):
                px, pz = round(x - s * i), round(z + c * i); g = w.g(px, pz)
                if g < 60 or w.get(px, g, pz) not in ("grass_block", "stone", "dirt", "andesite", "calcite"): continue
                w.set(px, g, pz, "water"); w.set(px, g - 1, pz, "gravel")
        g = w.g((r - 1) * c, -8 + (r - 1) * s)
        for i in (-1, 0, 1):
            px, pz = round((r + 1.2) * c - s * i), round(-8 + (r + 1.2) * s + c * i)
            for y in range(g, g - 44 - i * 5, -1):
                if w.get(px, y, pz) == "air": w.set(px, y, pz, "water[level=8]")


def isles_deco(w, isles):
    for i, (x, z, r, y, _, _) in enumerate(isles[2:]):
        g = w.g(x, z)
        if g < 60: continue
        if r > 29: bl.giant_tree(w, x, g, z, h=30, r=19, trunk=3, seed=i, roots=6, root_len=9, levels=2, leaf="yellow_poplar_leaves" if i % 2 else "oak_leaves", log="oak_wood")
        else: bl.round_tree(90 + i, 12, 6, "birch_log", "oak_leaves", blobs=7).place(w, x, g + 1, z)


def dress(w, land, main, road, s0):
    X, Z = w.X, w.Z; s = slope(w.H); tops = w.b[np.clip(w.H.astype(int) + 64, 0, 383), np.arange(768)[:, None], np.arange(768)[None]]; gr = tops == B("grass_block")
    far = np.minimum.reduce([road - 4, w.dist(*FOUNT) - 29, w.dist(*RING) - 34, np.maximum(np.abs(X) - 38, np.abs(Z - (VF + VB) / 2 + 8) - 62), w.dist(*TREE) - 32, w.dist(*WATCH) - 18, w.dist(*FORGE) - 30, w.dist(*TEMPLE) - 26, w.dist(*STORE) - 24, w.dist(*SHOP) - 22, w.dist(*ORCH) - 28, w.dist(*GATE) - 26, np.maximum(np.abs(X) - 22, np.abs(Z - 176) - 14), np.abs(X) - np.where(Z > -60, 26, 42), w.dist(*RING) - 50, w.dist(*FOUNT) - 40])
    ok = main & gr & (far > 1) & (s < 1.0) & (w.dist(0, -8) < 190)
    bl.sprinkle(w, [no.fir(i, 9 + i * 2, 3 + i * .25) for i in range(5)], w.scatter(ok & (w.noise(60, 3, 31) > -.1), 17, 1), 1); bl.sprinkle(w, [bl.round_tree(i, 7 + i % 3, 4, "birch_log", "oak_leaves", ry=.8) for i in range(4)], w.scatter(ok, 27, 2), 2); bl.sprinkle(w, [bl.rock(i, 1.8 + i % 3, "stone") for i in range(5)], w.scatter(ok & (far > 2), 24, 3), 3, sink=1)
    w.rescan(); m = land & (road > 3.2); w.grow(m, .26, Mix("short_grass", 9, "oxeye_daisy", .8, "dandelion", .8, "azure_bluet", .8, "allium", .5), ["grass_block"])


def clouds(w):
    g = bl.rng(12)
    for i in range(44):
        a, r = g.random() * 6.283, g.uniform(60, 360); x, z = r * math.cos(a), r * math.sin(a); y = g.uniform(-6, 24) if r < 235 else g.uniform(8, 92)
        for k in range(5): w.ball(x + g.uniform(-16, 16), y + g.uniform(-1.6, 1.6), z + g.uniform(-9, 9), g.uniform(8, 17), g.uniform(2, 4.4), g.uniform(6, 11), "white_stained_glass", only="air", rough=.3, seed=i * 9 + k)
        w.ball(x, y, z, 10, 2.4, 7, "snow_block", only=("white_stained_glass",), rough=.3, seed=i)


SHOTS = [
    ("00_bird", (150, 250, 300), (0, 112, 0), {"fog": 1 / 2600}), ("01_bifrost", (-40, 146, 300), (4, 122, 200), {"biome": "asgard_bifrost"}), ("02_plaza", (26, 142, 124), (-4, 122, 50), {}), ("03_ring", (40, 146, 48), (0, 122, -10), {}),
    ("04_valhalla", (-44, 142, -10), (0, 136, -80), {}), ("05_inside", (3, 135, -61), (0, 130, -140), {"gain": 1.1}), ("06_feast", (18, 131, -156), (-10, 126, -172), {"gain": 1.1}), ("07_west", (-54, 150, 116), (-110, 124, 40), {}),
    ("08_east", (52, 150, 124), (106, 124, 40), {}), ("09_tree", (-52, 150, -20), (-118, 160, -92), {}), ("10_watch", (84, 156, -40), (140, 138, -96), {}), ("11_westdoor", (-54, 134, -84), (-26, 132, -100), {}), ("12_under", (240, 70, 240), (0, 90, 0), {"fog": 1 / 1800}),
]
