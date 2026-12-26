"""니플헤임. 디자인 v7 37~44쪽. 남쪽은 얼어붙은 바다와 등대, 동쪽 절벽에서는 세계수의 뿌리 한 줄기가 샘으로 내려온다.
안개 들판, 얼음 묘지, 엘리바가르 강가를 지나 북쪽 끝에 헬로 가는 끊긴 다리가 있다. 거인의 무덤은 서쪽 산속, 뿌리굴은 샘 아래에 숨어 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *
from caves import *

SEA, SHORE = 64, 68
LIGHT = (22, 214)
SPRING, SY = (110, 30), 76
TOMB, TY = (-110, -95), 78
ROOTC, RY = (134, 34), 36
BRZ = -150


def build():
    w = World("niflheim", 768, -64, 320, "niflheim"); p = Plan("niflheim"); X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(120, 4, 1), w.noise(42, 4, 2), w.noise(18, 3, 3); ridge = w.noise(80, 5, 7, ridged=True)
    H = 73 + n1 * 2.5 + n2 * 2 + smooth(70, -40, Z) * 2
    # 산: 서쪽은 무덤을 품고, 동쪽은 뿌리가 내려오는 절벽
    west = smooth(-112, -152, X + n2 * 16 + 26 * np.exp(-((Z + 95) / 60) ** 2) * -1); east = smooth(150, 176, X + n2 * 12); north = smooth(-216, -250, Z + n2 * 14)
    H = H + np.maximum.reduce([west, east, north]) * (46 + 52 * np.clip(ridge + .25, 0, 1.3) + n2 * 8)
    H = lerp(H, 122 + n2 * 10 + ridge * 16, 1 - smooth(44, 66, np.maximum(np.abs(X - TOMB[0]) * 1.05, np.abs(Z - TOMB[1] + 6)) + n3 * 5))
    coast = Z - 214 + n2 * 14 + 12 * np.cos(X / 34); bay = smooth(-20, 6, coast) * (1 - smooth(18, 34, 40 - w.dist(*LIGHT) + 20)); H = lerp(H, SEA - 6 + n2 * 2, smooth(-10, 8, coast)); H = np.where((coast > -30), lerp(H, np.minimum(H, SHORE + n3), smooth(-30, -12, coast)), H)
    # 북쪽의 깊은 골
    gulf = np.exp(-((Z + 190 + n2 * 8) / 20) ** 4); H = lerp(H, 8 + n2 * 6, smooth(.2, .8, gulf))
    # 터
    H = flat(w, H, *LIGHT, 20, SHORE + 2, 10); H = flat_box(w, H, -34, 172, 34, 204, SHORE + 1, 12); H = flat(w, H, *SPRING, 16, SY, 14)
    H = flat_box(w, H, -10, BRZ - 6, 10, BRZ + 14, 76, 12); H = np.where(Z < BRZ - 22, H, H)
    H = p.level(w, H, None, r=11, fall=9, least=71)
    arm1 = curve([(126, -10), (110, -20), (92, -28), (50, -34), (0, -44), (-46, -46), (-60, -66), (-56, -126), (-64, -160), (-60, -186)]); arm2 = curve([(52, -34), (50, -70), (45, -104), (22, -121), (-20, -124), (-56, -128)])
    W = 67                      # 강의 물 높이
    H, r1 = dig(w, H, arm1, 7, W - 4, 6); H, r2 = dig(w, H, arm2, 6, W - 4, 6); rv = np.minimum(r1, r2)
    R = {}
    for k, pts, ends in (("main", [(0, 188), (-14, 165), (-22, 140), (-28, 104), (-24, 78), (-10, 60), (-8, 32), (-14, 6), (-20, -14), (-12, -34), (-6, -56), (-2, -90), (0, -120), (0, BRZ + 8)], (SHORE + 1, 76)),
                         ("mist", [(-4, 176), (22, 160), (32, 134), (30, 98), (12, 70), (-8, 56)], (None, None)), ("spring", [(-8, 28), (6, 14), (30, 17), (60, 22), (84, 28), (96, 30)], (None, SY)),
                         ("bank", [(-6, -58), (14, -58), (34, -58), (52, -60), (55, -84), (57, -104)], (None, None)), ("tomb", [(-18, -20), (-40, -28), (-72, -28), (-98, -28), (-110, -36), (-110, -48)], (None, TY))):
        c = curve(pts); keep = H; H, d = grade(w, H, c, 3.4, 7, ends=ends, least=71); H = np.where(rv < 5, np.minimum(H, W - 4 + np.maximum(0, rv - 3)), H); R[k] = (c, d)
    road = np.minimum.reduce([v[1] for v in R.values()]); H = p.level(w, H, None, r=9, fall=3, least=71)
    H = flat(w, H, *SPRING, 14, SY, 7)
    s = slope(H)
    top = layers(w, H, [(H < SEA + 1, "gravel"), ((coast > -14) & (H < SHORE + 1.6), "gravel"), (s > 1.3, "stone"), (rv < 6, "gravel")], "snow_block")
    sub = np.where(s > 1.1, B("stone"), B("snow_block")).astype(np.uint16)
    guard = np.minimum.reduce([road, p.near(w) - 7, w.dist(*SPRING) - 14, w.dist(*LIGHT) - 18])
    w.terrain(H, top, sub, Mix("stone", 1), 3, 6 * smooth(.9, 2, s) * smooth(4, 11, guard)); shade_rock(w, "stone", "deepslate", "andesite", 0, 300, 3, 15)
    # 얼어붙은 바다: 얼음판과 갈라진 물길
    crack = np.abs(w.noise(46, 4, 31)); sea = (coast > -12) | (Z > 232); w.water(SEA, sea, bottom=40); w.rescan()
    j, i = np.nonzero(sea & (w.b[SEA - w.ymin] == B("water")) & (crack > .07)); w.b[SEA - w.ymin, j, i] = B("packed_ice"); w.b[SEA - 1 - w.ymin, j, i] = B("packed_ice")
    j, i = np.nonzero(sea & (w.b[SEA - w.ymin] == B("packed_ice")) & (crack < .10)); w.b[SEA - w.ymin, j, i] = B("blue_ice")
    j, i = np.nonzero(sea & (w.b[SEA - w.ymin] == B("packed_ice")) & (w.noise(26, 3, 33) > .18)); w.b[SEA - w.ymin, j, i] = B("snow_block")
    w.water(W, (rv < 12) & (Z > -182), bottom=W - 6); w.rescan()
    w.set_biome("niflheim_grave", (Z < 68) & (Z > -38) & (X < 92) & (X > -80)); w.set_biome("niflheim_river", (Z <= -38) & (Z > -240) | (X >= 92) & (Z < 90))
    G = ["snow_block", "stone", "gravel", "andesite", "deepslate"]
    for k in R: pave(w, R[k][1], 2.6 if k in ("main", "tomb") else 1.9, "gravel", "andesite", G)
    for a, b in (((-12, -34), (-8, -54)), ((0, -112), (0, -132)), ((40, -58), (60, -60))): bl.bridge(w, (a[0], max(w.g(*a), 72), a[1]), (b[0], max(w.g(*b), 72), b[1]), 7, "spruce_planks", "spruce_fence", 1, "spruce_log", None, "soul_lantern")
    p.floor(w, {"mist_field": ("andesite", "snow_block"), "ice_graveyard": ("stone_bricks", "light_blue_concrete"), "elivagar_bank": ("smooth_stone", "light_blue_terracotta")})
    for g, col in (("mist_field", "stone"),):       # 눈밭에서 눈 테두리는 보이지 않으므로 바깥에 한 줄을 더 두른다
        for sp in p.of(g): w.walls(sp[2] - 5, sp[4], sp[3] - 5, sp[2] + 5, sp[4], sp[3] + 5, col)
    lighthouse(w); spring(w); tomb(w); rootcave(w); bridge(w); wreck(w)
    w.rescan_keep = None; w.rescan(); dress(w, p, road, rv, coast, s)
    lamp = Struct(); lamp.box(0, 0, 0, 0, 2, 0, "cobbled_deepslate_wall"); lamp.set(0, 3, 0, "soul_lantern")
    for k in R: lamps(w, R[k][0], lamp, 24, 4.6, skip=lambda a, b: p.busy(a, b) or rv[int(b) + w.half, int(a) + w.half] < 8)
    p.sign(w, "mist_field", -18, 158, 0); p.sign(w, "ice_graveyard", -14, 64, 0); p.sign(w, "elivagar_bank", -17, -30, 0)
    p.finish(w, dict(mist_field=64, ice_graveyard=66, elivagar_bank=60), dict(mist_field=110, ice_graveyard=112, elivagar_bank=112))
    w.points.update(arrival=(0, SHORE + 2, 190, 180), hermod=(-7, SHORE + 2, 186), portal_midgard=(-20, SHORE + 2, 192), mist_lighthouse=(8, SHORE + 2, 200))
    return w


def ice(seed, n=7, h=12, block="packed_ice", dark="blue_ice", cap=True):
    """모난 얼음 기둥의 무리. 가운데가 높고, 몇은 어두운 얼음이다."""
    s, g = Struct(), bl.rng(seed)
    for i in range(n):
        a = i * 2.4 + g.random(); d = 0 if i == 0 else 1.5 + i * .55; k = h * (1 if i == 0 else g.uniform(.3, .85) * (1 - d / (n + 3))); x, z = round(d * math.cos(a)), round(d * math.sin(a)); r = 1 if k > 5 else 0
        b = dark if i % 3 == 1 else block
        for u in range(-r, r + 1):
            for v in range(-r, r + 1):
                if r and abs(u) == 1 and abs(v) == 1 and i % 2: continue
                t = int(k - (abs(u) + abs(v)) * .8); s.box(x + u, -3, z + v, x + u, t, z + v, b)
                if cap and i % 3 != 1 and t > 2: s.set(x + u, t + 1, z + v, "snow[layers=2]")
    return s


def lighthouse(w):
    """얼음 해안 등대. 25x25x41칸. 방해석 탑, 산화 구리 지붕, 주황 유리 뒤의 불빛."""
    x, z = LIGHT; y = SHORE + 2; X, Z = w.X, w.Z; r = w.dist(x, z)
    j, i = np.nonzero((r > 13) & (r < 24)); w.paint((r < 23), "snow_block"); w.paint((r > 13) & (r < 23) & (w.noise(9, 2, 55) > .2), "gravel")
    for a in range(9):          # 바다 쪽의 바위 밑동
        t = .3 + a * .32; px, pz = round(x + 19 * math.cos(t)), round(z + 19 * math.sin(t)); no.stone_pile(w, px, pz, 5, a, "stone")
    for k in range(6):
        R = 12.2 - k; w.cyl(x, z, R, y + k * 5 - (3 if k == 0 else 0), y + k * 5 + 4, "calcite")
        for q in range(8):
            t = q * math.pi / 4 + .39; w.box(round(x + (R + .2) * math.cos(t)), y + k * 5, round(z + (R + .2) * math.sin(t)), round(x + (R + .2) * math.cos(t)), y + k * 5 + 4, round(z + (R + .2) * math.sin(t)), "polished_andesite")
        w.cyl(x, z, R + .4, y + k * 5, y + k * 5, "polished_andesite", inner=R - .8); w.cyl(x, z, R - 2.4, y + k * 5 - (0 if k else -1), y + k * 5 + 4, "air") if k else w.cyl(x, z, R - 2.4, y + 1, y + 4, "air")
    w.cyl(x, z, 10.4, y - 1, y, "polished_andesite")
    w.cyl(x, z, 9.6, y + 29, y + 30, "polished_andesite"); w.cyl(x, z, 9.6, y + 31, y + 31, "polished_andesite_slab" if False else "andesite_wall", inner=8.6)
    w.cyl(x, z, 7, y + 31, y + 35, "orange_stained_glass", inner=6); w.cyl(x, z, 6, y + 31, y + 35, "air"); w.cyl(x, z, 2.2, y + 31, y + 34, "ochre_froglight"); w.cyl(x, z, 1.2, y + 31, y + 34, "shroomlight")
    for q in range(8): t = q * math.pi / 4; w.box(round(x + 7 * math.cos(t)), y + 31, round(z + 7 * math.sin(t)), round(x + 7 * math.cos(t)), y + 35, round(z + 7 * math.sin(t)), "polished_andesite")
    for q, R in enumerate((9, 7.4, 5.6, 3.6, 1.6)): w.cyl(x, z, R, y + 36 + q, y + 36 + q, "waxed_oxidized_cut_copper")
    w.box(x, y + 41, z, x, y + 43, z, "lightning_rod"); w.cyl(x, z, 6, y + 36, y + 36, "waxed_oxidized_cut_copper")
    # 안쪽의 나선 계단. 가운데가 뚫려 있다
    n = 30; ang = 0.0
    w.box(x - 1, y + 1, z - 1, x + 1, y + 30, z + 1, "polished_andesite")
    for q in range(0, n * 2):
        yy = y + 1 + q / 2; ang = q * .19 + 2.6; R = 10 - (q / 2) / 5
        for rr in np.arange(2, min(R - 2.2, 6), .5):
            for da in (0, .06, .12, .18): a, b = round(x + rr * math.cos(ang + da)), round(z + rr * math.sin(ang + da)); f = math.floor(yy); w.set(a, f - (0 if q % 2 else 0), b, "polished_andesite_slab[type=%s]" % ("bottom" if q % 2 == 0 else "top"))
    m = [(a, b) for a in range(x - 6, x + 7) for b in range(z - 6, z + 7) if 1.6 < math.hypot(a - x, b - z) < 5]
    e = (n * 2 - 1) * .19 + 2.6
    for a, b in m:
        t = (math.atan2(b - z, a - x) - e) % (2 * math.pi)
        if t > 2 * math.pi - 2.4: w.box(a, y + 29, b, a, y + 30, b, "air")
    for q in range(4, 30, 6): w.set(x + 2, y + q + 1, z, "lantern") if False else w.box(x + 1, y + q, z, x + 1, y + q, z, "ochre_froglight")
    # 문은 북쪽. 앞에 샘의 문양: 가운데에서 갈라지는 열한 줄
    w.box(x - 2, y + 1, z - 13, x + 2, y + 5, z - 8, "air"); w.box(x - 2, y, z - 13, x + 2, y, z - 8, "polished_andesite"); w.box(x - 3, y + 1, z - 13, x - 3, y + 6, z - 12, "polished_andesite"); w.box(x + 3, y + 1, z - 13, x + 3, y + 6, z - 12, "polished_andesite"); w.box(x - 3, y + 6, z - 13, x + 3, y + 6, z - 12, "polished_andesite"); w.set(x - 3, y + 4, z - 14, "lantern") if False else None
    cx, cz = 4, 194; w.paint((w.dist(cx, cz) < 9.6), "polished_andesite")
    for i in range(11):
        t = i * 2 * math.pi / 11
        for q in np.arange(2.6, 9, .5): bend = t + .25 * math.sin(q * .7); w.paint((X == round(cx + q * math.cos(bend))) & (Z == round(cz + q * math.sin(bend))), "light_blue_concrete")
    w.paint(w.dist(cx, cz) < 2.3, "light_blue_concrete")
    bl.portal(4, "stone_bricks", "lime_stained_glass", "sea_lantern", ("미드가르드",), "spruce").place(w, -20, SHORE + 1, 192, 3)
    for px, pz, k in ((-22, 178, 3), (26, 184, 1)): ha.boat_house(15, 9, 3, "spruce_planks", "spruce_log").place(w, px, SHORE + 1, pz, k); 


def spring(w):
    """엘리바가르의 샘. 열한 물줄기의 문이 둘러싼 봉헌대. 절벽에서 뿌리 한 줄기가 내려온다."""
    x, z = SPRING; y = SY; X, Z = w.X, w.Z; r = w.dist(x, z)
    w.paint(r < 12, "stone_bricks"); w.paint((r > 11.2) & (r < 12.2), "light_blue_concrete"); m = (r > 3.7) & (r < 5.8) & (np.abs(Z - z) > 1) & (np.abs(X - x) > 1); j, i = np.nonzero(m); w.b[y - w.ymin, j, i] = B("water"); w.b[y - 1 - w.ymin, j, i] = B("prismarine")
    altar(w, x, y, z, "stone_bricks", "light_blue_terracotta", "stone_brick_stairs", "soul_campfire")
    for i, (a, c) in enumerate(((8, 0), (7, 4), (3, 7), (-1, 8), (-5, 6), (-8, 2), (-8, -2), (-5, -6), (-1, -8), (3, -7), (7, -4))):
        px, pz = x + a, z + c; L = math.hypot(a, c); w.set(px, y + 1, pz, "chiseled_stone_bricks"); w.set(px, y + 2, pz, "lever[face=floor]"); w.points[f"spring_lever_{i + 1}"] = (round(x + a * .8), y + 1, round(z + c * .8))
        if a < -6 and abs(c) < 3: continue
        for q in np.arange(9.5, 19, .5):
            b = i * .9 + q * .3; ex, ez = round(x + a / L * q + math.sin(b) * .8), round(z + c / L * q + math.cos(b) * .8); g = w.g(ex, ez)
            if g <= y + 3 and r[ez + w.half, ex + w.half] > 8.6: w.box(ex, g + 1, ez, ex, g + 2, ez, "air"); w.set(ex, g, ez, "blue_ice"); w.set(ex, g - 1, ez, "packed_ice")
    # 폭 17칸의 뿌리
    main = [(236, 176, 8, 9.5), (206, 158, 12, 9), (182, 134, 20, 8.6), (163, 110, 26, 8.4), (148, 91, 29, 8), (138, 79, 30, 7)]; w.tube(main, 8, "oak_wood", rough=.12, seed=3)
    for k in range(4):          # 비틀린 골. 어두운 껍질 네 줄
        q = []
        for i, t in enumerate(np.linspace(0, len(main) - 1.001, 26)):
            a, b = main[int(t)], main[int(t) + 1]; f = t % 1; c = [a[u] + (b[u] - a[u]) * f for u in range(4)]; an = k * 1.571 + t * .8; q.append((c[0] + math.sin(an) * c[3] * .35, c[1] + math.sin(an) * c[3] * .82, c[2] + math.cos(an) * c[3] * .98, 1.5))
        w.tube(q, 1.4, "spruce_wood")
    g = bl.rng(6)
    for i, t in enumerate((-2.5, -1.95, -1.4, -.8, -.2, .35, .95, 1.5, 2.05, 2.5)):      # 땅 위로 뻗은 잔뿌리. 서쪽 길은 비운다
        a = t; px, pz = 138, 30; pts = [(px, y + 3, pz, 5)]
        for q in range(1, 9):
            a += g.uniform(-.28, .28); px += 7.5 * math.cos(a); pz += 7.5 * math.sin(a); yy = w.g(px, pz)
            if yy > y + 26 or w.dist(x, z)[int(pz) + w.half, int(px) + w.half] < 15 or px < x - 6 and abs(pz - z) < 14: break
            pts.append((px, yy + (1.6 if q % 2 else .4), pz, max(.8, 4.2 - q * .45)))
        if len(pts) > 2: w.tube(pts, 2, "oak_wood", rough=.15, seed=i)
    w.shape(x - 13, y + 1, z - 13, x + 13, y + 9, z + 13, lambda a, b, c: (np.hypot(a - x, c - z) < 12.4) & ((b > y + 4) | (np.hypot(a - x, c - z) > 9)), "air")
    w.points["ember_niflheim"] = (x - 4, y + 1, z); w.points["exposed_root"] = (x + 2, y + 1, z + 10)


def rootcave(w):
    """히든: 흐베르겔미르의 뿌리굴. 샘의 동쪽, 뿌리 뒤의 틈으로 내려간다."""
    x, z = ROOTC; y = RY; X, Z = w.X, w.Z; H0 = w.H.copy()
    pts = [(124, 50, w.g(124, 50)), (138, 58, 72), (156, 58, 64), (168, 40, 56), (164, 14, 46), (148, 6, 39), (140, 14, 36)]; way(w, pts, 3.4, "stone", "stone", "stone_brick_slab", 31, 1.2)
    c = Cave(w, x, y, z, 31, 27, 17, "snow_block", 6, .10, .5, 6); d = c.D
    for k in range(y - 1, y + 30):
        v = w.b[k - w.ymin]; q = (d > .94) & (d < 1.13) & (v != 0) & (v != B("snow_block")); v[q] = B("blue_ice"); v[q & ((X + Z + k // 5) % 7 < 2)] = B("packed_ice")
    j, i = np.nonzero((np.abs(d - .8) < .05) & (w.H == y) & (Z > z - 24)); w.b[y - w.ymin, j, i] = B("water"); w.b[y - 1 - w.ymin, j, i] = B("prismarine")
    way(w, pts[-3:], 3, "stone", "stone", "stone_brick_slab", 31, 1.2)
    g = bl.rng(3)
    for i in range(9):          # 천장을 뚫고 내려온 뿌리와 갉힌 자국
        t = -2.7 + i * .29; e = (x + 23 * math.cos(t), y + 1, z + 20 * math.sin(t)); w.tube([(x + 2, y + 21, z - 16, 3.2), (x + 14 * math.cos(t), y + 13, z - 8 + 10 * math.sin(t), 2), (e[0], e[1] + 3, e[2], 1.8), (e[0] + 3 * math.cos(t), y - 1, e[2] + 3 * math.sin(t), 1.2)], 2, "oak_wood", rough=.12, seed=i)
        w.ball(x + 13 * math.cos(t), y + 11, z - 8 + 10 * math.sin(t), 1.6, 1.8, 1.6, "stripped_oak_wood", only=["oak_wood"])
        w.ball(e[0], y + 4, e[2], 1.8, 1.4, 1.8, "stripped_oak_wood", only=["oak_wood"])
    for i in range(3):          # 발톱 자국 세 줄
        for t in np.linspace(0, 1, 40): w.set(round(x - 9 + 17 * t + i * 1.2), y, round(z + 1 + i * 3 + 6 * math.sin(t * 2.2)), "gray_concrete")
    for i in range(12): a = g.random() * 6.3; q = g.uniform(6, 20); w.set(round(x + q * math.cos(a)), y + 1, round(z + q * .8 * math.sin(a)), "stripped_oak_log[axis=%s]" % "xz"[i % 2])
    for px, pz in ((-16, 12), (14, 14), (18, -4)): w.cyl(x + px, z + pz, 2.6, y, y, "polished_blackstone", only="solid")
    drip(w, c, 7, 5, "packed_ice", 7); bl.glow(w, x - 28, y + 7, z - 24, x + 28, z + 24, 8, 12, c.inside(w)); w.points["root_cave"] = (x, y + 1, z + 4)
    w.set_biome("niflheim_tomb", c.D < 1.2, y - 6, y + 26); w.H = H0


def tomb(w):
    """거인의 무덤. 배 모양의 산속 동굴 61x77칸. 북쪽에 석관, 얼음 기둥 여덟, 남쪽에 화로 둘."""
    x, z = TOMB; y = TY; X, Z = w.X, w.Z; E = lambda a, c: np.maximum(np.abs(c) / 38.5, np.abs(a) / np.maximum(30.5 * (1 - (c / 38.5) ** 2), .01))
    m = arena(w, x, y, z, E, "deepslate_bricks", 10, 4, "stone"); e = E(X - x, Z - z); hollow(w, m, np.full(e.shape, y, np.float32), y + 10 + 14 * np.sqrt(np.clip(1 - np.minimum(e, 1) ** 2, 0, 1)))
    w.paint(m & (e > .86) & (e < .93), "light_blue_concrete"); w.paint(m & (e > .62) & (e < .66), "light_blue_concrete")
    # 바닥 가운데의 배 문양: 용골 한 줄과 늑재
    w.paint(m & (e < .62) & (X == x), "light_blue_concrete"); w.paint(m & (e < .62) & ((Z - z) % 8 == 0), "polished_deepslate")
    for a, c in ROOMS["tomb"]["pillar"]: w.box(x + a - 1, y + 1, z + c - 1, x + a + 1, y + 6, z + c + 1, "packed_ice"); w.box(x + a - 1, y + 1, z + c - 1, x + a + 1, y + 1, z + c + 1, "polished_deepslate"); w.box(x + a, y + 2, z + c, x + a, y + 5, z + c, "sea_lantern"); w.box(x + a - 1, y + 6, z + c - 1, x + a + 1, y + 6, z + c + 1, "blue_ice")
    for a, c in ROOMS["tomb"]["brazier"]: w.box(x + a - 1, y + 1, z + c - 1, x + a + 1, y + 2, z + c + 1, "polished_deepslate"); w.set(x + a, y + 3, z + c, "campfire")
    # 석관
    n = z - 29; w.box(x - 5, y + 1, n - 3, x + 5, y + 1, n + 3, "polished_deepslate"); w.box(x - 4, y + 2, n - 2, x + 4, y + 4, n + 2, "stone_bricks"); w.box(x - 5, y + 5, n - 3, x + 5, y + 5, n + 3, "polished_deepslate"); w.box(x - 3, y + 6, n - 1, x + 3, y + 6, n + 1, "light_blue_concrete"); w.box(x - 5, y + 1, n + 4, x + 5, y + 1, n + 4, "deepslate_brick_stairs[facing=north]")
    g = bl.rng(9)
    for i in range(64):         # 벽의 고드름과 얼음
        t = i * 2 * math.pi / 64; q = next((k for k in np.arange(8, 48, .5) if w.get(round(x + k * math.cos(t)), y + 3, round(z + k * math.sin(t))) not in ("air",)), 40); px, pz = x + (q + .4) * math.cos(t), z + (q + .4) * math.sin(t)
        if abs(px - x) < 9: continue
        h = g.uniform(5, 13); w.tube([(px, y - 1, pz, 1.5), (px, y + h, pz, .4)], 1, "packed_ice" if i % 3 else "blue_ice", only="air")
    # 남쪽 문: 산에서 튀어나온 세 겹의 뾰족한 아치
    f = -52; w.box(x - 8, y + 1, f - 8, x + 8, y + 14, z + 36, "air") if False else None
    w.shape(x - 6, y + 1, z + 30, x + 6, y + 12, f + 14, lambda a, b, c: np.abs(a - x) <= np.minimum(5, (y + 12 - b) * .9), "air"); w.box(x - 5, y, z + 30, x + 5, y, f + 6, "deepslate_bricks")
    f = next(q for q in range(f + 14, f - 24, -1) if w.g(x + 12, q) > y + 14)
    for k in range(3):
        r = 6 + k * 2; w.shape(x - 16, y - 3, f - 6, x + 16, y + 24, f + 4 - k * 2, lambda a, b, c: (np.abs(a - x) <= np.minimum(r + 1, (y + 13 + k * 3 - b) * .9 + 1)) & (np.abs(a - x) > np.minimum(r - 1, (y + 12 + k * 3 - 2 - b) * .9)), ("polished_deepslate", "stone_bricks", "deepslate_bricks")[k])
    w.shape(x - 6, y + 1, z + 30, x + 6, y + 12, f + 14, lambda a, b, c: np.abs(a - x) <= np.minimum(4, (y + 11 - b) * .9), "air")
    for sg in (-1, 1): w.box(x + sg * 12, y - 2, f + 4, x + sg * 13, y + 3, f + 5, "polished_deepslate"); w.set(x + sg * 12, y + 4, f + 4, "campfire")
    bl.glow(w, x - 28, y + 8, z - 34, x + 28, z + 34, 8, 11); mark(w, x, y, z, "tomb", "tomb"); w.points["boss_giant_zombie"] = w.points.pop("boss_tomb"); w.points["giant_tomb"] = (x, y + 1, z + 34); w.set_biome("niflheim_tomb", e < 1.25, y - 4, y + 32)


def bridge(w):
    """헬로 가는 끊긴 다리. 앞의 눈밭에는 여덟 다리 말의 발자국이 있고, 다리가 끊긴 곳에 포털이 서 있다."""
    y = 76; z0 = BRZ
    while w.g(0, z0) >= y - 1: z0 -= 1
    end = z0 - 26
    for z in range(end - 9, z0 + 5):
        for x in range(-5, 6):
            if z < end and (abs(x) + (end - z) * 1.1 + (x * 7 + z * 3) % 5 > 10): continue
            w.box(x, y - 2, z, x, y - 1, z, "deepslate_bricks"); w.set(x, y, z, "polished_deepslate" if abs(x) == 5 else "deepslate_tiles"); w.box(x, y + 1, z, x, y + 12, z, "air")
            if abs(x) == 5 and z >= end: w.set(x, y + 1, z, "polished_deepslate_wall")
    for q, z in enumerate((z0, z0 - 13, end)):
        for sg in (-1, 1):
            w.box(sg * 5 - 1, y - 14, z - 1, sg * 5 + 1, y + 6, z + 1, "deepslate_bricks"); w.set(sg * 5, y + 7, z, "soul_campfire")
            for k in range(6): w.box(sg * 5 - 1 + 0, y - 15 - k, z - 1 + k // 3, sg * 5 + 1 - k // 2 * (sg < 0), y - 15 - k, z + 1 - k // 3, "deepslate_bricks")
    bl.portal(5, "deepslate_bricks", "cyan_stained_glass", "soul_lantern", ("헬",), "dark_oak").place(w, 0, y, end + 4, 0)
    w.points["portal_helheim"] = (0, y + 1, end + 4)
    for i in range(26):         # 말발굽 자국
        t = i / 26; px, pz = 7 + (i % 2) * 2 + (i // 2 % 2) * 3 + math.sin(t * 5) * 2, BRZ + 34 - t * 34; yy = w.g(px, pz)
        for a, b in ((0, 0), (1, 0), (0, 1)):
            if w.get(round(px) + a, yy, round(pz) + b) == "snow_block": w.set(round(px) + a, yy, round(pz) + b, "gray_concrete_powder" if (a, b) != (1, 0) else "gray_concrete_powder")


def wreck(w):
    """눈 덮인 모래톱에 얹힌 난파선."""
    x, z = -76, 196; X, Z = w.X, w.Z; r = np.hypot((X - x) / 1.6, Z - z) + w.noise(12, 3, 44) * 3
    j, i = np.nonzero(r < 21)
    for a, b in zip(i - w.half, j - w.half): q = r[b + w.half, a + w.half]; h = SEA + 1 + int(max(0, (21 - q) / 5)); w.box(a, SEA - 5, b, a, h - 1, b, "sand"); w.set(a, h, b, "snow_block" if q < 17 else "sand"); w.box(a, h + 1, b, a, h + 20, b, "air")
    w.rescan(); y = w.g(x, z); s = bl.ship(43, 13, "dark_oak", mast=0, shields=False); q = Struct(); g = bl.rng(5)
    for (a, b, c), v in s.d.items():
        if 2 < c < 6 + (a + b) % 3 or b > 1 and g.random() < .16 or c > 8 and b > 3 and a > 0: continue
        dy = round(-c * .10) + (1 if c > 5 else 0); q.set(a + (2 if c > 5 else 0), b + dy + 1, c, v)
    q.place(w, x, y + 1, z, 1)
    for a, b, h in ((-8, 0, 19), (6, 1, 14)): w.line((x + a, y, z + b), (x + a - 5, y + h, z + b - 4), "stripped_spruce_log"); w.line((x + a - 9, y + h - 5, z + b - 7), (x + a + 2, y + h - 3, z + b + 2), "stripped_spruce_log"); w.line((x + a - 8, y + h - 6, z + b - 6), (x + a - 7, y + h - 9, z + b - 6), "gray_wool")
    w.line((x + 13, y + 2, z + 5), (x + 22, y + 1, z + 10), "stripped_spruce_log"); w.rescan()


def boat_stones(w, x, z, L, wd, ang, seed):
    """배 모양으로 둘러 세운 비석."""
    c, s = math.cos(ang), math.sin(ang); n = int(L * .85)
    for i in range(n):
        t = i / n * 2 * math.pi; a = L / 2 * math.cos(t); b = wd / 2 * math.sin(t) * (1 - .35 * math.cos(t) ** 2) if abs(math.sin(t)) > .01 else 0; px, pz = round(x + a * c - b * s), round(z + a * s + b * c); y = w.g(px, pz); h = 2 + round(3.4 * abs(math.cos(t)) ** 3)
        w.box(px, y, pz, px, y + h, pz, "stone_bricks"); w.set(px, y + h + 1, pz, "snow[layers=2]")


def dress(w, p, road, rv, coast, s0):
    X, Z = w.X, w.Z; s = slope(w.H); edge = np.maximum(np.abs(X), np.abs(Z)) < 368
    near = np.minimum.reduce([road, p.near(w) - 9.5, rv - 3, w.dist(*SPRING) - 30, w.dist(*LIGHT) - 25, np.maximum(np.abs(X) - 34, np.abs(Z - 188) - 18), np.maximum(np.abs(X) - 12, np.abs(Z - BRZ + 14) - 40), np.hypot((X + 76) / 1.6, Z - 196) - 24])
    for a, b in ((-52, 26), (6, 62), (46, 60), (80, 40), (38, 6), (-46, 0), (28, -26), (82, -20), (-66, 56)): near = np.minimum(near, np.where(w.dist(a, b) < 14, 3.9, near))
    ok = (near > 4) & (s < 1.1) & (w.H > 40) & edge
    big = [ice(i, 9, 12 + i * 2) for i in range(6)]; low = [ice(20 + i, 5, 4 + i) for i in range(5)]; n = w.noise(38, 3, 61)
    c = w.scatter(ok & (near > 8) & (n > .2) & (w.H < 110), 12, 2); bl.sprinkle(w, big, c, 2)
    bl.sprinkle(w, low, w.scatter(ok & (n <= .2) & (w.H < 110), 27, 3), 3)
    bl.sprinkle(w, [ice(40 + i, 4, 3 + i, cap=False) for i in range(3)], w.scatter((rv > 3.4) & (rv < 6) & (road > 6) & (p.near(w) > 11) & (Z < 60) & (Z > -180), 8, 4), 4)
    # 바다 위의 얼음 봉우리
    bl.sprinkle(w, big, w.scatter((coast > 14) & (w.dist(*LIGHT) > 32) & (w.noise(40, 3, 62) > .1) & edge, 13, 5), 5)
    bl.sprinkle(w, [no.fir(i, 10 + i * 2, 3 + i * .2, snow=True) for i in range(4)], w.scatter(ok & (Z > 60) & (np.abs(X) > 88) & (w.H < 130) & (near > 4), 12, 6), 6)
    bl.sprinkle(w, [bl.dead_tree(i, 9 + i, "spruce_wood") for i in range(4)], w.scatter(ok & (n < -.1) & (w.H < 100), 34, 7), 7)
    graves = ((-52, 26, 21, .4), (6, 62, 15, 0), (46, 60, 21, -.5), (80, 40, 19, 1.4), (38, 6, 17, .2), (-46, 0, 21, .9), (28, -26, 17, 0), (82, -20, 17, 1.2), (-66, 56, 17, 1.3))
    # 얼음 묘지: 자리 밖에 배 모양의 비석 무리
    for i, (x, z, L, a) in enumerate(graves):
        if near[z + w.half, x + w.half] > 2: boat_stones(w, x, z, L, L * .46, a, i)
    # 안개 들판: 얼어붙은 깃대
    for i, (x, z) in enumerate(((20, 118), (-22, 162), (72, 134), (-78, 92), (28, 78), (-36, 84), (74, 88), (-80, 140))):
        y = w.g(x, z)
        if near[z + w.half, x + w.half] < 2: continue
        w.line((x, y, z), (x + 1, y + 9, z + 1), "stripped_spruce_log"); w.box(x + 1, y + 8, z + 1, x + 4, y + 8, z + 1, "spruce_fence"); [w.box(x + 1 + q, y + 7 - (q * 3 + i) % 4, z + 1, x + 1 + q, y + 7, z + 1, "light_blue_wool") for q in range(1, 4)]
    w.rescan(); m = (w.H > SEA) & (road > 3.6) & (p.near(w) > 4.6) & (w.noise(12, 3, 71) > .15); w.grow(m, .5, Mix("snow[layers=1]", 3, "snow[layers=2]", 2, "snow[layers=3]", 1), ["snow_block"])


SHOTS = [
    ("00_bird", (30, 260, 330), (10, 60, 30), {"fog": 1 / 4000}), ("01_light", (-16, 84, 172), (20, 88, 214), {}), ("02_mist", (-20, 100, 172), (0, 70, 108), {}), ("03_grave", (-8, 92, 74), (10, 74, 8), {"biome": "niflheim_grave"}),
    ("04_bank", (-10, 104, -30), (36, 70, -88), {"biome": "niflheim_river"}), ("05_spring", (80, 100, 56), (128, 78, 24), {"biome": "niflheim_river"}), ("06_rootcave", (132, 48, 52), (134, 40, 20), {"biome": "niflheim_tomb", "gain": 1.4}), ("07_tombgate", (-104, 92, -14), (-110, 84, -60), {"biome": "niflheim_river"}),
    ("08_tomb", (-110, 88, -64), (-110, 80, -110), {"biome": "niflheim_tomb", "gain": 1.4}), ("09_bridge", (18, 92, -128), (-2, 78, -186), {"biome": "niflheim_river"}), ("11_sea", (60, 110, 300), (0, 70, 200), {}), ("10_wreck", (-58, 84, 226), (-78, 70, 192), {}),
]
