"""바나헤임. 디자인 v7 25~36쪽. 남쪽 나루에서 북쪽으로 80칸을 오르면 전쟁의 폐허이고, 네 갈래 길이 갈라진다.
동쪽은 고블린의 숲, 북쪽은 오크의 평원, 서쪽은 트롤의 늪, 북서쪽은 오거의 고원이다. 네 왕의 방은 저마다 그 끝에 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *
from caves import hollow

SEA, PORT, RUIN = 62, 66, 78
GOBK, GY = (235, 40), 84
ORCK, OY = (35, -125), 86
TROK, TY = (-225, 105), 64
OGRK, RY = (-205, -125), 108
WIND, WY = (110, -15), 104
TIDE = (122, 262)
COIN = [".###.", "#####", "#####", ".###."]; HORN = ["#...#", "##.##", ".###.", "..#.."]; HAND = ["#.#.#", "#.#.#", "#####", ".###."]; POT = ["#####", ".###.", ".###.", "#...#"]


def build():
    w = World("vanaheim", 768, -64, 320, "vanaheim"); p = Plan("vanaheim"); X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(120, 4, 1), w.noise(42, 4, 2), w.noise(20, 3, 3); ridge = w.noise(90, 5, 7, ridged=True)
    goblin = smooth(48, 74, X + n2 * 10) * smooth(-8, 24, Z + n1 * 14 + n2 * 8) * (1 - smooth(196, 214, Z + n2 * 8))
    troll = (1 - smooth(-74, -58, X + n3 * 5)) * smooth(66, 88, Z + n2 * 10) * (1 - smooth(200, 216, Z + n2 * 8))
    ogre = (1 - smooth(-84, -68, X + n3 * 5)) * (1 - smooth(52, 72, Z + n2 * 8))
    orc = (1 - smooth(74, 98, np.abs(X - 14) + n2 * 10)) * (1 - smooth(54, 74, Z + n2 * 6)) * (1 - ogre)
    H = 80 + n1 * 3 + n2 * 2 + orc * 3 + goblin * (n2 * 5 + 1)
    # 오거 고원: 남동쪽 끝에서 북서쪽으로 25칸을 천천히 오른다
    rise = np.clip(((-X - 70) * .62 + (56 - Z) * .5) / 150, 0, 1); H = lerp(H, 83 + 25 * rise + n2 * 1.5, ogre)
    H = lerp(H, SEA - .2 + w.noise(24, 3, 8) * 3.2, troll)
    # 바깥 산. 남쪽은 바다
    far = np.maximum(np.maximum(np.abs(X) - 262, -Z - 190) / 60, np.hypot(np.maximum(np.abs(X) - 200, 0), np.maximum(-Z - 130, 0)) / 90 - .55) + n2 * .12
    H = H + smooth(0, 1, far) * (46 + 50 * np.clip(ridge + .25, 0, 1.3)) + smooth(-.35, .1, far) * 5
    coast = Z - 226 + n2 * 9 + 24 * np.exp(-((X - 6) / 70) ** 2) - 20 * np.exp(-((np.abs(X) - 105) / 34) ** 2)
    H = lerp(H, 40 + n2 * 4, smooth(0, 16, coast)); H = np.where(coast > -26, lerp(H, np.minimum(H, 65.5 + n2), smooth(-26, -8, coast)), H)
    # 강: 북쪽 산에서 오거 고원과 오크 평원 사이의 골짜기로 내려와 폐허 서쪽을 지난다
    river = curve([(-40, -200), (-62, -140), (-66, -80), (-56, -30), (-56, 24), (-44, 72), (-46, 124), (-42, 178), (-58, 214), (-62, 250)]); H, rd = dig(w, H, river, 9, SEA - 5, 7)
    # 터
    H = flat_box(w, H, -52, 160, 60, 214, PORT, 12); H = np.where(coast > 0, np.minimum(H, 44 + n2 * 4), H)
    H = flat(w, H, 0, 110, 27, RUIN, 12); H = np.where(rd < 7, np.minimum(H, SEA - 5), H)
    H = flat(w, H, *GOBK, 42, GY, 16); H = flat(w, H, *ORCK, 52, OY, 14); H = flat_box(w, H, OGRK[0] - 42, OGRK[1] - 38, OGRK[0] + 42, OGRK[1] + 40, RY, 14)
    H = lerp(H, 112 + n2 * 7, 1 - smooth(46, 64, np.maximum(np.abs(X - TROK[0]) * .98, np.abs(Z - TROK[1])) + n3 * 5))
    H = flat(w, H, *WIND, 15, WY, 40)
    L = dict(goblin_forest=None, orc_plain=OY - 2, troll_swamp=SEA + 1, ogre_plateau=None); H = p.level(w, H, L, r=11, fall=8, least=SEA + 1)
    R = {}
    for k, pts, ends, least in (("main", [(0, 192), (0, 170), (3, 150), (0, 136), (0, 122)], (PORT, RUIN), None),
                                ("goblin", [(20, 112), (50, 116), (62, 146), (98, 150), (106, 136), (148, 122), (154, 98), (152, 84), (156, 62), (176, 57), (202, 84), (232, 88), (235, 76)], (RUIN, GY), None),
                                ("orc", [(4, 90), (18, 66), (22, 42), (16, 20), (14, -4), (10, -30), (8, -52), (12, -70), (32, -76), (35, -82)], (RUIN, OY), None),
                                ("troll", [(-20, 114), (-34, 118), (-62, 122), (-84, 121), (-103, 126), (-106, 152), (-132, 160), (-146, 148), (-146, 118), (-160, 104), (-178, 114), (-188, 115)], (RUIN, SEA + 1), SEA + 1),
                                ("ogre", [(-14, 92), (-32, 74), (-62, 62), (-78, 44), (-80, 14), (-104, 10), (-128, 6), (-126, -24), (-126, -58), (-134, -88), (-158, -90), (-190, -82), (-204, -86)], (RUIN, RY), None),
                                ("wind", [(22, 100), (44, 80), (64, 52), (78, 28), (92, 12), (106, 2)], (RUIN, WY), None)):
        c = curve(pts); H, d = grade(w, H, c, 3.4, 7, ends=ends, least=least); R[k] = (c, d)
    road = np.minimum.reduce([v[1] for v in R.values()])
    H = np.where((rd < 6) & (np.abs(X + 45) < 30), np.minimum(H, SEA - 5 + np.maximum(0, rd - 4)), H)
    H = p.level(w, H, {g: None for g in L}, r=9, fall=3, least=SEA + 1)
    s = slope(H); sand = (coast > -12) & (H < 66.6)
    top = layers(w, H, [(sand, "sand"), ((troll > .5) & (H < SEA + .4), "mud"), ((troll > .5) & (H >= SEA + .4), "moss_block"), (H < SEA - 1, "gravel"), ((s > 1.0) & (troll < .5), "stone"), ((H > 158 + n2 * 8) & (s < 2), "snow_block")], "grass_block")
    sub = np.where(s > .95, B("stone"), np.where(sand, B("sandstone"), B("dirt"))).astype(np.uint16)
    guard = np.minimum.reduce([road, p.near(w) - 7, w.dist(*GOBK) - 40, w.dist(*ORCK) - 48, w.dist(*OGRK) - 46, w.dist(0, 110) - 24, w.dist(*WIND) - 13])
    w.terrain(H, top, sub, Mix("stone", 1), 3, 5 * smooth(.8, 1.8, s) * smooth(4, 11, guard)); shade_rock(w, "stone", "andesite", None, 40, 300)
    w.water(SEA, bottom=30); w.rescan()
    for k, m in (("goblin", goblin), ("orc", orc), ("troll", troll), ("ogre", ogre), ("ruin", 1 - smooth(26, 40, w.dist(0, 110)))): w.set_biome("vanaheim_" + k, m > .45)
    G = ["grass_block", "stone", "dirt", "andesite", "sand", "moss_block", "gravel", "mud"]
    for k, wd, a, b in (("main", 2.8, "stone_bricks", "mossy_stone_bricks"), ("goblin", 2.4, "dirt_path", "coarse_dirt"), ("orc", 2.8, "packed_mud", "coarse_dirt"), ("ogre", 2.6, "gravel", "cobblestone"), ("wind", 1.8, "gravel", "andesite")): pave(w, R[k][1], wd, a, b, G)
    port(w); ruin(w)
    for a, b in (((-32, 118), (-62, 122)), ((-32, 74), (-60, 63))): bl.bridge(w, (a[0], w.g(*a), a[1]), (b[0], w.g(*b), b[1]), 6, "spruce_planks", "spruce_fence", 2, "spruce_log", None, "lantern")
    # 늪의 널빤지 길. 폭 5칸
    d = R["troll"][1]; m = (d < 2.4) & (X < -64) & (X > -190); j, i = np.nonzero(m); w.b[SEA + 1 - w.ymin, j, i] = B("spruce_planks"); w.H[m] = SEA + 1
    for q in range(1, 5): w.b[SEA + 1 + q - w.ymin, j, i] = 0
    m = (d >= 2.4) & (d < 3.2) & (X < -64) & (X > -190) & (w.H < SEA + 1); j, i = np.nonzero(m); q = (i + j) % 9 == 0
    for u in range(-3, 3): w.b[SEA + u - w.ymin, j[q], i[q]] = B("spruce_log")
    p.floor(w, {"goblin_forest": ("moss_block", "mossy_cobblestone"), "orc_plain": ("coarse_dirt", "stripped_oak_log"), "troll_swamp": ("packed_mud", "moss_block"), "ogre_plateau": ("andesite", "cobblestone")})
    colosseum(w); goblin_hall(w); troll_cave(w); kitchen(w); wind(w); tide(w)
    w.rescan(); dress(w, p, road, dict(goblin=goblin, orc=orc, troll=troll, ogre=ogre), far, coast)
    for k, gap in (("main", 20), ("goblin", 26), ("orc", 26), ("ogre", 28)): lamps(w, R[k][0], bl.lamp_post("spruce", 3), gap, 4.8, skip=lambda a, b: p.busy(a, b, 11) or w.H[int(b) + w.half, int(a) + w.half] < SEA + 1)
    p.sign(w, "goblin_forest", 54, 121, 4, "spruce"); p.sign(w, "orc_plain", 13, 72, 0, "spruce"); p.sign(w, "troll_swamp", -66, 117, 4, "spruce"); p.sign(w, "ogre_plateau", -70, 60, 4, "spruce")
    gx = next(x for x in range(-60, -110, -1) if w.g(x, -46) >= 88)      # 고원에서 골짜기로 떨어지는 물
    fall(w, gx - 14, -46, 1, 0, 8, w.g(gx - 3, -46), SEA); fall(w, 60, 226, 0, 1, 1, 0, 1) if False else None
    p.finish(w, dict(goblin_forest=70, orc_plain=74, troll_swamp=56, ogre_plateau=78), dict(goblin_forest=120, orc_plain=120, troll_swamp=100, ogre_plateau=150))
    w.points.update(arrival=(0, PORT + 1, 190, 180), portal_midgard=(-24, PORT + 1, 196), njord=(9, PORT + 1, 186), freyja=(0, RUIN + 1, 104), war_ruins=(0, RUIN + 1, 112))
    return w


# ---------------------------------------------------------------- 나루와 폐허

def port(w):
    """냐르드의 나루. 배를 뒤집은 지붕의 집이 초승달 모양 부두를 둘러싼다."""
    y = PORT; X, Z = w.X, w.Z
    m = (np.hypot(X, (Z - 188) * 1.1) < 22) & (w.H > SEA); w.paint(m, "stone_bricks"); w.paint(m & (np.abs(np.hypot(X, (Z - 188) * 1.1) - 21) < .8), "mossy_stone_bricks")
    kinds = [ha.boat_house(17, 9, 3), ha.boat_house(15, 9, 3, "oak_planks", "oak_log"), ha.boat_house(21, 11, 4, rise=7)]
    for x, z, k, i, lab in ((-32, 176, 3, 0, "잡화점"), (-32, 192, 3, 1, None), (32, 176, 1, 1, "스킬북 상점"), (34, 194, 1, 0, None), (-16, 160, 0, 0, None), (20, 158, 0, 2, "냐르드의 집"), (48, 180, 0, 1, None), (-46, 166, 2, 1, None)):
        w.box(x - 6, y - 5, z - 6, x + 6, y, z + 6, "dirt", only=["air", "water"]); kinds[i].place(w, x, y, z, k)
        if lab:
            dx, dz = {0: (0, 1), 1: (-1, 0), 2: (0, -1), 3: (1, 0)}[k]; q = {0: 8, 1: 7, 2: 10}[i]; w.box(x + dx * (q + 1) + dz * 3, y + 1, z + dz * (q + 1) + dx * 3, x + dx * (q + 1) + dz * 3, y + 1, z + dz * (q + 1) + dx * 3, "spruce_log"); w.set(x + dx * (q + 1) + dz * 3, y + 2, z + dz * (q + 1) + dx * 3, f"spruce_sign[rotation={ {0: 0, 1: 4, 2: 8, 3: 12}[k]}]", bl.sign_data("", lab))
    bl.portal(3, "stone_bricks", "lime_stained_glass", "sea_lantern", ("미드가르드",), "spruce").place(w, -24, y, 196, 1)
    # 부두: 물가를 따라 도는 널길과 다섯 갈래의 잔교
    def shore(x): return next((z for z in range(196, 270) if w.g(x, z) < SEA - 1), 232)
    for x in range(-56, 57):
        a = shore(x)
        for z in range(a - 7, a + 3): w.set(x, SEA + 2, z, "spruce_planks"); w.box(x, SEA + 3, z, x, SEA + 7, z, "air"); w.box(x, w.g(x, z) + 1, z, x, SEA + 1, z, "cobblestone") if z < a - 1 and w.g(x, z) < SEA + 1 else None
        if x % 7 == 0: w.box(x, SEA - 14, a + 2, x, SEA + 3, a + 2, "spruce_log"); w.set(x, SEA + 4, a + 2, "lantern") if x % 14 == 0 else None
    for i, x in enumerate((-44, -22, 0, 22, 44)):
        a = shore(x); L = 20 + (i % 2) * 6
        w.box(x - 2, SEA + 2, a, x + 2, SEA + 2, a + L, "spruce_planks"); w.box(x - 2, SEA + 3, a, x + 2, SEA + 6, a + L, "air")
        for z in range(a + 5, a + L + 1, 7):
            for sx in (-3, 3): w.box(x + sx, SEA - 16, z, x + sx, SEA + 3, z, "spruce_log")
            w.set(x + 3, SEA + 4, z, "lantern")
        w.box(x - 1, SEA + 3, a + L - 1, x, SEA + 3, a + L, "barrel[facing=up]")
        if i % 2: bl.ship(27 if i == 1 else 23, 7, "spruce", ("red_wool", "white_wool") if i == 1 else ("orange_wool", "white_wool"), 15).place(w, x + 8, SEA, a + 14)
    # 광장에서 부두로 내려가는 계단
    a = shore(0) - 7
    for i in range(PORT - SEA - 2):
        z = a - (PORT - SEA - 2) + i; yy = PORT - i
        for x in range(-4, 5): w.box(x, SEA, z, x, yy - 1, z, "stone_bricks"); w.box(x, yy, z, x, yy + 5, z, "air"); w.set(x, yy, z, "stone_brick_stairs[facing=north]")
    for x in (-12, 12): bl.stall("red" if x < 0 else "orange").place(w, x, y, 178, 0)
    w.rescan()


def ruin(w):
    """전쟁의 폐허. 무너진 둥근 문과 기둥, 부러진 창대. 네 갈래 길이 여기서 갈라진다."""
    y = RUIN; x, z = 0, 110; r = w.dist(x, z); w.paint(r < 24, "stone_bricks"); w.paint((r > 22.6) & (r < 24), "mossy_stone_bricks"); w.paint(np.abs(r - 13) < .6, "chiseled_stone_bricks"); w.paint((r < 24) & (w.noise(12, 3, 31) > .42), "grass_block")
    w.cyl(x, z - 16, 9, y, y + 1, "stone_bricks"); w.cyl(x, z - 16, 9.4, y + 1, y + 1, "stone_brick_slab", inner=8.6)
    # 둥근 문의 남은 반쪽
    w.shape(-11, y + 1, z - 26, 11, y + 23, z - 22, lambda a, b, c: (np.abs(np.hypot(a, b - y - 11) - 9) < 1.6) & ~((a > 1) & (b > y + 14)) | (np.abs(np.abs(a) - 9) < 1.7) & (b < y + 11), "stone_bricks")
    w.shape(-11, y + 1, z - 26, 11, y + 23, z - 22, lambda a, b, c: (np.abs(np.hypot(a, b - y - 11) - 7.6) < .7) & (np.abs(c - z + 24) < 1) & ~((a > 1) & (b > y + 14)), "calcite")
    for i in range(12):
        a = i * math.pi / 6 + .26; px, pz = round(x + 20 * math.cos(a)), round(z + 20 * math.sin(a)); h = (11, 4, 7, 2, 9, 5)[i % 6]
        if min(abs(px), abs(pz - z - 4)) < 4 and pz > z - 8: continue
        w.box(px - 1, y + 1, pz - 1, px + 1, y + 1, pz + 1, "chiseled_stone_bricks"); w.cyl(px, pz, 1, y + 2, y + h, "stone_bricks")
        if h < 6: w.tube([(px + 3, y + 1.4, pz + 1), (px + 8 * math.cos(a + 1), y + 1.4, pz + 6 * math.sin(a + 1))], 1.2, "stone_bricks", only="air")
    g = bl.rng(4)
    for i in range(26):             # 땅에 박힌 창대와 방패
        a = g.random() * 6.3; q = g.uniform(27, 40); px, pz = x + q * math.cos(a), z + q * math.sin(a); yy = w.g(px, pz)
        if yy < SEA + 4 or abs(px) < 6 and pz > z: continue
        L = g.uniform(3, 7); w.line((px, yy, pz), (px + g.uniform(-2.5, 2.5), yy + L, pz + g.uniform(-2.5, 2.5)), "stripped_spruce_log" if i % 3 else "spruce_fence")
        if i % 6 == 0: no.round_shield(w, px + 3, w.g(px + 3, pz) + 1, pz, 2.6, a, .5, (("red_wool", "white_wool"), ("green_wool", "yellow_wool"), ("brown_wool", "white_wool"))[i // 6 % 3])
    for i, (px, pz, art, cl) in enumerate(((21, 122, COIN, "green_wool"), (12, 88, HORN, "red_wool"), (-26, 124, HAND, "gray_wool"), (-24, 88, POT, "brown_wool"))): ha.flagpole(w, px, pz, cl, "yellow_wool" if i == 0 else "bone_block" if i != 3 else "bone_block", art, 10)


# ---------------------------------------------------------------- 네 왕의 방

def colosseum(w):
    """오크 왕의 투기장. 바닥 지름 61칸, 반지름 31~38의 관람석 네 단, 39~40의 외벽. 앞은 12칸, 뒤는 25칸."""
    x, z = ORCK; y = OY; X, Z = w.X, w.Z; r = w.dist(x, z); th = np.arctan2(X - x, Z - z)          # 0이 남쪽
    w.paint((r < 52) & (r > 40), "coarse_dirt"); w.paint(np.abs(r - 51) < .7, "stripped_oak_log")
    m = arena(w, x, y, z, lambda a, c: np.hypot(a, c) / 30.6, "packed_mud", 40, 4, "dirt"); w.paint(m & (np.abs(r - 20.5) < .55), "red_terracotta"); w.paint(m & (r > 29.6), "coarse_dirt")
    top = 12 + 13 * smooth(1.2, 2.5, np.abs(th)); door = (np.abs(X - x) <= 4) & (Z > z); ring = (r > 30.6) & (r <= 42)
    j, i = np.nonzero(ring & ~door)
    for a, b in zip(i - w.half, j - w.half):
        q = math.hypot(a - x, b - z); t = abs(th[b + w.half, a + w.half]); h = int(round(top[b + w.half, a + w.half]))
        if q <= 38.5:
            n = min(3, int((q - 30.6) // 2)); f = 3 + n * 2; w.box(a, y - 3, b, a, y + f - 1, b, "spruce_planks"); w.set(a, y + f, b, "stripped_spruce_log" if (q - 30.6) % 2 < 1 else "spruce_planks"); w.box(a, y + f + 1, b, a, y + 30, b, "air")
            if q < 31.6: w.box(a, y, b, a, y + 3, b, "dark_oak_planks"); w.set(a, y + 4, b, "spruce_fence")
        elif q <= 40.6: w.box(a, y - 4, b, a, y + 3, b, "cobblestone"); w.box(a, y + 4, b, a, y + h, b, "dark_oak_planks")
        elif int((th[b + w.half, a + w.half] + math.pi) * 40) % 9 < 3: w.box(a, y - 4, b, a, y + 4, b, "stone_bricks"); w.box(a, y + 5, b, a, y + h + 2, b, "spruce_log"); w.set(a, y + h + 3, b, "bone_block"); w.set(a, y + h + 4, b, "pointed_dripstone") if q > 41 else None
        else: w.box(a, y - 4, b, a, y + 2, b, "stone_bricks")
        # 뒤쪽 관람석 위의 붉은 천. 안쪽으로 세 칸마다 한 칸씩 내려온다
        if t > 1.25 and 30.6 < q <= 41 and int(t * 40) % 21 > 1 and abs(t - math.pi) > .16: w.set(a, y + h - int((41 - q) // 3), b, "red_wool")
    for s in range(24):             # 천을 받치는 기둥과 등불
        a = math.pi * 2 * s / 24 + .13
        if abs(((a + math.pi) % (2 * math.pi)) - math.pi) < 1.3: continue
        px, pz = round(x + 33 * math.sin(a)), round(z + 33 * math.cos(a)); h = int(12 + 13 * float(smooth(1.2, 2.5, abs(((a + math.pi) % (2 * math.pi)) - math.pi)))); w.box(px, y + 5, pz, px, y + h - 2, pz, "spruce_log"); w.set(px + (1 if px < x else -1), y + h - 4, pz, "lantern[hanging=true]"); w.set(px + (1 if px < x else -1), y + h - 3, pz, "spruce_log[axis=x]")
    # 북쪽의 왕의 자리: 소머리뼈 깃발과 뿔
    n = z - 38; w.box(x - 5, y + 9, n - 2, x + 5, y + 27, n, "dark_oak_planks"); w.box(x - 6, y + 9, n - 3, x - 6, y + 29, n + 1, "spruce_log"); w.box(x + 6, y + 9, n - 3, x + 6, y + 29, n + 1, "spruce_log"); w.box(x - 6, y + 28, n - 3, x + 6, y + 28, n + 1, "spruce_planks"); w.set(x, y + 29, n, "campfire")
    skull = ["#.......#", "##.....##", ".#######.", "..#####..", "..#.#.#..", "...###...", "...###...", "....#...."]
    for r0 in range(13):
        for q in range(-4, 5):
            if r0 > 10 and (q + r0) % 2: continue
            on = 1 <= r0 <= 8 and skull[r0 - 1][q + 4] == "#"; w.set(x + q, y + 26 - r0, n + 1, "bone_block" if on else "red_wool")
    for sg in (-1, 1): horn(w, x + sg * 6, y + 29, n - 1, sg, 9); w.box(x + sg * 6, y + 10, n + 2, x + sg * 6, y + 10, n + 2, "stone_bricks"); w.set(x + sg * 6, y + 11, n + 2, "campfire")
    # 남쪽 문
    s = z + 41; w.box(x - 4, y, z + 30, x + 4, y, s + 3, "stone_bricks"); w.box(x - 4, y + 1, z + 28, x + 4, y + 8, s + 3, "air")
    for sg in (-1, 1): w.box(x + sg * 5, y - 2, z + 30, x + sg * 7, y + 5, s + 2, "stone_bricks"); w.box(x + sg * 5, y + 6, z + 36, x + sg * 6, y + 12, s + 1, "spruce_log"); w.set(x + sg * 6, y + 6, s + 2, "campfire"); horn(w, x + sg * 6, y + 13, s, sg, 10)
    w.box(x - 6, y + 9, z + 37, x + 6, y + 11, s + 1, "spruce_planks"); w.box(x - 8, y + 12, z + 37, x + 8, y + 12, s + 1, "stripped_spruce_log[axis=x]")
    for i in range(6): w.box(x - 2 + i // 5, y + 11 - i, s + 2, x + 2 - i // 5, y + 11 - i, s + 2, "red_wool")
    for a, c in ROOMS["orc"]["stake"]: w.box(x + a, y + 1, z + c, x + a, y + 3, z + c, "stripped_oak_log"); w.set(x + a, y + 4, z + c, "iron_block"); w.set(x + a, y, z + c, "iron_block"); [w.set(x + a + u, y + 1, z + c + v, "iron_chain[axis=%s]" % ("z" if u else "x")) for u, v in ((1, 0), (-1, 0), (0, 1), (0, -1))]
    for a, c in ROOMS["orc"]["flag"]: ha.flagpole(w, x + a, z + c, "red_wool", "bone_block", HORN, 9, y=y)
    mark(w, x, y, z, "orc", "orc"); w.points["orc_throne"] = (x, y + 1, z + 34)


def horn(w, x, y, z, sg, h):
    """바깥으로 휘어 올라 안으로 굽는 뿔."""
    w.tube([(x + sg * (1 + 4.4 * math.sin(t * 2.6)) * h / 10, y + h * t, z, 1.5 - t) for t in np.linspace(0, 1, 9)], 1, "bone_block")


def goblin_hall(w):
    """고블린 왕의 소굴. 통나무를 둘러 세운 65x61칸의 마당과 큰 버섯들."""
    x, z = GOBK; y = GY; X, Z = w.X, w.Z; E = lambda a, c: room_edge("goblin", a, c, 8, .08, 5)
    m = arena(w, x, y, z, E, "moss_block", 34, 4, "dirt"); r = w.dist(x, z); w.paint(m & (r < 24), "packed_mud"); w.paint(m & (np.abs(r - 24) < .7), "stripped_oak_log")
    e = E(X - x, Z - z); j, i = np.nonzero((e > 1) & (e < 1.075))
    for a, b in zip(i - w.half, j - w.half):
        if abs(a - x) < 5 and b > z: continue
        h = 11 + (a * 7 + b * 5) % 4; w.box(a, y - 3, b, a, y + h, b, "dark_oak_log"); w.set(a, y + 8, b, "stripped_oak_log")
    s = z + 31; w.box(x - 4, y, s - 3, x + 4, y, s + 6, "packed_mud"); w.box(x - 4, y + 1, s - 3, x + 4, y + 9, s + 6, "air")
    for sg in (-1, 1): w.box(x + sg * 5, y, s - 1, x + sg * 6, y + 12, s + 1, "oak_log"); w.set(x + sg * 5, y + 6, s + 2, "lantern")
    w.box(x - 7, y + 10, s, x + 7, y + 12, s, "oak_planks")
    for i, (a, c) in enumerate(ROOMS["goblin"]["lever"]):
        w.box(x + a - 1, y, z + c - 1, x + a + 1, y, z + c + 1, "mossy_cobblestone"); w.set(x + a, y + 1, z + c, "mossy_cobblestone"); w.set(x + a, y + 2, z + c, "lever[face=floor]")
        d = [(8, 0), (0, 8)][i % 2]; col = ("red", "orange", "yellow", "lime", "light_blue", "purple")[i]; w.set(x + a, y, z + c + (2 if c <= 0 else -2), f"{col}_concrete")
    for a, c in ROOMS["goblin"]["chest"]: w.box(x + a - 1, y, z + c - 1, x + a + 1, y, z + c + 1, "oak_planks"); w.set(x + a, y + 1, z + c, "chest[facing=%s]" % ("east" if a < 0 else "west"))
    # 북벽: 지렛대의 순서. 색 여섯을 왼쪽에서 오른쪽으로 읽는다
    n = max(next(q for q in range(z - 20, z - 40, -1) if w.get(x + a, y + 4, q) != "air") for a in range(-14, 15)) + 2
    w.box(x - 13, y + 1, n - 2, x + 13, y + 14, n - 1, "oak_planks"); w.walls(x - 14, y + 1, n - 1, x + 14, y + 15, n - 1, "dark_oak_log")
    for i, k in enumerate((2, 5, 0, 3, 1, 4)):
        px = x - 10 + i * 4; w.box(px - 1, y + 5, n - 1, px, y + 6, n - 1, ("red", "orange", "yellow", "lime", "light_blue", "purple")[k] + "_concrete")
        for t in range(i + 1): w.set(px - 1 + t % 2 * 1, y + 3 - t // 2, n - 1, "black_concrete")
    s_ = Struct(); ha.banner(s_, 0, 0, 0, 7, "green_wool", "yellow_wool", "oak_log", 3); s_.place(w, x, y + 14, n, 0)
    cap = [bl.mushroom(i, 13 + i * 3, 7 + i, "red_mushroom_block", glow="shroomlight") for i in range(4)]
    for i in range(11):
        a = i * 2 * math.pi / 11 + .3; px, pz = round(x + 44 * math.cos(a)), round(z + 42 * math.sin(a))
        if abs(px - x) < 14 and pz > z: continue
        cap[i % 4].place(w, px, w.g(px, pz) if w.g(px, pz) < y + 12 else y + 6, pz)
    bl.glow(w, x - 28, y + 8, z - 26, x + 28, z + 26, 12, 12); mark(w, x, y, z, "goblin", "goblin"); w.points["goblin_throne"] = (x, y + 1, z + 29)


def troll_cave(w):
    """트롤 왕의 늪 동굴. 73x67칸, 천장의 채광창 넷, 덮개 줄 끝은 바닥 바로 위까지 내려온다."""
    x, z = TROK; y = TY; X, Z = w.X, w.Z; E = lambda a, c: room_edge("troll", a, c, 8, .09, 5)
    m = arena(w, x, y, z, E, "packed_mud", 11, 4, "stone"); e = E(X - x, Z - z); hollow(w, m, np.full(e.shape, y, np.float32), y + 10 + 13 * np.sqrt(np.clip(1 - e ** 2, 0, 1)))
    w.paint(rim(m, 3), "moss_block"); w.paint(m & (np.abs(w.dist(x, z) - 20.5) < .6), "moss_block")
    j, i = np.nonzero(rim(m, 2) & (w.noise(13, 2, 5) > .05) & (np.abs(Z - z - 10) > 7)); w.b[y - w.ymin, j, i] = B("water"); w.b[y - 1 - w.ymin, j, i] = B("clay")
    w.box(x + 26, y + 1, z + 7, x + 54, y + 6, z + 13, "air"); w.box(x + 26, y, z + 7, x + 40, y, z + 13, "packed_mud")
    for q in range(x + 34, x + 56): yy = y if q < x + 38 else SEA + 1; w.box(q, yy - 3, z + 7, q, yy, z + 13, "packed_mud", only=["air", "water", "stone", "andesite", "grass_block", "dirt", "moss_block", "mud"]) if w.get(q, yy, z + 10) != "spruce_planks" else None
    for a, c in ROOMS["troll"]["rope"]:       # 채광창 5x5와 줄
        px, pz = x + a, z + c; t = y + 9
        for q in range(y + 9, 170): w.box(px - 2, q, pz - 2, px + 2, q, pz + 2, "air")
        while w.get(px, t, pz) == "air" and w.get(px + 3, t, pz) == "air" and t < 150: t += 1
        w.walls(px - 3, t + 1, pz - 3, px + 3, t + 1, pz + 3, "mossy_cobblestone"); w.box(px - 2, t + 2, pz, px + 2, t + 2, pz, "stripped_mangrove_log[axis=x]"); w.box(px, y + 2, pz, px, t + 1, pz, "iron_chain"); w.set(px, y + 1, pz, "tripwire_hook[facing=south]") if False else None; w.box(px - 1, y, pz - 1, px + 1, y, pz + 1, "moss_block")
    for a, c in ROOMS["troll"]["brazier"]: w.box(x + a - 1, y, z + c - 1, x + a + 1, y + 1, z + c + 1, "mossy_cobblestone"); w.set(x + a, y + 2, z + c, "campfire")
    a, c = ROOMS["troll"]["torch"][0]; w.box(x + a - 1, y, z + c, x + a + 1, y, z + c + 2, "mossy_cobblestone"); w.box(x + a - 1, y + 1, z + c + 2, x + a + 1, y + 1, z + c + 2, "barrel[facing=up]"); w.set(x + a - 1, y + 2, z + c + 2, "torch"); w.set(x + a + 1, y + 2, z + c + 2, "torch")
    g = bl.rng(4)
    for i in range(60):       # 벽을 덮은 잎과 덩굴
        t = g.random() * 6.3; q = next((k for k in np.arange(12, 45, .5) if w.get(round(x + k * math.cos(t)), y + 6, round(z + k * math.sin(t))) != "air"), 40); px, pz = round(x + (q - .6) * math.cos(t)), round(z + (q - .6) * math.sin(t))
        if abs(pz - z - 10) < 6 and px > x: continue
        h = int(g.uniform(5, 12)); w.ball(px, y + h, pz, 2, 1.6, 2, "moss_block", only="solid"); w.box(px, y + h - int(g.uniform(2, 5)), pz, px, y + h, pz, "mangrove_leaves", only="air")
    s_ = Struct(); ha.banner(s_, 0, 0, 0, 7, "gray_wool", "bone_block", "mangrove_log", 2); n = next(q for q in range(z - 20, z - 40, -1) if w.get(x, y + 8, q) != "air") + 1; s_.place(w, x, y + 10, n, 0)
    bl.glow(w, x - 34, y + 8, z - 32, x + 34, z + 32, 9, 11); mark(w, x, y, z, "troll", "troll"); w.points["troll_throne"] = (x + 33, y + 1, z + 10)


def kitchen(w):
    """오거 왕의 부엌. 하늘이 열린 79x69칸의 바위 마당. 큰 솥 넷에는 두 사람이 숨는 틈이 있다."""
    x, z = OGRK; y = RY; X, Z = w.X, w.Z; E = lambda a, c: room_edge("ogre", a, c, 8, .08, 5)
    m = arena(w, x, y, z, E, "mud_bricks", 60, 5, "stone"); w.paint(rim(m, 2), "cobblestone"); w.paint(m & (np.abs(w.dist(x, z) - 20.5) < .6), "cobblestone")
    e = E(X - x, Z - z); j, i = np.nonzero((e > 1) & (e < 1.06))
    for a, b in zip(i - w.half, j - w.half):
        if abs(a - x) < 5 and b > z: continue
        w.box(a, y - 5, b, a, y + 3 + (a * 3 + b * 5) % 7 // 4, b, "cobblestone")
    w.box(x - 4, y, z + 32, x + 4, y, z + 42, "cobblestone"); w.box(x - 4, y + 1, z + 32, x + 4, y + 9, z + 42, "air")
    for a, c in ROOMS["ogre"]["pot"]:
        px, pz = x + a, z + c; sg = 1 if a < 0 else -1
        w.box(px - 3, y, pz - 3, px + 3, y, pz + 3, "cobblestone"); w.shape(px - 4, y + 2, pz - 4, px + 4, y + 8, pz + 4, lambda u, v, t: np.hypot(np.hypot(u - px, t - pz) / 3.7, (v - y - 5.4) / 4.4) < 1, "polished_blackstone"); w.cyl(px, pz, 3.6, y + 8, y + 8, "polished_blackstone", inner=2.4); w.cyl(px, pz, 2.4, y + 7, y + 7, "orange_concrete"); w.cyl(px, pz, 2.4, y + 8, y + 9, "air")
        for u in (-3, 3):
            for v in (-3, 3): w.box(px + u, y + 1, pz + v, px + u, y + 2, pz + v, "cobblestone")
        w.box(px - 1, y + 1, pz - 1, px + 1, y + 1, pz + 1, "campfire")
        w.box(px + sg * 2, y + 1, pz - 2, px + sg * 3, y + 3, pz + 1, "air"); w.box(px + sg * 2, y, pz - 2, px + sg * 3, y, pz + 1, "polished_andesite")     # 두 사람이 설 2x4칸
    for a, c in ROOMS["ogre"]["board"]: w.box(x + a - 3, y + 1, z + c - 1, x + a + 3, y + 1, z + c + 1, "stripped_spruce_log[axis=x]"); w.box(x + a - 2, y + 2, z + c, x + a - 1, y + 2, z + c, "red_terracotta"); w.set(x + a + 1, y + 2, z + c, "melon"); w.set(x + a + 2, y + 2, z + c, "iron_block")
    for a, c, k in ((-33, 0, 3), (33, 0, 1), (-14, 30, 0), (14, 30, 0)):
        for u in range(-3, 4): px, pz = (x + a, z + c + u) if k in (1, 3) else (x + a + u, z + c); w.set(px, y + 1, pz, "spruce_planks"); w.set(px, y + 2, pz, ("melon", "red_terracotta", "barrel[facing=up]", "pumpkin")[(u + 3) % 4]) if u % 2 else None
    for sg in (-1, 1): w.box(x + sg * 5, y, z + 33, x + sg * 6, y + 9, z + 35, "cobblestone"); w.set(x + sg * 5, y + 10, z + 34, "campfire"); ha.flagpole(w, x + sg * 14 - 3, z - 33, "brown_wool", "bone_block", POT, 12, y=y)
    mark(w, x, y, z, "ogre", "ogre"); w.points["ogre_throne"] = (x, y + 1, z + 32)


def wind(w):
    """바람의 언덕. 높이 7칸의 풍향계 여섯이 봉헌대를 둘러싼다."""
    x, z = WIND; y = WY; X, Z = w.X, w.Z; r = w.dist(x, z)
    w.shape(x - 12, y + 1, z - 12, x + 12, y + 24, z + 12, lambda a, b, c: np.hypot(a - x, c - z) < 12, "air"); w.paint(r < 11.4, "calcite"); w.paint(np.abs(r - 11) < .6, "polished_andesite"); w.paint((r < 11) & ((X == x) | (Z == z)), "polished_andesite")
    altar(w, x, y, z, "calcite", "polished_andesite", "smooth_quartz_stairs", "campfire")
    for i, (a, c) in enumerate(((8, 0), (4, 7), (-4, 7), (-8, 0), (-4, -7), (4, -7))):
        px, pz = x + a, z + c; w.set(px, y, pz, "polished_andesite"); w.box(px, y + 1, pz, px, y + 6, pz, "spruce_log"); w.set(px, y + 1, pz, "polished_andesite")
        t = i * 1.047 + .5; ux, uz = (1, 0) if i % 2 else (0, 1); sg = 1 if i < 3 else -1
        for q in range(-2, 4): w.set(px + ux * q * sg, y + 7, pz + uz * q * sg, "waxed_cut_copper")
        w.set(px + ux * 3 * sg, y + 8, pz + uz * 3 * sg, "gold_block"); w.set(px - ux * 2 * sg, y + 8, pz - uz * 2 * sg, "red_wool"); w.set(px - ux * 3 * sg, y + 7, pz - uz * 3 * sg, "red_wool"); w.points[f"vane_{i + 1}"] = (px, y + 1, pz)
    w.points["ember_vanaheim"] = (x + 4, y + 1, z + 1)


def tide(w):
    """히든: 냐르드의 밀물 성소. 동쪽 앞바다의 작은 섬. 반쪽 선체가 벽이고 물때 선이 세 줄이다."""
    x, z = TIDE; X, Z = w.X, w.Z; n = w.noise(14, 3, 77) * 2; r = np.hypot((X - x) / 1.25, Z - z) + n
    j, i = np.nonzero(r < 21); y = SEA + 1
    for a, b in zip(i - w.half, j - w.half):
        q = r[b + w.half, a + w.half]; h = y if q < 17 else y - 1 if q < 19 else y - 3; w.box(a, 36, b, a, h - 1, b, "sandstone", only=["water", "air"]); w.box(a, h, b, a, y + 30, b, "air"); w.set(a, h, b, "grass_block" if q < 14 else "sand") if h > SEA - 1 else (w.set(a, h, b, "sand"), w.box(a, h + 1, b, a, SEA, b, "water"))
    k = 0                      # 북쪽을 막아선 반쪽 선체. 늑재 일곱과 젖은 널
    for i in range(-20, 21):
        t = i / 20; px = x + i; pz = round(z - 15 - 5 * (1 - t * t)); h = round(9 + 5 * (1 - t * t))
        for q in range(h + 1):
            b = "stripped_spruce_wood" if q in (3, 6, 9) else "dark_oak_planks"; c = pz - round(max(0, q - 5) * .3); w.box(px, y - 2 + q, c - 1, px, y - 2 + q, c, b)
        if i % 6 == 0: w.box(px, y - 2, pz + 1, px, y + h, pz + 1, "stripped_dark_oak_log"); w.set(px, y + h + 1, pz, "stripped_dark_oak_log")
        else:
            sag = round(2.4 * math.sin((i % 6) / 6 * math.pi)); w.box(px, y + h - 3 - sag, pz + 1, px, y + h - sag, pz + 1, "orange_wool" if i // 6 % 2 else "red_wool")
    w.paint((r < 15) & (Z < z - 5) & (Z > z - 16), "dark_oak_planks"); w.paint((r < 15) & (np.abs(Z - z + 4 - n) < 1.2), "sand")
    s = no.boat_wreck(3); s.place(w, x - 20, y, z + 5, 0, "air")
    for a, b in ((15, 6), (12, 11), (-6, 15)): w.cyl(x + a, z + b, 3, y, y, "water"); w.cyl(x + a, z + b, 3, y - 1, y - 1, "sea_lantern")
    w.box(x - 1, y + 1, z - 12, x + 1, y + 1, z - 11, "prismarine_bricks"); w.set(x, y + 2, z - 12, "conduit"); w.set(x - 1, y + 2, z - 12, "candle[candles=3,lit=true]"); w.set(x + 1, y + 2, z - 12, "candle[candles=2,lit=true]")
    w.rescan(); w.points["tide_shrine"] = (x, y + 1, z + 2)
    # 물속 바위 징검다리: 나루의 동쪽 기슭에서
    a = curve([(70, 214), (84, 226), (98, 240), (106, 252)], 4)
    for q, (px, pz) in enumerate(a):
        if w.g(px, pz) < SEA + 1: w.cyl(px, pz, 2.4, 44, SEA, "stone"); w.cyl(px, pz, 2, SEA, SEA, "mossy_cobblestone")
    w.rescan()


# ---------------------------------------------------------------- 나무와 소품

def treehouse(w, x, z, seed):
    """큰 나무 위의 고블린 창고."""
    y = w.g(x, z); g = bl.rng(seed); h = 20 + seed % 5; w.tube([(x, y - 2, z, 3), (x, y + 6, z, 2), (x + 1, y + h, z, 1.4)], 2, "oak_wood")
    for a in range(6): t = a * 1.047; w.tube([(x + math.cos(t) * 1.5, y + 3, z + math.sin(t) * 1.5, 1), (x + math.cos(t) * 5, y - 1, z + math.sin(t) * 5, .8)], 1, "oak_wood")
    for a in range(5): t = a * 1.257 + g.random(); r = g.uniform(4, 7); w.ball(x + r * math.cos(t), y + h + g.uniform(-2, 3), z + r * math.sin(t), 5, 3, 5, "oak_leaves", only="air", rough=.3, seed=seed + a)
    w.ball(x, y + h + 4, z, 6, 3.4, 6, "oak_leaves", only="air", rough=.3, seed=seed)
    f = y + 9; w.cyl(x, z, 6, f, f, "oak_planks"); w.cyl(x, z, 6.2, f + 1, f + 1, "oak_fence", inner=5.4); w.box(x - 4, f + 1, z - 4, x - 1, f + 4, z - 2, "stripped_oak_log"); w.box(x - 3, f + 1, z - 3, x - 2, f + 3, z - 2, "air"); w.box(x - 5, f + 5, z - 5, x, f + 5, z - 1, "green_wool")
    for a, c in ((3, 3), (4, 1), (2, 4)): w.set(x + a, f + 1, z + c, "barrel[facing=up]")
    w.box(x, y + 1, z + 7, x, f, z + 7, "oak_log"); w.box(x, y + 1, z + 8, x, f, z + 8, "ladder[facing=south]"); w.box(x - 1, f + 1, z + 5, x + 1, f + 2, z + 7, "air"); w.set(x, f, z + 6, "oak_planks"); w.set(x, f + 1, z - 5, "lantern")


def jar(w, x, y, z, r):
    """오거가 쓰는 큰 항아리. 어깨에 띠 두 줄."""
    h = r * 2.3
    def prof(v): t = np.clip(v / h, 0, 1); return r * (.62 + .9 * np.sin(np.clip(t * 1.25, 0, 1) * math.pi) * .42 + .0) * np.where(t > .78, .62 + .5 * np.abs(t - .9) * 4 * .5, 1)
    w.shape(x - r - 2, y - 1, z - r - 2, x + r + 2, y + h, z + r + 2, lambda a, b, c: np.hypot(a - x, c - z) <= prof(b - y), "terracotta")
    w.shape(x - r - 2, y + 3, z - r - 2, x + r + 2, y + h + 1, z + r + 2, lambda a, b, c: np.hypot(a - x, c - z) <= prof(b - y) - 1.6, "air", only=["terracotta"])
    for q in (.46, .62): w.shape(x - r - 2, y + int(h * q), z - r - 2, x + r + 2, y + int(h * q), z + r + 2, lambda a, b, c: np.hypot(a - x, c - z) <= r + 2, "brown_terracotta" if q < .5 else "white_terracotta", only=["terracotta"])


def mesa(w, x, z, r, h, seed):
    """꼭대기가 평평하고 옆이 곧은 바위. 위에는 풀이 있다."""
    y = w.g(x, z); R = int(r) + 3; n = w.noise(9, 2, seed + 40)[z - R + w.half:z + R + 1 + w.half, x - R + w.half:x + R + 1 + w.half] * 2.2
    a, c = np.meshgrid(np.arange(-R, R + 1), np.arange(-R, R + 1)); d = np.hypot(a, c) + n
    for q in range(-3, h + 1):
        m = d < r - .9 * (q > h * .55) - .8 * (q > h * .8); w.put(x - R, y + q, z - R, m[None], "grass_block" if q == h else "andesite" if q % 6 == 3 else "stone")
        if q < h and q in (int(h * .55), int(h * .8)): w.put(x - R, y + q, z - R, (m & (d >= r - .9 - .8 * (q > h * .7)))[None], "grass_block")


def dress(w, p, road, zone, far, coast):
    X, Z = w.X, w.Z; s = slope(w.H); near = np.minimum.reduce([road, p.near(w) - 9.5, w.dist(*GOBK) - 50, w.dist(*ORCK) - 52, np.maximum(np.abs(X - OGRK[0]) - 44, np.abs(Z - OGRK[1]) - 40), w.dist(*TROK) - 46, w.dist(*WIND) - 21, w.dist(0, 110) - 26, np.maximum(np.abs(X) - 62, np.abs(Z - 185) - 36), w.dist(*TIDE) - 30])
    ok = (near > 4.5) & (s < 1) & (w.H > SEA) & (np.maximum(np.abs(X), np.abs(Z)) < 362); go, orc, tr, og = (zone[k] > .5 for k in ("goblin", "orc", "troll", "ogre")); rest = ~(go | orc | tr | og)
    # 고블린 숲: 나무 위 창고, 큰 붉은 버섯, 빽빽한 참나무
    big = w.scatter(ok & go & (near > 9), 34, 2)
    for i, (x, z) in enumerate(big[:9]): treehouse(w, x, z, i)
    b = np.minimum.reduce([w.dist(*q) for q in big[:9]] + [np.full(X.shape, 99.)]); shroom = [bl.mushroom(i, 9 + i * 3, 5 + i, "red_mushroom_block", glow="shroomlight") for i in range(4)]
    m = w.scatter(ok & go & (b > 13) & (near > 7), 19, 3); bl.sprinkle(w, shroom, m, 3, sink=1); b = np.minimum.reduce([b] + [w.dist(*q) + 3 for q in m])
    oak = [bl.round_tree(i, 9 + i, 3.6 + i * .2, "oak_log", "oak_leaves", ry=.8) for i in range(6)]
    bl.sprinkle(w, oak, w.scatter(ok & go & (b > 9), 11, 4), 4); bl.sprinkle(w, oak, w.scatter(ok & rest & (far < .8) & (coast < -20), np.where(w.noise(40, 3, 9) > 0, 9, 17), 5), 5)
    bl.sprinkle(w, [no.fir(i, 11 + i * 2, 3.2 + i * .2) for i in range(4)], w.scatter(ok & (far > .25) & (w.H < 160), 11, 6), 6)
    # 오크 평원: 전장 밖의 붉은 천막과 모닥불
    t = [q for q in w.scatter(ok & orc & (near > 8), 24, 7)][:14]
    for i, (x, z) in enumerate(t):
        y = w.g(x, z); bl.tent("red", 3 + i % 2, 6 + i % 2 * 2).place(w, x, y, z, i % 4, "air")
    ac = [bl.round_tree(20 + i, 7 + i, 3.6, "acacia_log", "acacia_leaves", ry=.4) for i in range(4)]; q = np.minimum.reduce([w.dist(*a) for a in t]); bl.sprinkle(w, ac, w.scatter(ok & orc & (q > 10), 21, 8), 8)
    # 트롤 늪: 물에 발을 담근 버드나무
    wil = [bl.willow(i, 10 + i, 5.5 + i * .4) for i in range(5)]
    for i, (x, z) in enumerate(w.scatter(tr & (near > 5.5) & (s < 1.4) & (w.H > SEA - 3), 15, 9)): wil[i % 5].place(w, x, w.g(x, z) + 1, z, i % 4, "air")
    for x, z in w.scatter(tr & (w.H < SEA) & (road > 3), 5, 10):
        if w.get(x, SEA + 1, z) == "air" and "water" in w.get(x, SEA, z): w.set(x, SEA + 1, z, "lily_pad")
    # 오거 고원: 바위와 흙으로 빚은 큰 항아리
    pots = w.scatter(ok & og & (near > 13), 46, 11)[:7]
    for i, (x, z) in enumerate(pots): jar(w, x, w.g(x, z), z, 6 + i % 3 * 1.6)
    q = np.minimum.reduce([w.dist(*a) for a in pots])
    for i, (x, z) in enumerate(w.scatter(ok & og & (q > 15) & (near > 9), 30, 12)): mesa(w, x, z, 5 + i % 4 * 1.6, 6 + i % 5 * 3, i)
    bl.sprinkle(w, oak, w.scatter(ok & og & (q > 14) & (w.noise(34, 3, 61) > .12) & (w.H < 101), 12, 14), 14)
    for i, (x, z) in enumerate(w.scatter(ok & (rest | orc), 40, 13)): no.stone_pile(w, x, z, 2 + i % 2, i, "stone")
    for g, art, cl, mk in (("goblin_forest", COIN, "green_wool", "yellow_wool"), ("orc_plain", HORN, "red_wool", "bone_block"), ("troll_swamp", HAND, "gray_wool", "bone_block"), ("ogre_plateau", POT, "brown_wool", "bone_block")):
        for sp in p.of(g)[::2]:
            for dx, dz in ((13, -12), (-14, 12), (13, 12), (-14, -12)):
                x, z = sp[2] + dx, sp[3] + dz
                if road[z + w.half, x + w.half] > 5 and w.g(x, z) > SEA and w.get(x, w.g(x, z) + 1, z) == "air" and abs(w.g(x, z) - sp[4]) < 5: ha.flagpole(w, x, z, cl, mk, art, 10); break
    w.rescan(); near = np.minimum(road, p.near(w) - 4.5) > 3.4
    w.grow(near & ~orc, .16, Mix("short_grass", 8, "fern", 2, "dandelion", .5, "poppy", .4, "azure_bluet", .4), ["grass_block", "moss_block"]); w.grow(near & orc, .12, Mix("short_grass", 6, "dead_bush", .3), ["grass_block"]); w.grow(near & go, .07, Mix("large_fern", 1, "red_mushroom", 1, "brown_mushroom", .6), ["grass_block"])


SHOTS = [
    ("00_bird", (0, 250, 330), (-6, 60, 60), {"fog": 1 / 4000}), ("01_port", (-6, 92, 262), (0, 70, 176), {}), ("02_ruin", (-3, 88, 133), (0, 84, 90), {"biome": "vanaheim_ruin"}), ("03_goblin", (150, 118, 150), (132, 80, 96), {"biome": "vanaheim_goblin"}),
    ("04_gobking", (235, 112, 82), (235, 84, 30), {"biome": "vanaheim_goblin"}), ("05_colosseum", (58, 112, -50), (35, 92, -118), {"biome": "vanaheim_orc"}), ("06_arena", (35, 98, -100), (35, 98, -160), {"biome": "vanaheim_orc"}), ("07_troll", (-64, 74, 122), (-120, 64, 140), {"biome": "vanaheim_troll"}),
    ("08_trocave", (-196, 72, 116), (-240, 70, 96), {"biome": "vanaheim_troll", "gain": 1.3}), ("09_ogre", (-70, 124, 40), (-140, 96, -40), {"biome": "vanaheim_ogre"}), ("10_kitchen", (-205, 128, -78), (-205, 108, -130), {"biome": "vanaheim_ogre"}), ("11_tide", (122, 82, 296), (122, 66, 250), {}),
    ("12_wind", (124, 113, 4), (108, 106, -18), {}),
]
