"""무스펠헤임. 재의 야영지에서 잿빛 들판, 용암 강, 화산 기슭을 지나 수르트의 화산까지 한 길로 이어진다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

LAVA = 62
VOL = (0, -330)
GATE = (285, -40)
ASH = Mix("gray_concrete_powder", 3, "tuff", 3, "light_gray_concrete_powder", 1.5, "basalt", 1.5, "gravel", 1)
DARK = Mix("blackstone", 5, "basalt", 3, "smooth_basalt", 3, "deepslate", 1.5, "magma_block", .25)
FORT = Mix("polished_blackstone_bricks", 5, "cracked_polished_blackstone_bricks", 2, "nether_bricks", 1.5, "red_nether_bricks", .8)


def build():
    w = World("muspelheim", 1024, -64, 320, "muspelheim")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(170, 5, 1), w.noise(48, 4, 2), w.noise(85, 4, 3)
    H = 74 + n1 * 9 + n2 * 3.5
    ridge = w.noise(110, 5, 7, ridged=True)
    edge = np.maximum(smooth(300, 440, np.abs(X + n1 * 90) + n3 * 75), smooth(425, 490, np.abs(Z) + n3 * 30 + n1 * 20))
    H = H + edge * (48 + 84 * np.clip(ridge + .25, 0, 1.4))
    zone = Z + n3 * 60 + n1 * 46 + n2 * 12
    lava_zone = smooth(140, 95, zone) * smooth(-175, -120, zone) * (1 - edge)
    H = H + lava_zone * (w.noise(30, 4, 9) * 7 + 2)
    foot = smooth(-120, -170, zone) * (1 - edge)
    # 화산
    vx, vz = VOL
    d = w.dist(vx, vz); a = np.arctan2(Z - vz, X - vx)
    rib = 1 + .10 * np.sin(a * 9 + n3 * 3) + .08 * np.sin(a * 17 + n2 * 2)
    cone = np.clip(1 - (d - 34) / (180 * rib), 0, 1) ** 1.75
    H = np.maximum(H, 74 + cone * 186 + n2 * 4 * cone)
    H = erode(H, 220000, 5, mask=np.clip(1 - lava_zone * .5, 0, 1))
    crater = 1 - smooth(20, 36, d + n2 * 2)
    H = lerp(H, 205, crater)
    # 용암 강: 화산에서 흘러 서쪽 산과 동쪽 불의 문으로
    r1 = curve([(-150, -240), (-205, -170), (-160, -110), (-205, -40), (-140, 10), (-60, -20), (0, 26), (70, -8), (130, 34), (190, 6), (236, -36)])
    r2 = curve([(150, -235), (190, -180), (140, -130), (90, -95), (70, -8)])
    r3 = curve([(-60, -20), (-86, 48), (-160, 70), (-240, 60), (-330, 90)])
    H, l1 = dig(w, H, r1, 13, LAVA - 5, 12)
    H, l2 = dig(w, H, r2, 8, LAVA - 4, 10)
    H, l3 = dig(w, H, r3, 9, LAVA - 4, 10)
    pool = 1 - smooth(20, 34, w.dist(GATE[0] - 44, GATE[1] + 2) + n2 * 4)
    H = lerp(H, LAVA - 6, pool)
    H = flat(w, H, 0, 402, 36, 76, 24, wob=6)
    main = curve([(0, 392), (14, 330), (-26, 272), (24, 210), (-16, 150), (6, 92), (0, 50), (0, -4), (-14, -60), (20, -110), (-10, -160), (0, -196)])
    H, dm = grade(w, H, main, 4.5, 14, ends=(76, 92), least=LAVA + 4)
    side = curve([(6, 92), (80, 84), (160, 74), (225, 58), (GATE[0] - 24, 34), (GATE[0] - 28, -4), (GATE[0] - 28, GATE[1] + 14)])
    H, ds = grade(w, H, side, 3.5, 12, ends=(None, 72), least=LAVA + 4)
    H = flat(w, H, GATE[0] + 14, GATE[1], 34, 72, 14)
    # 강을 건너는 곳은 다시 판다. 다리를 놓는다
    H = np.where((l1 < 17) & (np.abs(X) < 34), np.minimum(H, LAVA - 5 + smooth(10, 17, l1) * 12), H)
    s = slope(H)
    ch = d + n2 * 3
    top = layers(w, H, [
        (n3 > .15, Mix("tuff", 3, "gravel", 2, "gray_concrete_powder", 3, "basalt", 1)),
        (lava_zone > .5, Mix("blackstone", 4, "basalt", 3, "magma_block", .9, "smooth_basalt", 2, "gray_concrete_powder", 1.5)),
        (foot > .5, Mix("basalt", 3, "blackstone", 3, "tuff", 1.5, "smooth_basalt", 2, "magma_block", .4, "netherrack", .5)),
        (s > .95, Mix("basalt", 4, "blackstone", 4, "smooth_basalt", 3, "deepslate", 1)),
        (np.minimum.reduce([l1 - 13, l2 - 8, l3 - 9]) < 5, Mix("magma_block", 2.2, "blackstone", 3, "netherrack", 1, "obsidian", .6)),
        (ch < 60, Mix("blackstone", 3, "magma_block", 1.6, "obsidian", 1, "netherrack", 1)),
    ], ASH)
    sub = np.where(s > .9, B("blackstone"), B("tuff")).astype(np.uint16)
    amp = 7 * smooth(.6, 1.5, s) * smooth(9, 18, np.minimum(dm, ds)) * smooth(26, 50, d)
    w.terrain(H, top, sub, DARK, 3, amp)
    w.water(LAVA, (H < LAVA + 1) & (d > 60), "lava", bottom=44)
    # 산 비탈을 타고 흐르는 용암 줄기
    for i, ang in enumerate((.35, 1.1, 2.3, 3.5, 4.3, 5.6)):
        p = [(vx + r * math.cos(ang + math.sin(r / 23 + i) * .14), vz + r * math.sin(ang + math.sin(r / 23 + i) * .14)) for r in range(34, 170 if i % 2 else 210, 4)]
        q, _ = w.path_dist(p); m = q + n2 * .8 < 2.1
        zz, xx = np.nonzero(m & (dm > 10) & (H > LAVA + 2)); yy = np.floor(H[zz, xx]).astype(int) - w.ymin
        for a_, c_, b_ in zip(xx, zz, yy):
            col = w.b[max(0, b_ - 3):b_ + 5, c_, a_]; k = np.flatnonzero(col)
            if len(k): t = max(0, b_ - 3) + k[-1]; w.b[t, c_, a_] = B("lava") if (a_ + c_) % 9 else B("magma_block"); w.b[t - 1, c_, a_] = B("magma_block")
    w.rescan()
    w.set_biome("muspelheim_lava", lava_zone > .4)
    w.set_biome("muspelheim_volcano", (d < 175) | (foot > .5))
    road = Mix("polished_blackstone_bricks", 2, "cracked_polished_blackstone_bricks", 2, "gravel", 2, "basalt", 1.5, "tuff", 1)
    bl.road(w, main, 3.0, road); bl.road(w, side, 2.3, road)
    camp(w)
    bl.bridge(w, (0, 70, 52), (0, 70, -8), 9, deck="polished_blackstone_bricks", side="polished_blackstone_brick_wall", rise=4, pier=FORT, arch_block="blackstone", lamp="lantern")
    gate(w)
    volcano(w)
    ruins(w, lava_zone, foot, edge, np.minimum(dm, ds))
    near = np.minimum.reduce([dm, ds, w.dist(0, 402) - 34, d - 120, w.dist(*GATE) - 60])
    s = slope(w.H); ok = (near > 8) & (s < .9) & (w.H > LAVA + 1)
    # 현무암 기둥 무리, 탄 나무, 뼈
    col = []
    for i in range(6):
        c, g = Struct(), bl.rng(i)
        for x in range(-4, 5):
            for z in range(-4, 5):
                q = math.hypot(x, z)
                if q < 4.4: c.box(x, -3, z, x, int((5 + i) * (1 - q / 6) + g.uniform(-1.5, 1.5)), z, "polished_basalt" if g.random() < .5 else "basalt")
        col.append(c)
    bl.sprinkle(w, col, w.scatter(ok & ((lava_zone > .3) | (foot > .3)), 26, 1), 1)
    bl.sprinkle(w, [bl.dead_tree(i, 12 + i % 4 * 2, Mix("coal_block", 1, "black_concrete_powder", .0001).names[0] if i % 3 == 0 else "dark_oak_wood") for i in range(7)], w.scatter(ok & (lava_zone < .3) & (foot < .3) & (edge < .2), 27, 2), 2)
    bl.sprinkle(w, [bl.rock(i, 2 + i % 3, DARK) for i in range(7)], w.scatter(ok, 24, 3), 3, sink=1)
    bl.sprinkle(w, [bl.crystal(i, 6 + i, Mix("obsidian", 3, "crying_obsidian", 1), None, .3, 1.5) for i in range(5)], w.scatter(ok & (lava_zone > .3), 38, 4), 4)
    w.rescan()
    m = (near > 1) & (w.noise(20, 2, 91) > .35)
    for x, z in w.scatter(ok & (lava_zone > .1), 13, 5): w.set(x, w.g(x, z), z, "netherrack"); w.set(x, w.g(x, z) + 1, z, "fire")
    w.areas["ash_plain"] = (-240, 55, 130, 240, 130, 345)
    w.areas["lava_river"] = (-240, 50, -115, 230, 130, 125)
    w.areas["volcano_foot"] = (-190, 55, -240, 190, 170, -125)
    w.points.update(arrival=(0, 77, 408, 180), portal_midgard=(0, 77, 424), ash_camp=(0, 77, 400), fire_gate=(GATE[0] - 28, 73, GATE[1]), volcano=(0, 93, -198))
    return w


def camp(w):
    y = 76
    w.paint(w.dist(0, 402) < 30, Mix("polished_blackstone_bricks", 2, "gravel", 2, "tuff", 3, "cobbled_deepslate", 2))
    bl.portal(0, FORT, "lime_stained_glass", "shroomlight", ("미드가르드",)).place(w, 0, y, 424, 2)
    # 뼈와 가죽으로 만든 천막, 방벽
    for i, (x, z, c) in enumerate(((-20, 396, "red"), (-24, 412, "orange"), (22, 394, "gray"), (25, 410, "red"), (-12, 384, "gray"))): bl.tent(c, 3, 8, "crimson").place(w, x, w.g(x, z), z, i)
    w.box(-1, y + 1, 401, 1, y + 1, 403, "polished_blackstone_bricks"); w.set(0, y + 2, 402, "campfire")
    s = bl.house(1, 11, 13, 5, "dark", "dark_oak", base=FORT, wall="polished_blackstone_bricks", kind="smith"); s.place(w, 30, y, 424, 1)
    s = bl.house(2, 9, 11, 4, "dark", "dark_oak", base=FORT, wall="nether_bricks", kind="shop"); s.place(w, -30, y, 426, 3)
    pts = [(38 * math.cos(a), 402 + 36 * math.sin(a)) for a in np.linspace(-1.35, 4.49, 60)]
    for i, (x, z) in enumerate(pts):
        yy = w.g(x, z)
        w.box(x - 1, yy - 2, z - 1, x + 1, yy + 4 + i % 2, z + 1, FORT)
        if i % 4 == 0: w.tube([(x, yy + 3, z, 1.1), (x + (x) * .08, yy + 11, z + (z - 402) * .08, .6)], 1, "bone_block")
    for q in (-9, 9): bl.statue(15, FORT, "polished_blackstone", "sword", "shroomlight").place(w, q, w.g(q, 366), 366, 2)
    for x, z in ((8, 392), (-8, 392), (10, 414), (-10, 414)): bl.brazier("polished_blackstone_brick").place(w, x, y, z)


def gate(w):
    """불의 문. 용암 강이 끝나는 못가의 거대한 문. 앞에는 재로 덮인 기억의 발판이 있다."""
    x, z = GATE; y = 72
    gx = x + 26
    w.box(gx - 3, y - 6, z - 34, gx + 8, y + 40, z + 34, FORT)
    for q in range(-34, 35):
        if q % 6 < 3: w.box(gx - 4, y - 4, z + q, gx + 8, y + 43 + (abs(q) < 12) * 6, z + q, "polished_blackstone_bricks")
    w.shape(gx - 5, y + 1, z - 11, gx + 3, y + 32, z + 11, lambda X, Y, Z: (np.abs(Z - z) <= 10) & (Y < y + 20) | (np.hypot(Z - z, Y - y - 20) <= 10), "air")
    w.shape(gx + 1, y + 1, z - 11, gx + 3, y + 32, z + 11, lambda X, Y, Z: (np.abs(Z - z) <= 10) & (Y < y + 20) | (np.hypot(Z - z, Y - y - 20) <= 10), Mix("magma_block", 3, "shroomlight", 1, "red_stained_glass", 2, "orange_stained_glass", 2))
    for q in (-13, 13): w.tube([(gx - 4, y + 34, z + q, 2.4), (gx - 9, y + 44, z + q * 1.3, 1.8), (gx - 7, y + 54, z + q * 1.1, .7)], 2, Mix("bone_block", 3, "blackstone", 1))
    for q in (-17, 17): bl.statue(26, FORT, "polished_blackstone", "sword", "shroomlight", horns=True).place(w, gx - 9, y, z + q, 1)
    # 용암 위의 발판: 5줄 x 8칸. 바깥에 용암 못을 두른다
    px = x - 24
    w.box(px, y - 6, z - 9, x + 12, y, z + 9, "blackstone"); w.box(px + 1, y - 3, z - 8, x + 11, y, z + 8, "lava"); w.box(px + 1, y + 1, z - 9, x + 12, y + 8, z + 9, "air")
    n = 0
    for i in range(8):
        for j in range(5):
            a, c = px + 2 + i * 4, z - 8 + j * 3 + 1
            w.box(a, y, c, a + 1, y, c + 1, "cyan_terracotta"); w.set(a, y + 1, c, "light_gray_carpet"); w.set(a + 1, y + 1, c + 1, "gray_carpet"); w.set(a + 1, y + 1, c, "gray_carpet"); w.set(a, y + 1, c + 1, "light_gray_carpet")
            n += 1; w.points[f"fire_step_{i + 1}_{j + 1}"] = (a, y + 1, c)
    w.box(px - 8, y - 5, z - 9, px, y, z + 9, FORT); w.box(px - 8, y + 1, z - 9, px, y + 6, z + 9, "air")
    bl.brazier("polished_blackstone_brick").place(w, px - 3, y, z - 7); bl.brazier("polished_blackstone_brick").place(w, px - 3, y, z + 7)
    w.box(px - 8, y - 5, z + 9, px + 4, y, z + 16, FORT); w.box(px - 8, y + 1, z + 10, px + 4, y + 6, z + 18, "air")
    # 발판 옆으로 돌아가지 못하게 벽을 두르고, 불씨 자리는 용암으로 떼어 놓는다
    for q in (-9, 9): w.box(px + 1, y + 1, z + q, x + 13, y + 5, z + q, FORT)
    w.box(x + 13, y - 5, z - 9, x + 21, y, z + 9, FORT); w.box(x + 14, y, z - 5, x + 18, y, z + 5, "obsidian"); w.box(x + 13, y + 1, z - 8, x + 20, y + 14, z + 8, "air")
    for q in (-9, 9): w.box(x + 13, y + 1, z + q, x + 20, y + 5, z + q, FORT)
    w.set(x + 18, y + 1, z, "crying_obsidian"); w.set(x + 18, y + 2, z, "campfire")
    w.points["ember_muspelheim"] = (x + 16, y + 1, z)


def volcano(w):
    """수르트의 화산. 남쪽 굴로 들어가면 용암에 둘러싸인 둥근 터가 있고, 위로 분화구가 열려 있다."""
    x, z = VOL; y = 88
    rock = Mix("blackstone", 5, "basalt", 3, "magma_block", .7, "smooth_basalt", 2)
    w.shape(x - 62, y - 14, z - 62, x + 62, y + 130, z + 62, lambda X, Y, Z: np.hypot(X - x, Z - z) <= np.where(Y < y + 40, 58 - np.maximum(0, (y + 4 - Y)) * .6, 58 - (Y - y - 40) * .42) + 2.5 * np.sin(np.arctan2(Z - z, X - x) * 11 + Y * .21), "air")
    w.cyl(x, z, 60, y - 16, y - 8, rock, only="air"); w.cyl(x, z, 56, y - 8, y - 4, "lava", only="air")
    # 터
    w.cyl(x, z, 38, y - 14, y, rock, r1=35); w.cyl(x, z, 35, y, y, Mix("polished_blackstone_bricks", 3, "blackstone", 3, "obsidian", 1.4, "cracked_polished_blackstone_bricks", 2, "magma_block", .4))
    for r in (12, 23, 33): w.cyl(x, z, r, y, y, "red_nether_bricks", inner=r - 1)
    for i in range(8):
        a = i * math.pi / 4
        for t in np.arange(12, 33, .5): w.set(round(x + t * math.cos(a)), y, round(z + t * math.sin(a)), "gilded_blackstone" if int(t) % 5 == 0 else "red_nether_bricks")
    # 세계수의 뿌리 여섯: 궁극기에서 지키는 자리
    for i in range(6):
        a = i * math.pi / 3 + .52; px, pz = x + 27 * math.cos(a), z + 27 * math.sin(a)
        w.tube([(px, y - 4, pz, 2.4), (px + math.cos(a) * 2, y + 6, pz + math.sin(a) * 2, 1.9), (px + math.cos(a) * 12, y + 20, pz + math.sin(a) * 12, 1.5), (px + math.cos(a) * 34, y + 30, pz + math.sin(a) * 34, 2)], 2, Mix("dark_oak_wood", 3, "stripped_dark_oak_wood", 1, "coal_block", .5), rough=.12, seed=i)
        w.points[f"surtr_root_{i + 1}"] = (round(px - math.cos(a) * 3), y + 1, round(pz - math.sin(a) * 3))
    # 왕좌
    w.box(x - 9, y + 1, z - 34, x + 9, y + 2, z - 28, FORT); w.box(x - 6, y + 3, z - 35, x + 6, y + 4, z - 31, FORT); w.box(x - 4, y + 5, z - 36, x + 4, y + 18, z - 34, FORT); w.box(x - 2, y + 5, z - 34, x + 2, y + 6, z - 32, "gilded_blackstone")
    for q in (-5, 5): w.tube([(x + q, y + 4, z - 35, 1.6), (x + q * 1.4, y + 24, z - 36, .7)], 1, "bone_block"); w.set(x + q, y + 7, z - 32, "shroomlight")
    for i in range(16):
        a = i * math.pi / 8 + .2
        if abs(math.cos(a)) < .3 and math.sin(a) > 0: continue
        px, pz = round(x + 33.5 * math.cos(a)), round(z + 33.5 * math.sin(a)); w.box(px, y + 1, pz, px, y + 2, pz, "polished_blackstone_brick_wall"); w.set(px, y + 3, pz, "shroomlight")
    # 벽을 타고 떨어지는 용암
    for i in range(9):
        a = i * .7 + .3
        for t in range(y - 4, y + 34 + i % 3 * 6):
            for q in (0, .03): 
                r = 55.0 if t < y + 38 else 55 - (t - y - 38) * .42
                w.set(round(x + r * math.cos(a + q)), t, round(z + r * math.sin(a + q)), "lava[level=8]")
    # 남쪽 굴과 다리. 용암 위 14칸 폭
    w.box(x - 6, y - 8, z + 33, x + 6, y, z + 64, FORT, only=("air", "lava")); w.box(x - 6, y, z + 33, x + 6, y, z + 64, "polished_blackstone_bricks")
    for t in range(56, 146):
        q = z + t; yy = y + round((t - 56) / 90 * 4)
        w.box(x - 6, yy - 1, q, x + 6, yy, q, FORT)
        w.shape(x - 7, yy + 1, q, x + 7, yy + 12, q, lambda X, Y, Z: (np.abs(X - x) <= 6) & (Y - yy <= 6) | (np.hypot(X - x, Y - yy - 6) <= 5.6), "air")
        if t % 9 == 0:
            for s in (-6, 6): w.box(x + s, yy + 1, q, x + s, yy + 7, q, "polished_blackstone_bricks"); w.set(x + s - s // 6, yy + 5, q, "lantern"); w.set(x + s - s // 6, yy + 4, q, "polished_blackstone_brick_wall")
    # 화산 입구
    ez = z + 142
    for s in (-1, 1):
        w.tube([(x + s * 11, 88, ez, 4), (x + s * 10, 108, ez, 3), (x + s * 3, 118, ez + 2, 2)], 3, Mix("bone_block", 5, "blackstone", 1), rough=.08)
        bl.brazier("polished_blackstone_brick").place(w, x + s * 8, w.g(x + s * 8, ez + 8), ez + 8)
    w.shape(x - 8, 93, ez - 6, x + 8, 106, ez + 10, lambda X, Y, Z: np.hypot((X - x), (Y - 95) * .8) <= 7.6, "air")
    w.points["boss_surtr"] = (x, y + 1, z)


def ruins(w, lz, foot, edge, d):
    ok = (d > 16) & (edge < .1) & (w.H > LAVA + 2) & (w.dist(*VOL) > 185) & (w.dist(0, 402) > 60) & (w.dist(*GATE) > 80)
    for i, (x, z) in enumerate(w.scatter(ok, 78, 6)):
        y = w.g(x, z); t = i % 4
        if t == 0:
            bl.tower(w, x, y, z, 6, 18 + i % 3 * 4, FORT, crown=FORT, door=i % 4, lamp="lantern", ladder=False); w.ball(x - 5, y + 21, z + 3, 8, 9, 8, "air", rough=.5, seed=i); bl.debris(w, x - 6, z + 3, 10, 24, FORT, i)
        elif t == 1:
            for a in range(7): 
                q = a * .9; px, pz = round(x + 12 * math.cos(q)), round(z + 12 * math.sin(q)); w.box(px - 1, w.g(px, pz) - 2, pz - 1, px, w.g(px, pz) + 4 + a * 3 % 7, pz, "polished_basalt")
            w.set(x, y + 1, z, "campfire")
        elif t == 2:
            for k in range(6):
                for s in (-1, 1): w.tube([(x + s * 1, y + 1, z + k * 5, 1), (x + s * 7, y + 6, z + k * 5, .9), (x + s * 5, y + 13, z + k * 5, .6)], 1, "bone_block")
            w.tube([(x, w.g(x, z - 4), z - 4, 1.5), (x, w.g(x, z + 30), z + 30, 1.2)], 1, "bone_block")
        else:
            for a in range(4): 
                px = x - 9 + a * 6; w.box(px, w.g(px, z) - 2, z, px + 1, w.g(px, z) + 9 - a, z + 1, FORT)
            w.box(x - 9, y + 8, z, x - 2, y + 9, z + 1, FORT)


SHOTS = [
    ("01_camp", (-46, 108, 350), (6, 78, 408), {}), ("02_ash", (60, 112, 340), (-20, 76, 200), {}), ("03_river", (70, 124, 120), (-20, 66, 0), {"biome": "muspelheim_lava"}), ("04_gate", (222, 100, 24), (306, 90, -42), {}),
    ("05_volcano", (90, 130, -40), (0, 150, -300), {}), ("06_arena", (30, 122, -292), (-6, 90, -346), {}), ("07_enter", (0, 106, -150), (0, 98, -200), {}), ("08_arena2", (0, 97, -276), (0, 100, -350), {}),
]
