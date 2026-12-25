"""바나헤임. 남쪽 바닷가에 냐르드의 나루터가 있고, 가운데 전쟁의 폐허에서 고블린, 오크, 트롤, 오거의 땅으로 길이 갈라진다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

SEA = 62
PORT = (0, 296)
RUIN = (0, 40)
WIND = (225, -130)
GOB, GOBK = (232, 118), (398, 150)
ORC, ORCK = (30, -215), (52, -396)
TRO, TROK = (-262, 96), (-404, 62)
OGR, OGRK = (-262, -270), (-372, -392)
BONE = Mix("bone_block", 4, "calcite", 1)
MUD = Mix("packed_mud", 4, "mud_bricks", 3, "coarse_dirt", 1)


def build():
    w = World("vanaheim", 1024, -64, 320, "vanaheim")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(170, 5, 1), w.noise(50, 4, 2), w.noise(85, 4, 3)
    ridge = w.noise(130, 5, 7, ridged=True)
    H = 73 + n1 * 7 + n2 * 3

    def zone(x, z, r, f, sx=1.0, sz=1.0): return 1 - smooth(r, r + f, np.hypot((X - x) * sx, (Z - z) * sz) + n1 * 46 + n3 * 44)
    goblin = zone(312, 130, 140, 60, 1, .85)
    orc = zone(40, -285, 150, 60, .78, 1)
    troll = zone(-315, 85, 118, 60, 1, .9)
    ogre = zone(-310, -315, 112, 40)
    ruin = zone(*RUIN, 78, 60)
    H = H + orc * (1 + w.noise(70, 3, 5) * 4) + goblin * (w.noise(44, 4, 6) * 9 + 3)
    H = lerp(H, SEA + .7 + w.noise(20, 3, 8) * 2.6, troll * (1 - smooth(-350, -385, X + n3 * 20)))
    H = H + ogre * (30 + w.noise(60, 4, 9) * 9)
    H = H + (1 - smooth(26, 92, w.dist(*WIND) + n3 * 14)) * 36
    # 바깥 산과 남쪽 바다
    side = np.maximum(smooth(395, 500, np.abs(X) + n1 * 42 + n3 * 40), smooth(430, 505, -Z + n1 * 34 + n3 * 40))
    coast = smooth(318, 372, Z + n1 * 30 + n3 * 36)
    H = H + side * (1 - coast) * (34 + 78 * np.clip(ridge + .3, 0, 1.4))
    H = lerp(H, 44 + n2 * 4, coast)
    H = erode(H, 240000, 3, mask=np.clip(1 - troll * .9, 0, 1))
    # 앞바다의 섬
    for x, z, r, y in ((-210, 420, 30, 78), (180, 440, 24, 72), (330, 400, 34, 84), (-350, 450, 26, 74)):
        H = np.maximum(H, lerp(np.float32(44), y + n2 * 6, 1 - smooth(r * .4, r * 1.7, w.dist(x, z) + n2 * 9)))
    # 강: 오거 고원에서 폐허 서쪽을 지나 바다로
    river = curve([(-205, -330), (-150, -262), (-118, -196), (-150, -130), (-96, -70), (-112, -10), (-78, 48), (-104, 110), (-70, 170), (-88, 240), (-74, 310), (-80, 380)])
    H, rd = dig(w, H, river, 9, SEA - 5, 22)
    # 터
    H = flat(w, H, *PORT, 40, 67, 26, wob=8)
    H = flat(w, H, *RUIN, 46, 76, 34, wob=8)
    H = flat(w, H, *GOB, 34, 80, 24, wob=6)
    H = flat(w, H, *GOBK, 40, 84, 24, wob=5)
    H = flat(w, H, *ORC, 48, 79, 30, wob=6)
    H = flat(w, H, *ORCK, 44, 86, 26, wob=5)
    H = flat(w, H, *TRO, 30, SEA + 3, 18, wob=6)
    H = flat(w, H, *OGR, 40, 106, 24, wob=6)
    H = flat_box(w, H, OGRK[0] - 36, OGRK[1] - 46, OGRK[0] + 36, OGRK[1] + 60, 112, 24)
    H = flat(w, H, *WIND, 26, 112, 20)
    tx, tz = TROK
    H = lerp(H, 112 + n2 * 8 + n3 * 8, 1 - smooth(40, 72, w.dist(tx - 8, tz) + n3 * 9))
    # 길
    main = curve([(0, 258), (10, 210), (-14, 160), (8, 110), (0, 84)])
    toG = curve([(44, 44), (92, 70), (140, 58), (178, 96), (200, 112)])
    toGK = curve([(264, 122), (305, 140), (340, 128), (358, 148)])
    toO = curve([(4, -6), (-14, -56), (18, -110), (8, -150), (24, -168)])
    toOK = curve([(34, -262), (62, -300), (40, -332), (52, -352)])
    toT = curve([(-44, 48), (-78, 60), (-112, 78), (-150, 62), (-196, 92), (-232, 96)])
    toTK = curve([(-290, 94), (-318, 74), (-345, 62)])
    toR = curve([(-30, 0), (-66, -40), (-104, -44), (-150, -58), (-176, -110), (-160, -170), (-206, -214), (-232, -240)])
    toRK = curve([(-290, -296), (-322, -304), (-360, -318), (-372, -332)])
    toW = curve([(8, -116), (60, -96), (110, -118), (150, -92), (186, -108), (202, -120)])
    ds = []
    for p, e, least in ((main, (67, 76), 65), (toG, (76, 80), None), (toGK, (80, 84), None), (toO, (76, 79), None), (toOK, (79, 86), None), (toT, (76, SEA + 3), SEA + 2),
                        (toTK, (SEA + 3, 67), SEA + 2), (toR, (76, 106), SEA + 3), (toRK, (106, 112), None), (toW, (None, 112), None)):
        H, d = grade(w, H, p, 4, 13, ends=e, least=least); ds.append(d)
    road = np.minimum.reduce(ds)
    # 다리 놓을 자리는 다시 판다
    for x, z in ((-90, 66), (-104, -44)): H = np.where((rd < 15) & (w.dist(x, z) < 30), np.minimum(H, SEA - 4 + smooth(7, 15, rd) * 12), H)
    s = slope(H)
    burnt = (1 - smooth(20, 46, w.dist(WIND[0] + 22, WIND[1] + 34) + n3 * 14))
    top = layers(w, H, [
        (goblin > .4, Mix("grass_block", 6, "podzol", 2, "moss_block", 2, "rooted_dirt", .7)),
        (orc > .45, Mix("grass_block", 7, "coarse_dirt", 2, "packed_mud", .8, "red_sand", .5)),
        ((orc > .6) & (w.noise(20, 3, 21) > .34), Mix("coarse_dirt", 3, "packed_mud", 2, "red_sand", 1.4, "terracotta", .6)),
        (troll > .5, Mix("grass_block", 4, "mud", 3, "podzol", 1.4, "moss_block", 2)),
        ((troll > .5) & (H < SEA + .3), Mix("mud", 5, "clay", 1, "muddy_mangrove_roots", 1)),
        (ogre > .5, Mix("grass_block", 5, "gravel", 1.4, "coarse_dirt", 1.6, "stone", .8)),
        (ruin > .5, Mix("grass_block", 7, "coarse_dirt", 1.6, "gravel", .7, "stone_bricks", .3)),
        ((ruin > .5) & (w.noise(16, 3, 22) > .42), Mix("coarse_dirt", 3, "gravel", 1.4, "tuff", 1, "soul_soil", .8)),
        ((H < SEA + 1.4) & (troll <= .5), Mix("sand", 6, "gravel", .7)),
        ((H < SEA + 3.4) & (Z + n3 * 44 + n1 * 30 > 292) & (troll < .4) & (n2 > -.1), "sand"),
        (H < SEA - 2, Mix("sand", 4, "gravel", 2, "clay", 1)),
        ((s > .95) & (troll < .5), Mix("stone", 5, "andesite", 2.4, "tuff", 1.4, "mossy_cobblestone", .8, "granite", .8)),
        (burnt > .5, Mix("coarse_dirt", 3, "gray_concrete_powder", 2, "podzol", 1, "tuff", 1, "magma_block", .3)),
        ((H > 172 + n2 * 8) & (s < 1.5), "snow_block"),
    ], "grass_block")
    sub = np.where(s > .95, B("stone"), np.where(H < SEA + 2, B("sandstone"), B("dirt"))).astype(np.uint16)
    guard = np.minimum.reduce([road, w.dist(*GOBK) - 36, w.dist(*ORCK) - 40, w.dist(*RUIN) - 40])
    w.terrain(H, top, sub, Mix("stone", 12, "andesite", 3, "granite", 2, "tuff", 2), 3, 6 * smooth(.6, 1.6, s) * smooth(7, 16, guard))
    w.water(SEA, bottom=36); w.rescan()
    for k, m in (("goblin", goblin), ("orc", orc), ("troll", troll), ("ogre", ogre), ("ruin", ruin)): w.set_biome("vanaheim_" + k, m > .45)
    dirt = Mix("dirt_path", 5, "coarse_dirt", 2, "gravel", 1.6, "packed_mud", 1)
    for p in (main, toG, toGK, toO, toOK, toTK, toR, toRK, toW): bl.road(w, p, 2.5, dirt, Mix("coarse_dirt", 1, "grass_block", 1))
    bl.road(w, toT, 2.4, dirt)
    causeway(w, w.path_dist(toT)[0], troll); causeway(w, w.path_dist(toTK)[0], troll)
    for a, b in (((-70, 62), (-112, 76)), ((-84, -44), (-126, -48))): bl.bridge(w, (a[0], max(w.g(*a), SEA + 3), a[1]), (b[0], max(w.g(*b), SEA + 3), b[1]), 5, rise=3, pier="spruce_log", lamp="lantern")
    port(w); war_ruin(w, ruin, road); goblins(w); orcs(w); trolls(w, troll, road); ogres(w); wind_hill(w)
    throne_goblin(w); throne_orc(w); throne_troll(w); throne_ogre(w)
    greenery(w, dict(goblin=goblin, orc=orc, troll=troll, ogre=ogre, ruin=ruin, burnt=burnt), road, side)
    w.areas["goblin_forest"] = (175, 55, 20, 440, 150, 250)
    w.areas["orc_plain"] = (-130, 55, -372, 210, 150, -130)
    w.areas["troll_swamp"] = (-430, 50, -20, -170, 130, 210)
    w.areas["ogre_plateau"] = (-420, 80, -420, -190, 190, -200)
    w.points.update(arrival=(0, 68, 284, 180), njord=(9, 68, 280), portal_midgard=(-22, 68, 306), freyja=(0, 77, 62), war_ruins=(0, 77, 72))
    return w


def causeway(w, d, troll):
    """늪을 건너는 나무 길."""
    z, x = np.nonzero((d < 2.3) & (troll > .4) & (w.H < SEA + 1.5))
    for a, c in zip(x - w.half, z - w.half):
        w.set(a, SEA + 1, c, "mangrove_planks"); w.box(a, SEA + 2, c, a, SEA + 4, c, "air"); w.H[c + w.half, a + w.half] = SEA + 1


def port(w):
    x, z = PORT; y = 67
    w.paint(w.dist(x, z - 6) < 19, Mix("cobblestone", 3, "gravel", 2, "sandstone", 2, "andesite", 1.4, "dirt_path", 1)); w.paint(np.abs(w.dist(x, z - 6) - 19) < .8, "spruce_planks")
    bl.portal(3, Mix("cobblestone", 3, "mossy_cobblestone", 2, "prismarine_bricks", 1), "lime_stained_glass", "sea_lantern", ("미드가르드",), "spruce").place(w, -26, y, 306, 3)
    # 배 뼈대를 뒤집어 얹은 냐르드의 집
    bl.great_hall(5, 15, 31, 6, "spruce", "spruce", banner="cyan").place(w, 36, y, 288, 1)
    for hx, hz, k, kind, sign in ((-32, 278, 3, "shop", ("잡화점",)), (-20, 256, 0, "books", ("스킬북 상점",)), (24, 252, 0, "inn", ("선원 쉼터",)), (-50, 296, 3, "home", None), (52, 262, 1, "smith", ("대장간",)), (58, 312, 1, "home", None)):
        bl.house(hz, 9, 11 + (hz % 2) * 2, 4, "oak", "spruce", kind=kind, sign=sign).place(w, hx, w.g(hx, hz), hz, k)
    bl.statue(18, Mix("prismarine_bricks", 2, "dark_prismarine", 1, "prismarine", 2), "polished_andesite", "spear").place(w, 0, y, 270, 0)
    for i in range(4): bl.brazier().place(w, *((-8, y, 276), (8, y, 276), (-8, y, 290), (8, y, 290))[i])
    for i, (sx, sz, k) in enumerate(((-13, 262, 2), (13, 264, 2), (-14, 292, 1))): bl.stall(("cyan", "yellow", "red")[i]).place(w, sx, y, sz, k)
    # 부두
    for dx, z1 in ((-14, 386), (14, 398), (44, 372)):
        for q in range(308, z1):
            for a in range(-2, 3): w.set(dx + a, SEA + 2, q, "spruce_planks" if a % 2 else "oak_planks"); w.box(dx + a, SEA + 3, q, dx + a, SEA + 6, q, "air")
            if q % 8 == 0:
                for a in (-3, 3): w.box(dx + a, 40, q, dx + a, SEA + 3, q, "stripped_spruce_log"); w.set(dx + a, SEA + 4, q, "lantern" if q % 16 == 0 else "spruce_slab")
        for i in range(4):
            w.box(dx - 2, SEA + 3, 304 + i, dx + 2, y - i, 304 + i, "spruce_planks"); w.box(dx - 2, y - i, 305 + i, dx + 2, y - i, 305 + i, "spruce_stairs[facing=north]"); w.box(dx - 2, y + 1 - i, 305 + i, dx + 2, y + 5, 305 + i, "air")
        w.box(dx - 2, SEA + 2, 300, dx + 2, SEA + 2, 310, "spruce_planks", only="air")
    for sx, sz, L, B_, wd, sail in ((-26, 362, 33, 9, "dark_oak", ("red_wool", "white_wool")), (28, 366, 37, 9, "spruce", ("cyan_wool", "white_wool")), (57, 348, 25, 7, "oak", ("yellow_wool", "white_wool")), (0, 352, 21, 5, "spruce", ("white_wool", "light_gray_wool"))):
        bl.ship(L, B_, wd, sail, 17 + L // 8).place(w, sx, SEA, sz, 0)
    bl.ship(41, 9, "dark_oak", ("black_wool", "red_wool"), 22).place(w, -150, SEA, 440, 1)
    # 그물 말리는 대와 등대
    for i in range(5):
        px = -58 + i * 3; pz = 316; g = w.g(px, pz)
        w.box(px, g + 1, pz, px, g + 3, pz, "spruce_fence"); w.box(px, g + 3, pz, px + 3, g + 3, pz, "spruce_fence") if i < 4 else None
        if i < 4: w.box(px + 1, g + 1, pz, px + 2, g + 2, pz, "cobweb")
    bl.tower(w, 76, w.g(76, 330), 330, 5, 26, Mix("stone_bricks", 3, "cobblestone", 3, "calcite", 1), roof="spruce_planks", door=0)
    yy = w.g(76, 330); w.cyl(76, 330, 4, yy + 26, yy + 26, "sea_lantern"); w.set(76, yy + 27, 330, "campfire")


def war_ruin(w, ruin, road):
    """신들의 전쟁터. 무너진 기둥 회랑과 신상 사이에서 프레이야가 전사들을 거둔다."""
    x, z = RUIN; y = 76
    st = Mix("stone_bricks", 4, "cracked_stone_bricks", 3, "mossy_stone_bricks", 2, "tuff_bricks", 1)
    w.paint(w.dist(x, z) < 34 + w.noise(10, 2, 60) * 5, Mix("stone_bricks", 3, "cracked_stone_bricks", 2, "grass_block", 2, "gravel", 1, "mossy_cobblestone", 1))
    g = bl.rng(4)
    for i in range(20):
        a = i * math.pi / 10; px, pz = round(x + 38 * math.cos(a)), round(z + 38 * math.sin(a))
        if min(abs(math.sin(a)), abs(math.cos(a))) < .12: continue
        h = int(g.uniform(4, 19)); w.cyl(px, pz, 1.6, y - 2, y + h, st); w.box(px - 2, y - 1, pz - 2, px + 2, y + 1, pz + 2, "polished_andesite")
        if h > 14: w.box(px - 2, y + h + 1, pz - 2, px + 2, y + h + 1, pz + 2, st)
        else: bl.debris(w, px, pz, 6, 9, Mix("cobblestone", 2, "stone_brick_slab", 2, "stone_bricks", 1), i)
    # 쓰러진 신상: 두 다리만 남은 받침과 누운 머리
    bl.ruin(bl.statue(44, st, "polished_andesite", "sword"), .42, 3).place(w, -22, y, 18, 0)
    w.ball(-4, y + 3, 4, 6, 5, 5.5, st); w.box(-6, y + 4, 9, -5, y + 4, 9, "air"); w.box(-3, y + 4, 9, -2, y + 4, 9, "air"); w.box(-5, y + 1, 9, -3, y + 1, 9, "deepslate_bricks")
    bl.statue(30, st, "polished_andesite", "spear").place(w, 24, y, 20, 0)
    # 프레이야의 꽃밭과 천막 제단
    w.paint(w.dist(0, 62) < 12, Mix("grass_block", 4, "moss_block", 2)); w.cyl(0, 62, 5, y, y, "polished_diorite")
    for a in range(8): bl.stone_lamp("diorite_wall", "lantern", 2).place(w, round(8 * math.cos(a * .785 + .39)), y, round(62 + 8 * math.sin(a * .785 + .39)))
    for q in (-1, 1): bl.round_tree(40 + q, 9, 4.5, "cherry_log", "cherry_leaves", ry=.6).place(w, q * 13, y + 1, 66)
    ring = w.dist(0, 62)
    w.grow((ring < 13) & (ring > 5.5), .6, Mix("poppy", 3, "white_tulip", 2, "red_tulip", 2, "oxeye_daisy", 1), ["grass_block", "moss_block"])
    # 무덤 언덕, 꽂힌 무기, 부서진 전차
    ok = (ruin > .35) & (w.dist(x, z) > 44) & (road > 5) & (w.H > SEA)
    for px, pz in w.scatter(ok, 9, 12):
        q = w.g(px, pz); t = g.random()
        if t < .3: w.set(px, q + 1, pz, "iron_bars"); w.set(px, q + 2, pz, "lightning_rod")
        elif t < .55: bl.grave(int(t * 999), "cobblestone").place(w, px, q, pz, int(t * 40) % 4)
        elif t < .7: w.box(px, q + 1, pz, px, q + 3, pz, "spruce_fence"); w.set(px, q + 4, pz, f"{('red', 'white', 'orange', 'black')[int(g.random() * 4)]}_banner[rotation={int(g.random() * 16)}]")
        elif t < .8: w.set(px, q + 1, pz, f"skeleton_skull[rotation={int(g.random() * 16)}]")
        elif t < .86: bl.ruin(bl.cart(), .7, int(t * 1000)).place(w, px, q, pz, int(g.random() * 4))
    for i, (px, pz) in enumerate(((-62, 104), (66, -4), (52, 104), (-50, -34))):
        bl.ruin(bl.great_hall(i, 15, 27, 6, "dark", "dark_oak", base=st, wall=st), .4, i + 5, "mossy_stone_bricks").place(w, px, w.g(px, pz), pz, i)
    for i, (px, pz) in enumerate(((86, 60), (-70, 20))): bl.standing_stone(i, 12, st, "chiseled_stone_bricks", 3).place(w, px, w.g(px, pz), pz)


def hut(seed, r=4, wall=MUD, roof="brown_mushroom_block", h=4, door=2):
    """둥근 오두막."""
    s, g = Struct(), bl.rng(seed)
    for x in range(-r - 2, r + 3):
        for z in range(-r - 2, r + 3):
            d = math.hypot(x, z)
            if d <= r + .3:
                s.box(x, -3, z, x, 0, z, wall); s.box(x, 1, z, x, h, z, wall if d > r - .8 else "air")
            for i in range(r + 1):
                rr = (r + 1.8) * (1 - (i / (r + 1)) ** 1.6)
                if rr - 1.7 < d <= rr: s.set(x, h + 1 + i, z, roof)
    s.box(-1, 1, r - 1, 1, 3, r + 1, "air")
    s.set(0, h, 0, "lantern[hanging=true]"); s.set(-r + 2, 1, 0, "barrel[facing=up]"); s.set(r - 2, 1, 0, "crafting_table"); s.set(0, 1, -r + 2, "decorated_pot")
    return s


def goblins(w):
    """고블린 마을. 버섯 지붕과 나무 위의 판자집, 고물 더미."""
    x, z = GOB; y = 80
    w.paint(w.dist(x, z) < 30 + w.noise(9, 2, 61) * 5, Mix("podzol", 3, "coarse_dirt", 3, "dirt_path", 2, "moss_block", 1))
    for i in range(9):
        a = i * .698 + .35; r = 21 + i % 3 * 5; px, pz = round(x + r * math.cos(a)), round(z + r * math.sin(a))
        if abs(math.sin(a)) < .22: continue
        face = round((math.degrees(a) + 90) / 90) % 4
        hut(i, 3 + i % 2, MUD, ("red_mushroom_block", "brown_mushroom_block", "mossy_cobblestone")[i % 3], 3).place(w, px, w.g(px, pz), pz, {0: 0, 1: 1, 2: 2, 3: 3}[(-face) % 4])
    w.set(x, y + 1, z, "campfire"); w.box(x - 1, y + 1, z - 2, x + 1, y + 1, z - 2, "spruce_log[axis=x]"); w.set(x, y + 1, z + 3, "cauldron")
    for i in range(5): bl.mushroom(i, 9 + i * 2, 4 + i % 3, ("red_mushroom_block", "brown_mushroom_block")[i % 2], glow="shroomlight").place(w, round(x + 32 * math.cos(i * 1.25 + .8)), w.g(x + 32 * math.cos(i * 1.25 + .8), z + 32 * math.sin(i * 1.25 + .8)) + 1, round(z + 32 * math.sin(i * 1.25 + .8)))
    for i, (px, pz) in enumerate(((x + 12, z - 12), (x - 13, z + 13))):       # 고물 더미
        for q in range(60):
            g = bl.rng(q + i * 99); a, r = g.random() * 6.3, 4 * math.sqrt(g.random()); cx, cz = round(px + r * math.cos(a)), round(pz + r * math.sin(a)); cy = w.g(cx, cz) + 1
            while w.get(cx, cy, cz) != "air": cy += 1
            if cy < y + 5: w.set(cx, cy, cz, one(Mix("barrel", 2, "iron_bars", 1, "raw_copper_block", 2, "spruce_planks", 2, "exposed_copper", 1, "gold_block", .15, "hay_block", 1)))
    for i in range(3):      # 큰 나무 위의 판자집
        px, pz = x - 40 + i * 44, z + (-46, 48, -52)[i]; g = w.g(px, pz)
        bl.round_tree(80 + i, 24, 9, "jungle_log", "jungle_leaves", blobs=9, vines=True).place(w, px, g + 1, pz); w.cyl(px, pz, 2, g - 2, g + 19, "jungle_wood")
        w.cyl(px, pz, 6, g + 12, g + 12, "spruce_planks", inner=2); w.cyl(px, pz, 6, g + 13, g + 13, "spruce_fence", inner=5.2); w.cyl(px, pz, 5.6, g + 13, g + 15, "air", inner=2)
        w.box(px, g + 1, pz + 3, px, g + 13, pz + 3, "ladder[facing=south]"); w.set(px + 4, g + 13, pz, "lantern"); w.set(px - 4, g + 13, pz, "barrel[facing=up]")
    pts = [(x + 40 * math.cos(a), z + 38 * math.sin(a)) for a in np.linspace(0, 6.2832, 50)]
    bl.palisade(w, pts, 4, "jungle_log", [(x - 40, z - 4, 6), (x + 40, z + 6, 6)])


def throne_goblin(w):
    """보물 더미 위의 옥좌. 둘레의 큰 뿌리가 벽이 되고, 벽에는 차례가 그려져 있다."""
    x, z = GOBK; y = 84
    w.cyl(x, z, 39, y, y, Mix("rooted_dirt", 3, "podzol", 3, "packed_mud", 2, "moss_block", 1.4)); w.cyl(x, z, 39, y + 1, y + 34, "air")
    for i in range(14):
        a = i * math.pi / 7 + .22
        if math.cos(a) < -.93: continue
        px, pz = x + 40 * math.cos(a), z + 40 * math.sin(a); q = a + .5
        w.tube([(px, y - 3, pz, 5), (px, y + 12, pz, 3.6), (x + 33 * math.cos(q), y + 25, z + 33 * math.sin(q), 2.4), (x + 16 * math.cos(q + .3), y + 31, z + 16 * math.sin(q + .3), 1.2)], 3, "jungle_wood", rough=.2, seed=i)
        w.ball(px, y + 27, pz, 11, 7, 11, "jungle_leaves", only="air", rough=.4, seed=i)
        w.tube([(px, y + 2, pz, 3), (x + 41 * math.cos(a + .45), y + 1, z + 41 * math.sin(a + .45), 2)], 2, "jungle_wood", rough=.2)
    w.tube([(x - 42, y + 1, z, 0), (x - 30, y + 1, z, 0)], 0, "air"); w.box(x - 52, y + 1, z - 4, x - 30, y + 8, z + 4, "air"); w.box(x - 48, y, z - 3, x - 30, y, z + 3, Mix("dirt_path", 3, "coarse_dirt", 2))
    for s in (-1, 1): bl.standing_stone(s + 5, 9, Mix("mossy_cobblestone", 3, "jungle_wood", 1), "gold_block", 2).place(w, x - 42, y, z + s * 6)
    # 보물 산과 옥좌
    gold = Mix("gold_block", 5, "raw_gold_block", 3, "copper_block", 1, "emerald_block", .3, "barrel", .8, "lapis_block", .2)
    w.shape(x + 12, y + 1, z - 16, x + 36, y + 12, z + 16, lambda X, Y, Z: np.hypot((X - x - 27) / 13, (Z - z) / 15) + (Y - y) / 9 < 1 + .12 * np.sin(X * 1.9 + Z * 2.3), gold)
    w.box(x + 24, y + 9, z - 3, x + 30, y + 9, z + 3, "spruce_planks"); w.box(x + 27, y + 10, z - 1, x + 29, y + 10, z + 1, "red_wool"); w.box(x + 29, y + 10, z - 2, x + 30, y + 17, z + 2, "stripped_jungle_wood"); w.box(x + 26, y + 10, z - 2, x + 28, y + 11, z - 2, "gold_block"); w.box(x + 26, y + 10, z + 2, x + 28, y + 11, z + 2, "gold_block")
    for q in (-1, 1): w.box(x + 30, y + 18, z + q * 2, x + 30, y + 21, z + q * 2, "bone_block")
    for i in range(6): w.box(x + 14 + i, y + 1, z - 2, x + 19, y + 1 + i, z + 2, "spruce_planks") if i < 5 else None
    for i in range(8): w.box(x + 15 + i, y + 1 + i, z - 1, x + 15 + i, y + 1 + i, z + 1, "spruce_stairs[facing=east]"); w.box(x + 15 + i, y + 2 + i, z - 1, x + 15 + i, y + 6 + i, z + 1, "air")
    # 욕심을 부르는 상자 넷, 벽의 지렛대 여섯과 그림
    for i in range(4):
        a = i * 1.571 + .785; px, pz = round(x - 4 + 17 * math.cos(a)), round(z + 17 * math.sin(a)); w.box(px - 1, y + 1, pz - 1, px + 1, y + 1, pz + 1, "polished_andesite"); w.set(px, y + 2, pz, "chest[facing=west]"); w.points[f"goblin_chest_{i + 1}"] = (px, y + 2, pz)
    for i in range(6):
        a = 1.9 + i * .47 if i < 3 else -1.9 - (i - 3) * .47; px, pz = round(x + 34 * math.cos(a)), round(z + 34 * math.sin(a)); w.box(px, y + 1, pz, px, y + 3, pz, "stripped_jungle_log"); w.set(px, y + 4, pz, "lever[face=floor]")
        w.set(px, y + 2, pz, ("red", "blue", "yellow", "lime", "purple", "orange")[i] + "_wool"); w.points[f"goblin_lever_{i + 1}"] = (px, y + 4, pz)
    for i in range(8): a = i * .785 + .39; bl.brazier().place(w, round(x + 28 * math.cos(a)), y, round(z + 28 * math.sin(a))) if math.cos(a) < .8 else None
    w.points["boss_goblin"] = (x, y + 1, z); w.points["goblin_throne"] = (x - 46, y + 1, z)


def orcs(w):
    """오크 마을. 붉은 지붕의 긴 집과 창끝 울타리, 싸움터."""
    x, z = ORC; y = 79
    w.paint(w.dist(x, z) < 44 + w.noise(9, 2, 62) * 5, Mix("coarse_dirt", 3, "packed_mud", 3, "dirt_path", 2, "red_sand", 1))
    for i, (dx, dz, k, L) in enumerate(((-30, -8, 3, 27), (30, -10, 1, 27), (-26, 22, 3, 21), (28, 20, 1, 21), (-14, -34, 0, 19), (18, -34, 0, 19))):
        s = bl.great_hall(i, 13, L, 5, "dark", "mangrove", 1, wall=MUD, banner="red") if L > 20 else bl.house(i, 11, L, 5, "dark", "mangrove", wall=MUD, chimney=False)
        s.place(w, x + dx, y, z + dz, k)
    # 싸움터
    w.cyl(x, z + 4, 11, y, y, Mix("red_sand", 3, "packed_mud", 1, "sand", 1)); w.cyl(x, z + 4, 11, y + 1, y + 1, "mangrove_fence", inner=10.2)
    for a in range(4): w.box(round(x + 11 * math.cos(a * 1.571)) - 1, y + 1, round(z + 4 + 11 * math.sin(a * 1.571)) - 1, round(x + 11 * math.cos(a * 1.571)) + 1, y + 1, round(z + 4 + 11 * math.sin(a * 1.571)) + 1, "air")
    for q in range(5):  # 뿔과 해골 말뚝
        a = q * 1.256 + .6; px, pz = round(x + 15 * math.cos(a)), round(z + 4 + 15 * math.sin(a)); w.box(px, y + 1, pz, px, y + 5, pz, "stripped_dark_oak_log"); w.set(px, y + 6, pz, "skeleton_skull"); w.set(px, y + 4, pz + 1, "red_wall_banner[facing=south]")
    for px, pz in ((x - 9, z - 18), (x + 9, z - 18), (x - 8, z + 26), (x + 8, z + 26)): bl.brazier("mud_brick").place(w, px, y, pz)
    pts = [(x + 58 * math.cos(a), z + 52 * math.sin(a)) for a in np.linspace(0, 6.2832, 70)]
    bl.palisade(w, pts, 5, "dark_oak_log", [(x - 2, z + 52, 7), (x + 4, z - 52, 7)])
    for sx, sz in ((-9, 50), (6, 50), (-4, -52), (12, -52)): bl.standing_stone(sx + 20, 9, "mud_bricks", "chiseled_red_sandstone", 2).place(w, x + sx, w.g(x + sx, z + sz), z + sz)
    for i, (px, pz) in enumerate(((-60, -300), (130, -262), (150, -180), (-90, -190))):     # 바깥 야영지
        g = w.g(px, pz); w.paint(w.dist(px, pz) < 11, Mix("coarse_dirt", 3, "packed_mud", 2)); w.set(px, g + 1, pz, "campfire")
        for a in range(4): q = a * 1.571 + i; ax, az = round(px + 8 * math.cos(q)), round(pz + 8 * math.sin(q)); bl.tent(("red", "brown", "orange", "black")[a], 3, 6, "dark_oak").place(w, ax, w.g(ax, az), az, a)


def throne_orc(w):
    """깃발의 옥좌. 통나무 성벽에 둘러싸인 둥근 결투장."""
    x, z = ORCK; y = 86; W = Mix("dark_oak_log", 3, "stripped_dark_oak_log", 1)
    w.cyl(x, z, 40, y, y, Mix("packed_mud", 3, "coarse_dirt", 2, "red_sand", 2, "mud_bricks", 1)); w.cyl(x, z, 42, y + 1, y + 30, "air")
    for i in range(200):
        a = i * 2 * math.pi / 200
        if math.sin(a) > .985: continue
        px, pz = round(x + 41 * math.cos(a)), round(z + 41 * math.sin(a)); h = 13 + (i % 2) * 2; w.box(px, y - 4, pz, px, y + h, pz, one(W)); w.set(px, y + h + 1, pz, "pointed_dripstone")
        if i % 4: px, pz = round(x + 39 * math.cos(a)), round(z + 39 * math.sin(a)); w.set(px, y + 9, pz, "mangrove_slab[type=top]"); w.set(px, y + 9, pz, "mangrove_planks") if i % 8 == 1 else None
    for i in range(12):
        a = i * math.pi / 6 + .26; px, pz = round(x + 37 * math.cos(a)), round(z + 37 * math.sin(a))
        if math.sin(a) > .9: continue
        w.box(px, y + 1, pz, px, y + 15, pz, "stripped_mangrove_log")
        for k in range(3): w.box(px - 1 if abs(math.sin(a)) > .7 else px, y + 8 + k * 2, pz if abs(math.sin(a)) > .7 else pz - 1, px + 1 if abs(math.sin(a)) > .7 else px, y + 9 + k * 2, pz if abs(math.sin(a)) > .7 else pz + 1, ("red_wool", "black_wool", "red_wool")[k])
        w.set(px, y + 16, pz, "campfire")
    # 싸움 깃발 셋과 사슬 말뚝 넷
    for i in range(3):
        a = i * 2.094 + .52; px, pz = round(x + 20 * math.cos(a)), round(z + 20 * math.sin(a)); w.cyl(px, pz, 2, y + 1, y + 1, "mud_bricks"); w.points[f"orc_flag_{i + 1}"] = (px, y + 2, pz)
    for i in range(4):
        a = i * 1.571 + .785; px, pz = round(x + 10 * math.cos(a)), round(z + 10 * math.sin(a)); w.box(px, y + 1, pz, px, y + 2, pz, "polished_basalt"); w.set(px, y + 3, pz, "iron_chain"); w.points[f"orc_stake_{i + 1}"] = (px, y + 1, pz)
    # 북쪽의 옥좌: 큰 짐승의 머리뼈 아래
    w.box(x - 12, y + 1, z - 36, x + 12, y + 2, z - 25, "mud_bricks"); w.box(x - 12, y + 1, z - 24, x + 12, y + 1, z - 24, "mud_brick_stairs[facing=north]"); w.box(x - 11, y + 2, z - 25, x + 11, y + 2, z - 25, "mud_brick_stairs[facing=north]")
    w.box(x - 3, y + 3, z - 34, x + 3, y + 4, z - 30, "polished_blackstone"); w.box(x - 3, y + 3, z - 36, x + 3, y + 13, z - 34, "dark_oak_wood"); w.box(x - 1, y + 5, z - 33, x + 1, y + 5, z - 31, "red_wool")
    from w_niflheim import giant_skull
    giant_skull(w, x, y + 18, z - 35, 7, BONE, 0)
    for s in (-1, 1): w.tube([(x + s * 6, y + 20, z - 36, 1.8), (x + s * 14, y + 25, z - 34, 1.5), (x + s * 18, y + 34, z - 30, .6)], 1, BONE); bl.brazier("mud_brick").place(w, x + s * 10, y + 2, z - 28)
    for s in (-1, 1): w.box(x + s * 6 - 1, y - 2, z + 39, x + s * 6 + 1, y + 18, z + 42, "dark_oak_log")
    w.box(x - 7, y + 14, z + 40, x + 7, y + 16, z + 41, "dark_oak_planks"); w.box(x - 5, y + 1, z + 36, x + 5, y + 13, z + 46, "air")
    w.points["boss_orc"] = (x, y + 1, z); w.points["orc_throne"] = (x, y + 1, z + 44)


def trolls(w, troll, road):
    x, z = TRO; y = SEA + 3
    st = Mix("mossy_cobblestone", 4, "cobblestone", 3, "moss_block", 2, "stone", 1)
    w.paint(w.dist(x, z) < 26, Mix("mud", 2, "podzol", 2, "moss_block", 2, "coarse_dirt", 2))
    for i in range(6):      # 돌을 얹은 둥근 굴
        a = i * 1.047 + .52; px, pz = round(x + 24 * math.cos(a)), round(z + 24 * math.sin(a)); g = w.g(px, pz)
        w.ball(px, g, pz, 8.5, 8, 8.5, st, rough=.25, seed=i); q = a + math.pi
        w.ball(px, g + 1.5, pz, 6, 4.6, 6, "air", rough=.15, seed=i); w.tube([(px, g + 2.6, pz), (px + 11 * math.cos(q), g + 2.6, pz + 11 * math.sin(q))], 2.2, "air")
        w.cyl(px, pz, 7, g - 2, g, Mix("mud", 1, "coarse_dirt", 2, "packed_mud", 1)); w.set(px, g + 1, pz, "campfire"); w.set(px + 2, g + 1, pz - 2, "bone_block"); w.set(px - 3, g + 1, pz, "decorated_pot")
    w.cyl(x, z, 4, y, y, "mud"); w.box(x - 1, y + 1, z - 1, x + 1, y + 1, z + 1, "cauldron")
    for i in range(3): bl.standing_stone(i, 7 + i, st, "verdant_froglight", 2).place(w, x - 9 + i * 9, y, z - 9 - i % 2 * 3)
    land = (troll > .55) & (road > 6) & (w.dist(x, z) > 36) & (w.dist(*TROK) > 62)
    bl.sprinkle(w, [bl.willow(i, 9 + i % 4, 6) for i in range(6)], w.scatter(land, 19, 3), 6)
    bl.sprinkle(w, [bl.dead_tree(i + 40, 13 + i, "mangrove_wood", True) for i in range(5)], w.scatter(land, 26, 4), 7)
    bl.sprinkle(w, [bl.rock(i + 9, 2.8, st) for i in range(5)], w.scatter(land, 24, 5), 8, sink=1)
    bl.sprinkle(w, [bl.mushroom(i, 6 + i, 4, "brown_mushroom_block", glow="shroomlight") for i in range(3)], w.scatter(land, 44, 6), 9)
    w.rescan()
    for px, pz in w.scatter((troll > .5) & (w.H < SEA) & (w.noise(12, 2, 71) > .1), 2.8, 9):
        if w.get(px, SEA + 1, pz) == "air" and w.get(px, SEA, pz).startswith("water"): w.set(px, SEA + 1, pz, "lily_pad")


def throne_troll(w):
    """햇빛을 가린 동굴. 천장의 덮개 넷을 당기면 빛이 든다."""
    x, z = TROK; y = 67; rock = Mix("stone", 3, "mossy_cobblestone", 3, "tuff", 2, "moss_block", 1)
    w.ball(x, y + 4, z, 36, 26, 34, rock, only="solid", rough=.1, seed=5)
    w.ball(x, y + 2, z, 33, 22, 31, "air", rough=.12, seed=5)
    w.box(x - 38, y - 8, z - 36, x + 38, y, z + 36, rock, only="air"); w.cyl(x, z, 34, y, y, Mix("mud", 3, "coarse_dirt", 2, "packed_mud", 2, "moss_block", 1, "gravel", 1), only="solid")
    for t in range(24, 64): w.ball(x + t, y + 3.6, z, 2, 6, 5.5, "air"); w.box(x + t, y, z - 4, x + t, y, z + 4, Mix("mud", 1, "coarse_dirt", 2, "gravel", 1))
    for s in (-1, 1): bl.standing_stone(s + 3, 11, rock, "verdant_froglight", 3).place(w, x + 60, y, z + s * 9)
    for i in range(4):      # 덮개
        a = i * 1.571 + .785; px, pz = round(x + 14 * math.cos(a)), round(z + 14 * math.sin(a)); w.cyl(px, pz, 4, y + 14, 140, "air"); w.cyl(px, pz, 4.6, y + 22, y + 22, Mix("dark_oak_planks", 3, "brown_wool", 1)); w.box(px, y + 8, pz, px, y + 21, pz, "iron_chain"); w.points[f"troll_rope_{i + 1}"] = (px, y + 1, pz)
        w.cyl(px, pz, 3, y, y, "stone")
    for i in range(5):      # 화로 다섯
        a = i * 1.256 + .3; bl.brazier("mossy_cobblestone", "campfire", 1).place(w, round(x + 25 * math.cos(a)), y, round(z + 25 * math.sin(a))) if abs(a - 0) > .5 else None
        w.points[f"troll_brazier_{i + 1}"] = (round(x + 22 * math.cos(a)), y + 1, round(z + 22 * math.sin(a)))
    g = bl.rng(8)
    for i in range(16):
        a, r = g.random() * 6.3, g.uniform(20, 30); px, pz = round(x + r * math.cos(a)), round(z + r * math.sin(a)); q = y + 24
        while q > y + 6 and w.get(px, q, pz) == "air": q -= 1
        for t in range(int(g.uniform(3, 8))): w.set(px, y + 18 - t + int((30 - r) / 5), pz, "dripstone_block")
    w.box(x - 30, y + 1, z - 6, x - 22, y + 2, z + 6, rock); w.box(x - 30, y + 3, z - 3, x - 27, y + 4, z + 3, "mossy_cobblestone"); w.box(x - 31, y + 3, z - 4, x - 30, y + 13, z + 4, rock); w.box(x - 21, y + 1, z - 5, x - 21, y + 1, z + 5, "mossy_cobblestone_stairs[facing=west]")
    w.cyl(x + 6, z - 20, 5, y, y, "water"); w.cyl(x + 6, z - 20, 5, y - 2, y - 1, "mud")
    for i in range(26):
        a, r = g.random() * 6.3, g.uniform(8, 28); px, pz = round(x + r * math.cos(a)), round(z + r * math.sin(a))
        if w.get(px, y + 1, pz) == "air" and w.get(px, y, pz) != "water": w.set(px, y + 1, pz, one(Mix("bone_block", 2, "skeleton_skull", 1, "moss_carpet", 3, "brown_mushroom", 2)))
    bl.glow(w, x - 28, y + 6, z - 26, x + 28, z + 26, 7, 12)
    w.set_biome("vanaheim_troll", w.dist(x, z) < 40, y - 8, y + 30)
    w.points["boss_troll"] = (x, y + 1, z); w.points["troll_throne"] = (x + 52, y + 1, z)


def ogres(w):
    """오거 마을. 모든 것이 두 배로 크다."""
    x, z = OGR; y = 106; st = Mix("cobblestone", 4, "stone", 3, "andesite", 2, "mossy_cobblestone", 1)
    w.paint(w.dist(x, z) < 34 + w.noise(9, 2, 63) * 5, Mix("coarse_dirt", 3, "gravel", 2, "dirt_path", 1, "stone", 1))
    for i, (dx, dz, k) in enumerate(((-26, 4, 3), (24, -20, 1), (6, 30, 2))):
        s = bl.house(i, 19, 23, 9, "spruce", "dark_oak", base=st, chimney=False); s.box(-3, 1, 11, 3, 7, 11, "air"); s.box(-4, 1, 11, -4, 8, 11, "spruce_log"); s.box(4, 1, 11, 4, 8, 11, "spruce_log"); s.box(-4, 8, 11, 4, 8, 11, "spruce_log[axis=x]"); s.box(-4, 1, 12, 4, 7, 13, "air")
        s.box(-3, 3, -4, 3, 3, 2, "dark_oak_planks"); s.box(-3, 1, -4, -3, 2, -4, "dark_oak_log"); s.box(3, 1, 2, 3, 2, 2, "dark_oak_log"); s.set(0, 4, -1, "campfire"); s.set(2, 4, 0, "cake")
        s.place(w, x + dx, y, z + dz, k)
    w.cyl(x, z, 5, y, y, "gravel"); w.box(x - 1, y + 1, z - 1, x + 1, y + 1, z + 1, "campfire")
    for a in range(6): px, pz = round(x + 9 * math.cos(a * 1.047)), round(z + 9 * math.sin(a * 1.047)); w.cyl(px, pz, 1.6, y + 1, y + 2, "stripped_spruce_wood")
    for i, (dx, dz) in enumerate(((30, 14), (-12, -30), (-36, 28))): bl.standing_stone(i, 15, st, None, 4).place(w, x + dx, w.g(x + dx, z + dz), z + dz)
    for i, (px, pz) in enumerate(((-210, -330), (-330, -240), (-300, -370))):   # 던져 놓은 바위와 큰 몽둥이
        bl.rock(i, 7, st).place(w, px, w.g(px, pz) + 2, pz); w.tube([(px + 9, w.g(px + 9, pz) + 1, pz, 1), (px + 20, w.g(px + 20, pz + 6) + 2, pz + 6, 2.4)], 1, "spruce_wood")


def throne_ogre(w):
    """먹보의 홀. 솥 넷이 끓는다."""
    x, z = OGRK; y = 112; st = Mix("cobblestone", 4, "stone_bricks", 3, "andesite", 2, "mossy_cobblestone", 1); T = "spruce_log"
    x0, x1, z0, z1 = x - 31, x + 31, z - 40, z + 40
    w.box(x0 - 3, y + 1, z0 - 3, x1 + 3, y + 60, z1 + 8, "air"); w.box(x0, y - 6, z0, x1, y, z1, st); w.box(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, Mix("spruce_planks", 3, "dark_oak_planks", 1, "packed_mud", 1))
    w.walls(x0, y + 1, z0, x1, y + 4, z1, st, 2); w.walls(x0, y + 5, z0, x1, y + 16, z1, "spruce_planks", 2)
    for q in range(z0, z1 + 1, 10):
        for px in (x0, x1): w.box(px - 1, y - 2, q - 1, px + 1, y + 18, q + 1, T)
        for px in (x - 15, x + 15): w.box(px - 1, y + 1, q - 1, px + 1, y + 30, q + 1, "stripped_spruce_log") if abs(q - z) > 5 else None
        w.box(x0, y + 17, q, x1, y + 17, q, "spruce_log[axis=x]") if abs(q - z) > 5 else None
    for i in range(34):     # 지붕
        r = 34 - i; yy = y + 17 + i
        for s in (-1, 1): w.box(x + s * r, yy, z0 - 3, x + s * r, yy + 1, z1 + 3, Mix("dark_oak_planks", 4, "spruce_planks", 1))
        for q in (z0, z1): w.box(x - r + 1, yy, q, x + r - 1, yy, q, "spruce_planks")
    w.box(x, y + 51, z0 - 5, x, y + 52, z1 + 5, "stripped_spruce_log[axis=z]")
    for q, d in ((z1 + 4, 1), (z0 - 4, -1)):
        for s in (-1, 1): w.tube([(x, y + 50, q, 1.2), (x + s * 9, y + 60, q + d, .8)], 1, "spruce_wood")
    for q in range(z0 + 15, z1 - 8, 20): w.box(x - 1, y + 49, q - 2, x + 1, y + 53, q + 2, "air")
    w.box(x - 8, y + 1, z1 - 2, x + 8, y + 14, z1 + 2, "air"); w.box(x - 9, y + 1, z1 - 2, x - 9, y + 15, z1 + 1, T); w.box(x + 9, y + 1, z1 - 2, x + 9, y + 15, z1 + 1, T); w.box(x - 9, y + 15, z1 - 2, x + 9, y + 16, z1 + 1, "spruce_log[axis=x]")
    for i in range(4):      # 솥
        px, pz = x + (-18, 18)[i % 2], z + (-14, 16)[i // 2]
        w.cyl(px, pz, 5, y, y, "magma_block"); w.cyl(px, pz, 4.6, y + 1, y + 1, Mix("campfire", 1, "spruce_wood", 2)); w.cyl(px, pz, 5, y + 2, y + 7, Mix("cauldron", .0001, "polished_blackstone", 3, "blackstone", 1)); w.cyl(px, pz, 3.8, y + 3, y + 7, "air"); w.cyl(px, pz, 3.8, y + 3, y + 5, "orange_stained_glass"); w.cyl(px, pz, 3.8, y + 3, y + 4, "shroomlight"); w.points[f"ogre_pot_{i + 1}"] = (px + (7 if i % 2 == 0 else -7), y + 1, pz)
    w.box(x - 14, y + 1, z0 + 3, x + 14, y + 2, z0 + 13, st); w.box(x - 14, y + 1, z0 + 14, x + 14, y + 1, z0 + 14, "cobblestone_stairs[facing=north]"); w.box(x - 13, y + 2, z0 + 13, x + 13, y + 2, z0 + 13, "cobblestone_stairs[facing=north]")
    w.box(x - 5, y + 3, z0 + 3, x + 5, y + 6, z0 + 8, "stripped_dark_oak_wood"); w.box(x - 5, y + 7, z0 + 3, x + 5, y + 18, z0 + 4, "dark_oak_wood"); w.box(x - 6, y + 3, z0 + 3, x - 5, y + 10, z0 + 8, "dark_oak_wood"); w.box(x + 5, y + 3, z0 + 3, x + 6, y + 10, z0 + 8, "dark_oak_wood")
    for s in (-1, 1): w.box(x + s * 26 - 2, y + 4, z - 26, x + s * 26 + 2, y + 4, z + 28, "dark_oak_planks"); [w.box(x + s * 26, y + 1, q, x + s * 26, y + 3, q, "dark_oak_log") for q in range(z - 24, z + 28, 12)]; [w.set(x + s * 26 + q % 3 - 1, y + 5, z - 24 + q * 5, ("cake", "decorated_pot", "bone_block", "hay_block")[q % 4]) for q in range(10)]
    for q in range(z0 + 10, z1 - 4, 20):
        for px in (x - 8, x + 8): w.box(px, y + 14, q, px, y + 26, q, "iron_chain"); w.box(px - 1, y + 13, q - 1, px + 1, y + 13, q + 1, "campfire")
    bl.glow(w, x0 + 4, y + 7, z0 + 4, x1 - 4, z1 - 4, 10, 11)
    w.points["boss_ogre"] = (x, y + 1, z + 4); w.points["ogre_throne"] = (x, y + 1, z1 + 8)


def wind_hill(w):
    """바람의 언덕. 풍향계 여섯과 불씨. 동남쪽 비탈은 불에 탔다."""
    x, z = WIND; y = 112
    w.cyl(x, z, 24, y, y, Mix("grass_block", 3, "gravel", 1, "stone", 1, "coarse_dirt", 1)); w.cyl(x, z, 9, y, y, Mix("stone_bricks", 2, "polished_andesite", 1)); w.cyl(x, z, 40, y + 1, y + 40, "air")
    w.box(x - 1, y + 1, z - 1, x + 1, y + 2, z + 1, "magma_block"); w.set(x, y + 3, z, "campfire")
    for i in range(6):
        a = i * 1.047; px, pz = round(x + 17 * math.cos(a)), round(z + 17 * math.sin(a))
        w.box(px - 1, y, pz - 1, px + 1, y + 1, pz + 1, "stone_bricks"); w.box(px, y + 2, pz, px, y + 11, pz, "stripped_spruce_log"); w.box(px - 3, y + 11, pz, px + 3, y + 11, pz, "spruce_planks"); w.box(px, y + 11, pz - 3, px, y + 11, pz + 3, "spruce_planks")
        k = i % 4; dx, dz = ((1, 0), (0, 1), (-1, 0), (0, -1))[k]
        for t in range(1, 6): w.set(px + dx * t, y + 13, pz + dz * t, "waxed_cut_copper"); w.set(px - dx * t, y + 13, pz - dz * t, ("red_wool", "white_wool")[t % 2]) if t < 5 else None
        w.box(px, y + 12, pz, px, y + 14, pz, "waxed_cut_copper"); w.set(px, y + 15, pz, "lightning_rod"); w.set(px - (1 if px > x else -1) * 2, y + 1, pz, "lever[face=floor]"); w.points[f"vane_{i + 1}"] = (px - (1 if px > x else -1) * 2, y + 1, pz)
    for i, (dx, dz) in enumerate(((-34, 26), (36, -28))):        # 바람개비 집
        px, pz = x + dx, z + dz; g = w.g(px, pz); bl.tower(w, px, g, pz, 5, 16, Mix("calcite", 2, "white_terracotta", 2, "birch_planks", 1), roof="spruce_planks", door=2, ladder=False)
        for a in range(4):
            q = a * 1.571 + .5
            for t in range(2, 13): w.set(round(px + t * math.cos(q)), round(g + 15 + t * math.sin(q)), pz + 7, "stripped_spruce_log" if t < 4 else "white_wool"); w.set(round(px + t * math.cos(q) - math.sin(q) * 1.6), round(g + 15 + t * math.sin(q) + math.cos(q) * 1.6), pz + 7, "white_wool") if t > 3 else None
        w.box(px, g + 15, pz + 5, px, g + 15, pz + 7, "stripped_spruce_log[axis=z]")
    bl.sprinkle(w, [bl.dead_tree(i, 10 + i, "dark_oak_wood") for i in range(5)], w.scatter(w.dist(x + 22, z + 34) < 34, 9, 10), 12)
    for px, pz in w.scatter(w.dist(x + 22, z + 34) < 30, 8, 11): w.set(px, w.g(px, pz), pz, "netherrack"); w.set(px, w.g(px, pz) + 1, pz, "fire")
    w.points["ember_vanaheim"] = (x + 5, y + 1, z)


def greenery(w, k, road, side):
    X, Z = w.X, w.Z; goblin, orc, troll, ogre, ruin, burnt = (k[n] for n in ("goblin", "orc", "troll", "ogre", "ruin", "burnt"))
    w.rescan(); s = slope(w.H)
    far = np.minimum.reduce([road - 6, w.dist(*PORT) - 66, w.dist(*RUIN) - 56, w.dist(*GOB) - 44, w.dist(*GOBK) - 48, np.hypot((X - ORC[0]) * .9, Z - ORC[1]) - 58, w.dist(*ORCK) - 48, w.dist(*TRO) - 36, w.dist(*TROK) - 40, w.dist(*OGR) - 46, w.dist(OGRK[0], OGRK[1] + 6) - 60, w.dist(*WIND) - 44])
    solid = w.b[np.clip(w.H.astype(int) - w.ymin, 0, 383), np.arange(1024)[:, None], np.arange(1024)[None]]
    soil = np.isin(solid, [B(t) for t in ("grass_block", "podzol", "moss_block", "rooted_dirt", "coarse_dirt", "packed_mud", "red_sand", "sand", "mud")])
    ok = (far > 0) & (s < .9) & (w.H > SEA) & soil & (burnt < .3)
    dens = w.noise(60, 3, 41)
    jungle = [bl.round_tree(i, 11 + i % 5 * 3, 5.4, "jungle_log", "jungle_leaves", blobs=6, vines=i % 2 == 0) for i in range(8)] + [bl.round_tree(20 + i, 22 + i * 2, 8, "jungle_log", "jungle_leaves", blobs=9, vines=True) for i in range(3)] + [bl.mushroom(i, 8 + i, 5, ("red_mushroom_block", "brown_mushroom_block")[i % 2], glow="shroomlight") for i in range(2)]
    acacia = [bl.round_tree(40 + i, 7 + i % 3, 5, "acacia_log", "acacia_leaves", ry=.32) for i in range(6)]
    leafy = [bl.round_tree(i, 8 + i % 4, 4.2) for i in range(5)] + [bl.round_tree(60 + i, 10 + i, 3.4, "birch_log", "birch_leaves", ry=1.1) for i in range(3)]
    pines = [bl.pine(i, 15 + i * 2, 4.4) for i in range(5)] + [bl.spruce(i, 13 + i * 3, 4) for i in range(5)]
    free = (troll < .3) & (ruin < .3)
    bl.sprinkle(w, jungle, w.scatter(ok & (goblin > .4), 8.5, 1), 1)
    bl.sprinkle(w, acacia, w.scatter(ok & (orc > .45) & (goblin <= .4), 27, 2), 2)
    bl.sprinkle(w, pines, w.scatter(ok & ((ogre > .3) | (side > .1)) & (dens > -.2), np.where(ogre > .4, 15, 9), 3), 3)
    bl.sprinkle(w, leafy, w.scatter(ok & free & (goblin <= .4) & (orc <= .45) & (ogre <= .3) & (side <= .1) & (dens > 0) & (w.H > SEA + 4), 9.5, 4), 4)
    palm = Struct(); palm.line((0, 0, 0), (2, 9, 1), "jungle_log")
    for a in range(8):
        for t in range(1, 6): palm.set(round(2 + t * math.cos(a * .785)), 10 - (t * t) // 9, round(1 + t * math.sin(a * .785)), "jungle_leaves")
    bl.sprinkle(w, [palm], w.scatter((far > 0) & (w.H > SEA) & (w.H < SEA + 6) & (Z > 260) & ((np.abs(X - 10) > 84) | (Z < 290)), 19, 5), 5)
    bl.sprinkle(w, [bl.rock(i, 1.7 + i % 4 * .8, Mix("stone", 4, "andesite", 2, "mossy_cobblestone", 2)) for i in range(7)], w.scatter(ok & (troll < .4), 25, 6), 6, sink=1)
    w.rescan(); g = (road > 3) & (np.minimum.reduce([w.dist(*GOBK), w.dist(*ORCK), w.dist(*TROK)]) > 40)
    w.grow(g & (goblin > .4), .34, Mix("fern", 5, "short_grass", 5, "large_fern", 2, "tall_grass", 1, "bush", 1, "brown_mushroom", .6, "red_mushroom", .6), ["grass_block", "podzol", "moss_block", "rooted_dirt"])
    w.grow(g & (orc > .45), .3, Mix("short_grass", 5, "short_dry_grass", 4, "tall_dry_grass", 2, "tall_grass", 2, "dead_bush", .5), ["grass_block", "coarse_dirt", "packed_mud", "red_sand"])
    w.grow(g & (troll > .4), .28, Mix("short_grass", 5, "fern", 3, "tall_grass", 2, "firefly_bush", .6, "brown_mushroom", .6, "blue_orchid", .5), ["grass_block", "podzol", "mud", "moss_block"])
    w.grow(g & (ogre > .4), .18, Mix("short_grass", 6, "fern", 2, "azure_bluet", .5), ["grass_block"])
    w.grow(g & (np.maximum.reduce([goblin, orc, troll, ogre]) < .4), .24, Mix("short_grass", 9, "tall_grass", 1.4, "fern", .8, "poppy", .4, "dandelion", .5, "cornflower", .4, "oxeye_daisy", .4), ["grass_block"])


SHOTS = [
    ("01_port", (-72, 118, 372), (10, 72, 290), {}), ("02_ruin", (56, 112, 96), (-6, 80, 34), {}), ("03_goblin", (188, 112, 160), (236, 82, 112), {"biome": "vanaheim_goblin"}), ("04_gobking", (352, 100, 158), (412, 90, 148), {"biome": "vanaheim_goblin"}),
    ("05_orc", (92, 122, -140), (26, 80, -220), {"biome": "vanaheim_orc"}), ("06_orcking", (40, 118, -350), (54, 90, -420), {"biome": "vanaheim_orc"}), ("07_troll", (-190, 96, 140), (-270, 66, 92), {"biome": "vanaheim_troll"}), ("08_trollking", (-374, 74, 66), (-424, 74, 58), {"biome": "vanaheim_troll", "gain": 1.5}),
    ("09_ogre", (-206, 142, -214), (-270, 108, -276), {"biome": "vanaheim_ogre"}), ("10_ogrehall", (-372, 124, -358), (-372, 122, -430), {"biome": "vanaheim_ogre", "gain": 1.2}), ("11_wind", (176, 138, -86), (228, 116, -132), {}), ("12_over", (330, 260, 420), (-60, 60, -80), {"fog": 1 / 1400}),
]
