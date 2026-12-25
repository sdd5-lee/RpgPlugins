"""헬. 걀라르브루 다리, 헬의 문, 궁전 엘류드니르 차례로 들어간다. 사냥은 모두 궁전 안에서 한다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

G = 72                      # 땅 높이
F1, C1 = 73, 99             # 궁전 1층 바닥과 천장
F2, C2 = 102, 132           # 2층
X0, X1, Z0, Z1 = -112, 112, -250, 42
BRICK = Mix("deepslate_bricks", 6, "cracked_deepslate_bricks", 2, "deepslate_tiles", 2, "polished_deepslate", 1)
BLACK = Mix("polished_blackstone_bricks", 5, "cracked_polished_blackstone_bricks", 2, "blackstone", 1)
PALE = Mix("tuff_bricks", 4, "polished_tuff", 2, "tuff", 2, "stone_bricks", 1)
FLOOR = Mix("deepslate_tiles", 5, "cracked_deepslate_tiles", 2, "polished_deepslate", 2)


def build():
    w = World("helheim", 768, -64, 256, "helheim")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(150, 5, 1), w.noise(44, 4, 2), w.noise(80, 4, 3)
    ridge = w.noise(90, 5, 7, ridged=True)
    H = G + n1 * 4 + n2 * 2.5
    edge = np.maximum(smooth(190, 300, np.abs(X + n1 * 60) + n3 * 50), np.maximum(smooth(335, 375, Z + n3 * 26), smooth(-285, -330, Z + n3 * 26)))
    H = H + edge * (46 + 70 * np.clip(ridge + .2, 0, 1.4))
    river = curve([(-384, 230), (-250, 262), (-120, 246), (0, 262), (120, 280), (250, 250), (384, 270)])
    rd, _ = w.path_dist(river); rd = rd + n3 * 8
    H = erode(H, 90000, 3)
    H = lerp(H, 24 + n2 * 3, 1 - smooth(25, 36, rd))
    H = flat_box(w, H, -16, 300, 16, 338, G, 16)
    H = flat_box(w, H, -120, -258, 120, 128, G, 26)
    H = flat_box(w, H, -14, 120, 14, 228, G, 10)
    cx, cz = -118, 176
    H = lerp(H, np.maximum(H, G + 40 + n2 * 7), 1 - smooth(34, 58, w.dist(cx - 20, cz - 4) + n2 * 5))
    main = [(0, 330), (0, 296)]; m2 = [(0, 228), (0, 46)]
    side = curve([(0, 178), (-34, 186), (-62, 178), (-78, 176)])
    H, ds = grade(w, H, side, 4, 9, ends=(G, G))
    s = slope(H)
    top = layers(w, H, [
        (n3 > .1, Mix("deepslate", 2, "tuff", 3, "gravel", 2, "soul_soil", 3)),
        (s > .9, Mix("deepslate", 5, "tuff", 2, "cobbled_deepslate", 2, "blackstone", 2)),
        (H < 44, Mix("blackstone", 3, "deepslate", 2, "gravel", 2)),
    ], Mix("soul_soil", 4, "coarse_dirt", 1, "tuff", 2, "gravel", 1.4, "soul_sand", 1.2))
    sub = np.where(s > .9, B("deepslate"), B("soul_soil")).astype(np.uint16)
    guard = np.minimum.reduce([ds, w.path_dist(m2)[0], w.path_dist(main)[0]])
    w.terrain(H, top, sub, Mix("deepslate", 8, "tuff", 2, "blackstone", 2), 2, 7 * smooth(.6, 1.6, s) * smooth(8, 18, guard) * (1 - ((np.abs(X) < 130) & (Z < 130) & (Z > -270))))
    w.water(32, H < 34, bottom=10)
    w.rescan()
    path = Mix("deepslate_tiles", 3, "cracked_deepslate_tiles", 2, "gravel", 1, "polished_blackstone_bricks", 1)
    for p, k in ((main, 4), (m2, 5), (side, 2.6)): bl.road(w, p, k, path)
    arrival(w)
    gjallarbru(w)
    gates(w)
    garm(w, cx, cz)
    palace(w)
    near = np.minimum.reduce([guard, w.dist(0, 320) - 14])
    s = slope(w.H); out = (near > 9) & (s < .9) & (w.H > 60) & ~((np.abs(X) < 132) & (Z < 60) & (Z > -266)) & (w.dist(cx, cz) > 60) & (np.abs(Z - 130) > 8)
    bl.sprinkle(w, [bl.dead_tree(i, 12 + i % 4 * 3, ("pale_oak_wood", "dark_oak_wood")[i % 2], i % 3 == 0) for i in range(8)], w.scatter(out, 17, 1), 1)
    bl.sprinkle(w, [bl.rock(i, 1.8 + i % 3, Mix("deepslate", 3, "tuff", 2, "blackstone", 1)) for i in range(6)], w.scatter(out, 21, 2), 2, sink=1)
    bl.sprinkle(w, [bl.grave(i, ("deepslate_brick", "polished_blackstone_brick", "tuff_brick")[i % 3]) for i in range(9)], w.scatter(out & (w.noise(40, 2, 5) > 0), 6, 3), 3)
    for x, z in w.scatter(out, 24, 4): w.set(x, w.g(x, z), z, "soul_soil"); w.set(x, w.g(x, z) + 1, z, "soul_fire")
    w.rescan(); g = (near > 2) & (Z > 60)
    w.grow(g, .035, Mix("closed_eyeblossom", 1, "wither_rose", 1, "dead_bush", 2, "warped_roots", 1), ["soul_soil", "coarse_dirt"])
    inside = (np.abs(X) < 114) & (Z < 44) & (Z > -252)
    w.set_biome("helheim_palace", inside, 68, C1 + 1)
    w.set_biome("helheim_hunger", inside, C1 + 1, C2 + 4)
    w.set_biome("helheim_cave", w.dist(cx - 30, cz) < 44, 64, 116)
    w.areas["outer_hall"] = (X0, F1, Z0, X1, C1, 2)
    w.areas["hunger_hall"] = (X0, F2, Z0, X1, C2, Z1)
    w.points.update(arrival=(0, G + 1, 322, 180), portal_midgard=(0, G + 1, 334), hel=(32, F1 + 1, 22), hunger_hall=(0, F2 + 1, -120), gnipahellir=(cx + 28, G + 1, cz))
    return w


def arrival(w):
    w.box(-12, G - 3, 308, 12, G, 338, FLOOR)
    w.box(-12, G + 1, 308, 12, G + 18, 338, "air")
    bl.portal(2, BLACK, "lime_stained_glass", "sea_lantern", ("미드가르드",)).place(w, 0, G, 334, 2)
    for x in (-10, 10):
        for z in (310, 322): bl.brazier("polished_blackstone_brick", "soul_campfire").place(w, x, G, z)


def gjallarbru(w):
    """금으로 지붕을 인 다리. 건너편에서 모드구드가 이름을 묻는다."""
    roof = Mix("gold_block", 3, "raw_gold_block", 1, "waxed_cut_copper", 1, "gilded_blackstone", .6)
    w.box(-6, G - 1, 226, 6, G, 306, BRICK); w.box(-6, G + 1, 226, 6, G + 16, 306, "air")
    for z in range(226, 307):
        for x in (-6, 6): w.set(x, G + 1, z, "polished_blackstone_brick_wall")
        t = (z - 266) / 40
        # 다리 밑 아치 셋
        q = ((z - 226) % 27) - 13
        for y in range(G - 26, G - 1):
            if (q / 11.5) ** 2 + ((y - (G - 26)) / 22) ** 2 > 1: w.box(-5, y, z, 5, y, z, one(BRICK))
        for y in range(20, G - 26):
            if abs(q) >= 11: w.box(-5, y, z, 5, y, z, one(BRICK))
        if (z - 226) % 8 == 0:
            for x in (-6, 6): w.box(x, G + 1, z, x, G + 8, z, "polished_blackstone_bricks"); w.set(x - x // 6, G + 5, z, "soul_lantern"); w.set(x - x // 6, G + 4, z, "polished_blackstone_brick_wall")
        for i in range(8):
            for x in (-8 + i, 8 - i): w.set(x, G + 8 + i, z, one(roof))
        w.set(0, G + 16, z, "gold_block" if z % 4 else "lightning_rod")
        if (z - 226) % 8 == 4: w.set(0, G + 14, z, "soul_lantern[hanging=true]"); w.set(0, G + 15, z, "gold_block")
    for z in (226, 306):
        for x in (-8, 8): w.box(x - 1, G - 4, z - 1, x + 1, G + 12, z + 1, BLACK); w.set(x, G + 13, z, "soul_campfire")
    # 모드구드의 돌 자리: 불씨와 문제를 두는 곳
    w.cyl(0, 206, 15, G, G, FLOOR); w.cyl(0, 206, 15, G, G, "polished_blackstone_bricks", inner=13.6)
    for i in range(8):
        a = i * math.pi / 4 + .39; px, pz = round(12 * math.cos(a)), round(206 + 12 * math.sin(a))
        bl.standing_stone(i, 5, "deepslate_bricks", rune="chiseled_deepslate", wide=1).place(w, px, G, pz); w.set(px, G + 6, pz, "soul_lantern") if w.get(px, G + 6, pz) == "air" else None
        w.points[f"modgud_stone_{i + 1}"] = (px, G + 1, pz)
    w.points["modgud"] = (6, G + 1, 214); w.points["ember_helheim"] = (0, G + 1, 200)
    w.box(-1, G + 1, 198, 1, G + 2, 200, "crying_obsidian"); w.set(0, G + 3, 199, "campfire")


def gates(w):
    """헬그린드. 산에서 산까지 막아선 벽과 문."""
    z = 130
    for x in range(-232, 233):
        g0 = w.g(x, z); top = G + 34 + (3 if x % 7 < 4 else 0)
        if g0 > top: continue
        if abs(x) > 9: w.box(x, G - 6, z - 4, x, G + 34, z + 4, BRICK); w.box(x, G + 35, z - 4, x, top, z - 4, one(BRICK)); w.box(x, G + 35, z + 4, x, top, z + 4, one(BRICK))
        if x % 22 == 0 and abs(x) > 14:
            w.box(x - 3, G - 6, z - 6, x + 3, G + 40, z + 6, BRICK)
            for i in range(9): w.box(x - 3 + i // 3, G + 41 + i, z - 6 + i * 2 // 3, x + 3 - i // 3, G + 41 + i, z + 6 - i * 2 // 3, "deepslate_tiles")
            w.set(x, G + 20, z + 7, "soul_lantern"); w.set(x, G + 19, z + 7, "polished_blackstone_brick_wall")
    bl.arch(w, 0, G + 1, z, 16, 28, BLACK, 12)
    for x in (-15, 15):
        w.cyl(x, z, 7, G - 6, G + 52, BLACK)
        for i in range(24): w.cyl(x, z, 8 * (1 - i / 24), G + 53 + i, G + 53 + i, "deepslate_tiles")
        for y in (G + 14, G + 30, G + 44): w.set(x, y, z + 8, "soul_lantern"); w.set(x, y - 1, z + 8, "polished_blackstone_brick_wall")
    for x in range(-90, 91, 30):
        for z2 in (66, 92, 112):
            if w.get(x, G + 9, z2) == "air": w.set(x, G + 9, z2, "light[level=13]")
    # 반쯤 열린 쇠문과 머리뼈
    for s in (-1, 1):
        for i in range(8):
            w.box(s * (8 - i // 3), G + 1, z + 2 + i, s * (8 - i // 3), G + 18, z + 2 + i, "iron_bars" if i % 4 else "polished_blackstone_bricks")
    from w_niflheim import giant_skull
    giant_skull(w, 0, G + 41, z + 5, 8, Mix("bone_block", 4, "calcite", 1), 0)
    for q in (-3, 3): w.set(q, G + 42, z + 11, "soul_lantern")
    for x in (-24, 24): bl.statue(24, PALE, "polished_blackstone", "spear", "soul_lantern").place(w, x, w.g(x, z + 16), z + 16)
    # 안뜰
    w.box(-110, G, 46, 110, G, 124, FLOOR); w.box(-110, G + 1, 46, 110, G + 26, 124, "air")
    for x in (-60, 60):
        w.cyl(x, 86, 16, G, G, "polished_blackstone_bricks", inner=14.6); w.cyl(x, 86, 14, G - 3, G - 1, "polished_deepslate"); w.cyl(x, 86, 14, G - 1, G, "water"); w.cyl(x, 86, 14, G - 2, G - 2, Mix("sea_lantern", 1, "dark_prismarine", 6))
        bl.dead_tree(5 if x > 0 else 6, 26, "pale_oak_wood", True).place(w, x, G + 1, 86)
        w.cyl(x, 86, 3, G - 3, G + 1, "soul_soil")
    for x in range(-96, 97, 24):
        for z2 in (56, 114):
            if abs(x) > 6: bl.stone_lamp("polished_blackstone_brick_wall", "soul_lantern", 4).place(w, x, G, z2)
    for z2 in range(52, 122, 14):
        for x in (-14, 14): bl.brazier("polished_blackstone_brick", "soul_campfire").place(w, x, G, z2)
    for i in range(40):
        a = bl.rng(i); x, z2 = int(a.uniform(-105, 105)), int(a.uniform(52, 120))
        if abs(x) > 18 and w.get(x, G + 1, z2) == "air" and "water" not in w.get(x, G, z2): bl.grave(i, "polished_blackstone_brick").place(w, x, G, z2, 0)


def garm(w, x, z):
    """그니파헬리르. 사슬이 박힌 말뚝 여섯이 둘러선 컴컴한 굴."""
    c = x - 30; y = G
    rock = Mix("deepslate", 5, "blackstone", 2, "tuff", 1)
    w.ball(c, y + 2, z, 36, 26, 34, "air", rough=.1, seed=2)
    w.box(c - 40, y - 20, z - 38, c + 40, y, z + 38, rock, only="air"); w.cyl(c, z, 31, y, y, Mix("cobbled_deepslate", 3, "deepslate", 2, "soul_soil", 2, "bone_block", .25, "red_nether_bricks", .3))
    for t in range(0, 42):
        w.ball(c + 26 + t, y + 4, z, 2, 6, 5.5, "air"); w.box(c + 26 + t, y, z - 4, c + 26 + t, y, z + 4, Mix("cobbled_deepslate", 2, "gravel", 1, "deepslate", 1))
    for s in (-1, 1):
        w.tube([(x + 14, y - 2, z + s * 8, 3.4), (x + 15, y + 9, z + s * 7, 2.4), (x + 15, y + 14, z + s * 2, 1.4)], 2, Mix("bone_block", 4, "calcite", 1)); bl.brazier("polished_blackstone_brick", "soul_campfire").place(w, x + 19, y, z + s * 8)
    for i in range(6):
        a = i * math.pi / 3; px, pz = round(c + 20 * math.cos(a)), round(z + 20 * math.sin(a))
        w.box(px - 1, y + 1, pz - 1, px + 1, y + 1, pz + 1, "polished_blackstone_bricks"); w.box(px, y + 2, pz, px, y + 6, pz, "iron_block" if i % 2 else "polished_basalt"); w.set(px, y + 7, pz, "soul_lantern")
        for t in range(3, 17):
            q = 20 - t; w.set(round(c + q * math.cos(a)), y + 1, round(z + q * math.sin(a)), "iron_chain[axis=%s]" % ("x" if abs(math.cos(a)) > .6 else "z"))
        w.points[f"garm_stake_{i + 1}"] = (round(c + 17 * math.cos(a)), y + 1, round(z + 17 * math.sin(a)))
    w.cyl(c, z, 3, y, y, "chiseled_deepslate")
    for i in range(22):
        g = bl.rng(i + 50); a, r = g.random() * 6.3, g.uniform(7, 28); px, pz = round(c + r * math.cos(a)), round(z + r * math.sin(a))
        if w.get(px, y + 1, pz) == "air": w.set(px, y + 1, pz, ("bone_block", "skeleton_skull", "bone_block[axis=x]")[i % 3])
    for i in range(8):
        a = i * .785 + .4; px, pz = round(c + 28 * math.cos(a)), round(z + 28 * math.sin(a))
        if w.get(px, y + 1, pz) == "air": w.set(px, y, pz, "soul_soil"); w.set(px, y + 1, pz, "soul_fire")
    bl.glow(w, c - 28, y + 5, z - 28, c + 28, z + 28, 9, 10)
    w.points["boss_garm"] = (c, y + 1, z)


def column(w, x, z, y0, y1, r=3, block="polished_blackstone_bricks", cap="polished_deepslate"):
    w.cyl(x, z, r, y0, y1, block)
    for i in range(4): w.cyl(x, z, r + 2.6 - i * .8, y0 + i, y0 + i, cap); w.cyl(x, z, r + 2.6 - i * .8, y1 - i, y1 - i, cap)


def chandelier(w, x, y, z, drop=6):
    for i in range(drop): w.set(x, y - i, z, "iron_chain")
    q = y - drop
    for a in range(8):
        px, pz = round(x + 3 * math.cos(a * .785)), round(z + 3 * math.sin(a * .785)); w.set(px, q, pz, "polished_blackstone_brick_slab"); w.set(px, q + 1, pz, "soul_lantern")
    w.line((x - 3, q, z), (x + 3, q, z), "polished_blackstone_brick_slab"); w.line((x, q, z - 3), (x, q, z + 3), "polished_blackstone_brick_slab"); w.set(x, q - 1, z, "soul_lantern[hanging=true]"); w.set(x, q, z, "polished_blackstone_bricks")


def palace(w):
    """엘류드니르."""
    w.box(X0 - 4, G - 8, Z0 - 4, X1 + 4, G, Z1 + 4, BRICK)
    w.box(X0 - 4, G + 1, Z0 - 4, X1 + 4, 200, Z1 + 4, "air")
    # 바깥벽, 바닥, 천장
    w.walls(X0 - 2, G, Z0 - 2, X1 + 2, C2 + 4, Z1 + 2, BRICK, 4)
    w.box(X0, F1 - 1, Z0, X1, F1, Z1, FLOOR)
    w.box(X0, C1, Z0, X1, F2, Z1, BRICK); w.box(X0, F2, Z0, X1, F2, Z1, FLOOR)
    w.box(X0, C2, Z0, X1, C2 + 2, Z1, BRICK)
    # 큰 지붕: 가운데는 높고 양옆은 낮다
    for i in range(46):
        r = 46 - i; y = C2 + 3 + int(i * 1.35)
        for yy in (y, y + 1):
            for s in (-1, 1): w.box(s * r, yy, Z0 - 4, s * (r - 1), yy, Z1 + 4, Mix("deepslate_tiles", 5, "cracked_deepslate_tiles", 1))
            for z in (Z0 - 2, Z1 + 2): w.box(-r + 1, yy, z, r - 1, yy, z, BRICK)
    for s in (-1, 1):
        for i in range(30):
            y = C2 + 3 + i // 2; a, b = s * (X1 + 3 - i * 2), s * (X1 + 1 - i * 2)
            w.box(a, y, Z0 - 3, b, y, Z1 + 3, "deepslate_tiles")
    # 버팀벽과 첨탑, 긴 창
    for z in range(Z0, Z1 + 1, 24):
        for s in (-1, 1):
            x = s * (X1 + 5)
            w.box(x - 3, G - 8, z - 3, x + 3, C2 + 6, z + 3, BLACK)
            for i in range(16): w.box(x - 3 + i // 5, C2 + 7 + i, z - 3 + i // 5, x + 3 - i // 5, C2 + 7 + i, z + 3 - i // 5, "deepslate_tiles")
            w.set(x, C2 + 23, z, "lightning_rod")
            for y0, y1 in ((F1 + 6, C1 - 5), (F2 + 6, C2 - 6)):
                q = z + 12
                if q > Z1 - 6: continue
                w.shape(min(s * (X1 - 2), s * (X1 + 4)), y0, q - 4, max(s * (X1 - 2), s * (X1 + 4)), y1 + 4, q + 4, lambda X, Y, Z: (np.abs(Z - q) <= 3) & (Y <= y1) | (np.abs(Z - q) <= 3 - (Y - y1)), "air", only="solid")
                w.shape(s * X1, y0, q - 4, s * X1, y1 + 4, q + 4, lambda X, Y, Z: (np.abs(Z - q) <= 3) & (Y <= y1) | (np.abs(Z - q) <= 3 - (Y - y1)), Mix("cyan_stained_glass", 3, "black_stained_glass", 1, "light_blue_stained_glass", 1), only="air")
    # 앞면: 두 탑과 장미창, 큰 문
    for s in (-1, 1):
        for x, r, h in ((s * 54, 13, 104), (s * 104, 11, 84)):
            w.cyl(x, Z1 + 6, r, G - 8, G + h, BRICK, inner=r - 3); w.cyl(x, Z1 + 6, r + 1, G + h, G + h + 2, BLACK)
            for i in range(int(r * 3.4)): w.cyl(x, Z1 + 6, (r + 1.5) * (1 - i / (r * 3.4)), G + h + 3 + i, G + h + 3 + i, "deepslate_tiles")
            for y in range(G + 16, G + h - 8, 18):
                w.box(x - 1, y, Z1 + 6 + r - 3, x + 1, y + 7, Z1 + 8 + r, "air"); w.box(x - 1, y, Z1 + 5 + r, x + 1, y + 7, Z1 + 5 + r, "cyan_stained_glass"); w.set(x, y + 3, Z1 + 3 + r, "sea_lantern"); w.set(x, y + 2, Z1 + 3 + r, "polished_blackstone")
    w.shape(-14, C2 + 8, Z1 - 1, 14, C2 + 38, Z1 + 5, lambda X, Y, Z: np.hypot(X, Y - C2 - 22) <= 13, "air")
    w.shape(-14, C2 + 8, Z1 + 2, 14, C2 + 38, Z1 + 2, lambda X, Y, Z: (np.hypot(X, Y - C2 - 22) <= 13) & ((np.hypot(X, Y - C2 - 22).astype(int) % 5 == 0) | (np.abs(np.sin(np.arctan2(Y - C2 - 22, X + .01) * 4)) < .2)), "polished_blackstone")
    w.shape(-14, C2 + 8, Z1 + 2, 14, C2 + 38, Z1 + 2, lambda X, Y, Z: np.hypot(X, Y - C2 - 22) <= 13, Mix("cyan_stained_glass", 2, "light_blue_stained_glass", 1, "purple_stained_glass", 1), only="air")
    w.box(-30, C2 + 5, Z1 - 8, 30, C2 + 6, Z1 - 7, "sea_lantern")
    bl.arch(w, 0, F1 + 1, Z1 + 3, 16, 24, BLACK, 12); w.box(-8, F1, Z1 - 2, 8, F1, Z1 + 10, "polished_deepslate")
    w.shape(-9, F1 + 1, Z1 - 3, 9, F1 + 25, Z1 + 10, lambda X, Y, Z: (np.abs(X) <= 8) & (Y <= F1 + 16) | (np.hypot(X, Y - F1 - 16) <= 8), "air")
    for i in range(3): w.box(-12 - i, G, Z1 + 10, 12 + i, G, Z1 + 12, "polished_deepslate")
    w.box(-10, F1, Z1 + 9, 10, F1, Z1 + 10, "polished_deepslate_stairs[facing=north]")
    for x in (-13, 13): bl.statue(22, PALE, "polished_blackstone", "sword", "soul_lantern").place(w, x * 1.9, G, Z1 + 18)
    foyer(w); first(w); second(w)
    for y, k in ((F1 + 5, 11), (F1 + 16, 10)): bl.glow(w, X0 + 4, y, Z0 + 4, X1 - 4, Z1 - 4, 9, k)
    for y, k in ((F2 + 5, 10), (F2 + 18, 9)): bl.glow(w, X0 + 4, y, Z0 + 4, X1 - 4, Z1 - 4, 9, k)


def foyer(w):
    """문간방. 쉬는 곳이다. 헬이 반은 검고 반은 흰 자리에 앉아 있다."""
    y = F1; z = 4
    w.box(X0, y + 1, z - 2, X1, C1 - 1, z + 1, BRICK)
    for x in (-46, 46): w.box(x - 1, y + 1, z, x + 1, C1 - 1, Z1, BRICK)
    w.shape(-9, y + 1, z - 3, 9, y + 22, z + 2, lambda X, Y, Z: (np.abs(X) <= 6) & (Y <= y + 13) | (np.hypot(X, Y - y - 13) <= 6), "air")
    # 문턱: 걸려 넘어지는 곳
    w.box(-6, y, z - 2, 6, y, z + 1, "polished_blackstone"); w.box(-6, y + 1, z, 6, y + 1, z, "polished_blackstone_slab")
    for x in (-24, 24):
        for q in (14, 32): column(w, x, q, y + 1, C1 - 1, 2, "polished_blackstone_bricks")
    w.box(-3, y + 1, z + 3, 3, y + 1, Z1 - 1, "cyan_carpet"); w.box(-2, y + 1, z + 3, 2, y + 1, Z1 - 1, "black_carpet")
    # 헬의 자리(동쪽)
    w.box(36, y + 1, 14, 44, y + 2, 30, "polished_deepslate"); w.box(34, y + 1, 16, 35, y + 1, 28, "polished_deepslate_stairs[facing=east]")
    w.box(35, y + 1, 17, 36, y + 1, 27, "polished_deepslate")
    w.box(41, y + 3, 18, 44, y + 14, 22, "polished_blackstone_bricks"); w.box(41, y + 3, 23, 44, y + 14, 27, "quartz_bricks"); w.box(39, y + 3, 20, 40, y + 3, 22, "polished_blackstone"); w.box(39, y + 3, 23, 40, y + 3, 25, "smooth_quartz")
    for q, b in ((18, "polished_blackstone"), (27, "smooth_quartz")): w.box(39, y + 3, q, 41, y + 5, q, b)
    for i in range(5): w.box(43, y + 15 + i, 18 + i, 44, y + 15 + i, 22, "polished_blackstone_bricks"); w.box(43, y + 15 + i, 23, 44, y + 15 + i, 27 - i, "quartz_bricks")
    # 서쪽: 가게와 물약
    for i, q in enumerate((14, 24, 34)): bl.stall(("cyan", "black", "gray")[i], "light_gray", "dark_oak").place(w, -38, y, q, 1)
    w.set(-30, y + 1, 36, "ender_chest[facing=north]"); w.set(-28, y + 1, 36, "brewing_stand")
    for x in (-12, 12): bl.brazier("polished_blackstone_brick", "soul_campfire").place(w, x, y, 24)
    for x in (-34, 0, 34): chandelier(w, x, C1 - 1, 23, 8)


def first(w):
    """바깥 홀. 기둥 숲과 곁방."""
    y = F1
    for z in range(-12, -190, -24):
        for x in (-40, -14, 14, 40): column(w, x, z, y + 1, C1 - 1, 3)
    # 곁방을 나누는 벽과 문
    for s in (-1, 1):
        w.box(s * 58, y + 1, Z0, s * 60, C1 - 1, 1, BRICK)
        for z in range(-24, -240, -36):
            w.shape(min(s * 57, s * 61), y + 1, z - 6, max(s * 57, s * 61), y + 14, z + 6, lambda X, Y, Z: (np.abs(Z - z) <= 4) & (Y <= y + 8) | (np.hypot(Z - z, Y - y - 8) <= 4), "air")
        for z in range(-42, -240, -36):
            w.box(s * 61, y + 1, z - 1, s * X1, C1 - 1, z, BRICK)
            w.shape(min(s * 84, s * 96), y + 1, z - 2, max(s * 84, s * 96), y + 13, z + 1, lambda X, Y, Z: (np.abs(X - s * 90) <= 4) & (Y <= y + 7) | (np.hypot(X - s * 90, Y - y - 7) <= 4), "air")
        for i, z in enumerate(range(-24, -240, -36)):
            cx = s * 86
            chandelier(w, cx, C1 - 1, z, 9)
            for a in (-20, 20):
                for c in (-11, 11):
                    px, pz = cx + a, z + c
                    if i % 3 == 0:      # 병상: 헬의 침상은 쾨르(병상)라 불린다
                        w.box(px - 1, y + 1, pz - 2, px + 1, y + 1, pz + 2, "polished_deepslate_slab[type=top]"); w.box(px - 1, y + 2, pz - 2, px + 1, y + 2, pz + 1, "light_gray_carpet"); w.set(px, y + 2, pz + 2, "bone_block[axis=x]")
                    elif i % 3 == 1: w.box(px - 1, y + 1, pz - 2, px + 1, y + 2, pz + 2, "chiseled_tuff_bricks"); w.box(px - 1, y + 3, pz - 2, px + 1, y + 3, pz + 2, "tuff_brick_slab"); w.set(px, y + 4, pz, "candle[candles=2,lit=true]")
                    else: w.box(px, y + 1, pz, px, y + 4, pz, "bookshelf"); w.box(px + 1, y + 1, pz, px + 1, y + 3, pz, "bookshelf"); w.set(px, y + 1, pz + 2, "lectern[facing=north]"); w.set(px, y + 5, pz, "soul_lantern")
    w.box(-4, y + 1, -186, 4, y + 1, 0, "cyan_carpet"); w.box(-3, y + 1, -186, 3, y + 1, 0, "black_carpet")
    for z in range(-24, -186, -24):
        for x in (-27, 0, 27): chandelier(w, x, C1 - 1, z, 7 + (abs(x) > 0) * 3)
        for x in (-50, 50): bl.statue(13, PALE, "polished_blackstone", ("sword", "spear")[z // 24 % 2]).place(w, x, y, z, 3 if x > 0 else 1)
    for z in range(-12, -190, -24):
        for s in (-1, 1):
            for dz in (-5, 5): w.set(s * 57, y + 12, z + dz, f"cyan_wall_banner[facing={'west' if s > 0 else 'east'}]")
    # 양쪽 큰 계단
    for s in (-1, 1):
        n = F2 - F1
        for i in range(n):
            z = -200 - i
            a, b = sorted((s * 14, s * 34))
            w.box(a, y + 1, z, b, y + i, z, BRICK) if i else None
            w.box(a, y + 1 + i, z, b, y + 1 + i, z, "polished_deepslate_stairs[facing=north]")
            w.box(a, y + 2 + i, z, b, min(y + 12 + i, C2 - 8), z, "air")
            for x in (a, b): w.set(x, y + 2 + i, z, "polished_blackstone_brick_wall")
        w.box(s * 14, F2, -230, s * 34, F2, -247, FLOOR); w.box(*(s * 14, y + 1, -230, s * 34, F2 - 1, -247), BRICK)
    w.box(-12, y + 1, -240, 12, y + 2, -226, "polished_deepslate"); bl.statue(22, Mix("polished_blackstone_bricks", 1, "deepslate_bricks", 1), "polished_blackstone", "spear", "soul_lantern").place(w, 0, y + 2, -233)
    for x in (-9, 9): bl.brazier("polished_blackstone_brick", "soul_campfire").place(w, x, y, -222)


def second(w):
    """굶주림의 식당. 끝없이 긴 식탁에 빈 접시만 놓여 있다."""
    y = F2
    for z in range(20, -200, -24):
        for x in (-92, -46, 46, 92): column(w, x, z, y + 1, C2 - 1, 3, "polished_blackstone_bricks", "red_nether_bricks")
    for x in (-69, -24, 24, 69):
        for z0, z1 in ((-60, 10), (-160, -84)):
            w.box(x - 2, y + 2, z0, x + 2, y + 2, z1, "dark_oak_planks"); w.box(x - 2, y + 3, z0, x + 2, y + 3, z1, "air")
            for z in range(z0, z1 + 1):
                if (z - z0) % 9 == 0:
                    for q in (-2, 2): w.set(x + q, y + 1, z, "dark_oak_log")
                if (z - z0) % 3 == 1:
                    for q, f in ((-4, "west"), (4, "east")): w.set(x + q, y + 1, z, f"dark_oak_stairs[facing={f}]")
                    for q in (-2, 2): w.set(x + q, y + 3, z, "heavy_weighted_pressure_plate")
                if (z - z0) % 9 == 4: w.set(x, y + 3, z, "candle[candles=4,lit=true]")
                if (z - z0) % 9 == 8: w.set(x, y + 3, z, ("decorated_pot", "skeleton_skull", "bone_block[axis=x]")[(z - z0) // 9 % 3])
                w.set(x, y + 3, z, "red_carpet") if (z - z0) % 9 in (1, 6) else None
    w.box(-5, y + 1, -188, 5, y + 1, 30, "red_carpet"); w.box(-4, y + 1, -188, 4, y + 1, 30, "black_carpet")
    for z in range(8, -190, -24):
        for x in (-69, -24, 24, 69): chandelier(w, x, C2 - 1, z, 9)
        if z % 48 == 8: chandelier(w, 0, C2 - 1, z - 12, 6)
    # 불 꺼진 부엌(서북, 동북)
    for s in (-1, 1):
        for i in range(5):
            x = s * (66 + i * 10)
            w.box(x - 3, y + 1, -248, x + 3, y + 7, -243, "red_nether_bricks"); w.box(x - 1, y + 1, -245, x + 1, y + 3, -243, "air"); w.set(x, y + 1, -245, "soul_campfire" if i % 2 else "cauldron")
        w.box(s * 60, y + 1, -232, s * 104, y + 1, -230, "smooth_stone")
    # 남쪽 끝의 높은 자리: 굶주림이라는 접시와 배고픔이라는 칼
    w.box(-22, y + 1, 26, 22, y + 2, Z1, "polished_blackstone_bricks"); w.box(-22, y + 1, 25, 22, y + 1, 25, "polished_blackstone_brick_stairs[facing=south]"); w.box(-21, y + 2, 26, 21, y + 2, 26, "polished_blackstone_brick_stairs[facing=south]")
    w.box(-12, y + 3, 30, 12, y + 3, 33, "polished_blackstone"); w.cyl(0, 31, 1, y + 4, y + 4, "gold_block"); w.box(4, y + 4, 31, 9, y + 4, 31, "iron_block")
    w.box(-3, y + 3, 37, 3, y + 14, 39, BLACK); w.box(-1, y + 4, 36, 1, y + 4, 36, "gilded_blackstone")
    for x in (-18, 18): bl.brazier("polished_blackstone_brick", "soul_campfire").place(w, x, y + 2, 34)


SHOTS = [
    ("01_bridge", (62, 104, 330), (0, 76, 240), {}), ("02_gate", (-30, 104, 226), (4, 96, 130), {}), ("03_palace", (74, 118, 128), (-6, 116, 20), {}), ("04_foyer", (-20, 84, 12), (36, 80, 25), {"gain": 1.4, "biome": "helheim_palace"}),
    ("05_first", (8, 84, -6), (-10, 84, -110), {"gain": 1.4, "biome": "helheim_palace"}), ("06_stairs", (0, 88, -180), (0, 88, -235), {"gain": 1.5, "biome": "helheim_palace"}), ("07_second", (0, 114, -10), (-26, 106, -90), {"gain": 1.5, "biome": "helheim_hunger"}),
    ("08_garm", (-122, 82, 178), (-160, 78, 172), {"gain": 1.6, "biome": "helheim_cave"}), ("09_high", (160, 190, 250), (0, 100, 0), {"fog": 1 / 900}), ("10_side", (80, 86, -28), (104, 78, -60), {"gain": 1.6, "biome": "helheim_palace"}),
]
MAP = {}
