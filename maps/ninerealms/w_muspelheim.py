"""무스펠헤임. 디자인 v7 62~71쪽. 용암 바다에 뜬 검은 땅. 야영지 앞의 능선을 넘으면 잿빛 들판, 용암 강의 세 섬, 화산 기슭이 차례로 이어지고 화산 속에 수르트의 궁전이 있다.
불의 문은 용암 강의 동쪽 끝, 불과 서리의 경계는 서쪽에 숨어 있다. 좌표는 모두 도착 지점이 (0, 0)이다(plan.At)."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *
from w_niflheim import ice

G, IY, LAVA, FOOT, F = 80, 76, 72, 88, 92     # 들판, 용암 강의 섬, 용암, 기슭, 궁전의 바닥
SEA = 62
PAL = (0, -382)             # 궁전의 가운데. 도면의 (0, -360)은 기슭의 정예 자리와 겹쳐서 북쪽으로 22칸 옮겼다
VOL = (0, -458)             # 분화구
GATE = (125, -165)
RIFT = (-172, -98)          # 불과 서리의 경계
BARN = (-146, -250)
BLACK, ROCK, TRIM = "polished_blackstone_bricks", "basalt", "polished_blackstone"
RIVER = [(-260, -172), (-150, -160), (-80, -152), (-35, -158), (20, -172), (68, -192), (112, -178), (150, -172)]
ROADS = dict(main=[(0, 8), (-8, -8), (-12, -24), (-14, -40), (-14, -58), (4, -68), (34, -74), (35, -88), (22, -94), (9, -100), (8, -116), (-10, -126), (-35, -131)],
             foot=[(62, -224), (46, -229), (28, -227), (0, -227), (-20, -236), (-27, -250), (-26, -264), (-8, -274), (4, -286), (4, -304), (0, -316), (0, -324)],
             gate=[(36, -92), (62, -95), (84, -112), (106, -132), (121, -145), (125, -154)], barn=[(-27, -262), (-56, -267), (-92, -258), (-120, -250)], rift=[(-14, -60), (-50, -66), (-90, -78), (-126, -90), (-146, -94)])


def build():
    w = World("muspelheim", 768, -64, 320, "muspelheim"); p = Plan("muspelheim"); o = At(w, *ORIGIN["muspelheim"]); X, Z = o.X, o.Z
    n1, n2, n3 = w.noise(140, 4, 1), w.noise(44, 4, 2), w.noise(18, 3, 3); ridge = w.noise(80, 5, 7, ridged=True); fine = w.noise(30, 4, 8, ridged=True)
    e = np.hypot(X / 224, (Z + 185) / 256) + n2 * .06 + n3 * .025; land = 1 - smooth(.965, 1.0, e)
    H = G + n1 * 3 + n2 * 4 + smooth(-205, -235, Z) * (FOOT - G) + smooth(.80, .95, e) * (6 + 10 * np.clip(fine, 0, 1))
    H = H + 12 * np.exp(-((Z + 24 + n3 * 3) / 7) ** 2) * (1 - smooth(48, 80, np.abs(X)))      # 야영지 앞의 능선
    # 화산. 분화구의 둘레는 궁전의 용마루보다 20칸 넘게 높다
    v = np.hypot((X - VOL[0]) / 1.12, Z - VOL[1]) + n3 * 5 + n2 * 9; cone = np.clip((150 - v) / 122, 0, 1); H = H + 92 * cone ** 1.35 + 14 * fine * np.clip(cone * (1 - cone) * 4, 0, 1); H = np.where(v < 28, np.minimum(H, 150 + np.maximum(0, v - 20) * 4), H)
    west = np.exp(-(((X + 176) / 44) ** 2 + ((Z + 175) / 60) ** 2) ** 2); H = H + west * 14 * (.4 + ridge * .8)
    H = lerp(np.float32(40) + n2 * 4, H, land)
    H = flat(w, H, *o.p(0, 2), 20, G, 10, wob=3); H = flat(w, H, *o.p(*RIFT), 27, G + 2, 9, wob=3); H = flat_box(w, H, *o.p(BARN[0] - 32, BARN[1] - 26), *o.p(BARN[0] + 28, BARN[1] + 26), FOOT + 2, 12)
    H = flat_box(w, H, *o.p(-54, -346), *o.p(54, -314), FOOT, 9); lv = dict(ash_plain=None, lava_river=IY, volcano_foot=FOOT); H = p.level(w, H, dict(ash_plain=G, lava_river=IY, volcano_foot=FOOT), r=11, fall=9)
    R = {}
    for k, pts in ROADS.items():
        ends = dict(main=(G, G), foot=(FOOT, FOOT), gate=(None, G), barn=(None, FOOT + 2), rift=(None, G + 2))[k]; c = curve([o.p(*q) for q in pts]); H, d = grade(w, H, c, 3.4, 6, sigma=9, ends=ends); R[k] = (c, d)
    road = np.minimum.reduce([v_[1] for v_ in R.values()])
    # 용암 강과 25x25칸의 세 섬
    river = curve([o.p(*q) for q in RIVER]); rd, _ = w.path_dist(river); rd = rd + n3 * 3; east = smooth(96, 122, X); bed = 1 - smooth(27 + east * 6, 33 + east * 6, rd); H = np.where(road < 4, np.where(rd < 29, np.minimum(H, 66), H), lerp(H, np.minimum(H, 66), bed))
    gx, gz = GATE; pen = np.minimum(np.hypot(X - gx, Z - gz + 0), np.where(Z > gz, np.abs(X - gx) + 4.2, 99)); H = np.where((pen < 10.5) & (np.abs(X - gx) < 7.7) & (Z < gz + 40), G, H); H = np.where((np.abs(X - gx) >= 7.7) & (np.abs(X - gx) < 26) & (Z < gz + 9) & (Z > gz - 28) | (np.abs(X - gx) < 7.7) & (Z < gz - 10) & (Z > gz - 26), 66, H)
    isl = p.near(w, "lava_river"); H = np.where(isl <= 12, IY, np.where(isl < 22, np.minimum(H, 66), H)); H = p.level(w, H, dict(ash_plain=G, lava_river=IY, volcano_foot=FOOT), r=9, fall=1.5)
    # 분화구에서 흘러내린 용암 줄기
    fl = {}
    for i, pts in enumerate(([(-20, -440), (-52, -410), (-78, -370), (-92, -330), (-104, -290), (-96, -240), (-84, -182)], [(20, -440), (56, -412), (84, -372), (104, -330), (112, -280), (108, -230), (112, -196)])): c = curve([o.p(*q) for q in pts]); fl[i], _ = w.path_dist(c)
    flow = np.minimum(fl[0], fl[1]) + n3 * 1.2; fm = (flow < 3.4) & (road > 5) & (H > 73); H = np.where(flow < 6, H + 1.5 * smooth(6, 3.4, flow), H); H = np.where(fm, H - 3, H)
    s = slope(H)
    top = layers(w, H, [(s > 1.0, ROCK), ((e > .95), ROCK)], "smooth_basalt"); sub = np.full(H.shape, B(ROCK), np.uint16); guard = np.minimum.reduce([road, isl - 14, p.near(w) - 9, np.where((np.abs(X - gx) < 12) & (np.abs(Z - gz) < 24), 0, 99), np.maximum(np.abs(X) - 56, np.abs(Z - PAL[1]) - 70)])
    w.terrain(H, top, sub, Mix("basalt", 1), 3, 5 * smooth(.9, 2, s) * smooth(4, 11, guard)); shade_rock(w, ROCK, "blackstone", None, 0, 300, 3, 13)
    w.water(LAVA, (rd < 60) & (e < .97) & (Z < -120), "lava", bottom=58); w.water(SEA, e > .94, "lava", bottom=30); w.water(162, v < 34, "lava", bottom=140); w.rescan()
    j, i = np.nonzero(fm); y = np.floor(w.H[j, i]).astype(int) + 1; w.b[y - w.ymin, j, i] = B("lava")
    w.rescan()
    for k in R: pave(w, R[k][1], 2.5 if k != "rift" else 1.6, "tuff_bricks", "polished_tuff", ["smooth_basalt", "basalt", "blackstone"])
    p.floor(w, {"ash_plain": ("tuff", "blackstone"), "lava_river": ("tuff_bricks", "smooth_basalt"), "volcano_foot": ("tuff_bricks", "orange_terracotta")})
    islands(w, o, p); camp(w, o); firegate(w, o); palace(w, o); barn(w, o); rift(w, o); w.rescan(); dress(w, o, p, road, e, rd, flow, v, s, isl)
    lamp = Struct(); lamp.box(0, 0, 0, 0, 2, 0, "polished_blackstone_wall"); lamp.set(0, 3, 0, "lantern")
    for k in R: lamps(w, R[k][0], lamp, 24, 4.4, skip=lambda a, b: p.busy(a, b) or o.dist(*GATE)[int(b) + w.half, int(a) + w.half] < 16 or rd[int(b) + w.half, int(a) + w.half] < 34 or o.dist(0, 0)[int(b) + w.half, int(a) + w.half] < 18)
    p.sign(w, "ash_plain", *o.p(-17, -32), 0, "crimson"); p.sign(w, "lava_river", *o.p(-29, -129), 0, "crimson"); p.sign(w, "volcano_foot", *o.p(56, -223), 0, "crimson")
    p.finish(w, dict(ash_plain=G - 12, lava_river=LAVA - 4, volcano_foot=FOOT - 12), dict(ash_plain=G + 34, lava_river=G + 34, volcano_foot=FOOT + 36))
    w.set_biome("muspelheim_lava", (rd < 44) & (e < .97)); w.set_biome("muspelheim_volcano", (np.abs(X) < 54) & (np.abs(Z - PAL[1]) < 54), F - 8, F + 64)
    o.point("arrival", 0, G + 1, 0, 180); o.point("portal_midgard", 0, G + 1, 14); o.point("ash_camp", 5, G + 1, -4); return w


def pyre(o, x, y, z, h=3, r=1):
    """불을 올린 검은 받침."""
    o.box(x - r, y - 3, z - r, x + r, y + h, z + r, BLACK); o.box(x - r, y + h - 1, z - r, x + r, y + h - 1, z + r, "shroomlight"); o.box(x - r - 1, y + h + 1, z - r - 1, x + r + 1, y + h + 1, z + r + 1, TRIM); o.box(x - r, y + h + 1, z - r, x + r, y + h + 1, z + r, "magma_block"); o.set(x, y + h + 2, z, "campfire")


def deck(o, a, b, width=7, block="tuff_bricks", rail="polished_blackstone_brick_wall"):
    """두 점을 잇는 돌다리. a, b는 (x, y, z). 가운데가 살짝 높다."""
    L = math.dist((a[0], a[2]), (b[0], b[2])); ux, uz = (b[0] - a[0]) / L, (b[2] - a[2]) / L; w = o.w; t = ((o.X - a[0]) * ux + (o.Z - a[2]) * uz); s = np.abs((o.X - a[0]) * uz - (o.Z - a[2]) * ux); m = (t > -1.5) & (t < L + 1.5) & (s <= width / 2 + .2)
    q = np.clip(t / L, 0, 1); y = a[1] + (b[1] - a[1]) * q + np.sin(q * math.pi) * min(3, L / 9); base = np.floor(y + .25); half = (y + .25 - base) > .5
    fill(w, m, base - 1, base, block); fill(w, m & half, base + 1, base + 1, block.replace("bricks", "brick") + "_slab"); fill(w, m, base + 2, base + 7, "air"); fill(w, m & ~half, base + 1, base + 1, "air")
    e = m & (s > width / 2 - .7); fill(w, e, base, base + 1, "polished_blackstone_bricks"); fill(w, e & (np.floor(t) % 2 == 0), base + 2, base + 2, rail)
    for f in (.0, .33, .67, 1.0) if L > 20 else (0, 1): px, pz = a[0] + ux * L * f, a[2] + uz * L * f; fill(w, m & (np.abs(t - L * f) < 1.5), 58, base - 2, BLACK, only=["air", "lava"])
    w.H[m] = (base + half)[m]


def islands(w, o, p):
    """25x25칸의 섬 셋. 가장자리에 한 칸 턱을 두르고 다리와 만나는 곳만 튼다."""
    for q in p.of("lava_river"):
        x, z, y = q[2], q[3], q[4]; m = np.maximum(np.abs(w.X - x), np.abs(w.Z - z)); fill(w, m <= 12, y - 16, y - 1, BLACK, only=["air", "lava", "basalt", "smooth_basalt", "blackstone"]); fill(w, (m <= 12) & (m > 4), y, y, "smooth_basalt"); fill(w, m == 12, y, y + 1, BLACK); fill(w, m == 11, y, y, TRIM); w.H[m <= 12] = y
        for a in (-12, 12):
            for b in (-12, 12): w.box(x + a, y + 1, z + b, x + a, y + 3, z + b, BLACK); w.set(x + a, y + 4, z + b, "campfire")
    for a, b in (((-35, G, -130), (-35, IY, -142)), ((-23, IY, -158), (8, IY, -167)), ((32, IY, -174), (56, IY, -191)), ((66, IY, -207), (63, FOOT, -223))): deck(o, a, b)


def camp(w, o):
    """잿더미 야영지. 줄무늬 천막 셋과 모닥불."""
    y = G; w.paint(np.hypot(o.X, o.Z - 2) + w.noise(9, 2, 60) * 3 < 13, "tuff"); bl.portal(9, BLACK, "lime_stained_glass", "sea_lantern", ("미드가르드",), "crimson").place(w, o.ox, y, 14 + o.oz, 2)
    o.box(8, y, -8, 10, y, -6, BLACK); o.set(9, y + 1, -7, "campfire")
    for x, z in ((-13, -2), (17, 2), (-13, 12)):       # 둥근 천막: 붉은 줄과 흰 줄
        g = o.g(x, z)
        for h in range(8):
            r = 4.4 - h * .6
            for a in range(-5, 6):
                for c in range(-5, 6):
                    d = math.hypot(a, c)
                    if r - 1.1 < d <= r and not (h < 3 and c < -1 and abs(a) < 2): o.set(x + a, g + 1 + h, z + c, "red_wool" if int((math.atan2(c, a) + 3.2) * 1.6) % 2 else "white_wool")
        o.box(x, g + 8, z, x, g + 10, z, "crimson_fence"); o.set(x, g + 1, z + 2, "barrel[facing=up]"); o.set(x + 1, g + 5, z, "lantern")
    for i, (x, z) in enumerate(((12, -10), (5, -10), (13, -5))): o.set(x, y + 1, z, "stripped_crimson_stem[axis=x]")
    for x in (-6, 6): pyre(o, x + (-4 if x < 0 else 4), y, -13, 2)


def firegate(w, o):
    """불의 문. 높이 13칸의 두 기둥 사이에 불의 고리가 서 있다. 양옆은 용암."""
    x, z = GATE; y = G; m = (np.abs(o.X - x) < 7.7) & (o.dist(x, z) < 11); fill(w, m, y - 16, y - 1, ROCK, only=["air", "lava"]); w.paint(m, "tuff_bricks"); w.paint(rim(m, 1), TRIM); fill(w, (np.abs(np.abs(o.X - x) - 8) < .6) & (np.abs(o.Z - z) < 10), LAVA - 8, y + 1, BLACK)
    altar(w, x + o.ox, y, z + o.oz, BLACK, "orange_terracotta", "polished_blackstone_brick_stairs", "campfire")
    for sg in (-1, 1):
        a = x + sg * 6; o.box(a - 1, y - 2, z - 5, a + 1, y + 12, z - 3, BLACK); o.box(a - 1, y + 10, z - 5, a + 1, y + 10, z - 3, "shroomlight"); o.box(a - 2, y + 13, z - 6, a + 2, y + 13, z - 2, TRIM); o.box(a - 1, y + 13, z - 5, a + 1, y + 13, z - 3, "magma_block"); o.set(a, y + 14, z - 4, "campfire"); o.set(a, y + 5, z - 2, "gold_block"); o.box(a - 1, y + 1, z - 5, a + 1, y + 1, z - 3, "gold_block")
    for t in np.linspace(0, math.pi, 60): px, py = x + 5 * math.cos(t), y + 4 + 7 * math.sin(t); o.set(round(px), round(py), z - 4, "shroomlight"); o.set(round(x + 4.1 * math.cos(t)), round(y + 4 + 6 * math.sin(t)), z - 4, "orange_stained_glass") if abs(math.cos(t)) < .96 else None
    fill(w, (np.abs(o.X - x) < 7.5) & (o.Z < z - 9) & (o.Z > z - 13), LAVA - 6, y - 5, BLACK) if False else None
    o.point("ember_muspelheim", x, y + 1, z + 4); o.point("fire_gate", x, y + 1, z + 9)


RINGS = {0: (11, 12), 5: (10, 12), 6: (9, 11), 7: (8, 10), 8: (7, 9), 9: (6, 8), 10: (5, 7), 11: (0, 6), 12: (0, 5)}
RINGS2 = {0: (17, 18), 7: (16, 18), 8: (15, 17), 9: (14, 16), 10: (13, 15), 11: (12, 14), 12: (11, 13), 13: (10, 12), 14: (9, 11), 15: (8, 10), 16: (7, 9), 17: (0, 8), 18: (0, 7)}
RINGS3 = {0: (23, 24), 10: (22, 24), 11: (21, 23), 12: (20, 22), 13: (19, 21), 14: (18, 20), 15: (17, 19), 16: (16, 18), 17: (15, 17), 18: (14, 16), 19: (13, 15), 20: (12, 14), 21: (11, 13), 22: (10, 12), 23: (0, 11), 24: (0, 10)}


def octagon(ax, az):
    """팔각 띠 세 줄(시공표). 표에 적히지 않은 줄은 바로 앞 줄과 같다."""
    out = np.zeros(ax.shape, bool)
    for t, last in ((RINGS, 12), (RINGS2, 18), (RINGS3, 24)):
        cur = None
        for k in range(last + 1): cur = t.get(k, cur); out |= (az == k) & (ax >= cur[0]) & (ax <= cur[1])
    return out


def palace(w, o):
    """수르트의 화산 궁전. 101x101x56칸. 도면의 Y0은 바닥 블록의 윗면이라 여기서는 F + 1이다."""
    cx, cz = PAL; X, Z = o.X - cx, o.Z - cz; ax, az = np.abs(X), np.abs(Z); Y = lambda n: F + 1 + n; q = lambda x0, y0, z0, x1, y1, z1, b, only=None: o.box(cx + x0, Y(y0), cz + z0, cx + x1, Y(y1), cz + z1, b, only); put = lambda x, y, z, b: o.set(cx + x, Y(y), cz + z, b)
    foot = (ax <= 50) & (az <= 50); roof = 30 + (50 - ax) // 2; inside = (ax < 40) & (az < 50)
    fill(w, foot, Y(-12), Y(-1), BLACK); fill(w, foot, Y(0), Y(0) + roof - 1, "air"); fill(w, (ax >= 40) & foot, Y(0), Y(29), BLACK); fill(w, foot & (az == 50), Y(0), Y(0) + roof - 1, BLACK); fill(w, foot & (Z == -49), Y(0), Y(0) + roof - 1, BLACK)
    fill(w, foot | (ax <= 50) & (az <= 53), Y(0) + roof - 0, Y(0) + roof, "red_concrete"); fill(w, foot, Y(0) + roof - 1, Y(0) + roof - 1, "red_nether_bricks", only="air")
    for d in (-53, 53): fill(w, (ax <= 50) & (Z == d), Y(0) + roof - 2, Y(0) + roof + 1, BLACK); fill(w, (ax <= 50) & (Z == d) & (X % 4 < 2), Y(0) + roof - 1, Y(0) + roof - 1, "gold_block"); fill(w, (ax <= 50) & (Z == d), Y(0) + roof + 1, Y(0) + roof + 1, "gold_block")
    q(0, 56, -53, 0, 57, 53, "gold_block")
    # 바닥: 매끄러운 현무암에 주황색 팔각 띠 세 줄. 밑은 빈 공간 4칸과 용암
    fill(w, inside, Y(-1), Y(-1), "smooth_basalt"); ring = octagon(ax, az) & inside; fill(w, ring, Y(-1), Y(-1), "orange_terracotta"); core = (ax <= 24) & (az <= 24) & (ax + az <= 35); fill(w, core, Y(-5), Y(-2), "air"); fill(w, core, Y(-6), Y(-6), "lava"); w.H[inside] = Y(-1)
    # 열주 여섯
    for i, (a, c) in enumerate(ROOMS["surtr"]["root"]):
        q(a - 2, 0, c - 2, a + 2, 2, c + 2, "red_nether_bricks"); q(a - 2, 3, c - 2, a + 2, 25, c + 2, BLACK); q(a - 2, 26, c - 2, a + 2, 27, c + 2, "shroomlight"); q(a - 2, 28, c - 2, a + 2, 29, c + 2, TRIM); q(a - 1, 30, c - 1, a + 1, 30 + (50 - abs(a)) // 2 - 1, c + 1, BLACK)
        pts = [(cx + a + 3.0 * math.cos(t * 1.1 + i), Y(0) + t * 1.45, cz + c + 3.0 * math.sin(t * 1.1 + i), 1.25 - t * .03) for t in np.arange(0, 18, .5)]; o.tube(pts, 1, "oak_wood", only="air")      # 기둥을 감은 뿌리
        s = Struct(); ha.banner(s, 0, 0, 0, 12, "red_concrete", "gold_block", "crimson_stem", 2); s.place(w, cx + (39 if a > 0 else -39) + o.ox, Y(22), cz + c + 10 + o.oz, 1 if a > 0 else 3) if c < 20 else None
    for sg in (-1, 1):
        for c in (-39, -13, 13, 39): q(sg * 39, 0, c - 1, sg * 39, 29, c + 1, TRIM); q(sg * 39, 12, c, sg * 39, 13, c, "shroomlight")
    # 기단과 옥좌
    q(-18, 0, -48, 18, 6, -31, BLACK)
    for i in range(1, 7): q(-18, 0, -31 + i, 18, 6 - i, -31 + i, BLACK); q(-17, 6 - i, -31 + i, 17, 6 - i, -31 + i, "polished_blackstone_brick_stairs[facing=north]")
    q(-18, 6, -31, 18, 6, -31, "gold_block"); q(-10, 7, -48, 10, 31, -45, "red_concrete")
    prof = [(18, 31, 12), (32, 33, 10), (34, 35, 8), (36, 37, 6), (38, 38, 4)]
    for y0, y1, g in prof: q(-g + 2, y0, -48, g - 2, y1, -45, "red_concrete"); [q(sg * (g - 1), y0, -48, sg * (g - 1), y1, -45, "obsidian") for sg in (-1, 1)]; [q(sg * g, y0, -48, sg * g, y1, -45, "gold_block") for sg in (-1, 1)]
    q(-10, 7, -44, 10, 12, -37, "red_concrete"); [q(sg * 11, 7, -48, sg * 15, 17, -37, "obsidian") for sg in (-1, 1)]; [q(sg * 11, 16, -44, sg * 15, 16, -37, "gold_block") for sg in (-1, 1)]
    for x in range(-8, 9):
        for y in range(-8, 9):
            if abs(x) + abs(y) in (5, 8): put(x, 23 + y, -45, "gold_block")
    # 옥좌 뒤의 용암 폭포: 유리로 막았다
    for sg in (-1, 1): q(sg * 19, 0, -48, sg * 23, 28, -48, "lava"); q(sg * 19, 0, -47, sg * 23, 28, -47, "orange_stained_glass"); q(sg * 18, 7, -48, sg * 18, 29, -47, TRIM); q(sg * 24, 0, -48, sg * 24, 29, -47, TRIM); q(sg * 18, 29, -48, sg * 24, 29, -47, TRIM)
    # 남쪽의 문: 가운데 19칸
    q(-9, 0, 50, 9, 24, 50, "air"); q(-11, 0, 49, -10, 26, 51, TRIM); q(10, 0, 49, 11, 26, 51, TRIM); q(-11, 25, 49, 11, 26, 51, TRIM); q(-10, 25, 51, 10, 25, 51, "gold_block")
    for i in range(-7, 8):
        for j in range(-7, 8):
            if abs(i) + abs(j) in (7, 4): put(i, 39 + j, 51, "gold_block")
    for sg in (-1, 1):
        for a in (17, 27, 37, 47): q(sg * a - 1, 0, 51, sg * a + 1, 29, 51, TRIM); q(sg * a, 26, 51, sg * a, 27, 51, "shroomlight")
        for a in (22, 32): s = Struct(); ha.banner(s, 0, 0, 0, 14, "red_concrete", "gold_block", "crimson_stem", 2); s.place(w, cx + sg * a + o.ox, Y(22), cz + 51 + o.oz, 0)
    for a, c in ROOMS["surtr"]["frost"]: o.ball(cx + a, Y(0), cz + c, 2.4, 2.6, 2.2, "packed_ice"); put(a, 2, c, "blue_ice"); q(a - 1, -1, c - 1, a + 1, -1, c + 1, "blue_ice")
    # 문 앞의 계단과 불받침
    for i in range(5): q(-12, -12, 51 + i, 12, -1 - i, 51 + i, BLACK); q(-11, -1 - i, 51 + i, 11, -1 - i, 51 + i, "polished_blackstone_brick_stairs[facing=north]") if i else q(-11, -1, 51, 11, -1, 51, TRIM); q(-11, -i, 51 + i, 11, 8, 51 + i, "air")
    for sg in (-1, 1): pyre(o, cx + sg * 15, FOOT, cz + 57, 6, 2); pyre(o, cx + sg * 30, FOOT, cz + 56, 9, 2); pyre(o, cx + sg * 45, FOOT, cz + 56, 5, 2)
    x, z = o.p(cx, cz); mark(w, x, F, z, "surtr", "surtr"); o.point("volcano", 0, FOOT + 1, PAL[1] + 60)
    bl.glow(w, x - 36, Y(8), z - 28, x + 36, z + 46, 8, 14); bl.glow(w, x - 36, Y(22), z - 42, x + 36, z + 46, 9, 14); bl.glow(w, x - 24, Y(38), z - 42, x + 24, z + 46, 9, 14)


def barn(w, o):
    """기마대의 마구간. 두 탑 사이에 문이 있고, 안쪽 양옆에 말 칸이 늘어섰다."""
    x, z = BARN; y = FOOT + 2; X, Z = o.X - x, o.Z - z; m = (np.abs(X) < 27) & (np.abs(Z) < 22); w.paint(m, "blackstone"); e = m & ((np.abs(X) > 25) | (np.abs(Z) > 20)); fill(w, e, y - 4, y + 9, BLACK); fill(w, e & (np.floor(X + Z) % 4 < 2), y + 10, y + 11, BLACK); fill(w, m & ~e, y + 1, y + 24, "air")
    o.box(x + 25, y + 1, z - 3, x + 27, y + 7, z + 3, "air")
    for sg in (-1, 1): bx, bz = x + 26, z + sg * 8; o.box(bx - 4, y - 4, bz - 4, bx + 4, y + 18, bz + 4, BLACK); [o.box(bx + a, y + 19, bz + b, bx + a, y + 21, bz + b, BLACK) for a in range(-4, 5) for b in range(-4, 5) if max(abs(a), abs(b)) == 4 and (a + b) % 4 < 2]; o.box(bx + 4, y + 9, bz - 1, bx + 4, y + 14, bz + 1, "orange_stained_glass"); o.box(bx + 3, y + 9, bz - 1, bx + 3, y + 14, bz + 1, "shroomlight"); o.set(bx, y + 19, bz, "campfire")
    s, top = ha.longhall(19, 41, 7, "crimson_planks", BLACK, "crimson_stem", "red_nether_bricks", "red_nether_brick_stairs", "gold_block", "packed_mud", BLACK, up=1, step=5, eave=2, over=2, glass="orange_stained_glass", horns=3, front_open=7); s.place(w, x + 14 + o.ox, y - 1, z + o.oz, 3)
    for i in range(7):
        for sg in (-1, 1): a = x + 8 - i * 5; c = z + sg * 7; o.box(a, y + 1, z + sg * 5, a, y + 3, z + sg * 8, "crimson_fence"); o.box(a - 4, y + 1, z + sg * 5, a - 1, y + 1, z + sg * 5, "crimson_fence_gate[facing=north]" if sg < 0 else "crimson_fence_gate[facing=south]"); o.set(a - 2, y + 1, z + sg * 8, "hay_block" if i % 2 else "cauldron"); o.set(a - 3, y + 1, z + sg * 8, "hay_block")
    for i in range(4): o.set(x + 6 - i * 9, y + 6, z, "lantern[hanging=true]"); o.box(x + 6 - i * 9, y + 7, z, x + 6 - i * 9, y + 9, z, "iron_chain")
    o.point("rider_stable", x + 20, y + 1, z)


def rift(w, o):
    """히든: 불과 서리의 경계. 서쪽은 현무암, 동쪽은 방해석. 비스듬한 틈에서 김이 솟는다."""
    x, z = RIFT; y = G + 2; X, Z = o.X - x, o.Z - z; r = np.hypot(X, Z) + w.noise(14, 2, 66) * 3; line = X * .82 + Z * .57 + 2.2 * np.sin(Z * .3) + w.noise(9, 2, 67) * 2
    m = r < 26; w.paint(m & (line < 0), "smooth_basalt"); w.paint(m & (line >= 0), "calcite"); c = (np.abs(line) < 1.2) & (r < 24); c &= ~(np.abs(Z - 6) < 2.5); fill(w, c, y - 5, y, "air"); fill(w, c, y - 6, y - 6, "magma_block"); fill(w, (np.abs(line) >= 1.2) & (line > 0) & (line < 2.6) & m, y, y, "packed_ice"); fill(w, (line < -1.2) & (line > -2.6) & m, y, y, "magma_block") if False else fill(w, (line < -1.2) & (line > -2.6) & m, y, y, "blackstone")
    j, i = np.nonzero(c & ((np.floor(Z) % 5) == 0)); [w.set(a - w.half, y - 5, b - w.half, "campfire[signal_fire=true]") for a, b in zip(i, j)]
    g = bl.rng(3)
    for t in np.arange(0, 6.28, .26):
        a = 25 + g.uniform(-1, 3); px, pz = round(x + a * math.cos(t)), round(z + a * math.sin(t)); l = (px - x) * .82 + (pz - z) * .57
        if math.cos(t) > .9 and abs(math.sin(t)) < .35: continue
        ice(int(t * 50), 5, g.uniform(6, 13), "packed_ice" if l > 0 else "basalt", "blue_ice" if l > 0 else "blackstone", l > 0).place(w, px + o.ox, o.g(px, pz), pz + o.oz)
    o.box(x - 9, y + 1, z - 3, x - 7, y + 1, z - 1, "blackstone"); o.set(x - 8, y + 2, z - 2, "campfire"); o.box(x + 8, y + 1, z + 1, x + 10, y + 1, z + 3, "calcite"); o.box(x + 9, y + 2, z + 2, x + 9, y + 3, z + 2, "blue_ice"); o.point("fire_ice_border", x + 6, y + 1, z + 6)


def dress(w, o, p, road, e, rd, flow, v, s0, isl):
    X, Z = o.X, o.Z; s = slope(w.H); H0 = w.H.copy(); near = np.minimum.reduce([road, p.near(w) - 11.5, isl - 13, o.dist(0, 2) - 27, o.dist(*GATE) - 16, np.maximum(np.abs(X) - 58, np.abs(Z - PAL[1]) - 72), np.maximum(np.abs(X - BARN[0]) - 34, np.abs(Z - BARN[1]) - 28), o.dist(*RIFT) - 30, flow - 4, rd - 30]); n = w.noise(40, 3, 41); ok = (near > 3) & (s < 1.2) & (e < .95) & (w.H > LAVA + 2)
    # 가장자리와 들판의 현무암 기둥
    bl.sprinkle(w, [ice(i, 8, 8 + i * 2, "basalt", "blackstone", False) for i in range(6)], w.scatter(ok & (e > .82) | ok & (n > .5) & (near > 6), 12, 1), 1)
    bl.sprinkle(w, [ice(20 + i, 5, 4 + i, "basalt", "blackstone", False) for i in range(4)], w.scatter(ok & (n <= .5) & (e <= .82), 34, 2), 2)
    # 붉은 나무의 숲: 서쪽
    red = [bl.round_tree(i, 8 + i % 3, 4, "crimson_hyphae", "nether_wart_block", 5) for i in range(4)]; bl.sprinkle(w, red, w.scatter(ok & (X < -45) & (Z > -140) & (near > 5) & (n < .2), 15, 3), 3)
    bl.sprinkle(w, [bl.dead_tree(i, 8 + i, "polished_blackstone_wall" if False else "dark_oak_wood") for i in range(4)], w.scatter(ok & (X > -40) & (near > 5) & (n < .2) & (Z > -300), 30, 4), 4)
    bl.sprinkle(w, [ice(40 + i, 5, 6 + i * 2, "raw_gold_block", "gold_block", False) for i in range(3)], w.scatter(ok & (X > 40) & (Z > -120) & (near > 6), 34, 5, 7), 5)
    # 불탄 배: 잿빛 들판의 서쪽
    x, z = -48, -98; y = o.g(x, z); sh = bl.ship(37, 9, "dark_oak", mast=0, shields=False); q = Struct(); g = bl.rng(6)
    for (a, b, c), blk in sh.d.items():
        if b > 1 and g.random() < .35 or a > 1 and b > 0 and abs(c) < 13 and c % 4: continue
        q.set(a, b, c, "coal_block" if blk == "spruce_planks" and g.random() < .5 else "blackstone" if blk == "spruce_planks" else blk)
    q.place(w, x + o.ox, y + 2, z + o.oz, 1); [o.set(x + a, y + 3, z, "campfire") for a in (-9, 0, 8)]; o.line((x, y + 2, z), (x + 9, y + 13, z + 5), "dark_oak_log"); o.line((x + 5, y + 10, z - 1), (x + 10, y + 7, z + 8), "dark_oak_log")
    # 화산 기슭: 무너진 열주
    for i, (x, z) in enumerate([(sg * a, c) for c in (-262, -278, -310) for a, sg in ((26, 1), (54, 1), (58, -1))] + [(34, -262), (62, -240), (-62, -236), (-60, -300)]):
        if near[z + o.oz + w.half, x + o.ox + w.half] < 2.5: continue
        y = o.g(x, z); h = (9, 4, 13, 6, 3)[i % 5]; o.box(x - 2, y - 2, z - 2, x + 2, y + 1, z + 2, TRIM); o.box(x - 1, y + 2, z - 1, x + 1, y + h, z + 1, "tuff_bricks"); o.set(x + 1, y + h, z + 1, "air"); o.set(x, y + h, z + 1, "air")
        if h < 7: o.tube([(x + 4, y + 2, z + 2), (x + 11, y + 1.6, z + (4 if i % 2 else -1))], 1.5, "tuff_bricks")
    w.rescan(); r = w.noise(12, 2, 71); m = (near > 1.5) & (w.H <= H0) & (s < 1.4) & (r > .22) & (e < .97) & (w.H > LAVA + 2); m2 = m & (np.random.default_rng(3).random(m.shape) < .6); w.paint(m2, "crimson_nylium", ["smooth_basalt", "basalt", "blackstone"]); w.grow(m2, .7, Mix("crimson_roots", 5, "crimson_fungus", 1), ["crimson_nylium"])


SHOTS = [
    ("00_bird", (170, 230, 300), (0, 70, 0), {"fog": 1 / 2600}), ("01_camp", (24, 96, 246), (-4, 82, 208), {}), ("02_ash", (-34, 100, 196), (30, 80, 130), {}), ("03_river", (-60, 104, 100), (30, 74, 32), {"biome": "muspelheim_lava"}),
    ("04_gate", (116, 96, 84), (125, 86, 46), {"biome": "muspelheim_lava"}), ("05_foot", (-60, 112, 10), (10, 90, -80), {}), ("06_front", (24, 104, -56), (0, 116, -120), {}), ("07_hall", (0, 112, -124), (0, 112, -200), {"biome": "muspelheim_volcano"}),
    ("08_throne", (14, 104, -160), (-4, 112, -210), {"biome": "muspelheim_volcano"}), ("09_barn", (-92, 110, -10), (-140, 94, -36), {}), ("10_rift", (-152, 106, 146), (-174, 82, 114), {}), ("11_volcano", (-150, 170, 60), (0, 130, -200), {"fog": 1 / 2000}),
]
