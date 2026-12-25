"""니플헤임. 남쪽 안개 등대에서 북쪽으로 갈수록 춥다. 들판, 묘지, 엘리바가르의 언 강을 지나면 헬로 내려가는 다리가 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

SEA = 60
ICE = Mix("packed_ice", 6, "blue_ice", 2, "snow_block", 1)
GLACIER = Mix("packed_ice", 7, "blue_ice", 3, "ice", .0001, "light_blue_stained_glass", .0001)
SPRING = (150, -40)
TOMB = (-265, -235)


def giant_skull(w, x, y, z, r, block, face=0, jaw=True):
    """땅에서 솟은 거인의 머리뼈. face 0은 남쪽을 본다."""
    def loc(X, Z):
        a, c = X - x, Z - z
        for _ in range(face % 4): a, c = c, -a
        return a / r, c / r

    def f(X, Y, Z):
        a, c = loc(X, Z); h = (Y - y) / r
        top = (a / .8) ** 2 + ((h - .3) / .82) ** 2 + ((c + .05) / 1.0) ** 2 <= 1
        cheek = (a / .62) ** 2 + ((h + .25) / .5) ** 2 + ((c - .45) / .5) ** 2 <= 1
        j = ((a / .58) ** 2 + ((h + .72) / .3) ** 2 + ((c - .38) / .6) ** 2 <= 1) if jaw else False
        hole = ((np.abs(a) - .34) / .23) ** 2 + ((h - .12) / .25) ** 2 + ((c - .85) / .42) ** 2 <= 1
        nose = (np.abs(a) < .1 + (.0 - h) * .25) & (h < .0) & (h > -.3) & (c > .7)
        gap = (h < -.5) & (h > -.6) & (c > .3)
        teeth = gap & ((np.floor(a * r) % 2) == 0) & (c > .72) & (c < .9)
        return ((top | cheek | j) & ~hole & ~nose & ~gap) | (teeth & (np.abs(a) < .5))
    R = int(r * 1.2) + 2
    w.shape(x - R, y - R, z - R, x + R, y + R, z + R, f, block)


def build():
    w = World("niflheim", 1024, -64, 320, "niflheim")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(190, 5, 1), w.noise(55, 4, 2), w.noise(90, 4, 3)
    H = 68 + n1 * 8 + n2 * 3 + smooth(200, -300, Z) * 16
    # 좌우의 빙벽
    side = smooth(325, 455, np.abs(X + n1 * 95) + n3 * 75)
    ridge = w.noise(120, 5, 7, ridged=True)
    H = H + side * (60 + 70 * np.clip(ridge * .9 + .3, 0, 1.4))
    # 남쪽의 언 바다
    sea = smooth(405, 450, Z + n3 * 40 + n1 * 34)
    H = lerp(H, 48 + n2 * 2, sea)
    # 북쪽 끝의 깊은 틈
    abyss = smooth(-412, -436, Z + (n3 * 34 + n2 * 12) * smooth(20, 90, np.abs(X)))
    zone = Z + n3 * 62 + n1 * 45 + n2 * 12
    grave = smooth(105, 60, zone) * smooth(-150, -110, zone) * (1 - side)
    bank = smooth(-110, -160, zone) * (1 - side)
    H = H + bank * w.noise(36, 3, 9) * 5
    H = erode(H, 160000, 4)
    # 무덤이 든 빙산
    tx, tz = TOMB
    tomb = 1 - smooth(48, 92, np.hypot(X - tx, Z - tz) + n3 * 10)
    H = lerp(H, 126 + n2 * 7 + w.noise(26, 3, 5) * 5, tomb)
    # 길: 등대 - 들판 - 묘지 - 강가 - 다리
    main = curve([(0, 380), (-18, 320), (28, 255), (-14, 190), (10, 120), (0, 60), (-22, 0), (6, -60), (-10, -120), (-46, -180), (-18, -245), (22, -310), (0, -372), (0, -404)])
    H = flat(w, H, 0, 376, 26, 70, 26, wob=5)
    H, dm = grade(w, H, main, 4, 13, ends=(70, 84))
    side1 = curve([(-46, -180), (-110, -200), (-160, -190), (-203, -205)])
    H, d1 = grade(w, H, side1, 4, 12, ends=(None, 84))
    side2 = curve([(-22, 0), (50, -14), (100, -30), (SPRING[0] - 27, SPRING[1])])
    H, d2 = grade(w, H, side2, 3, 12, ends=(None, 74))
    side3 = curve([(-18, -245), (70, -235), (150, -225), (225, -215)])
    H, d3 = grade(w, H, side3, 3, 12)
    H = flat(w, H, *SPRING, 30, 74, 20)
    # 엘리바가르: 샘에서 부채꼴로 갈라져 북쪽 틈으로 떨어지는 열한 줄기
    streams, sd = [], np.full(H.shape, 1e9, np.float32)
    g = bl.rng(3)
    for i in range(11):
        ex = -300 + i * 62
        p = [(SPRING[0] - 6 + i * 1.2, SPRING[1] - 26)]
        for t in (.12, .3, .5, .7, .88, 1.02):
            p.append((lerp(SPRING[0], ex, t ** .8) + g.uniform(-16, 16), lerp(SPRING[1] - 26, -440, t) + g.uniform(-7, 7)))
        c = curve(p)
        if w.path_dist(c)[0][(np.hypot(X - tx, Z - tz) < 60)].min() < 10 and i < 3: c = [q for q in c if math.hypot(q[0] - tx, q[1] - tz) > 74]
        streams.append(c)
        sd = np.minimum(sd, w.path_dist(c)[0] - (2.4 + (i % 3) * .9))
    sd = sd + w.noise(14, 2, 31) * 1.2
    rough = gaussian_filter(H, 5)
    river = (sd < 0) & (tomb < .3)
    H = np.where(sd < 4, np.minimum(H, lerp(rough - 2.2, H, smooth(0, 4, sd))), H)
    H = np.where(river, rough - 2.0, H)
    H = lerp(H, -40, abyss)
    s = slope(H)
    top = layers(w, H, [
        (n2 > .32, Mix("snow_block", 4, "packed_ice", 2, "calcite", 1)),
        (grave > .5, Mix("snow_block", 6, "podzol", 1.4, "coarse_dirt", 1.2, "gravel", 1, "light_gray_concrete_powder", 1)),
        ((bank > .5) & (n3 > 0), Mix("snow_block", 3, "packed_ice", 3, "blue_ice", .8, "calcite", 1)),
        (s > 1.0, Mix("packed_ice", 5, "blue_ice", 1.4, "calcite", 2, "diorite", 2, "stone", 1.5, "snow_block", 1)),
        (tomb > .55, Mix("packed_ice", 5, "blue_ice", 2, "snow_block", 3)),
        (river, Mix("blue_ice", 5, "packed_ice", 1.4, "light_blue_stained_glass", .6)),
        (H < SEA - 3, Mix("gravel", 3, "packed_ice", 1, "clay", 1)),
    ], "snow_block")
    sub = np.where((s > 1) | (tomb > .4) | river, B("packed_ice"), B("snow_block")).astype(np.uint16)
    amp = 6 * smooth(.7, 1.6, s) * smooth(8, 18, np.minimum.reduce([dm, d1, d2, d3, w.dist(*SPRING) - 28, w.dist(0, 376) - 26]))
    w.terrain(H, top, sub, Mix("stone", 8, "packed_ice", 2, "diorite", 2, "calcite", 1.5, "andesite", 2), np.where(tomb > .3, 60, 4), amp)
    # 언 바다: 두꺼운 얼음과 물이 드러난 틈
    crack = w.noise(26, 3, 61, ridged=True) > .82
    m = (H < SEA) & (Z > 300)
    w.water(SEA, m, bottom=40)
    k = SEA - w.ymin
    v = w.b[k]; v[m & (v == B("water")) & ~crack] = B("packed_ice")
    v = w.b[k]; v[m & (v == B("packed_ice")) & (w.noise(20, 2, 62) > .1)] = B("snow_block")
    w.rescan()
    w.set_biome("niflheim_grave", grave > .4)
    w.set_biome("niflheim_river", bank > .4)
    path = Mix("gravel", 3, "light_gray_concrete_powder", 2, "packed_mud", 1, "cobblestone", 1.5, "snow_block", 1)
    for p, r in ((main, 2.6), (side1, 2.2), (side2, 2.0), (side3, 2.0)): bl.road(w, p, r, path)
    lighthouse(w)
    field(w, grave, bank, sea, side, dm)
    graves(w, grave, np.minimum(dm, d2))
    spring(w)
    root(w)
    tomb_room(w)
    hel_bridge(w)
    # 얼음 기둥, 눈 덮인 나무
    near = np.minimum.reduce([dm, d1, d2, d3, w.dist(*SPRING) - 26, w.dist(0, 376) - 24, sd + 3])
    s = slope(w.H); ok = (near > 7) & (s < 1) & (w.H > SEA) & (tomb < .1) & (w.dist(250, -215) > 46)
    bl.sprinkle(w, [bl.crystal(i, 7 + i * 1.6, Mix("packed_ice", 4, "blue_ice", 1), None, .22, 1.3 + i * .12) for i in range(8)], w.scatter(ok & (bank > .4), 21, 5), 9)
    bl.sprinkle(w, [bl.dead_tree(i, 11 + i % 4 * 2, "pale_oak_wood") for i in range(6)], w.scatter(ok & (grave > .4), 30, 6), 10)
    tr = [bl.spruce(i, 11 + i, 3.4, snow=True) for i in range(7)] + [bl.dead_tree(20 + i, 12 + i, "spruce_wood") for i in range(3)]
    bl.sprinkle(w, tr, w.scatter(ok & (bank < .1) & (grave < .1) & (w.noise(60, 3, 71) > .12), 9, 7), 11)
    bl.sprinkle(w, [bl.rock(i, 1.6 + i % 3, Mix("packed_ice", 2, "diorite", 2, "snow_block", 2, "calcite", 1)) for i in range(6)], w.scatter(ok, 30, 8), 12, sink=1)
    w.rescan()
    w.grow((near > 2) & (w.H > SEA) & (sea < .5), .3, Mix("snow[layers=1]", 5, "snow[layers=2]", 3, "snow[layers=3]", 1.5), ["snow_block", "packed_ice", "coarse_dirt", "podzol"])
    w.grow((near > 2) & (grave > .3), .03, Mix("wither_rose", 1, "dead_bush", 2, "closed_eyeblossom" if "closed_eyeblossom" in BLOCKS else "white_tulip", 1), ["podzol", "coarse_dirt"])
    w.areas["mist_field"] = (-250, 55, 110, 250, 130, 340)
    w.areas["ice_graveyard"] = (-250, 55, -120, 250, 140, 90)
    w.areas["elivagar_bank"] = (-190, 50, -400, 270, 140, -135)
    w.points.update(arrival=(0, 71, 366, 180), hermod=(-7, 71, 362), portal_midgard=(-14, 71, 378), mist_lighthouse=(0, 71, 370),
                    elivagar_bank=(-46, w.g(-46, -180) + 1, -180), exposed_root=(222, w.g(222, -215) + 1, -215), giant_tomb=(TOMB[0] + 56, w.g(TOMB[0] + 60, TOMB[1] + 28) + 1, TOMB[1] + 28), portal_helheim=(0, 73, -478))
    return w


def lighthouse(w):
    y = 70
    st = Mix("stone_bricks", 4, "cobblestone", 2, "diorite", 1, "cracked_stone_bricks", 1)
    w.paint(w.dist(0, 376) < 24, Mix("cobblestone", 3, "gravel", 2, "stone_bricks", 2, "snow_block", 1.4))
    x, z = 16, 390
    w.H[:] = w.H
    w.cyl(x, z, 11, y - 14, y + 1, st)
    bl.tower(w, x, y, z, 7, 44, st, floors=9, door=0, window="light_blue_stained_glass_pane", floor="spruce_planks")
    w.cyl(x, z, 9, y + 44, y + 44, "stone_bricks"); w.cyl(x, z, 9, y + 45, y + 45, "stone_brick_wall", inner=8)
    w.cyl(x, z, 5.4, y + 45, y + 52, "light_blue_stained_glass", inner=4.2)
    for a in range(6): w.box(round(x + 5 * math.cos(a * 1.047)), y + 45, round(z + 5 * math.sin(a * 1.047)), round(x + 5 * math.cos(a * 1.047)), y + 52, round(z + 5 * math.sin(a * 1.047)), "polished_andesite")
    w.cyl(x, z, 2, y + 45, y + 46, "stone_bricks"); w.ball(x, y + 49, z, 2.4, 2.4, 2.4, Mix("sea_lantern", 3, "pearlescent_froglight", 1))
    for i in range(9): w.cyl(x, z, 7 - i * .8, y + 53 + i, y + 53 + i, "dark_oak_planks")
    for h in (14, 27, 38): w.cyl(x, z, 7.6, y + h, y + h + 1, "red_terracotta", inner=6.3)
    for hx, hz, k, i, kind in ((-22, 392, 3, 1, "inn"), (-24, 366, 3, 2, "shop"), (22, 362, 1, 3, "home")):
        s = bl.house(80 + i, 9, 13, 4, "spruce", "dark_oak", base=st, kind=kind); bl.snowcap(s, bl.rng(i), .85); s.place(w, hx, y, hz, k)
    bl.portal(1, glow="lime_stained_glass", rune="sea_lantern", label=("미드가르드",)).place(w, -14, y, 378, 2)
    for a, b in ((8, 360), (-8, 358), (6, 378), (-4, 392), (12, 372)): bl.lamp_post(lamp="soul_lantern").place(w, a, w.g(a, b), b)
    w.set(0, y + 1, 376, "campfire")
    for a in range(4): w.set((3, -3, 0, 0)[a], y + 1, 376 + (0, 0, 3, -3)[a], "spruce_log[axis=%s]" % "zzxx"[a])
    # 얼음에 갇힌 배 두 척
    s = bl.ship(33, 9, "dark_oak", ("light_gray_wool", "white_wool"), 17); bl.snowcap(s, bl.rng(4), .5); s.place(w, -70, SEA + 2, 446, 1)
    bl.ruin(bl.ship(29, 7, "spruce", mast=14, broken=True, shields=False), .8, 2).place(w, 86, SEA + 1, 452, 0)


def field(w, grave, bank, sea, side, dm):
    ok = (w.Z < 340) & (w.Z > 118) & (side < .1) & (dm > 14)
    for i, (x, z) in enumerate(w.scatter(ok, 88, 15)):
        y = w.g(x, z)
        if i % 3 == 2:
            for a in range(7):
                q = a * .9; px, pz = round(x + 9 * math.cos(q)), round(z + 9 * math.sin(q)); bl.standing_stone(a + i, 4 + a % 3, Mix("diorite", 2, "stone", 2, "packed_ice", 2)).place(w, px, w.g(px, pz), pz)
            w.set(x, y + 1, z, "soul_campfire")
        else:
            s = bl.ruin(bl.house(90 + i, 9 + i % 2 * 4, 13, 4, "spruce", "spruce"), .62, i, "packed_ice"); bl.snowcap(s, bl.rng(i), .7); s.place(w, x, y, z, i)
            for a in range(5): bl.crystal(a, 3 + a, "packed_ice", None, .25, 1).place(w, x + 7 * (-1) ** a, w.g(x + 7 * (-1) ** a, z - 6 + a * 3), z - 6 + a * 3)
    # 얼어붙은 사람 모양의 얼음
    for i, (x, z) in enumerate(w.scatter(ok, 34, 16)):
        y = w.g(x, z)
        w.box(x, y + 1, z, x, y + 3, z, "light_blue_stained_glass" if i % 2 else "packed_ice"); w.set(x + 1, y + 2, z, "packed_ice") if i % 3 else None
        w.set(x, y + 4, z, "snow[layers=2]")


def graves(w, grave, d):
    g = bl.rng(8)
    ok = (grave > .55) & (d > 5) & (w.dist(*SPRING) > 38)
    kinds = [bl.grave(i, ("cobblestone", "stone_brick", "deepslate_brick")[i % 3], True) for i in range(12)]
    # 줄을 맞춘 묘비
    X, Z = w.X.astype(int), w.Z.astype(int)
    rows = ok & (X % 5 == 0) & (Z % 7 == 0) & (w.noise(50, 2, 81) > -.25)
    for z, x in zip(*np.nonzero(rows)):
        a, c = int(x) - w.half, int(z) - w.half
        if g.random() < .8: kinds[int(g.random() * 12)].place(w, a, w.g(a, c), c, 0)
    # 무덤집
    st = Mix("deepslate_bricks", 4, "cracked_deepslate_bricks", 2, "polished_deepslate", 1, "packed_ice", .8)
    for i, (x, z) in enumerate(((-90, 40), (-150, -30), (70, 62), (-70, -78), (60, -92), (-190, 50), (215, 40), (190, -100))):
        y = w.g(x, z)
        s = Struct()
        s.box(-5, -3, -6, 5, 0, 6, st); s.box(-5, 1, -6, 5, 11, 6, "air"); s.walls(-4, 1, -5, 4, 5, 5, st); s.box(-1, 1, 5, 1, 3, 5, "air")
        bl.gable(s, -4, 4, -5, 5, 6, "deepslate_tile_stairs", "deepslate_tiles", wall="deepslate_bricks", slab="deepslate_tile_slab")
        for a in (-4, 4): s.box(a, 1, 7, a, 5, 7, "polished_deepslate"); s.set(a, 6, 7, "soul_lantern")
        s.box(-1, 1, -3, 1, 1, 0, "polished_diorite"); s.box(-1, 2, -3, 1, 2, 0, "smooth_quartz_slab"); s.set(0, 5, -1, "soul_lantern[hanging=true]"); s.set(3, 1, -4, "decorated_pot"); s.set(-3, 1, -4, "skeleton_skull")
        bl.snowcap(s, bl.rng(i), .7); s.place(w, x, y, z, i)
    # 쇠울타리와 문
    z0 = 92
    for x in range(-150, 151):
        if abs(x + 6 - 14) < 9 or w.path_dist([(10, 120), (0, 60)])[0][z0 + w.half, x + w.half] < 6: continue
        y = w.g(x, z0)
        if x % 9 == 0: w.box(x, y - 1, z0, x, y + 4, z0, "deepslate_brick_wall"); w.set(x, y + 5, z0, "soul_lantern" if x % 27 == 0 else "deepslate_tile_slab")
        else: w.box(x, y, z0, x, y + 2 + (x % 2 == 0), z0, "iron_bars")
    for x, z in ((-34, 22), (34, -30)): bl.statue(16, Mix("diorite", 3, "polished_diorite", 2, "packed_ice", 1), "polished_deepslate", "sword", "sea_lantern").place(w, x, w.g(x, z), z, 1 if x < 0 else 3)


def spring(w):
    """흐베르겔미르. 불씨를 두는 곳이다. 얼음 고리 안의 끓지 않는 샘에서 열한 물길이 나간다."""
    x, z = SPRING; y = 74
    w.cyl(x, z, 27, y - 1, y, Mix("packed_ice", 3, "snow_block", 2, "calcite", 2, "polished_diorite", 1)); w.cyl(x, z, 27, y + 1, y + 24, "air")
    w.cyl(x, z, 12, y - 10, y, "calcite"); w.cyl(x, z, 11, y - 9, y, "water"); w.cyl(x, z, 11, y - 10, y - 10, "sea_lantern")
    w.cyl(x, z, 13, y + 1, y + 1, "polished_diorite_slab" if "polished_diorite_slab" in BLOCKS else "smooth_quartz_slab", inner=11.6)
    w.cyl(x, z, 2.4, y - 9, y + 2, Mix("obsidian", 3, "crying_obsidian", 1)); w.set(x, y + 3, z, "magma_block"); w.set(x, y + 4, z, "campfire"); w.points["ember_niflheim"] = (x + 14, y + 1, z)
    for i in range(11):
        a = math.radians(-90 + (i - 5) * 30)
        c, s = math.cos(a), math.sin(a)
        for t in np.arange(12, 27, .5): 
            px, pz = round(x + t * c), round(z + t * s); w.set(px, y, pz, "blue_ice"); w.set(px, y + 1, pz, "air")
        px, pz = round(x + 23 * c - 2.4 * s), round(z + 23 * s + 2.4 * c)
        bl.standing_stone(i, 6, Mix("diorite", 2, "packed_ice", 2, "calcite", 1), rune="sea_lantern", wide=1).place(w, px, y, pz)
        # 물줄기를 돌리는 돌 손잡이
        px, pz = round(x + 17 * c - 2 * s), round(z + 17 * s + 2 * c); w.set(px, y + 1, pz, "chiseled_stone_bricks"); w.set(px, y + 2, pz, "lever[face=floor,facing=north]")
        w.points[f"spring_lever_{i + 1}"] = (px, y + 2, pz)
    for i in range(16):
        a = i * math.pi / 8 + .2
        if abs(math.sin(a)) < .3 and math.cos(a) < 0: continue
        bl.crystal(i, 11 + i % 3 * 3, Mix("packed_ice", 3, "blue_ice", 2), None, .1, 2).place(w, round(x + 28 * math.cos(a)), y - 1, round(z + 28 * math.sin(a)))


def root(w):
    """드러난 뿌리. 세계수의 뿌리 하나가 빙벽에서 나와 땅을 뚫고 들어간다. 니드호그가 갉은 자국이 있다."""
    y = w.g(250, -215)
    bark = Mix("dark_oak_wood", 5, "stripped_dark_oak_wood", .7, "spruce_wood", 2)
    p = curve([(400, -150), (345, -175), (290, -190), (255, -222), (205, -262), (150, -275), (112, -300)], 4)
    ys = np.interp(np.linspace(0, 1, len(p)), [0, .25, .5, .72, .9, 1], [y + 70, y + 44, y + 22, y + 16, y + 2, y - 16])
    main = [(a, h, c, 11 - 5 * i / len(p)) for i, ((a, c), h) in enumerate(zip(p, ys))]
    w.tube(main, 9, bark, rough=.12, seed=2)
    for i, (at, to) in enumerate(((.35, (300, -120)), (.5, (225, -160)), (.6, (270, -285)), (.75, (150, -215)))):
        a = main[int(at * len(main))]; g0 = w.g(*to)
        m = ((a[0] + to[0]) / 2, max(a[1], g0) + 2, (a[2] + to[1]) / 2, 3.6)
        w.tube([(a[0], a[1], a[2], 5), m, (to[0], g0 - 4, to[1], 1.4)], 3, bark, rough=.15, seed=i)
    # 갉은 자국
    t = main[int(len(main) * .52)]
    w.ball(t[0] - 2, t[1] + 6, t[2] + 7, 7, 6, 6, "air", rough=.4, seed=3); w.ball(t[0] - 2, t[1] + 4, t[2] + 4, 6, 5, 5, Mix("stripped_dark_oak_wood", 2, "resin_block", 1, "orange_terracotta", 1), only=("dark_oak_wood", "spruce_wood"), rough=.3)
    for i in range(12): w.set(round(t[0] - 6 + i), w.g(t[0] - 6 + i, t[2] + 13) + 1, round(t[2] + 13 + i % 3), "resin_clump[down=true]")
    for a, c in ((214, -210), (232, -222)): bl.stone_lamp("cobblestone_wall", "soul_lantern").place(w, a, w.g(a, c), c)


def tomb_room(w):
    """얼음에 묻힌 거인의 무덤. 빙산 안의 둥근 방. 벽 속에 거인이 얼어 있다."""
    x, z = TOMB; y = 84
    ice = Mix("packed_ice", 6, "blue_ice", 2, "snow_block", 1)
    w.ball(x, y + 4, z, 37, 27, 37, "air", rough=.10, seed=4)
    w.box(x - 40, y - 22, z - 40, x + 40, y, z + 40, ice, only="air")
    w.cyl(x, z, 33, y, y, Mix("packed_ice", 4, "snow_block", 2, "calcite", 1, "blue_ice", 1.5))
    # 동쪽 들머리
    for t in np.linspace(0, 1, 34):
        px, pz = x + 32 + 34 * t, z + 6 + 24 * t
        w.ball(px, y + 4, pz, 4.4, 4.4, 4.4, "air"); w.cyl(px, pz, 4, y, y, Mix("gravel", 1, "packed_ice", 2, "snow_block", 2))
        w.box(px - 4, y - 2, pz - 4, px + 4, y - 1, pz + 4, "packed_ice", only="air")
    # 거인: 머리와 어깨, 두 손이 벽에서 나온다
    body = Mix("cyan_terracotta", 3, "prismarine", 2, "packed_ice", 2, "stone", 1)
    w.ball(x - 28, y + 3, z - 4, 13, 12, 24, body, rough=.1); giant_skull(w, x - 23, y + 21, z - 4, 11, Mix("bone_block", 4, "calcite", 2, "packed_ice", 1.5), 3)
    for q in (-4.4, 3.8): w.ball(x - 15, y + 22.4, z - 4 + q, 1.6, 1.6, 1.6, "sea_lantern")
    for sgn in (-1, 1):
        w.tube([(x - 28, y + 9, z - 4 + sgn * 22, 5.4), (x - 14, y + 6, z - 4 + sgn * 27, 4.4), (x - 4, y + 1.5, z - 4 + sgn * 25, 3.4)], 4, body, rough=.15)
        for f in range(4): w.tube([(x - 3, y + 2, z - 9 + sgn * 25 + f * 3, 1.4), (x + 3, y + 1, z - 10 + sgn * 24 + f * 3.4, .9)], 1, body)
    # 숨을 얼음 기둥 여덟, 화로 셋
    for i in range(8):
        a = i * math.pi / 4 + .39; px, pz = x + 4 + 19 * math.cos(a), z + 19 * math.sin(a)
        w.tube([(px, y - 1, pz, 2.7), (px + .6, y + 10, pz, 1.9), (px, y + 26, pz, 2.6)], 2, Mix("blue_ice", 2, "packed_ice", 3), rough=.12, seed=i)
        w.points[f"tomb_pillar_{i + 1}"] = (round(px), y + 1, round(pz))
    for i, (a, c) in enumerate(((26, -14), (30, 2), (24, 18))): bl.brazier("deepslate_brick", "campfire", 1).place(w, x + a, y, z + c)
    for i in range(10):
        a = i * .628; px, pz = round(x + 29 * math.cos(a)), round(z + 29 * math.sin(a))
        if w.get(px, y + 1, pz) == "air": w.set(px, y + 1, pz, "sea_lantern"); w.set(px, y + 2, pz, "light_blue_stained_glass")
    for i in range(26):
        a, r = i * 2.4, 6 + i * 1.1; px, pz = round(x + r * math.cos(a)), round(z + r * math.sin(a)); q = y + 34
        while q > y + 8 and w.get(px, q, pz) == "air": q -= 1
        q = y + 8
        while q < y + 40 and w.get(px, q, pz) == "air": q += 1
        for t in range(3 + i % 5): w.set(px, q - 1 - t, pz, "packed_ice" if t < 2 else "light_blue_stained_glass")
    w.set_biome("niflheim_tomb", w.dist(x, z) < 40, y - 4, y + 36)
    w.points["boss_giant_zombie"] = (x + 6, y + 1, z)
    # 들머리 바깥의 거인 손과 비석
    gx, gz = x + 70, z + 36
    for sgn in (-7, 7): bl.standing_stone(sgn + 30, 9, Mix("packed_ice", 2, "diorite", 2, "stone", 2), rune="chiseled_stone_bricks").place(w, gx + sgn // 2 - 2, w.g(gx, gz + sgn), gz + sgn)
    hx, hz = x + 58, z - 30; hy = w.g(hx, hz)
    w.tube([(hx, hy - 6, hz, 6), (hx, hy + 8, hz, 4.6)], 5, body, rough=.12)
    for f in range(5): 
        a = -.9 + f * .45; w.tube([(hx + f * 2.2 - 4.4, hy + 8, hz, 1.8), (hx + f * 3 - 6, hy + 15 - abs(f - 2), hz + 1, 1.5), (hx + f * 3 - 6, hy + 18 - abs(f - 2) * 1.4, hz + 5, 1.1)], 1, body)


def hel_bridge(w):
    """북쪽 끝. 끝없는 틈 위로 헬에 내려가는 다리가 놓여 있다."""
    y = 84
    st = Mix("deepslate_bricks", 4, "cracked_deepslate_bricks", 2, "deepslate_tiles", 1, "polished_blackstone_bricks", 1)
    for q in range(-9, 10):
        if abs(q) > 4: w.box(q, w.g(0, -398) - 6, -404, q, y + 14 - abs(abs(q) - 6), -400, st)
    bl.arch(w, 0, y, -402, 8, 13, st, 4)
    w.box(-4, y + 1, -404, 4, y + 9, -399, "air")
    for q in (-7, 7): bl.statue(20, st, "polished_blackstone", "spear", "soul_lantern").place(w, q * 2, w.g(q * 2, -390), -390, 0)
    bl.bridge(w, (0, y, -402), (0, 72, -470), 7, deck="deepslate_tiles", side="polished_blackstone_brick_wall", rise=0, pier=None, arch_block="deepslate_bricks", lamp="soul_lantern", post="polished_blackstone_bricks")
    w.ball(0, 58, -482, 20, 15, 16, Mix("deepslate", 4, "blackstone", 2, "tuff", 1), rough=.25); w.cyl(0, -480, 15, 72, 72, st); w.cyl(0, -480, 16, 73, 92, "air")
    bl.portal(3, Mix("polished_blackstone_bricks", 3, "cracked_polished_blackstone_bricks", 1), "cyan_stained_glass", "sea_lantern", ("헬",)).place(w, 0, 72, -478, 0)
    for a in (-10, 10): bl.brazier("polished_blackstone_brick", "soul_campfire").place(w, a, 72, -474)


SHOTS = [
    ("01_light", (-40, 100, 330), (8, 84, 384), {}), ("02_field", (40, 100, 330), (-20, 70, 200), {}), ("03_grave", (30, 104, 96), (-30, 74, 0), {"biome": "niflheim_grave"}), ("04_spring", (110, 108, 0), (152, 74, -44), {"biome": "niflheim_grave"}),
    ("05_rivers", (60, 170, -160), (40, 70, -330), {"biome": "niflheim_river"}), ("06_root", (190, 122, -160), (262, 98, -222), {}), ("07_tomb", (-233, 97, -222), (-290, 97, -240), {"gain": 1.7, "biome": "niflheim_tomb"}), ("08_tombout", (-170, 118, -190), (-214, 90, -212), {}),
    ("09_bridge", (34, 116, -372), (0, 76, -440), {"biome": "niflheim_river"}), ("10_ship", (-30, 84, 420), (-74, 66, 448), {}),
]
