"""알브헤임. 디자인 v7 9~16쪽. 바다 위 절벽 섬이고 가운데에 거울 호수가 있다.
남쪽 빛의 나루에서 서쪽과 북쪽은 노란 잎의 밝은 숲, 동쪽은 보랏빛의 저무는 숲이다. 호수 북쪽 섬에 볼룬드의 대장간이 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *

SEA, LAKE, P0 = 50, 67, 71          # 바다, 호수의 물 높이, 나루 바닥
HALL = "smooth_quartz"
FORGE = (10, -80)
TEMPLE, TY = (170, 60), 74
GROVE, GY = (-168, 66), 74
ISLETS = [(-43, -54), (-32, -44), (-20, -37), (-7, -34), (6, -38)]


def build():
    w = World("alfheim", 768, -64, 320, "alfheim"); p = Plan("alfheim")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(120, 4, 1), w.noise(44, 4, 2), w.noise(22, 3, 3)
    ridge = w.noise(60, 5, 7, ridged=True)
    # 섬의 윤곽. 1보다 크면 바다
    out = np.hypot((X - 5) / 228, (Z + 5) / 212) + n1 * .06 + n2 * .035
    out = np.maximum(out, 1.32 - np.hypot((X + 4) / 74, (Z - 236) / 66) * .32 + n2 * .03)      # 나루 앞의 만
    H = 72 + n1 * 2.4 + n2 * 1.4
    ang = np.arctan2(Z + 5, X - 5)
    nw = np.exp(-((ang + 2.35) / .62) ** 2)                                                        # 북서쪽 설산
    H = H + smooth(.66, .93, out) * (nw * (42 + 26 * np.clip(ridge + .2, 0, 1.2)) + 4 * n1)
    hills = smooth(.6, .85, out) * (1 - nw) * 6
    H = H + hills + smooth(.9, 1, out) * -2
    # 호수
    lk = np.minimum(np.hypot((X - 2) / 82, (Z + 88) / 84), np.hypot((X - 2) / 66, (Z - 28) / 47)) + n2 * .05
    lake = lk < 1
    H = np.where(lk < 1.5, lerp(np.minimum(H, 71 + n2), H, smooth(1.15, 1.5, lk)), H); H = np.where(lk < 1.3, np.maximum(H, LAKE + 1.4), H)
    H = lerp(H, 58 + n2 * 2, 1 - smooth(.93, 1.02, lk))
    # 섬들
    isles = [(s[2], s[3], 13.5) for s in p.of("mirror_lake")] + [(*p.spot("smith_road", "elite")[2:4], 13.5)] + [(x, z, 3.6) for x, z in ISLETS]
    for x, z, r in isles: H = np.maximum(H, lerp(np.float32(52), LAKE + 2, 1 - smooth(r, r + 6, w.dist(x, z) + n3 * 1.5)))
    fx, fz = FORGE
    di = np.minimum(np.hypot(X - fx, Z - fz) - 36, np.maximum(np.abs(X - fx) - 21, np.abs(Z - fz + 58) - 26)) + n3 * 2
    H = np.maximum(H, lerp(np.float32(52), LAKE + 3, 1 - smooth(1, 9, di)))
    H = np.where(out > 1, lerp(H, 33 + n2 * 4, smooth(1.0, 1.045, out)), H)
    # 저무는 숲. 동쪽으로 갈수록 깊다
    dusk = smooth(48, 84, X + n2 * 14) * smooth(-10, 34, Z + n1 * 24 + n2 * 10 - (X - 60) * .1 + 20) * (out < 1.02)
    # 길
    south = curve([(0, 146), (0, 112), (0, 94), (-6, 80), (-9, 73)])
    H = flat_box(w, H, -52, 98, 52, 156, P0, 14); H = np.where(out > 1.0, np.minimum(H, 36 + n2 * 4), H)
    H = flat(w, H, 0, 150, 26, P0, 5)
    H, d1 = grade(w, H, south, 3, 7, ends=(P0, LAKE + 2))
    west = curve([(-2, 92), (-46, 88), (-86, 62), (-104, 34), (-100, 8), (-94, -2)]); H, d2 = grade(w, H, west, 3, 8, ends=(P0, None))
    smith = curve([(-94, -6), (-112, -16), (-126, -34), (-130, -45), (-128, -62), (-112, -80), (-95, -90), (-84, -80), (-74, -70)]); H, d3 = grade(w, H, smith, 3, 8, ends=(None, LAKE + 2), least=LAKE + 2)
    east = curve([(2, 100), (36, 104), (62, 106), (80, 108), (100, 124), (116, 138), (134, 128), (144, 104), (142, 84), (152, 68), (160, 60)]); H, d4 = grade(w, H, east, 3, 8, ends=(P0, TY))
    grove = curve([(-104, 34), (-124, 44), (-140, 60), (-150, 66)]); H, d5 = grade(w, H, grove, 1.6, 5, ends=(None, GY))
    H = flat(w, H, *TEMPLE, 15, TY, 10)
    dg = np.hypot(X - GROVE[0], (Z - GROVE[1]) * 1.1)
    H = np.where((dg > 26) & (dg < 40) & (d5 > 4), np.maximum(H, GY + 9 * smooth(26, 31, dg) * (1 - smooth(34, 40, dg)) + n3 * 2), H); H = lerp(np.float32(GY), H, smooth(25, 27, dg))
    H = p.level(w, H, {"mirror_lake": LAKE + 2}, r=9, fall=7, least=LAKE + 2)
    for x, z, r in isles[:4]: H = np.where((w.dist(x, z) > r + 7) & lake & (di > 10) & (np.minimum.reduce([w.dist(a, b) - c for a, b, c in isles]) > 6), np.minimum(H, 60 + n2 * 2), H)
    s = slope(H)
    top = layers(w, H, [
        (s > 1.0, "stone"), ((s > .8) & (dusk > .5), "deepslate"),
        ((H < LAKE + .6) & lake, "clay"), ((H < SEA + 1) & ~lake, "gravel"),
        ((H > 92 + n2 * 7) & (s < 2.4), "snow_block"),
    ], "grass_block")
    sub = np.where((s > .9) & (dusk > .5), B("deepslate"), np.where(s > 1, B("stone"), B("dirt"))).astype(np.uint16)
    roads = np.minimum.reduce([d1, d2, d3, d4, d5, p.near(w) - 6, w.dist(0, 128) - 44, di, w.dist(*TEMPLE) - 14, dg - 25])
    w.terrain(H, top, sub, Mix("stone", 1), 3, 4.5 * smooth(.9, 2, s) * smooth(5, 12, roads))
    # 동쪽 절벽은 심층암
    q = (dusk > .5)[None] & (w.b == B("stone")); w.b[q] = B("deepslate"); del q
    shade_rock(w, "stone", "andesite", "calcite", 40); shade_rock(w, "deepslate", "polished_deepslate", None, 40)
    w.water(LAKE, lk < 1.06, bottom=50); w.water(SEA, (out > .97) & ~lake, bottom=20)
    w.rescan()
    w.set_biome("alfheim_lake", lk < 1.2); w.set_biome("alfheim_dusk", dusk > .4)
    for d in (d1, d2, d3): pave(w, d, 2.6, "calcite", "polished_diorite", ["grass_block", "stone", "dirt", "clay", "andesite"])
    pave(w, d5, 1.0, "calcite", "moss_block", ["grass_block", "stone", "dirt"]); pave(w, d4, 2.6, "polished_tuff", "polished_deepslate", ["grass_block", "stone", "dirt", "deepslate", "andesite"])
    harbor(w)
    # 다리: 나루, 세 징검섬, 서쪽 기슭
    m = [tuple(q[2:4]) for q in p.of("mirror_lake")]; y = LAKE + 2
    span(w, (-9, 76), m[0], y, 0, 12); span(w, m[0], m[1], y, 12, 12); span(w, m[1], m[2], y, 12, 12); span(w, m[2], (-66, -2), y, 12, 0)
    span(w, (-76, -72), p.spot("smith_road", "elite")[2:4], y, 1, 12, 5)
    chain = [p.spot("smith_road", "elite")[2:4]] + ISLETS + [(10, -46)]
    for i, (a, b) in enumerate(zip(chain, chain[1:])): span(w, a, b, y, 12 if i == 0 else 3, 3 if i < 5 else 0, 5)
    p.floor(w, {"dusk_forest": ("moss_block", "deepslate"), "mirror_lake": ("smooth_stone", "calcite"), "smith_road": ("tuff_bricks", "smooth_basalt")})
    forge(w, FORGE[0], LAKE + 3, FORGE[1]); temple(w); tooth_grove(w)
    e = p.spot("smith_road", "elite")
    for i in range(4):          # 파수꾼의 섬: 부러진 날개 넷
        a = i * math.pi / 2 + .785; x, z = round(e[2] + 13.6 * math.cos(a)), round(e[3] + 13.6 * math.sin(a)); wing(w, x, e[4], z, 7 + i % 2 * 3, a)
    # 대장장이의 길: 볼룬드가 떨군 것
    for i, (x, z) in enumerate(((-100, -30), (-146, -40), (-116, -66), (-112, -98), (-78, -104))):
        y = w.g(x, z); w.box(x - 1, y, z - 1, x + 1, y, z + 1, "polished_deepslate"); w.set(x, y + 1, z, ("anvil[facing=north]", "smithing_table", "iron_block", "grindstone[face=floor]", "anvil[facing=east]")[i]); wing(w, x + 3, y, z, 5 + i, i)
    p.sign(w, "dusk_forest", 58, 101, 4, "birch"); p.sign(w, "mirror_lake", -4, 80, 0, "birch"); p.sign(w, "smith_road", -90, 14, 0, "birch")
    # 볼거리: 물가 바위의 백조 옷, 쓰러진 거목, 버섯 고리
    for x, z in ((-58, 60), (70, 24)):
        no.stone_pile(w, x, z, 4, x, "calcite"); y = max(w.g(x + a, z) for a in (-1, 0, 1)) + 5
        while w.get(x, y - 1, z) == "air": y -= 1
        for a, b in ((0, 0), (1, 0), (-1, 0), (0, 1), (1, 1), (0, -1)):
            q = y + 2
            while q > y - 8 and w.get(x + a, q - 1, z + b) == "air": q -= 1
            w.set(x + a, q, z + b, "white_carpet")
    w.rescan(); forest(w, p, out, dusk, lk, np.minimum.reduce([d1, d2, d3, d4, d5 + 1, w.dist(0, 128) - 40, di + 2, w.dist(*TEMPLE) - 14, dg - 20]), dg)
    lamp = Struct(); lamp.box(0, 0, 0, 0, 2, 0, "diorite_wall"); lamp.set(0, 3, 0, "sea_lantern")
    dark = Struct(); dark.box(0, 0, 0, 0, 2, 0, "polished_deepslate_wall"); dark.set(0, 3, 0, "pearlescent_froglight")
    for r in (west, smith): lamps(w, r, lamp, 22, 4.6, skip=p.busy)
    lamps(w, east, dark, 20, 4.6, skip=p.busy)
    for x, z, dx, dz, wd, t in ((-60, 176, -.4, .9, 9, 69), (74, 176, .4, .9, 8, 69), (-200, 20, -1, 0, 8, 70), (-150, 130, -.7, .7, 7, 70), (60, -186, .3, -.95, 9, 70), (-60, -180, -.3, -.95, 7, 72), (216, 0, 1, 0, 8, 70)): fall(w, x - dx * 24, z - dz * 24, dx, dz, wd, t, SEA)
    p.finish(w, LAKE - 14, 130)
    w.points.update(arrival=(0, P0 + 1, 120, 180), portal_midgard=(0, P0 + 1, 145), light_harbor=(0, P0 + 1, 112), freyr=(-12, P0 + 1, 116), volund_island=(10, LAKE + 4, -40), tooth_grove=(*GROVE[:1], GY + 1, GROVE[1]), ember_alfheim=(TEMPLE[0] + 4, TY + 1, TEMPLE[1]))
    return w


def span(w, a, b, y, ra, rb, width=5):
    """섬 가장자리에서 섬 가장자리까지의 흰 다리."""
    L = math.dist(a, b); u = ((b[0] - a[0]) / L, (b[1] - a[1]) / L)
    p = (a[0] + u[0] * ra, y, a[1] + u[1] * ra); q = (b[0] - u[0] * rb, y, b[1] - u[1] * rb)
    if math.dist(p, q) < 5: 
        w.tube([(p[0], y - .3, p[2]), (q[0], y - .3, q[2])], width / 2, "calcite", flat=.12); return
    n = math.dist(p, q)
    bl.bridge(w, p, q, width, "smooth_quartz", "diorite_wall", 1 + int(n > 18), "quartz_bricks" if n > 12 else None, "calcite", "sea_lantern" if n > 12 else None, post="quartz_pillar")


def wing(w, x, y, z, h, a):
    """땅에 꽂힌 은빛 날개 하나."""
    c, s = math.cos(a + 1.57), math.sin(a + 1.57)
    for i in range(5):
        t = .5 + i * .22; L = h * (1 - i * .13)
        w.line((x, y + 1, z), (round(x + c * L * math.cos(t)), round(y + 1 + L * math.sin(t)), round(z + s * L * math.cos(t))), "iron_block" if i % 2 else "smooth_quartz")


def harbor(w):
    """빛의 나루. 흰 목조 전당은 하나뿐이고 나머지는 온실과 정자다."""
    y = P0; X, Z = w.X, w.Z
    d = np.hypot(X, (Z - 122) * 1.0)
    w.paint((d < 24), "polished_diorite"); w.paint((np.abs(d - 23.5) < 1) | (np.abs(d - 9.5) < .8), "smooth_quartz")
    w.paint((np.abs(X) < 3.5) & (Z > 140) & (Z < 172) & (w.H > 68), "polished_diorite"); w.paint((np.abs(np.abs(X) - 4) < .6) & (Z > 142) & (Z < 172) & (w.H > 68), "smooth_quartz")
    # 가운데의 수정 샘. 도착하는 자리는 남쪽으로 비켜 둔다
    cx, cz = 0, 104
    w.cyl(cx, cz, 6, y, y + 1, "smooth_quartz"); w.cyl(cx, cz, 5, y, y + 1, "water"); w.cyl(cx, cz, 5, y - 1, y - 1, "sea_lantern")
    for i in range(7): bl.crystal(i, 5 + (i == 0) * 6 + i % 3, "light_blue_stained_glass" if i else "calcite", None, .32, 1.1 + (i == 0) * .8).place(w, cx + round(2.6 * math.cos(i * 1.05)) * (i > 0), y, cz + round(2.6 * math.sin(i * 1.05)) * (i > 0))
    bl.portal(1, "smooth_quartz", "lime_stained_glass", "pearlescent_froglight", ("미드가르드",), "birch").place(w, 0, y, 145, 2)
    white_hall().place(w, -17, y, 122, 3)
    greenhouse(w, 36, y, 106); greenhouse(w, 38, y, 138)
    for x, z, goods, lab in ((26, 122, "bookshelf", "스킬북 상점"), (-22, 144, "barrel[facing=up]", "잡화점"), (22, 146, "flowering_azalea", None)):
        gazebo(5, 5).place(w, x, y, z)
        for a, b in ((-2, -2), (2, -2), (0, -3)): w.set(x + a, y + 1, z + b, goods)
        if lab: w.set(x + (0 if x < 0 else 0), y + 1, z + 3, f"birch_sign[rotation=0]", bl.sign_data("", lab))
    # 절벽에서 바다의 부두로 내려가는 계단
    for i in range(P0 - SEA - 1):
        for x in range(-3, 4):
            z = 160 + i; yy = y - i
            w.box(x, SEA - 6, z, x, yy - 1, z, "calcite"); w.box(x, yy, z, x, yy + 5, z, "air"); w.set(x, yy, z, "smooth_quartz_stairs[facing=north]")
        for x in (-4, 4): w.box(x, SEA - 6, z, x, yy, z, "smooth_quartz"); w.set(x, yy + 1, z, "sea_lantern" if i % 6 == 0 else "diorite_wall")
    z0 = 160 + P0 - SEA - 1
    w.box(-6, SEA - 8, z0, 6, SEA + 1, z0 + 8, "calcite"); w.box(-6, SEA + 1, z0, 6, SEA + 1, z0 + 8, "polished_diorite"); w.box(-3, SEA + 2, z0, 3, SEA + 5, z0 + 1, "air")
    for x in range(-24, 25):
        for q in range(3): w.set(x, SEA + 1, z0 + 9 + q, "birch_planks")
        if x % 8 == 0: w.box(x, SEA - 10, z0 + 12, x, SEA + 2, z0 + 12, "birch_log"); w.set(x, SEA + 3, z0 + 12, "sea_lantern")
    for x in (-20, 20): bl.ship(29, 7, "birch", ("yellow_wool", "white_wool"), 16, shields=False).place(w, x, SEA, z0 + 30)


def white_hall():
    """흰 목조 전당. 노란 유리창과 금빛 테두리."""
    s, top = ha.longhall(17, 27, 7, "white_concrete", "stripped_birch_log", "stripped_birch_log", "calcite", "smooth_quartz_stairs", "stripped_birch_wood", "birch_planks", "smooth_quartz", up=2, step=4, eave=2, over=2, glass="yellow_stained_glass_pane", horns=4, base_h=2)
    for x in (-5, -4, 4, 5): s.box(x, 5, 0, x, 7, 0, "yellow_stained_glass_pane")
    for i in range(6): s.box(-(3 - i // 2), 12 + i, 0, 3 - i // 2, 12 + i, 0, "yellow_stained_glass_pane"); s.box(-(3 - i // 2), 12 + i, -1, 3 - i // 2, 12 + i, -1, "ochre_froglight") if i % 2 else None
    s.box(0, 11, 0, 0, 18, 0, "stripped_birch_log"); s.box(-1, 3, 0, 1, 6, 0, "air")
    for x in (-2, 2): s.box(x, 3, 1, x, 7, 1, "stripped_birch_log"); s.set(x, 6, 2, "lantern")
    s.box(-2, 7, 1, 2, 7, 1, "gold_block"); ha.stairs(s, -2, 2, 2, 2, 0, "smooth_quartz_stairs", "smooth_quartz")
    s.box(-2, 2, 1, 2, 2, 1, "smooth_quartz")
    for z in range(-22, -3, 5):
        for x in (-5, 5): s.box(x, 3, z, x, 3, z + 2, "birch_stairs[facing=%s]" % ("west" if x < 0 else "east")); s.set(x - (2 if x > 0 else -2), 3, z + 1, "birch_fence"); s.set(x - (2 if x > 0 else -2), 4, z + 1, "white_carpet")
        s.set(0, 13, z, "iron_chain"); s.set(0, 12, z, "lantern[hanging=true]"); s.box(-5, 14, z, 5, 14, z, "stripped_birch_log[axis=x]")
    s.box(-2, 3, -25, 2, 3, -24, "smooth_quartz"); s.set(0, 4, -25, "enchanting_table"); s.set(-2, 4, -25, "candle[candles=3,lit=true]"); s.set(2, 4, -25, "candle[candles=3,lit=true]")
    return s


def greenhouse(w, x, y, z):
    """유리 온실. 뼈대는 자작나무."""
    s, top = ha.longhall(11, 13, 4, "light_blue_stained_glass", "stripped_birch_log", "stripped_birch_log", "white_stained_glass", None, "stripped_birch_wood", "polished_diorite", "smooth_quartz", up=1, step=4, eave=0, over=0)
    s.box(-1, 2, 0, 1, 4, 0, "air"); s.box(-1, 1, 1, 1, 1, 1, "smooth_quartz_stairs[facing=north]")
    for a in range(-11, -1):
        for b in (-4, -3, 3, 4): s.set(b, 1, a, "moss_block"); s.set(b, 2, a, ("allium", "white_tulip", "azure_bluet", "flowering_azalea", "lily_of_the_valley")[(a * 3 + b) % 5])
    s.set(0, 4, -6, "sea_lantern"); s.box(0, 5, -6, 0, 6, -6, "iron_chain")
    s.place(w, x, y, z, 1)


def gazebo(r=5, h=5):
    """기둥 여섯과 겹 지붕의 정자."""
    s = Struct()
    for x in range(-r - 1, r + 2):
        for z in range(-r - 1, r + 2):
            d = math.hypot(x, z)
            if d <= r + .4: s.box(x, -2, z, x, 0, z, "smooth_quartz")
            for i in range(r + 2):
                if r + 1.4 - i - 1 < d <= r + 1.4 - i: s.set(x, h + 1 + i, z, "calcite" if i else "stripped_birch_wood")
    for a in range(6):
        t = a * math.pi / 3 + .5; s.box(round(r * .86 * math.cos(t)), 1, round(r * .86 * math.sin(t)), round(r * .86 * math.cos(t)), h, round(r * .86 * math.sin(t)), "stripped_birch_log")
    s.set(0, h + r + 2, 0, "gold_block"); s.set(0, h + 1, 0, "iron_chain"); s.set(0, h, 0, "lantern[hanging=true]")
    for i in range(2, r + 2): s.d.setdefault((0, h + i, 0), "iron_chain")
    return s


def forge(w, x, y, z):
    """볼룬드의 섬 대장간. 지름 67칸의 전장 북쪽에 31x43x19칸의 대장간이 서 있다."""
    m = arena(w, x, y, z, lambda a, c: room_edge("volund", a, c), "smooth_stone", 26, 6, "stone")
    w.rescan(); m &= w.H == y
    r = w.dist(x, z)
    w.paint(m & (r > 31.4), "calcite")
    # 겹친 네 고리. 바닥과 같은 높이로 묻는다
    for a, c in ((0, -8), (0, 8), (-8, 0), (8, 0)): w.paint(m & (np.abs(w.dist(x + a, z + c) - 12.5) < .62), "gold_block")
    # 낮은 난간. 들어오는 남쪽과 대장간 쪽은 연다
    for i in range(220):
        t = i * 2 * math.pi / 220; a, c = round(32.6 * math.cos(t)), round(32.6 * math.sin(t))
        if c > 28 and abs(a) < 5 or c < -24 and abs(a) < 18: continue
        w.set(x + a, y + 1, z + c, "stone_brick_wall")
    for i, (a, c) in enumerate(ROOMS["volund"]["chain"]):
        px, pz = x + a, z + c; t = 0 if c == 0 else math.pi / 2
        w.box(px - 1, y + 1, pz - 1, px + 1, y + 3, pz + 1, "calcite"); w.box(px - 1, y + 3, pz - 1, px + 1, y + 3, pz + 1, "gold_block"); w.box(px, y + 1, pz, px, y + 3, pz, "calcite")
        ha.ring3(w, px, y + 7.5, pz, 3.5, "gold_block", .6, t, .6)
    for a, c in ROOMS["volund"]["anvil"]:
        w.box(x + a - 1, y, z + c - 1, x + a + 1, y, z + c + 1, "polished_deepslate"); w.set(x + a, y + 1, z + c, "anvil[facing=north]")
    mark(w, x, y, z, "volund", "volund")
    # 대장간
    s, top = ha.longhall(31, 43, 4, "deepslate_bricks", "dark_oak_log", "stripped_dark_oak_log", "deepslate_tiles", "deepslate_tile_stairs", "gold_block", "polished_deepslate", "deepslate_bricks", up=1, step=5, eave=1, over=2, horns=3, front_open=21, base_h=0)
    s.box(-10, 1, 0, 10, 5, 0, "air"); s.box(-14, 1, -41, 14, 4, -1, "air")
    for z1 in range(-40, -2, 6): s.box(-13, 5, z1, 13, 5, z1, "stripped_dark_oak_log[axis=x]"); s.box(-6, 6, z1, -6, 12, z1, "stripped_dark_oak_log"); s.box(6, 6, z1, 6, 12, z1, "stripped_dark_oak_log")
    for sx in (-1, 1):           # 앞 기둥과 검은 깃발
        for a in (11, 6): s.box(sx * a, 1, 1, sx * a, 9 if a > 8 else 12, 1, "dark_oak_log")
        ha.banner(s, sx * 11, 8, 2, 7, "black_wool", "yellow_wool", "dark_oak_log", 1); s.set(sx * 6, 6, 2, "lantern[hanging=true]"); s.set(sx * 6, 7, 2, "iron_chain"); s.set(sx * 6, 8, 2, "iron_chain"); s.set(sx * 6, 9, 2, "dark_oak_log[axis=z]")
        for z1 in (-10, -20, -30):       # 옆으로 뚫린 작업장
            s.box(sx * 15, 1, z1 - 3, sx * 15, 4, z1 + 1, "air")
    # 화덕: 두 모루 사이, 문 안쪽
    s.box(-4, 1, -8, 4, 7, -3, "deepslate_bricks"); s.box(-3, 1, -5, 3, 3, -3, "air"); s.box(-3, 0, -5, 3, 0, -3, "magma_block"); s.box(-3, 1, -5, 3, 1, -4, "campfire"); s.box(-4, 4, -3, 4, 4, -3, "gold_block")
    s.box(-3, 8, -8, 3, 22, -4, "deepslate_bricks"); s.box(-4, 22, -9, 4, 22, -3, "polished_deepslate"); s.box(-2, 23, -7, 2, 23, -5, "campfire")
    s.box(7, 1, -33, 11, 21, -29, "deepslate_bricks"); s.box(6, 20, -34, 12, 20, -28, "polished_deepslate"); s.box(8, 1, -33, 10, 3, -33, "air"); s.box(8, 0, -33, 10, 0, -32, "magma_block"); s.box(8, 22, -32, 10, 22, -30, "campfire")
    for i, (a, c) in enumerate(((-12, -14), (-12, -22), (-12, -34), (12, -14), (12, -24), (-6, -40), (0, -40))):
        s.box(a - 1, 1, c, a + 1, 1, c, "smithing_table" if i % 2 else "polished_deepslate"); s.set(a, 2, c, ("lantern", "decorated_pot")[i % 2])
    for c in (-14, -26, -38): s.set(0, 4, c, "lantern[hanging=true]"); s.set(0, 5, c, "stripped_dark_oak_log[axis=x]")
    # 바깥으로 내민 기중기
    s.box(17, 1, -20, 17, 9, -20, "dark_oak_log"); s.box(17, 10, -20, 24, 10, -20, "stripped_dark_oak_log[axis=x]"); s.box(23, 5, -20, 23, 9, -20, "iron_chain"); s.box(22, 3, -21, 24, 4, -19, "iron_block")
    s.place(w, x, y, z - 34, 0)
    w.rescan()


def temple(w):
    """꺼진 거울 신전. 23x23칸. 거울 여덟이 봉헌대를 둘러싼다."""
    x, z = TEMPLE; y = TY; d = w.dist(x, z)
    w.shape(x - 13, y + 1, z - 13, x + 13, y + 22, z + 13, lambda a, b, c: np.hypot(a - x, c - z) < 13, "air")
    w.paint(d <= 12, "calcite"); w.paint((d > 11) & (d <= 12.2), "polished_deepslate"); w.paint(np.abs(d - 5) < .6, "polished_deepslate")
    for a, c in ((8, 0), (6, 6), (0, 8), (-6, 6), (-8, 0), (-6, -6), (0, -8), (6, -6)):
        i = len([k for k in w.points if k.startswith("mirror_")]) + 1; px, pz = x + a, z + c
        tx, tz = (0, 1) if abs(a) > abs(c) else (1, 0)
        w.box(px - tx, y + 1, pz - tz, px + tx, y + 7, pz + tz, "polished_deepslate"); w.box(px - tx, y + 2, pz - tz, px + tx, y + 6, pz + tz, "gray_stained_glass" if i % 2 else "light_blue_stained_glass")
        w.points[f"mirror_{i}"] = (round(x + a * .72), y + 1, round(z + c * .72))
    for i in range(12):
        t = i * math.pi / 6 + .26; px, pz = round(x + 11.6 * math.cos(t)), round(z + 11.6 * math.sin(t)); h = (12, 7, 12, 4)[i % 4]
        if px < x - 9: continue
        w.box(px, y + 1, pz, px, y + h, pz, "quartz_pillar")
        if h == 12: w.box(px - 1, y + 13, pz - 1, px + 1, y + 13, pz + 1, "calcite")
    altar(w, x, y, z, "smooth_quartz", "polished_deepslate", "smooth_quartz_stairs", "soul_campfire")


def tooth_grove(w):
    """프레이르의 첫니 숲. 마름모 모양의 흰 마당, 제단 뒤에 황금 멧돼지 문양."""
    x, z = GROVE; y = GY; a, c = w.X - x, w.Z - z
    k = (np.abs(a) / 21) ** 1.5 + (np.abs(c) / 17) ** 1.5; near = w.dist(x, z) < 27
    w.paint(near & (k <= 1), "calcite"); w.paint(near & (k > .93) & (k <= 1.06), "smooth_quartz")
    pool = near & (k > 1.12) & (k < 1.75) & (np.abs(a) > 7) & (np.abs(c) > 3) & (a < 16)
    j, i = np.nonzero(pool)
    for p, q in zip(i - w.half, j - w.half): w.set(p, y, q, "water"); w.set(p, y - 1, q, "calcite")
    # 이삭: 바닥에 묻은 금빛 문양
    for t in np.linspace(0, 1, 40): w.set(round(x - 8 + 15 * t), y, round(z + 9 - 13 * t + 2 * math.sin(t * 3)), "gold_block")
    for t in np.linspace(.45, .97, 6):
        px, pz = x - 8 + 15 * t, z + 9 - 13 * t + 2 * math.sin(t * 3)
        for sg in (-1, 1):
            for q in range(1, 4): w.set(round(px + sg * q * .75 + q * .55), y, round(pz + sg * q * .6 - q * .6), "gold_block")
    # 제단과 첫니
    bz = z - 13
    w.box(x - 5, y + 1, bz - 3, x + 5, y + 1, bz + 1, "smooth_quartz"); w.box(x - 5, y + 1, bz + 2, x + 5, y + 1, bz + 2, "smooth_quartz_stairs[facing=north]")
    s, top = ha.longhall(11, 5, 4, "air", "stripped_birch_log", "stripped_birch_log", "calcite", "smooth_quartz_stairs", "stripped_birch_wood", "smooth_quartz", "smooth_quartz", up=1, step=10, eave=1, over=1)
    s.place(w, x, y, bz + 1); w.box(x - 4, y + 2, bz - 2, x + 4, y + 5, bz, "air")
    w.box(x - 1, y + 2, bz - 1, x + 1, y + 2, bz - 1, "gold_block"); w.set(x, y + 3, bz - 1, "quartz_pillar"); w.set(x, y + 4, bz - 1, "pointed_dripstone[vertical_direction=up]")
    boar = ["...##......", "..####.....", "#########..", "###########", "##########.", ".########..", ".##.#.##...", ".#..#..#..."]
    for r, row in enumerate(boar):
        for q, ch in enumerate(row):
            if ch == "#": w.set(x - 5 + q, w.g(x - 5 + q, bz - 13 + r), bz - 13 + r, "gold_block")
    w.rescan()


def forest(w, p, out, dusk, lk, near, dg):
    s = slope(w.H); near = np.minimum(near, p.near(w) - 9.5)
    dry = np.where(lk < 1.06, w.H > LAKE, w.H > SEA + 4); ok = dry & (near > 4) & (s < 1.0) & (out < .985)
    dens = w.noise(50, 3, 41)
    leaf = "yellow_poplar_leaves"
    light = [bl.round_tree(i, 8 + i % 4, 3.2, "birch_log", leaf, ry=.8) for i in range(6)] + [bl.round_tree(10 + i, 12 + i % 3, 4.2, "birch_log", leaf, blobs=7, ry=.7) for i in range(4)]; pink = [bl.round_tree(30 + i, 9 + i, 3.8, "birch_log", "cherry_leaves", ry=.7) for i in range(4)]
    a = w.scatter(ok & (dusk < .35) & (w.H < 100) & (dens > -.35), np.where(dens > .15, 8.5, 12)); rose = lambda c: math.hypot(c[0] - GROVE[0], c[1] - GROVE[1]) < 44 or lk[c[1] + w.half, c[0] + w.half] < 1.22
    bl.sprinkle(w, light, [c for c in a if not rose(c)], 1); bl.sprinkle(w, pink, [c for c in a if rose(c)], 8)
    bl.sprinkle(w, [no.fir(i, 11 + i, 3.2, snow=True) for i in range(4)], w.scatter(ok & (dusk < .3) & (w.H >= 94), 9, 2), 2)
    # 저무는 숲: 잎이 없는 나무. 동쪽으로 갈수록 굵다
    thin = [bl.dead_tree(60 + i, 11 + i, "dark_oak_wood") for i in range(4)]; thick = [bl.dead_tree(70 + i, 16 + i * 2, "dark_oak_wood", True) for i in range(5)]
    q = w.scatter(ok & (dusk >= .35), np.where(w.X > 120, 16, 12.5), 3)
    bl.sprinkle(w, thin, [c for c in q if c[0] < 116], 3); bl.sprinkle(w, thick, [c for c in q if c[0] >= 116], 4)
    big = (184, 108)
    if out[big[1] + w.half, big[0] + w.half] < .95: bl.giant_tree(w, big[0], w.g(*big), big[1], 44, 26, 4.4, "dark_oak_wood", seed=9, roots=8, root_len=15, dead=True)
    cr = [bl.crystal(i, 3 + i * .9, "amethyst_block", lean=.5, r=.8 + i * .12) for i in range(6)]
    bl.sprinkle(w, cr, w.scatter(ok & (dusk > .5), 14, 5), 5, sink=1)
    bl.sprinkle(w, [bl.crystal(20 + i, 4 + i, "light_blue_stained_glass", None, .35, 1.0) for i in range(4)], w.scatter(ok & (dusk < .3) & (near < 16), 26, 6), 6, sink=1)
    for i, (x, z) in enumerate(w.scatter(ok & (w.H < 95), 38, 7)): no.stone_pile(w, x, z, 2 + i % 3 * .7, i, "deepslate" if dusk[z + w.half, x + w.half] > .5 else "stone")
    w.rescan(); g = (near > -3) & (out < .99)
    w.grow(g & (dusk < .4) & (w.noise(20, 2, 51) > .05), .5, Mix("pink_petals[flower_amount=4]", 5, "pink_petals[flower_amount=2]", 2, "short_grass", 3), ["grass_block"])
    w.grow(g & (dusk < .4), .10, Mix("allium", 2, "white_tulip", 1, "short_grass", 6), ["grass_block"])
    w.grow(g & (dusk >= .4), .16, Mix("short_grass", 6, "fern", 4, "open_eyeblossom", .5, "closed_eyeblossom", .5), ["grass_block"])
    bk = (dg < 27) & (dg > 17); w.grow(bk, .35, Mix("lily_of_the_valley", 2, "oxeye_daisy", 2, "short_grass", 2), ["grass_block"])
    for x, z in w.scatter((lk < .97) & (w.H < LAKE - 2) & (near > 2) & (w.noise(14, 2, 71) > .35), 4, 8):
        if w.get(x, LAKE, z).startswith("water") and w.get(x, LAKE + 1, z) == "air": w.set(x, LAKE + 1, z, "lily_pad")


SHOTS = [
    ("00_bird", (10, 270, 300), (5, 50, 0), {"fog": 1 / 4000}),
    ("01_harbor", (34, 98, 176), (-10, 74, 110), {}), ("02_hall", (8, 84, 136), (-20, 80, 121), {}), ("03_lake", (-10, 96, 98), (6, 70, -20), {"biome": "alfheim_lake"}), ("04_forge", (10, 92, -30), (10, 76, -110), {"biome": "alfheim_lake"}),
    ("05_forge_near", (-14, 76, -78), (12, 80, -116), {}), ("06_smith", (-84, 96, 30), (-116, 70, -50), {}), ("07_dusk", (56, 100, 126), (130, 72, 100), {"biome": "alfheim_dusk"}), ("08_temple", (154, 84, 74), (172, 78, 58), {"biome": "alfheim_dusk"}),
    ("09_grove", (-168, 92, 94), (-168, 73, 58), {}), ("10_spot", (106, 88, 124), (128, 76, 142), {"biome": "alfheim_dusk"}), ("11_sea", (40, 60, 236), (0, 66, 160), {}),
]
