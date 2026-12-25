"""미드가르드. 산에 둘러싸인 분지 가운데에 시작마을이 있고, 북쪽 앞산, 서쪽 안개 늪, 동쪽 옛 전장으로 길이 갈라진다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

SEA = 62


def build():
    w = World("midgard", 1024, -64, 320, "midgard")
    X, Z = w.X, w.Z
    n1, n2 = w.noise(170, 5, 1), w.noise(60, 4, 2)
    ridge = w.noise(150, 5, 3, ridged=True, warp=(w.noise(90, 2, 8) * 25, w.noise(90, 2, 9) * 25))
    H = 74 + n1 * 7 + n2 * 2.5
    # 앞산: 북쪽으로 갈수록 높아지는 언덕
    hill = (1 - smooth(120, 230, np.abs(X + n1 * 40))) * smooth(-95, -170, Z) * 1.0
    H = H + hill * (10 + 16 * smooth(-120, -330, Z) + w.noise(48, 4, 4) * 13)
    # 옛 전장: 헐벗은 언덕
    n3 = w.noise(80, 4, 14)
    field = 1 - smooth(105, 185, np.hypot((X - 280), (Z + 5) * .95) + n1 * 45 + n3 * 42)
    H = H + field * (6 + w.noise(55, 3, 5) * 11)
    # 위미르의 눈썹이라 불리는 산울타리
    R = np.hypot(X, Z * .98) + n1 * 62 + w.noise(80, 4, 14) * 40
    wall = smooth(385, 505, R)
    sea_gap = 1 - (1 - smooth(60, 165, np.abs(X - 30 + n1 * 60 + n3 * 34))) * smooth(225, 345, Z + n3 * 40 + n1 * 30)
    H = H + wall * sea_gap * (52 + 74 * np.clip(ridge * .9 + .35, 0, 1.4))
    H = H - (1 - sea_gap) * 34 * smooth(240, 330, Z)
    # 안개 늪
    sw = 1 - smooth(95, 172, np.hypot(X + 285, (Z - 5)) + n1 * 45 + n3 * 40)
    H = lerp(H, SEA + .6 + w.noise(20, 3, 6) * 2.4, sw)
    H = erode(H, 260000, 3, mask=np.clip(1 - sw * .9, 0, 1))
    # 강: 북서쪽 산에서 내려와 마을 서쪽을 지나 남쪽 만으로
    river = curve([(-235, -355), (-205, -300), (-150, -262), (-168, -205), (-122, -160), (-98, -118), (-128, -70), (-100, -22), (-116, 30), (-84, 84), (-92, 130), (-44, 160), (-26, 205), (12, 240), (30, 330), (30, 420)])
    H, rd = dig(w, H, river, 9, SEA - 5, 26)
    H, _ = dig(w, H, curve([(-190, 5), (-150, 30), (-104, 40)]), 6, SEA - 3, 10)
    # 마을 터와 다른 곳의 터
    V = 76
    H = flat(w, H, 0, 0, 74, V, 34, wob=8)
    H = flat(w, H, 0, 118, 30, V + 4, 26, wob=4)
    dragon = (0, -432)
    d = w.dist(*dragon)
    canyon = curve([(-8, -300), (-26, -335), (14, -365), (0, -400)])
    pk = 1 - smooth(40, 170, w.path_dist(canyon[len(canyon) // 2:] + [dragon])[0] + n3 * 30)
    H = lerp(H, np.maximum(H, 136 + w.noise(40, 4, 12) * 14), pk)
    H = flat(w, H, dragon[0], dragon[1], 33, 92, 9)
    barrow = (412, 8)
    H = flat(w, H, barrow[0] - 4, barrow[1], 50, 84, 26, wob=6)
    north = curve([(0, -62), (6, -110), (-26, -160), (22, -205), (52, -245), (18, -285), (-8, -300)] )
    H, dn = grade(w, H, north + canyon[1:] + [dragon], 4, 12, steep=.4, ends=(V, 92))
    east = curve([(66, 0), (120, 14), (170, -22), (225, 12), (285, -20), (335, 10), (372, 8)])
    H, de = grade(w, H, east, 4, 12, ends=(V, 84))
    west = curve([(-66, 6), (-108, 8), (-160, -14), (-205, 12), (-262, 0), (-300, 22)])
    H, dw = grade(w, H, west, 4, 12, ends=(V, SEA + 2), least=SEA + 2)
    south = curve([(0, 60), (4, 90), (0, 112)])
    H, ds = grade(w, H, south, 4, 8, ends=(V, V + 4))
    port = curve([(20, 66), (52, 110), (58, 170), (48, 222), (46, 246)])
    H, dp = grade(w, H, port, 3, 10, ends=(V, SEA + 2), least=SEA + 2)
    H = flat(w, H, dragon[0], dragon[1], 30, 92, 5)
    # 서쪽 길이 강을 막지 않게 다시 파고 다리를 놓는다
    H = np.where((rd < 17) & (np.abs(Z - 6) < 26), np.minimum(H, SEA - 4 + smooth(8, 17, rd) * 12), H)
    s = slope(H)
    # 땅의 겉모습
    cold = 142 + n2 * 9
    top = layers(w, H, [
        (field > .35, Mix("grass_block", 7, "coarse_dirt", 2, "podzol", 1.2, "gravel", .5)),
        ((field > .5) & (w.noise(18, 3, 21) > .35), Mix("coarse_dirt", 4, "gravel", 1, "rooted_dirt", 1)),
        ((hill > .5) & (w.noise(26, 3, 22) > .3), Mix("podzol", 3, "grass_block", 2, "coarse_dirt", .6)),
        (sw > .5, Mix("grass_block", 5, "mud", 3, "podzol", 1, "moss_block", 1.4)),
        ((sw > .5) & (H < SEA + .3), Mix("mud", 5, "clay", 1, "coarse_dirt", 1)),
        ((H < SEA + 1.2) & (sw <= .5), Mix("gravel", 3, "sand", 3, "coarse_dirt", 1, "stone", .5)),
        (H < SEA - 2, Mix("gravel", 4, "sand", 2, "clay", 1, "stone", 1)),
        ((s > .95) & (sw < .5), Mix("stone", 6, "andesite", 3, "cobblestone", 1, "tuff", 1, "mossy_cobblestone", .5)),
        ((H > cold) & (s < 1.5), "snow_block"),
        ((H > cold - 9) & (H <= cold) & (s < 1.1) & (n2 > 0), "snow_block"),
        ((d < 40) & (s < .9), Mix("coarse_dirt", 4, "gravel", 3, "podzol", 2, "tuff", 1.5)),
    ], "grass_block")
    sub = np.where(s > .95, B("stone"), np.where(H > cold, B("snow_block"), B("dirt"))).astype(np.uint16)
    roads = np.minimum.reduce([dn, de, dw, ds, dp, w.dist(0, 0) - 60, d - 24, w.dist(*barrow) - 40])
    amp = 6.5 * smooth(.6, 1.6, s) * smooth(7, 16, roads)
    w.terrain(H, top, sub, Mix("stone", 14, "andesite", 3, "granite", 1.5, "tuff", 1.5, "diorite", .8), 3, amp)
    w.water(SEA, bottom=40)
    w.rescan()
    H = w.H
    dry = H > SEA
    w.set_biome("midgard_hill", (hill > .4) | ((R > 380) & (H < 140)))
    w.set_biome("midgard_swamp", sw > .45)
    w.set_biome("midgard_field", field > .45)
    w.set_biome("midgard_peak", H > 138)
    # 길
    dirt = Mix("dirt_path", 6, "coarse_dirt", 2, "gravel", 1.5, "cobblestone", .5)
    for p, k in ((north + canyon[1:], 2.6), (east, 2.6), (west, 2.6), (south, 3.0), (port, 2.4)): bl.road(w, p, k, dirt, Mix("coarse_dirt", 1, "grass_block", 1))
    ya, yb = w.g(-91, 7), w.g(-137, 1)
    bl.bridge(w, (-90, max(ya, SEA + 3), 7), (-138, max(yb, SEA + 3), 0), 5, rise=3, pier="spruce_log", lamp="lantern")
    village(w, V)
    tree_and_portals(w, 0, 118)
    harbor(w)
    camps(w, north)
    swamp(w, sw, west)
    battlefield(w, field, east)
    barrow_mound(w, *barrow)
    lindwurm(w, *dragon)
    # 숲
    near = np.minimum.reduce([dn - 5, de - 5, dw - 5, ds - 6, dp - 5, w.dist(0, 0) - 84, w.dist(0, 118) - 44, d - 46, w.dist(*barrow) - 46, w.path_dist(canyon)[0] - 16])
    s = slope(w.H)
    ok = (near > 0) & dry & (s < .9) & (w.H < 150)
    dens = w.noise(70, 3, 41)
    conifer = [bl.spruce(i, 12 + i % 5 * 3, 3 + i % 3 * .8) for i in range(9)] + [bl.spruce(20 + i, 26 + i * 2, 5.2) for i in range(4)] + [bl.pine(i, 16 + i, 4) for i in range(6)]
    snowy = [bl.spruce(50 + i, 10 + i, 3.4, snow=True) for i in range(6)]
    leafy = [bl.round_tree(i, 7 + i % 4, 3.6) for i in range(5)] + [bl.round_tree(10 + i, 9 + i % 3, 3, "birch_log", "birch_leaves", ry=1.1) for i in range(5)] + [bl.round_tree(30 + i, 15 + i, 6, blobs=7) for i in range(3)]
    dirtlike = ["grass_block", "podzol", "coarse_dirt", "dirt", "snow_block", "mud", "moss_block", "rooted_dirt"]
    ground = np.isin(top, [B(t) for t in dirtlike])
    f1 = ok & ground & ((hill > .3) | (wall > .05)) & (dens > -.35) & (field < .4) & (sw < .3)
    bl.sprinkle(w, conifer, w.scatter(f1 & (w.H < 132), np.where(dens > .25, 5.5, 8)), 1)
    bl.sprinkle(w, snowy, w.scatter(f1 & (w.H >= 132), 8), 2)
    bl.sprinkle(w, leafy, w.scatter(ok & ground & (hill <= .3) & (wall < .1) & (field < .3) & (sw < .2) & (dens > .05), 8.5), 3)
    bl.sprinkle(w, [bl.dead_tree(i, 13 + i % 4 * 3) for i in range(8)], w.scatter(ok & (field > .4), 34), 4)
    bl.sprinkle(w, [bl.rock(i, 1.5 + i % 4 * .7, Mix("stone", 4, "andesite", 2, "mossy_cobblestone", 2)) for i in range(9)], w.scatter(ok & (sw < .4), 27), 5, sink=1)
    # 풀과 꽃
    w.rescan()
    grass = near > -4
    w.grow(grass & (field < .4) & (sw < .4), .22, Mix("short_grass", 9, "fern", 2, "tall_grass", 1.2, "large_fern", .5, "bush", .5), ["grass_block", "podzol"])
    w.grow(grass & (field < .3) & (sw < .3) & (w.noise(30, 2, 51) > .25), .12, Mix("dandelion", 2, "poppy", 1, "oxeye_daisy", 2, "cornflower", 2, "azure_bluet", 2, "allium", .6), ["grass_block"])
    w.grow(grass & (hill > .4), .02, Mix("sweet_berry_bush[age=3]", 1, "brown_mushroom", 1, "red_mushroom", .6), ["grass_block", "podzol"])
    w.grow(grass & (field > .4), .13, Mix("short_grass", 4, "short_dry_grass", 3, "tall_dry_grass", 1, "dead_bush", .7), ["grass_block", "podzol", "coarse_dirt"])
    w.grow(sw > .4, .28, Mix("short_grass", 5, "fern", 3, "tall_grass", 2, "firefly_bush", .5, "brown_mushroom", .5, "blue_orchid", .6), ["grass_block", "podzol", "mud", "moss_block"])
    # 좌표
    w.areas["front_hill"] = (-150, 60, -300, 150, 200, -92)
    w.areas["mist_swamp"] = (-420, 50, -140, -150, 130, 150)
    w.areas["old_battlefield"] = (130, 55, -170, 366, 160, 160)
    w.points.update(arrival=(0, V + 1, 60, 180), start_village=(0, V + 1, 0), halvar=(6, V + 1, 8), odin=(8, w.g(8, 88) + 1, 88), big_tree=(0, V + 5, 101),
                    lindwurm_valley=(0, w.g(0, -396) + 1, -396), boss_lindwurm=(0, w.g(0, -432) + 1, -432), barrow=(barrow[0] - 44, 85, 8))
    return w


def village(w, V):
    P = Mix("cobblestone", 4, "stone_bricks", 2, "mossy_cobblestone", 1, "andesite", 2, "gravel", 1.5)
    path = Mix("dirt_path", 6, "gravel", 2, "cobblestone", 1.5, "coarse_dirt", 1)
    # 광장
    w.paint(w.dist(0, 0) < 15.5, P)
    w.paint(np.abs(w.dist(0, 0) - 15.5) < .8, "stone_bricks")
    for a, b in (((0, 0), (0, -64)), ((0, 0), (0, 64)), ((0, 0), (68, 0)), ((0, 0), (-68, 6))): bl.road(w, [a, b], 2.6, path)
    ring = [(46 * math.cos(a), 44 * math.sin(a)) for a in np.linspace(0, 6.283, 40)]
    bl.road(w, ring, 1.8, path)
    # 가운데 우물 대신 선 룬 비석과 모닥불
    bl.statue(17, Mix("stone_bricks", 4, "mossy_stone_bricks", 1, "andesite", 1), weapon="sword").place(w, 0, V, 0, 0)
    for i in range(6):
        a = i * 1.047 + .52
        bl.brazier().place(w, round(11 * math.cos(a)), V, round(11 * math.sin(a)))
    wells = bl.well(); wells.place(w, -24, V, 22)
    # 집회소와 가게. (x, z, 돌리는 수, 건물)
    hall = bl.great_hall(1, 17, 35, 6)
    spots = [
        (-31, -22, 3, bl.great_hall(1, 15, 31, 6)),
        (30, -14, 1, bl.house(2, 11, 15, 5, "spruce", "dark_oak", kind="smith", sign=("대장간", "무기와 방어구"))),
        (24, -36, 1, bl.house(3, 9, 13, 4, "dark", "spruce", kind="shop", sign=("잡화점", "물약과 음식"))),
        (30, 16, 1, bl.house(4, 9, 13, 5, "oak", "dark_oak", kind="books", sign=("스킬북 상점",), chimney=False)),
        (22, 34, 2, bl.house(5, 11, 13, 4, "spruce", "spruce", kind="inn", sign=("여관", "파티 찾기"))),
        (-26, 36, 2, bl.house(6, 9, 11, 4, "oak", "dark_oak")),
        (-36, 18, 3, bl.house(7, 9, 11, 4, "spruce", "dark_oak")),
        (-12, -50, 0, bl.house(8, 9, 11, 4, "dark", "dark_oak")), (14, -52, 0, bl.house(9, 9, 11, 4, "oak", "spruce")),
        (52, -30, 1, bl.house(10, 9, 11, 4, "spruce", "dark_oak")), (56, 24, 1, bl.house(11, 9, 11, 4, "dark", "spruce")),
        (46, 46, 2, bl.house(12, 9, 11, 4, "oak", "dark_oak")), (-52, 42, 3, bl.house(13, 9, 11, 4, "spruce", "spruce")),
        (-58, -20, 3, bl.house(14, 9, 13, 4, "oak", "dark_oak")), (-46, -50, 0, bl.house(15, 9, 11, 4, "dark", "dark_oak")), (44, -56, 0, bl.house(16, 9, 11, 4, "spruce", "dark_oak")),
        (-20, 56, 2, bl.house(17, 9, 9, 4, "spruce", "dark_oak")),
    ]
    for x, z, k, s in spots: s.place(w, x, V, z, k)
    for x, z, k, c, c2 in ((-9, 17, 2, "red", "white"), (-17, 12, 3, "yellow", "white"), (10, 18, 2, "blue", "white"), (18, 10, 1, "green", "white")): bl.stall(c, c2).place(w, x, V, z, k)
    lamp = bl.lamp_post()
    for x, z in ((4, -24), (-4, -44), (4, 28), (-4, 46), (24, -4), (42, 4), (56, -4), (-24, 4), (-42, 0), (-60, 10), (36, 32), (-34, -4), (36, -34), (-10, 30)): lamp.place(w, x, V, z, (x + z) % 4)
    for x, z in ((18, -20), (-20, 28), (38, 10), (-44, 32)): bl.cart().place(w, x, V, z, (x * 3 + z) % 4)
    # 텃밭
    for x0, z0, c in ((-66, 26, "wheat[age=7]"), (58, 38, "carrots[age=7]"), (-68, -44, "wheat[age=6]"), (60, -52, "beetroots[age=3]")):
        for i in range(11):
            for j in range(9):
                x, z = x0 + i - 5, z0 + j - 4
                y = w.g(x, z)
                w.box(x, y + 1, z, x, y + 3, z, "air")
                if i in (0, 10) or j in (0, 8): w.set(x, y + 1, z, "oak_fence")
                elif j == 4: w.set(x, y, z, "water")
                else: w.set(x, y, z, "farmland[moisture=7]"); w.set(x, y + 1, z, c)
        w.set(x0, w.g(x0, z0) + 2, z0 - 3, "carved_pumpkin[facing=south]"); w.set(x0, w.g(x0, z0) + 1, z0 - 3, "hay_block")
        w.set(x0, w.g(x0, z0 + 4) + 1, z0 + 4, "oak_fence_gate[facing=north]")
    # 울타리와 문
    n = 72
    pts = [(78 * math.cos(a), 76 * math.sin(a)) for a in np.linspace(0, 6.2832, n + 1)]
    gates = [(0, -76, 0), (0, 76, 0), (78, 0, 1), (-78, 7, 1)]
    bl.palisade(w, pts, 5, gap=[(x, z, 6.5) for x, z, _ in gates])
    for x, z, k in gates:
        for q in (-6, 6):
            px, pz = (x + q, z) if k == 0 else (x, z + q)
            y = w.g(px, pz)
            w.box(px - 2, y - 4, pz - 2, px + 2, y + 9, pz + 2, "spruce_planks"); w.box(px - 1, y + 1, pz - 1, px + 1, y + 8, pz + 1, "air")
            for a in (-2, 2):
                for c in (-2, 2): w.box(px + a, y - 4, pz + c, px + a, y + 12, pz + c, "spruce_log")
            w.walls(px - 2, y + 10, pz - 2, px + 2, y + 10, pz + 2, "spruce_fence")
            for i in range(4): w.walls(px - 3 + i, y + 13 + i, pz - 3 + i, px + 3 - i, y + 13 + i, pz + 3 - i, "dark_oak_planks")
            w.set(px, y + 12, pz, "lantern[hanging=true]")
        y = w.g(x, z)
        for t in (7, 8): w.box(x - (4 if k == 0 else 0), y + t, z - (4 if k else 0), x + (4 if k == 0 else 0), y + t, z + (4 if k else 0), "dark_oak_planks" if t == 7 else "spruce_fence")
        for q in (-3, 3): w.set(x + (q if k == 0 else 0), y + 6, z + (q if k else 0), "lantern[hanging=true]")


def tree_and_portals(w, x, z):
    """마을 뒤의 큰 나무. 뿌리 사이마다 다른 세계로 가는 문이 선다."""
    y = w.g(x, z)
    w.paint(w.dist(x, z) < 33, Mix("grass_block", 5, "moss_block", 4, "podzol", 1))
    w.paint(np.abs(w.dist(x, z) - 24) < 2.2, Mix("cobblestone", 3, "mossy_cobblestone", 3, "gravel", 1, "stone_bricks", 1))
    bl.giant_tree(w, x, y, z, h=66, r=40, trunk=6.5, seed=5, roots=9, root_len=17, lamps="lantern[hanging=true]", log="oak_wood")
    names = [("alfheim", "알브헤임", "pink_stained_glass", "pearlescent_froglight"), ("nidavellir", "니다벨리르", "orange_stained_glass", "ochre_froglight"), ("vanaheim", "바나헤임", "lime_stained_glass", "verdant_froglight"),
             ("niflheim", "니플헤임", "light_blue_stained_glass", "sea_lantern"), ("helheim", "헬", "cyan_stained_glass", "sea_lantern"), ("jotunheim", "요툰헤임", "white_stained_glass", "sea_lantern"),
             ("muspelheim", "무스펠헤임", "red_stained_glass", "shroomlight"), ("asgard", "아스가르드", "yellow_stained_glass", "glowstone")]
    for i, (k, name, glass, rune) in enumerate(names):
        # 마을 쪽(북쪽)은 비우고 나머지를 두른다. 문은 나무를 바라본다
        a = math.radians(-90 + 40 + i * 40)
        px, pz = round(x + 31 * math.cos(a)), round(z + 31 * math.sin(a))
        yy = y
        w.cyl(px, pz, 6, yy - 6, yy, Mix("cobblestone", 3, "mossy_cobblestone", 3, "stone_bricks", 2)); w.cyl(px, pz, 6, yy + 1, yy + 11, "air")
        r = round((math.degrees(a) - 90) / 90) % 4
        # 문의 앞면이 나무를 보게 돌린다
        face = (r + 2) % 4
        s = bl.portal(i, glow=glass, rune=rune, label=(name,), small=True)
        s.place(w, px, yy, pz, face)
        w.points[f"portal_{k}"] = (px, yy + 1, pz)
        for q in (-5, 5):
            c, d2 = (q, 0) if face % 2 == 0 else (0, q)
            bl.stone_lamp("mossy_cobblestone_wall", "lantern", 2).place(w, px + c, yy, pz + d2)


def harbor(w):
    """마을 남동쪽의 작은 나루."""
    y = SEA + 1
    for x, z0, z1 in ((44, 236, 268), (30, 252, 276)):
        for z in range(z0, z1):
            for q in range(-1, 2):
                w.set(x + q, y, z, "spruce_planks")
                for k in range(1, 4): w.set(x + q, y + k, z, "air")
            if z % 6 == 0:
                for q in (-2, 2): w.box(x + q, y - 8, z, x + q, y + 1, z, "spruce_log")
                w.set(x + 2, y + 2, z, "lantern")
    w.box(30, y, 250, 44, y, 252, "spruce_planks")
    bl.ship(29, 7).place(w, 20, SEA, 268, 0); bl.ship(23, 5, "spruce", ("blue_wool", "white_wool"), 13).place(w, 56, SEA, 262, 0)
    for x, z, k, i in ((62, 226, 1, 1), (36, 224, 3, 2)):
        yy = w.g(x, z); bl.house(60 + i, 9, 11, 4, "spruce", "dark_oak").place(w, x, yy, z, k)


def camps(w, north):
    """앞산. 도적의 천막과 감시대, 늑대 굴."""
    for i, (x, z) in enumerate(((70, -170), (-85, -215), (88, -262))):
        y = w.g(x, z)
        w.paint(w.dist(x, z) < 11 + w.noise(8, 2, 60) * 2, Mix("coarse_dirt", 3, "dirt_path", 2, "podzol", 1))
        w.set(x, y + 1, z, "campfire")
        for a in range(4):
            q = a * 1.57 + .5 + i
            px, pz = round(x + 7.5 * math.cos(q)), round(z + 7.5 * math.sin(q))
            if a < 3: bl.tent(("brown", "gray", "green")[a], 2, 5).place(w, px, w.g(px, pz), pz, a)
            else: bl.cart().place(w, px, w.g(px, pz), pz, a)
        for a in range(5): w.set(x + (-2, 2, 0, 0, 2)[a], w.g(x + (-2, 2, 0, 0, 2)[a], z + (0, 0, 2, -2, 2)[a]) + 1, z + (0, 0, 2, -2, 2)[a], "spruce_log[axis=x]" if a > 1 else "spruce_log[axis=z]")
        px, pz = x + 12, z - 6; yy = w.g(px, pz)
        for a in (-1, 1):
            for c in (-1, 1): w.box(px + a, yy, pz + c, px + a, yy + 9, pz + c, "spruce_log")
        w.box(px - 2, yy + 8, pz - 2, px + 2, yy + 8, pz + 2, "spruce_planks"); w.walls(px - 2, yy + 9, pz - 2, px + 2, yy + 9, pz + 2, "spruce_fence"); w.box(px, yy + 1, pz + 1, px, yy + 8, pz + 1, "ladder[facing=north]")
        w.box(px - 1, yy + 1, pz + 1, px + 1, yy + 7, pz + 1, "spruce_planks"); w.box(px, yy + 1, pz, px, yy + 8, pz, "ladder[facing=north]")
    for i, (x, z) in enumerate(((-60, -140), (110, -215), (-120, -270))):
        bl.rock(i, 6, Mix("stone", 4, "mossy_cobblestone", 1, "andesite", 2)).place(w, x, w.g(x, z) + 1, z)
        y = w.g(x, z + 9)
        w.ball(x, y + 2, z + 5, 2.4, 2.2, 5, "air"); w.set(x, y + 1, z + 3, "bone_block"); w.set(x + 1, y + 1, z + 5, "bone_block[axis=x]")


def swamp(w, sw, west):
    near = w.path_dist(west)[0]
    land = (sw > .55) & (near > 6)
    bl.sprinkle(w, [bl.willow(i, 8 + i % 3, 5.5) for i in range(5)], w.scatter(land, 21, 3), 6)
    bl.sprinkle(w, [bl.dead_tree(i + 40, 11 + i, "mangrove_wood", True) for i in range(5)], w.scatter(land, 24, 4), 7)
    bl.sprinkle(w, [bl.rock(i + 9, 2.4, Mix("mossy_cobblestone", 5, "cobblestone", 1, "moss_block", 2)) for i in range(4)], w.scatter(land, 26, 5), 8, sink=1)
    # 늪을 건너는 나무 길
    d = near < 2.2
    z, x = np.nonzero(d & (sw > .5) & (w.H < SEA + 1.5))
    for a, c in zip(x - w.half, z - w.half):
        w.set(a, SEA + 1, c, "spruce_planks"); w.box(a, SEA + 2, c, a, SEA + 4, c, "air")
        w.H[c + w.half, a + w.half] = SEA + 1
    # 이끼 트롤의 다리와 굴, 잠긴 오두막
    for i, (x, z) in enumerate(((-330, -60), (-350, 70), (-245, 90), (-250, -85))):
        w.paint(w.dist(x, z) < 12, Mix("moss_block", 3, "podzol", 2, "mud", 2, "coarse_dirt", 1))
        if i % 2 == 0:
            s = bl.ruin(bl.house(70 + i, 9, 11, 4, "dark", "dark_oak"), .55, i, "mossy_cobblestone")
            s.place(w, x, w.g(x, z), z, i)
        else:
            y = w.g(x, z)
            w.ball(x, y, z, 11, 8, 10, Mix("mossy_cobblestone", 4, "stone", 3, "moss_block", 2), rough=.3, seed=i)
            w.ball(x, y + 2.5, z + 3, 6, 4, 9, "air", rough=.2, seed=i); w.box(x - 5, y, z - 4, x + 5, y, z + 12, Mix("mud", 2, "coarse_dirt", 2, "moss_block", 1), only="solid")
            w.set(x, y + 1, z, "campfire"); w.set(x + 3, y + 1, z - 2, "bone_block"); w.set(x - 3, y + 1, z, "decorated_pot")
    w.rescan()
    p = w.scatter((sw > .5) & (w.H < SEA) & (w.noise(12, 2, 71) > .1), 2.6, 9)
    for x, z in p:
        if w.get(x, SEA + 1, z) == "air" and w.get(x, SEA, z).startswith("water"): w.set(x, SEA + 1, z, "lily_pad")


def battlefield(w, field, east):
    g = bl.rng(5)
    near = w.path_dist(east)[0]
    ok = (field > .5) & (near > 5)
    # 꽂힌 무기와 깃발, 뼈
    for x, z in w.scatter(ok, 11, 11):
        y = w.g(x, z); t = g.random()
        if t < .34: w.set(x, y + 1, z, "iron_bars"); w.set(x, y + 2, z, "iron_bars" if t < .2 else "lightning_rod[facing=up]")
        elif t < .5: w.box(x, y + 1, z, x, y + 3, z, "spruce_fence"); w.set(x, y + 4, z, f"{('red', 'brown', 'gray', 'black')[int(g.random() * 4)]}_banner[rotation={int(g.random() * 16)}]")
        elif t < .72: w.set(x, y + 1, z, f"skeleton_skull[rotation={int(g.random() * 16)}]"); w.set(x + 1, w.g(x + 1, z) + 1, z, "bone_block[axis=x]")
        elif t < .85: w.set(x, y + 1, z, "decorated_pot")
        else:
            for i in range(3): w.box(x, y + 1, z + i * 2, x, y + 2 + (i == 1), z + i * 2, "bone_block[axis=y]"); w.set(x + 1, y + 3 + (i == 1), z + i * 2, "bone_block[axis=x]")
    # 줄지어 선 돌과 무너진 망루, 부서진 배
    for x, z, r, n in ((205, -70, 14, 11), (300, 80, 18, 13)):
        for i in range(n):
            a = 6.283 * i / n; px, pz = round(x + r * math.cos(a)), round(z + r * math.sin(a))
            if g.random() < .85: bl.standing_stone(i, 4 + i % 4, rune="chiseled_stone_bricks" if i % 3 == 0 else None).place(w, px, w.g(px, pz), pz, i)
        bl.standing_stone(99, 8, rune="chiseled_tuff_bricks").place(w, x, w.g(x, z), z)
    for i, (x, z) in enumerate(((240, 90), (320, -80), (175, 60))):
        y = w.g(x, z)
        bl.tower(w, x, y, z, 5, 16, Mix("cobblestone", 4, "stone_bricks", 3, "mossy_cobblestone", 2), crown="cobblestone", door=i % 4, ladder=False)
        w.ball(x + 4, y + 17, z + 2, 7, 9 + i, 7, "air", rough=.5, seed=i)
        bl.debris(w, x + 5, z + 3, 9, 26, Mix("cobblestone", 3, "stone_bricks", 1, "cobblestone_slab", 2), i)
    s = bl.ruin(bl.ship(31, 9, "spruce", mast=9, shields=False, broken=True), .85, 3)
    s.place(w, 262, w.g(262, -60) + 1, -60, 1)
    # 큰 짐승의 갈비뼈
    x, z = 335, 60
    for i in range(7):
        y = w.g(x, z + i * 4)
        for q in range(9):
            a = q / 8 * math.pi
            h = 7 + 2 * math.sin(i / 6 * 3.14)
            for sgn in (-1, 1): w.set(round(x + sgn * h * .75 * math.sin(a * .75)), round(y + h * (1 - math.cos(a * .62)) * 1.25) - 1, z + i * 4, "bone_block")


def barrow_mound(w, x, z):
    """돌무덤. 11-3에 적힌 크기: 73x27x73, 안쪽 방은 지름 40과 높이 14, 룬석은 가운데에서 14블록에 여섯. 입구만 서쪽으로 돌렸다."""
    y = 84
    st = Mix("stone_bricks", 4, "mossy_stone_bricks", 3, "cracked_stone_bricks", 2, "cobblestone", 2, "tuff_bricks", 1)
    w.shape(x - 38, y - 6, z - 38, x + 38, y + 24, z + 38, lambda X, Y, Z: ((X - x) ** 2 + (Z - z) ** 2) / 36 ** 2 + (np.maximum(Y - y + 2, 0) / 24) ** 2 <= 1, "dirt")
    w.rescan()
    m = w.dist(x, z) < 37.5
    w.paint(m, Mix("grass_block", 6, "moss_block", 1.5, "podzol", .8), ["dirt"])
    # 안쪽 방
    w.shape(x - 24, y - 4, z - 24, x + 24, y + 18, z + 24, lambda X, Y, Z: ((X - x) ** 2 + (Z - z) ** 2) / 23 ** 2 + (np.maximum(Y - y, 0) / 16.5) ** 2 <= 1, st)
    w.shape(x - 22, y + 1, z - 22, x + 22, y + 15, z + 22, lambda X, Y, Z: ((X - x) ** 2 + (Z - z) ** 2) / 20.3 ** 2 + ((Y - y) / 14.6) ** 2 <= 1, "air")
    w.cyl(x, z, 20, y, y, Mix("stone_bricks", 3, "gravel", 2, "cobblestone", 2, "coarse_dirt", 1, "mossy_cobblestone", 1))
    # 통로
    w.box(x - 40, y - 1, z - 4, x - 18, y + 7, z + 4, st, only="solid"); w.box(x - 42, y + 1, z - 2, x - 17, y + 5, z + 2, "air"); w.box(x - 40, y, z - 2, x - 18, y, z + 2, Mix("stone_bricks", 3, "gravel", 2, "cobblestone", 2))
    for i in range(3):
        px = x - 36 + i * 7
        for q in (-3, 3): w.box(px, y + 1, z + q, px, y + 5, z + q, "stripped_dark_oak_log")
        w.box(px, y + 6, z - 3, px, y + 6, z + 3, "stripped_dark_oak_log[axis=z]"); w.set(px, y + 5, z, "soul_lantern[hanging=true]")
    # 입구
    w.box(x - 44, y - 3, z - 7, x - 38, y, z + 7, st); w.box(x - 46, y + 1, z - 5, x - 39, y + 12, z + 5, "air")
    for q in (-5, 5): bl.standing_stone(int(q + 9), 9, rune="chiseled_stone_bricks", wide=2).place(w, x - 40, y, z + q)
    w.box(x - 41, y + 6, z - 4, x - 38, y + 8, z + 4, st)
    for q in (-4, 4): bl.brazier(fire="soul_campfire").place(w, x - 44, y, z + q)
    # 돌배와 보물 상자
    for i in range(-7, 8):
        r = 3.6 * (1 - (abs(i) / 7.6) ** 2.2)
        for sgn in (-1, 1): w.box(x + i, y + 1, round(z + sgn * r), x + i, y + 1 + (abs(i) > 5) + (abs(i) > 6), round(z + sgn * r), "cobbled_deepslate" if i % 2 else "deepslate_bricks")
    w.set(x, y + 1, z, "chest[facing=west]"); w.set(x + 2, y + 1, z, "decorated_pot"); w.set(x - 2, y + 1, z + 1, "skeleton_skull[rotation=5]")
    # 룬석 여섯. 버튼이 가운데를 본다
    for i in range(6):
        a = i * math.pi / 3 + math.pi / 6
        px, pz = round(x + 14 * math.cos(a)), round(z + 14 * math.sin(a))
        for h in range(1, 6): w.set(px, y + h, pz, "deepslate_bricks" if h != 4 else "chiseled_deepslate")
        dx, dz = (-1 if px > x else 1, 0) if abs(px - x) >= abs(pz - z) else (0, -1 if pz > z else 1)
        f = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}[(dx, dz)]
        w.set(px + dx, y + 2, pz + dz, f"stone_button[face=wall,facing={f}]")
        for q in (-1, 1): w.box(px + (q if dz else 0), y + 1, pz + (q if dx else 0), px + (q if dz else 0), y + 3, pz + (q if dx else 0), "deepslate_brick_wall")
        w.set(px, y + 6, pz, "soul_lantern")
        w.points[f"barrow_rune_{i + 1}"] = (px + dx, y + 2, pz + dz)
    for i in range(12):
        a = i * math.pi / 6
        px, pz = round(x + 18 * math.cos(a)), round(z + 18 * math.sin(a))
        if abs(pz - z) < 5 and px < x: continue
        w.box(px, y + 1, pz, px, y + 7, pz, "stripped_dark_oak_log")
    for i in range(4):
        a = i * math.pi / 2 + .78; bl.brazier("deepslate_brick", "soul_campfire", 1).place(w, round(x + 9 * math.cos(a)), y, round(z + 9 * math.sin(a)))
    w.points["ember_midgard"] = (x, y + 1, z)
    w.set_biome("midgard_barrow", w.dist(x, z) < 30, y - 4, y + 20)
    w.rescan()


def lindwurm(w, x, z):
    """린드부름의 골짜기. 절벽으로 둘러싸인 둥근 터에 벗어 놓은 허물과 뼈가 널려 있다."""
    y = 92
    w.cyl(x, z, 34, y - 3, y - 1, "stone", only="air")
    g = bl.rng(9)
    # 벗은 허물: 바깥을 따라 누운 커다란 고리
    p = []
    for t in np.linspace(.35, 5.2, 40):
        r = 29 + 1.5 * math.sin(t * 3)
        p.append((x + r * math.cos(t + 1.57 + .5), y + 1.6 + 1.4 * math.sin(t * 2.3), z + r * math.sin(t + 1.57 + .5), 3.1 - 1.9 * (t / 5.4) ** 2))
    w.tube(p, 2, Mix("dead_horn_coral_block" if "dead_horn_coral_block" in BLOCKS else "calcite", 2, "bone_block", 2, "smooth_sandstone", 2, "calcite", 2), rough=.08)
    q = [(a, b, c, max(.5, r - 1)) for a, b, c, r in p]
    w.tube(q, 1, "air")
    for _ in range(34):
        a, r = g.random() * 6.3, 10 + 17 * g.random(); px, pz = round(x + r * math.cos(a)), round(z + r * math.sin(a))
        if w.get(px, y + 1, pz) == "air": w.set(px, y + 1, pz, one(Mix("bone_block", 1, "skeleton_skull", 1, "bone_block[axis=x]", 1, "cobblestone_slab", 1)))
    # 솟은 돌기둥 여섯
    for i in range(6):
        a = i * 1.047 + .5; px, pz = x + 21 * math.cos(a), z + 21 * math.sin(a)
        if pz > z + 14 and abs(px - x) < 10: continue
        w.tube([(px, y - 3, pz, 2.6), (px + 1, y + 9 + i % 3 * 3, pz + 1, .9)], 2, Mix("stone", 4, "tuff", 2, "mossy_cobblestone", 1), rough=.25, seed=i)
    # 독 웅덩이
    for px, pz, r in ((x - 13, z - 9, 3.4), (x + 11, z - 14, 2.8), (x + 15, z + 8, 2.6)):
        w.cyl(px, pz, r + 1, y - 2, y, "mud"); w.cyl(px, pz, r, y, y, "lime_stained_glass"); w.cyl(px, pz, r, y - 1, y - 1, "verdant_froglight")
    # 들어가는 문과 단서가 적힌 비석
    for q in (-7, 7): bl.standing_stone(int(q) + 20, 11, Mix("stone", 3, "mossy_stone_bricks", 2, "andesite", 2), rune="chiseled_stone_bricks", wide=2).place(w, x + q, w.g(x + q, z + 34), z + 34)
    for a in range(5):
        t = a * 1.256; bl.brazier().place(w, round(x + 25 * math.cos(t - .9)), y, round(z + 25 * math.sin(t - .9)))


SHOTS = [
    ("01_village", (-70, 128, 88), (8, 78, -6), {}), ("02_square", (17, 84, 25), (-16, 84, -20), {}), ("03_tree", (-52, 100, 66), (0, 94, 118), {}), ("04_hill", (60, 150, -90), (0, 90, -230), {}),
    ("05_swamp", (-170, 92, 60), (-300, 62, -10), {}), ("06_battle", (170, 112, 70), (300, 80, -10), {}), ("07_barrow", (340, 108, 40), (400, 88, 8), {}), ("08_barrow_in", (397, 91, 8), (414, 88, 8), {"gain": 1.5}),
    ("09_dragon", (0, 150, -385), (0, 92, -436), {}), ("10_harbor", (86, 92, 300), (24, 66, 246), {}), ("11_portals", (24, 88, 92), (-6, 86, 140), {}),
]
