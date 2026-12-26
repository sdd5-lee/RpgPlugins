"""요툰헤임. 디자인 v7 53~61쪽. 지름 170칸의 설산을 가운데 두고 북쪽은 늑대 고개, 동쪽은 돌밭, 남쪽은 온천 골짜기, 서쪽은 무너진 산길과 우트가르드다.
토르의 야영지는 산의 북동쪽 기슭이다. 산을 한 바퀴 넘게 도는 길이 정상의 결투장으로 오른다. 좌표는 모두 도착 지점이 (0, 0)이다(plan.At)."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *
from w_niflheim import ice

G, TOP, UY = 90, 166, 102           # 야영지, 결투장, 우트가르드의 높이
PEAK = (-110, 110)
FX, CZ = -295, 110                  # 우트가르드의 앞벽과 가운데 줄. 앞은 동쪽
EMB = (FX + 7, CZ)
WELL, WY = (96, 246), 96            # 미미르의 우물
LEVEL = dict(wolf_pass=96, tiger_valley=80, giant_stones=90, broken_road=102)
RING = [(0, 6), (-30, 5), (-60, 2), (-84, -12), (-105, -28), (-132, -20), (-155, -3), (-185, 14), (-212, 34), (-219, 60), (-229, 86), (-248, 108), (-236, 134), (-219, 160), (-204, 190), (-184, 212), (-160, 219), (-136, 234), (-110, 249), (-84, 236), (-60, 219), (-30, 206), (0, 186), (-2, 160), (10, 138), (29, 115), (18, 90), (4, 66), (1, 36), (0, 10)]
BROOK = [(-168, 172), (-184, 186), (-190, 236), (-186, 262), (-150, 268), (-136, 292), (-96, 300), (-76, 270), (-32, 256), (-6, 270), (20, 300), (30, 400)]


def polar(a, r): return PEAK[0] + r * math.cos(math.radians(a)), PEAK[1] + r * math.sin(math.radians(a))


def build():
    w = World("jotunheim", 768, -64, 320, "jotunheim"); p = Plan("jotunheim"); o = At(w, *ORIGIN["jotunheim"]); X, Z = o.X, o.Z
    n1, n2, n3 = w.noise(140, 4, 1), w.noise(44, 4, 2), w.noise(18, 3, 3); ridge = w.noise(80, 5, 7, ridged=True); fine = w.noise(34, 4, 8, ridged=True)
    R = o.dist(*PEAK); south = smooth(180, 206, Z + n2 * 8) * (1 - smooth(60, 90, X + n2 * 10)); north = smooth(24, -6, Z + n2 * 10) * smooth(-14, -44, X + n2 * 8); west = smooth(-196, -212, X + n3 * 3) * smooth(10, 40, Z)
    H = G + n1 * 3 + n2 * 3 + north * 6 + west * 12 - south * 10
    # 바깥 산과 북쪽 고개의 두 절벽
    rimd = np.maximum.reduce([np.abs(w.X) - 268, np.abs(w.Z) - 226, (-X - 392) * 1.0]) + n2 * 18; far = smooth(0, 60, rimd); H = H + far * (44 + 56 * np.clip(ridge + .25, 0, 1.3) + n2 * 9)
    H = H + smooth(-68, -92, Z + n3 * 7 + n2 * 9) * smooth(10, -20, X) * (26 + 20 * np.clip(fine, 0, 1)) * (1 - far)
    cliff = np.exp(-((Z - 26 - .10 * (X + 110) - n2 * 4) / 8) ** 4) * (smooth(-52, -66, X) * smooth(-178, -164, X)); H = H + cliff * (18 + 9 * fine + n3 * 5)      # 고개와 설산 사이의 바위 줄
    # 설산
    foot = 92 + 17 * np.abs(np.sin(2 * np.arctan2(Z - PEAK[1], X - PEAK[0]))) + n3 * 5 + n2 * 7; cone = np.clip((foot - R) / (foot - 40), 0, 1); H = H + (TOP - G) * cone ** 1.32 + 15 * fine * np.clip(cone * (1 - cone) * 4, 0, 1) - np.where(cone > 0, (H - G) * cone, 0)
    # 산길 옆의 골
    gorge = np.exp(-((X + 203 + n2 * 3) / 7) ** 4) * smooth(46, 58, Z) * smooth(188, 176, Z); H = lerp(H, 74 + n3 * 3, np.clip(gorge * 1.4, 0, 1))
    # 터
    H = flat(w, H, *o.p(0, 0), 24, G, 14, wob=3); H = flat_box(w, H, *o.p(FX - 92, CZ - 54), *o.p(FX + 16, CZ + 52), UY, 12); H = lerp(H, np.maximum(H, 124 + n2 * 8 + n3 * 5), 1 - smooth(44, 62, o.dist(*WELL) + n3 * 4)); H = flat(w, H, *o.p(*WELL), 24, WY, 5)
    H = p.level(w, H, LEVEL, r=11, fall=9)
    R_ = {}
    sp = [(-16, 22), (-34, 36)] + [polar(-45 + 495 * t, 89 - 47 * t ** .92) for t in np.linspace(0, 1, 60)] + [polar(90, 36)]
    for k, pts, ends in (("ring", RING, (G, G)), ("peak", sp, (G, TOP)), ("utgard", [(-240, 128), (-262, 127), (-278, 122), (EMB[0] + 4, CZ + 6)], (None, UY)), ("well", [(4, 182), (30, 196), (52, 214), (70, 232), (82, 246)], (None, WY))):
        c = curve([o.p(*q) for q in pts], 5); H, d = grade(w, H, c, 3.4 if k != "well" else 2.2, 6 if k != "peak" else 5, sigma=12, ends=ends); R_[k] = (c, d)
    H = flat(w, H, *o.p(*PEAK), 38, TOP, 3); road = np.minimum.reduce([v[1] for v in R_.values()]); H = p.level(w, H, LEVEL, r=9, fall=3)
    W = 76; H, bd = dig(w, H, curve([o.p(*q) for q in BROOK]), 5, W - 3, 7); H = np.where(road < 3.6, np.maximum(H, np.where(bd < 14, W + 2, H)), H)
    pools = [(-86, 212, 8), (-136, 214, 7), (-132, 288, 9), (-84, 292, 7), (-38, 240, 8), (-186, 212, 6)]      # 온천
    s = slope(H); snowy = np.clip(cone * 3, 0, 1) + north + far * (Z < 190) * .8 - south > .45 + n3 * .15
    top = layers(w, H, [((south < .5) & (west > .5), "grass_block"), (snowy, "snow_block"), ((bd < 7) & (H < W + 2), "gravel"), (s > 1.2, "stone"), ((s > 1.0) & (s < 2.1 + n2 * .5) & (cone > .28 + n3 * .1), "snow_block")], "grass_block")
    ang = np.arctan2(Z - PEAK[1], X - PEAK[0]); fz = (np.sin(ang * 13 + n2 * 2.5) + n3 * .5 > .72) & (cone > .12) & (cone < .95) & (s > 1.3); top[fz] = B("packed_ice")      # 얼어붙은 폭포
    sub = np.where(fz, B("packed_ice"), np.where(s > 1.1, B("stone"), np.where(snowy, B("snow_block"), B("dirt")))).astype(np.uint16)
    guard = np.minimum.reduce([road, p.near(w) - 8, R - 36 + 200 * (R > 40), o.dist(*WELL) - 20, np.maximum(np.abs(X - FX + 40) - 62, np.abs(Z - CZ) - 56)])
    w.terrain(H, top, sub, Mix("stone", 1), 3, 6 * smooth(.9, 2, s) * smooth(4, 11, guard)); shade_rock(w, "stone", "deepslate", "andesite", 0, 320, 3, 15)
    w.water(W, bd < 24, bottom=W - 10); w.rescan()
    for k, a, b in (("ring", "gravel", "cobblestone"), ("peak", "gravel", "cobblestone"), ("utgard", "polished_andesite", "stone_bricks"), ("well", "gravel", "mossy_cobblestone")): pave(w, R_[k][1], 2.4 if k != "well" else 1.4, a, b, ["grass_block", "snow_block", "stone", "gravel", "andesite", "dirt", "packed_ice", "deepslate"])
    for a, b in (((-190, 208), (-176, 215)),): pass
    p.floor(w, {"wolf_pass": ("andesite", "snow_block"), "tiger_valley": ("moss_block", "stone"), "giant_stones": ("stone", "cobblestone"), "broken_road": ("tuff", "stone")})
    for q in p.of("wolf_pass"): w.walls(q[2] - 5, q[4], q[3] - 5, q[2] + 5, q[4], q[3] + 5, "stone")
    camp(w, o); duel(w, o, sp); utgard(w, o); well(w, o); cliffroad(w, o)
    for x, z, r in pools: spring(w, o, x, z, r)
    w.rescan(); dress(w, o, p, road, bd, south, north, west, R, snowy, pools)
    lamp = Struct(); lamp.box(0, 0, 0, 0, 1, 0, "cobblestone_wall"); lamp.box(0, 2, 0, 0, 3, 0, "spruce_fence"); lamp.set(0, 4, 0, "lantern")
    for k in ("ring", "peak"): lamps(w, R_[k][0], lamp, 27 if k == "ring" else 32, 4.4, skip=lambda a, b: p.busy(a, b) or o.dist(0, 0)[int(b) + w.half, int(a) + w.half] < 24)
    p.sign(w, "wolf_pass", *o.p(-26, 9), 0); p.sign(w, "giant_stones", *o.p(6, 28), 0); p.sign(w, "broken_road", *o.p(-207, 24), 0); p.sign(w, "tiger_valley", *o.p(-8, 198), 0)
    p.finish(w, {k: v - 14 for k, v in LEVEL.items()}, {k: v + 36 for k, v in LEVEL.items()})
    w.set_biome("jotunheim_wolf", north > .5); w.set_biome("jotunheim_tiger", south > .5); w.set_biome("jotunheim_giant", (X > -20) & (Z > 34) & (south < .5)); w.set_biome("jotunheim_pass", X < -200); w.set_biome("jotunheim_peak", (R < 60), 124)
    o.point("arrival", 0, G + 1, 0, 180); o.point("portal_midgard", 14, G + 1, -14); return w


def camp(w, o):
    """토르의 야영지. 염소 두 마리가 끄는 수레와 천막, 스카디의 오두막."""
    y = G; X, Z = o.X, o.Z; w.paint(np.hypot(X, Z) + w.noise(9, 2, 60) * 4 < 15, "coarse_dirt"); bl.portal(7, "stone_bricks", "lime_stained_glass", "sea_lantern", ("미드가르드",), "spruce").place(w, 14 + o.ox, y, -14 + o.oz, 0)
    o.box(-8, y + 1, -8, -8, y + 1, -8, "campfire"); o.walls = None
    for i in range(6): a = i * 1.047; o.set(round(-8 + 4 * math.cos(a)), y + 1, round(-8 + 4 * math.sin(a)), "stripped_spruce_log[axis=%s]" % ("x" if abs(math.sin(a)) > .5 else "z"))
    for i, (a, c, k, col) in enumerate(((-20, -6, 3, "red"), (-14, -20, 0, "white"), (2, -22, 0, "red"))): bl.tent(col, 4, 9).place(w, a + o.ox, o.g(a, c), c + o.oz, k)
    s = bl.house(5, 9, 11, 4, "spruce", "dark_oak", wall="spruce_planks", kind="hunter" if False else "home"); (s[0] if isinstance(s, tuple) else s).place(w, 24 + o.ox, y, 4 + o.oz, 1)
    # 수레: 바퀴 둘, 앞에는 멍에. 탄그리스니르와 탄그뇨스트
    x, z = 12, 12; o.box(x - 2, y + 2, z - 1, x + 2, y + 2, z + 1, "spruce_planks"); o.box(x + 2, y + 3, z - 1, x + 2, y + 4, z + 1, "spruce_planks"); o.box(x - 2, y + 3, z - 1, x + 1, y + 3, z - 1, "spruce_fence"); o.box(x - 2, y + 3, z + 1, x + 1, y + 3, z + 1, "spruce_fence")
    for c in (-2, 2):
        for a, b in ((0, 1), (0, 3), (-1, 2), (1, 2)): o.set(x + a, y + b, z + c, "stripped_oak_log[axis=z]")
        o.set(x, y + 2, z + c, "iron_block")
    o.box(x - 7, y + 2, z, x - 3, y + 2, z, "spruce_fence")
    for c in (-2, 2):
        g = x - 6; o.box(g - 1, y + 2, z + c, g + 2, y + 3, z + c, "white_wool"); o.set(g - 2, y + 3, z + c, "white_wool"); o.set(g - 2, y + 4, z + c, "white_wool"); o.set(g - 1, y + 5, z + c, "stripped_dark_oak_log[axis=x]"); [o.set(g + q, y + 1, z + c, "light_gray_wool") for q in (-1, 2)]
    o.point("thor", -4, y + 1, -6); o.point("skadi", 17, y + 1, 3)


def duel(w, o, path):
    """흐룽그니르의 결투장. 지름 71칸. 세 모서리를 잇는 선은 바닥에 묻혀 있고, 가장자리에는 낮은 돌 한 겹뿐이다."""
    x, z = o.p(*PEAK); y = TOP; X, Z = w.X - x, w.Z - z; r = np.hypot(X, Z)
    m = arena(w, x, y, z, lambda a, c: np.hypot(a, c) / 35.7, "stone_bricks", 60, 6, "stone"); w.paint(m & (r > 34.2), "polished_andesite"); w.paint(m & (np.abs(r - 30) < .6), "polished_andesite")
    ps = [(0, -24), (21, 12), (-21, 12)]
    for a, b in zip(ps, ps[1:] + ps[:1]): d, _ = w.path_dist([(x + a[0], z + a[1]), (x + b[0], z + b[1])]); w.paint(m & (d < 1.1), "polished_diorite")
    for a, c in ps: w.box(x + a - 1, y, z + c - 1, x + a + 1, y, z + c + 1, "chiseled_stone_bricks")
    for a, c in ROOMS["hrungnir"]["plate"]: w.box(x + a - 2, y, z + c - 2, x + a + 2, y, z + c + 2, "waxed_cut_copper"); w.box(x + a - 1, y, z + c - 1, x + a + 1, y, z + c + 1, "waxed_copper_block")
    g = bl.rng(2)
    for i in range(52):
        t = i / 52 * 2 * math.pi
        if abs(t - math.pi / 2) < .16: continue
        h = 1 + (i * 7 % 3); px, pz = x + 37.4 * math.cos(t), z + 37.4 * math.sin(t); w.ball(px, y + .6, pz, 2.2, h + .9, 2.2, "stone", rough=.15, seed=i); q = w.get(round(px), y + h + 1, round(pz)); w.set(round(px), y + h + 2, round(pz), "snow[layers=2]") if q == "stone" else None
    # 북쪽 가장자리의 심장 제단: 세 모서리의 돌 심장
    w.box(x - 3, y + 1, z - 34, x + 3, y + 1, z - 32, "polished_andesite"); w.box(x - 1, y + 2, z - 34, x + 1, y + 2, z - 33, "stone_bricks"); w.box(x - 1, y + 3, z - 34, x + 1, y + 3, z - 34, "red_nether_bricks"); w.set(x, y + 4, z - 34, "red_nether_bricks")
    mark(w, x, y, z, "hrungnir", "hrungnir")
    for i in range(3): w.points[f"heart_corner_{i + 1}"] = w.points.pop(f"hrungnir_heart_{i + 1}"); w.points[f"quake_plate_{i + 1}"] = w.points.pop(f"hrungnir_plate_{i + 1}")
    w.points["duel_ring"] = (x, y + 1, z + 34)


def utgard(w, o):
    """우트가르드. 폭 101, 깊이 91, 성벽 32칸, 큰 집의 용마루 47칸. a는 앞벽을 따라, b는 안쪽으로 잰 거리."""
    y = UY; A, D = o.Z - CZ, FX - o.X; S, Q, T, L = "stone_bricks", "polished_andesite", "deepslate_tiles", "spruce_log"
    q = lambda a0, y0, b0, a1, y1, b1, blk, only=None: o.box(FX - b0, y + y0, CZ + a0, FX - b1, y + y1, CZ + a1, blk, only)
    put = lambda a, h, b, blk: o.set(FX - b, y + h, CZ + a, blk)
    foot = (np.abs(A) <= 50) & (D >= 0) & (D <= 90); e = np.minimum(50 - np.abs(A), np.minimum(D, 90 - D))
    fill(w, foot, y - 12, y - 1, "stone", only="air"); fill(w, foot, y, y, S); fill(w, foot, y + 1, y + 60, "air")
    # 바깥벽과 그 안쪽을 두른 회랑
    fill(w, foot & (e < 4), y + 1, y + 28, S); fill(w, foot & (e < 1), y + 1, y + 3, Q); fill(w, foot & (e < 1), y + 24, y + 24, Q); fill(w, foot & (e < 4), y + 29, y + 29, Q)
    fill(w, foot & (e < 1) & ((np.floor(A + D) % 6) < 3), y + 30, y + 32, S); fill(w, foot & (e < 1), y + 30, y + 30, S)
    fill(w, foot & (e >= 3) & (e <= 14), y + 26 - np.floor(e * .5), y + 27 - np.floor(e * .5), T)      # 회랑의 지붕은 안뜰 쪽으로 기운다
    fill(w, foot & (e == 14), y + 18, y + 19, "stripped_spruce_wood")
    post = foot & (e >= 12) & (e < 14) & ((np.floor(np.abs(A)) % 9 < 2) & (np.abs(A) < 38) | (np.floor(D) % 9 < 2) & (np.abs(A) >= 36)); fill(w, post, y + 1, y + 20, L); fill(w, post, y + 1, y + 2, Q)
    for sg in (-1, 1):
        for b in range(12, 84, 12): put(sg * 41, 14, b, "lantern[hanging=true]"); q(sg * 41, 15, b, sg * 41, 20, b, "iron_chain")
    # 창 5x8칸: 세 면에 줄지어
    def window(face, c):
        for h in range(10, 18):
            for i in range(-3, 4):
                for d in range(4):
                    a, b = {"f": (c + i, d), "n": (-50 + d, c + i), "s": (50 - d, c + i), "b": (c + i, 90 - d)}[face]; fr = abs(i) == 3
                    if fr: put(a, h, b, "stripped_spruce_wood") if d == 0 else None
                    else: put(a, h, b, "orange_stained_glass" if d == 1 and i else "stripped_spruce_wood" if d == 1 else "air" if d == 0 else "ochre_froglight" if d == 2 else S)
        for i in range(-3, 4):
            a, b = {"f": (c + i, 0), "n": (-50, c + i), "s": (50, c + i), "b": (c + i, 90)}[face]; put(a, 18, b, "stripped_spruce_wood"); put(a, 9, b, Q)
    for c in (-30, 30): window("f", c)
    for c in (23, 37, 51, 65): window("n", c); window("s", c)
    for c in (-30, -16, 16, 30): window("b", c)
    for c in range(16, 76, 14):        # 비스듬한 버팀벽
        for k in range(4): [q(sg * (51 + k), 0 - 8, c - 1, sg * (51 + k), 15 - k * 4, c + 1, S) for sg in (-1, 1) if sg < 0 or c > 14]
    # 네 모서리의 탑과 문탑
    def tower(a0, a1, b0, b1, h):
        q(a0, -8, b0, a1, h, b1, S)
        for a, b in ((a0, b0), (a0, b1), (a1, b0), (a1, b1)): q(a, -8, b, a, h, b, Q)
        for hh in (h - 6, h): q(a0, hh, b0, a1, hh, b1, Q)
        for a in range(a0, a1 + 1):
            for b in range(b0, b1 + 1):
                if a in (a0, a1) or b in (b0, b1): put(a, h + 1, b, S); q(a, h + 2, b, a, h + 3, b, S) if (a + b) % 4 < 2 else None
        put((a0 + a1) // 2, h + 1, (b0 + b1) // 2, "campfire")
    for sg in (-1, 1):
        tower(*sorted((sg * 50, sg * 39)), 0, 11, 38); tower(*sorted((sg * 50, sg * 39)), 79, 90, 38); tower(*sorted((sg * 9, sg * 20)), 0, 13, 40)
        for b0, d in ((0, 0),):      # 문탑의 창과 마름모 매듭
            for i in (-3, 0, 3): q(sg * 14 + i, 30, 0, sg * 14 + i + (0), 35, 0, "ochre_froglight")
            for i in range(-4, 5):
                for j in range(-4, 5):
                    if abs(i) + abs(j) in (4, 2) or (abs(i) == abs(j) == 1): put(sg * 14 + i, 23 + j, -1 + 1, "polished_diorite")
    # 문: 폭 15, 높이 20. 두 칸씩 사이를 둔 쇠창살 다섯
    q(-7, 1, 0, 7, 20, 14, "air"); q(-8, 1, 0, -8, 21, 13, "stripped_spruce_wood"); q(8, 1, 0, 8, 21, 13, "stripped_spruce_wood"); q(-8, 21, 0, 8, 22, 13, "stripped_spruce_wood"); q(-8, 23, 0, 8, 28, 13, S); q(-8, 23, 0, 8, 28, 0, "spruce_planks")
    for a in (-6, -3, 0, 3, 6): q(a, 1, 1, a, 20, 1, "iron_block")
    for h in (7, 14): q(-7, h, 1, 7, h, 1, "polished_deepslate")
    for i in range(0, 11):
        q(-(10 - i), 28 + i, 1, 10 - i, 28 + i, 13, "spruce_planks"); [q(sg * (11 - i), 28 + i, -2, sg * (11 - i), 29 + i, 15, T) for sg in (-1, 1)]; [q(sg * (11 - i), 28 + i, -3, sg * (11 - i), 29 + i, -3, "stripped_spruce_wood") for sg in (-1, 1)]
    q(0, 39, -2, 0, 39, 15, Q); q(0, 28, 0, 0, 38, 0, L)
    for i in range(-4, 5):
        for j in range(-4, 5):
            if abs(i) + abs(j) in (4, 2): put(i, 32 + j, 0, "polished_diorite")
    q(-7, 0, -1, 7, 0, 14, Q)
    # 안뜰의 바닥: 마름모 네 겹
    yard = foot & (e > 14) & (D < 50); rh = np.abs(A) + np.abs(D - 32); fill(w, yard, y, y, Q)
    for k in (6, 12, 18, 24, 30): fill(w, yard & (np.abs(rh - k) < 1), y, y, S)
    # 거인의 가구: 의자는 8칸, 탁자는 10칸
    def chair(a, b, d):
        q(a - 2, 4, b - 2, a + 2, 4, b + 2, "spruce_planks"); [q(a + i, 1, b + j, a + i, 3, b + j, L) for i in (-2, 2) for j in (-2, 2)]; q(a + d * 2, 5, b - 2, a + d * 2, 8, b + 2, "spruce_planks"); q(a + d * 2, 8, b - 2, a + d * 2, 8, b + 2, "stripped_spruce_wood")
    q(18, 10, 24, 28, 10, 40, "spruce_planks"); [q(a, 1, b, a + 1, 9, b + 1, L) for a in (19, 26) for b in (25, 38)]; [q(a, 9, 24, a, 9, 40, "stripped_spruce_log[axis=x]") for a in (18, 28)]
    chair(14, 32, -1); chair(32, 32, 1); q(22, 11, 30, 24, 13, 32, "stripped_oak_wood"); q(23, 13, 31, 23, 13, 31, "white_wool"); q(20, 11, 36, 21, 11, 37, "bone_block")
    for a, b in ((-24, 26), (-27, 30), (-22, 31)): q(a, 1, b, a + 2, 4, b + 2, "barrel[facing=up]")      # 거인의 술통
    # 거인 계단 세 단과, 옆의 보통 계단
    for k in range(3): q(-25, 1, 51 + k * 4, 25, 3 + k * 3, 62, S); q(-25, 3 + k * 3, 51 + k * 4, 25, 3 + k * 3, 51 + k * 4, Q)
    for sg in (-1, 1):
        for i in range(9): q(sg * 15, 1, 50 + i, sg * 19, 9, 50 + i, "air"); q(sg * 15, 1, 50 + i, sg * 19, i, 50 + i, S) if i else None; q(sg * 15, i + 1, 50 + i, sg * 19, i + 1, 50 + i, "stone_brick_stairs[facing=west]")
        for i in range(9): [q(sg * a, 1, 50 + i, sg * a, i + 2, 50 + i, Q) for a in (14, 20)]
    # 우트가르다 로키의 큰 집
    q(-25, 1, 62, 25, 9, 90, S); q(-25, 10, 62, 25, 47, 90, "air")
    for a in (-25, 25): q(a, 10, 62, a, 28, 90, S); [q(a, 10, b, a, 28, b, L) for b in range(62, 91, 7)]
    q(-25, 10, 62, 25, 28, 62, S); q(-25, 10, 90, 25, 28, 90, S)
    for a in range(-28, 29):
        h = 28 + round((25 - abs(a)) * .74)
        if abs(a) <= 25: q(a, 28, 62, a, h, 62, "spruce_planks"); q(a, 28, 90, a, h, 90, "spruce_planks")
        q(a, h, 60, a, h + 1, 91, T); q(a, h, 59, a, h + 1, 59, "stripped_spruce_wood")
    q(-1, 47, 60, 1, 47, 91, Q); [q(sg * i, 46 + i, 59, sg * i, 47 + i, 59, "stripped_spruce_wood") for sg in (-1, 1) for i in range(1, 5)]
    for a in range(-24, 25, 8): q(a, 10, 61, a, 28 + round((25 - abs(a)) * .74) - 1, 61, L)
    q(-26, 28, 61, 26, 28, 61, "spruce_log[axis=z]"); q(-7, 10, 61, 7, 24, 62, "air"); q(-8, 10, 61, -8, 25, 61, "stripped_spruce_wood"); q(8, 10, 61, 8, 25, 61, "stripped_spruce_wood"); q(-8, 25, 61, 8, 25, 61, "stripped_spruce_wood")
    for a in (-4, 0, 4): q(a - 1, 31, 62, a + 1, 40 - abs(a), 62, "orange_stained_glass"); q(a - 1, 31, 63, a + 1, 40 - abs(a), 63, "ochre_froglight")
    for b in range(66, 90, 7): q(-24, 28, b, 24, 28, b, "spruce_log[axis=z]"); [q(a, 22, b, a, 27, b, "iron_chain") or put(a, 21, b, "lantern[hanging=true]") for a in (-14, 0, 14)]
    q(-8, 10, 84, 8, 11, 89, Q); q(-5, 12, 85, 5, 17, 89, S); q(-5, 18, 88, 5, 26, 89, S); [q(sg * 6, 12, 84, sg * 7, 21, 89, S) for sg in (-1, 1)]; q(-4, 18, 85, 4, 18, 87, "gray_wool")
    q(-3, 9, 70, 3, 9, 78, "cobblestone"); [put(a, 10, b, "campfire") for a in (-1, 1) for b in (72, 74, 76)]
    # 회색 고양이. 들어 올릴 수 없다
    c = lambda a, h, b, ra, rh_, rb, k="light_gray_wool": o.ball(FX - b, y + h, CZ + a, rb, rh_, ra, k)
    c(17, 13, 76, 4, 3.4, 7); c(17, 16, 68, 3, 2.8, 3); [q(a, 19, 68, a, 20, 68, "gray_wool") for a in (15, 19)]; q(16, 16, 65, 16, 16, 65, "lime_wool"); q(18, 16, 65, 18, 16, 65, "lime_wool"); q(12, 10, 72, 13, 10, 84, "gray_wool"); [q(14, 14, b, 20, 16, b, "gray_wool", only=["light_gray_wool"]) for b in (73, 76, 79)]
    # 바다에 이어진 뿔잔
    o.tube([(FX - 70, y + 11, CZ - 19, 2.6), (FX - 75, y + 12, CZ - 20, 2), (FX - 80, y + 14, CZ - 19, 1.4), (FX - 83, y + 17, CZ - 18, .7)], 2, "bone_block"); o.box(FX - 68, y + 9 + 1, CZ - 21, FX - 68, y + 13, CZ - 17, "gold_block"); o.box(FX - 68, y + 11, CZ - 20, FX - 68, y + 12, CZ - 18, "water") if False else None
    bl.glow(w, o.ox + FX - 88, y + 16, o.oz + CZ - 22, o.ox + FX - 64, o.oz + CZ + 22, 8, 12); bl.glow(w, o.ox + FX - 86, y + 8, o.oz + CZ - 46, o.ox + FX - 6, o.oz + CZ + 46, 10, 11)
    # 문 앞의 불씨
    ex, ez = EMB; m = (np.hypot(o.X - ex, A) < 11.5) & (o.X > FX); w.paint(m, Q); w.paint(rim(m, 1), S); altar(w, ex + o.ox, y, ez + o.oz, S, Q, "stone_brick_stairs", "campfire"); o.point("ember_jotunheim", ex + 4, y + 1, ez); o.point("utgard", FX - 6, y + 1, CZ - 1)
    for sg in (-1, 1): q(sg * 10, -2, -3, sg * 11, 3, -2, S); put(sg * 10, 4, -3, "campfire")


def spring(w, o, x, z, r):
    """김이 오르는 온천. 둥근 돌 테두리 안에 맑은 물."""
    y = o.g(x, z); d = np.hypot(o.X - x, o.Z - z) + w.noise(9, 2, 71) * 1.6
    w.paint(d < r + 1.6, "stone"); m = d < r; H = w.H
    fill(w, d < r + 1.6, y - 4, y - 4, "calcite"); fill(w, (d < r + 1.6) & (d >= r - .2), y - 3, y, "stone"); fill(w, m, y - 3, y - 1, "water"); fill(w, m, y, y + 4, "air"); fill(w, (d < r + 1.6) & (d >= r), y + 1, y + 5, "air"); w.H[m] = y - 4
    for i in range(3): a = i * 2.1 + x; px, pz = round(x + (r + 2.4) * math.cos(a)), round(z + (r + 2.4) * math.sin(a)); g = max(y, o.g(px, pz)); o.box(px, g - 1, pz, px, g, pz, "cobblestone"); o.set(px, g, pz, "campfire[signal_fire=true]"); [o.set(px + u, g + 1, pz + v, "cobblestone") for u, v in ((1, 0), (-1, 0), (0, 1), (0, -1))]


def well(w, o):
    """히든: 미미르의 우물. 기둥 바위에 둘러싸인 마당, 세계수의 뿌리 아래 우물, 물속의 눈 하나, 뿔잔."""
    x, z = WELL; y = WY; X, Z = o.X - x, o.Z - z; r = np.hypot(X, Z); m = r < 21; fill(w, m, y - 2, y, "stone_bricks"); fill(w, m, y + 1, y + 14, "air"); w.H[m] = y
    for k in (9, 13, 17): w.paint(m & (np.abs(r - k) < .6), "polished_andesite")
    g = bl.rng(12)
    for i in range(30):         # 네모난 돌기둥이 둘러섰다
        t = i / 30 * 6.283
        if math.cos(t - 3.14) > .955: continue
        for k in range(3): a = 22.5 + k * 3; px, pz = round(x + a * math.cos(t)), round(z + a * math.sin(t)); h = int(5 + k * 5 + g.integers(0, 5)); o.box(px - 1, y - 3, pz - 1, px + 1, y + h, pz + 1, "stone" if (i + k) % 3 else "andesite"); o.box(px - 1, y + h + 1, pz - 1, px + 1, y + h + 1, pz + 1, "snow_block" if k else "moss_carpet")
    cz = z - 13; c = np.hypot(X, Z + 13); fill(w, c < 6.6, y + 1, y + 2, "stone_bricks"); fill(w, c < 5.4, y - 6, y + 2, "water"); fill(w, (c < 6.6) & (c >= 5.4), y - 7, y, "prismarine_bricks"); fill(w, c < 5.4, y - 7, y - 7, "dark_prismarine")
    # 바닥의 눈 하나: 석영 눈동자 둘레와 바다 랜턴
    eye = np.abs(Z + 13) * 1.9 + np.abs(X) * .95 + .02 * X ** 2; fill(w, (c < 5.4) & (eye < 4.8), y - 7, y - 7, "quartz_block"); fill(w, (c < 5.4) & (np.hypot(X, Z + 13) < 1.5), y - 7, y - 7, "sea_lantern")
    for k in range(3):       # 물결
        for t in np.linspace(-1.1, 1.1, 60): q = 9 + k * 2 + .7 * math.sin(t * 14); o.set(round(x + q * math.sin(t)), y, round(cz + q * math.cos(t)), "dark_prismarine")
    o.tube([(x - 24, y + 1, z - 15, 3.4), (x - 15, y + 8, z - 17, 3), (x - 5, y + 13, z - 17, 3), (x + 6, y + 13, z - 17, 3), (x + 15, y + 7, z - 16, 2.8), (x + 20, y - 1, z - 10, 2.2)], 3, "oak_wood", rough=.15, seed=3); o.tube([(x + 13, y + 9, z - 17, 1.8), (x + 13, y + 3, z - 11, 1.4), (x + 11, y - 1, z - 7, 1)], 1, "oak_wood"); o.tube([(x - 13, y + 9, z - 17, 1.8), (x - 13, y + 3, z - 12, 1.4), (x - 11, y - 1, z - 7, 1)], 1, "oak_wood")
    o.shape(x - 24, y + 4, z - 22, x + 22, y + 19, z - 8, lambda a, b, d: True, "moss_block", only=None) if False else None
    o.tube([(x + 4.5, y + 3, cz + 5, .7), (x + 2, y + 3, cz + 6, 1), (x - 1, y + 3.4, cz + 6, 1.3), (x - 3, y + 4, cz + 6, 1.5)], 1, "bone_block"); o.box(x - 4, y + 3, cz + 5, x - 4, y + 5, cz + 7, "gold_block"); fill(w, m & (r < 4), y + 1, y + 1, "air")
    bl.glow(w, o.ox + x - 18, y + 5, o.oz + z - 8, o.ox + x + 18, o.oz + z + 18, 9, 11); o.point("mimir_well", x, y + 1, z)


def cliffroad(w, o):
    """골짜기 쪽 가장자리의 두 칸 높이 방지턱과, 무너진 옛 길의 벽."""
    for z in range(48, 188):
        x = next((q for q in range(-216, -196) if o.g(q, z) < 96), None)
        if x is None or (z // 9) % 6 == 5 and False: continue
        y = o.g(x - 1, z); o.box(x - 1, y + 1, z, x - 1, y + 2, z, "cobblestone"); o.set(x - 1, y + 3, z, "lantern") if z % 18 == 0 else None
    for i, (x, z, h) in enumerate(((-300, 44, 9), (-288, 38, 6), (-262, 78, 8), (-246, 60 - 24, 7), (-262, 142, 7), (-248, 182, 9), (-270, 188, 6), (-306, 188, 8))):
        y = o.g(x, z); o.box(x - 2, y - 2, z - 2, x + 2, y + h, z + 2, "tuff_bricks"); o.box(x - 3, y - 2, z - 3, x + 3, y + 1, z + 3, "polished_tuff"); o.ball(x + 2, y + h, z + 1, 3, 3, 3, "air", rough=.3, seed=i); o.box(x + 4, y, z + 2, x + 9, y + 2, z + 4, "tuff_bricks") if i % 2 else None


def dress(w, o, p, road, bd, south, north, west, R, snowy, pools):
    X, Z = o.X, o.Z; s = slope(w.H); edge = np.maximum(np.abs(w.X), np.abs(w.Z)) < 370
    near = np.minimum.reduce([road, p.near(w) - 9.5, bd - 4, o.dist(0, 0) - 30, R - 44, o.dist(*WELL) - 34, np.maximum(np.abs(X - FX + 42) - 62, np.abs(Z - CZ) - 58)] + [o.dist(a, c) - r - 4 for a, c, r in pools] + [np.maximum(np.abs(X - EMB[0] - 12) - 26, np.abs(Z - CZ) - 24)])
    ok = (near > 4) & (s < 1.15) & edge; topb = w.b[np.clip(w.H.astype(int) - w.ymin, 0, w.b.shape[0] - 1), np.arange(w.n)[:, None], np.arange(w.n)[None]]; gr = topb == B("grass_block"); sn = topb == B("snow_block"); n = w.noise(40, 3, 41); east = (X > -20) & (south < .5) & (Z > 30)
    firs = [no.fir(i, 11 + i * 2, 3.4 + i * .25) for i in range(6)]; white = [no.fir(20 + i, 10 + i * 2, 3.2 + i * .25, snow=True) for i in range(6)]
    out = (R > 125) & (np.maximum.reduce([np.abs(w.X) - 250, np.abs(w.Z) - 205]) > -20)
    bl.sprinkle(w, white, w.scatter(ok & sn & (w.H < 190) & ~(R < 80), np.where(out, 9, 13), 1), 1)
    bl.sprinkle(w, firs, w.scatter(ok & gr & (south < .4) & ((n > -.05) | out), np.where(out, 9, np.where(east, 24, 15)), 2), 2)
    # 북쪽: 절벽 아래의 뼈 무더기
    for i, (x, z) in enumerate(((-36, -36), (-78, -66), (-132, -62), (-174, -46), (-80, 14), (-128, 4), (-178, -4), (-34, 18))):
        if o.w.H is None or near[z + o.oz + w.half, x + o.ox + w.half] < 1: continue
        y = o.g(x, z)
        for k in range(5): no.rib(w, x + o.ox + k * 2 - 4, o.g(x + k * 2 - 4, z), z + o.oz, 5 + (k == 2), 0, 1 if i % 2 else -1, block="bone_block")
        o.ball(x + 7, o.g(x + 7, z) + 1, z + 2, 2.4, 1.8, 2, "bone_block")
    # 동쪽: 거인이 던진 바위와 기둥 바위
    bl.sprinkle(w, [ice(60 + i, 7, 9 + i * 2, "stone", "andesite", False) for i in range(5)], w.scatter(ok & east & (near > 6) & (n > .0), 21, 3), 3)
    bl.sprinkle(w, [bl.rock(i, 3 + i % 4, "stone") for i in range(6)], w.scatter(ok & east & (near > 7), 26, 4), 4, sink=1)
    bl.sprinkle(w, [ice(70 + i, 6, 8 + i * 2, "stone", "andesite", True) for i in range(4)], w.scatter(ok & (north > .5) & (near > 6), 28, 5), 5)
    # 산비탈의 얼음 기둥
    bl.sprinkle(w, [ice(80 + i, 6, 7 + i * 2) for i in range(4)], w.scatter((road > 6) & (R > 46) & (R < 92) & (w.H > 104) & (s < 2.4), 17, 6), 6)
    # 남쪽: 대나무 숲. 온천과 개울, 자리를 비운다
    g = bl.rng(6)
    for x, z in w.scatter(ok & gr & (south > .55) & (n > .02) & (near > 4) & (w.H < 100), 2.7, 7):
        y = w.g(x, z); h = int(g.uniform(9, 15)); w.box(x, y + 1, z, x, y + h - 4, z, "bamboo[age=1,leaves=none,stage=1]"); w.box(x, y + h - 3, z, x, y + h - 2, z, "bamboo[age=1,leaves=small,stage=1]"); w.box(x, y + h - 1, z, x, y + h, z, "bamboo[age=1,leaves=large,stage=1]")
    bl.sprinkle(w, [bl.rock(20 + i, 1.8 + i % 3, "stone") for i in range(5)], w.scatter(ok & (south > .4) & (n <= .02), 20, 8), 8, sink=1)
    # 폐허가 된 산길: 넘어진 기둥
    for i, (x, z) in enumerate(w.scatter(ok & (west > .5) & (near > 6), 30, 9)): y = w.g(x, z); w.tube([(x - 4, y + 1.4, z), (x + 4, y + 1.2, z + (i % 3 - 1) * 2)], 1.6, "tuff_bricks"); w.box(x + 6, y, z + 1, x + 8, y + 2, z + 3, "tuff_bricks")
    w.rescan(); m = (road > 2.6) & (p.near(w) > 4.6)
    w.grow(m & (south > .3), .30, Mix("short_grass", 8, "fern", 3, "azure_bluet", .5), ["grass_block"]); w.grow(m & (south <= .3), .16, Mix("short_grass", 8, "fern", 3), ["grass_block"]); w.grow(m & (p.near(w) > 9) & (road > 4), .3, Mix("snow[layers=1]", 3, "snow[layers=2]", 2), ["snow_block"])


SHOTS = [
    ("00_bird", (230, 230, 200), (20, 90, -10), {"fog": 1 / 2600}), ("01_camp", (188, 108, -84), (150, 92, -118), {}), ("02_wolf", (126, 116, -98), (40, 96, -146), {"biome": "jotunheim_wolf"}), ("03_stones", (150, 116, -70), (200, 90, 10), {"biome": "jotunheim_giant"}),
    ("04_tiger", (130, 104, 92), (30, 80, 150), {"biome": "jotunheim_tiger"}), ("05_road", (-34, 126, -60), (-100, 100, 10), {"biome": "jotunheim_pass"}), ("06_utgard", (-78, 126, 34), (-160, 114, -2), {"biome": "jotunheim_pass"}), ("07_yard", (-146, 112, 0), (-200, 116, 0), {"biome": "jotunheim_pass"}),
    ("08_hall", (-200, 118, -10), (-222, 118, 8), {"gain": 1.2}), ("09_duel", (50, 196, 58), (50, 170, -6), {"biome": "jotunheim_peak"}), ("10_well", (256, 112, 158), (256, 98, 122), {}), ("11_mountain", (190, 130, -130), (50, 120, 0), {}),
]
