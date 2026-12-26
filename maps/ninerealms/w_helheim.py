"""헬. 디자인 v7 45~52쪽. 검은 강을 금빛 지붕의 다리로 건너 관문을 지나면 궁전 엘류드니르가 나온다.
1층의 바깥 홀과 2층의 굶주림의 식당이 앞뒤로 이어진다. 관문의 서쪽 바위산에는 가름의 동굴, 강 하류에는 빈 배터가 있다.
좌표는 모두 도착 지점이 (0, 0)이다(plan.At)."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *
from caves import hollow

G, W = 72, 62               # 땅과 강물의 높이
F1, F2, CEIL = 76, 88, 22   # 1층과 2층의 바닥, 천장까지의 높이
GARM, GY = (-95, -90), 73
WOOD, PLANK, ROOF, RIDGE = "dark_oak_log", "dark_oak_planks", "bamboo_planks", "gold_block"
RIVER = [(-430, 96), (-270, 62), (-175, 12), (-95, -10), (-44, -32), (0, -40), (60, -42), (112, -26), (165, 2), (230, 12), (290, -14), (370, -20)]
HIDE = (176, 20)            # 강 하류의 배터


def build():
    w = World("helheim", 768, -64, 256, "helheim"); p = Plan("helheim"); o = At(w, *ORIGIN["helheim"]); X, Z = o.X, o.Z
    n1, n2, n3 = w.noise(140, 4, 1), w.noise(44, 4, 2), w.noise(18, 3, 3); ridge = w.noise(80, 5, 7, ridged=True)
    H = G + n1 * 3 + n2 * 3
    # 바위산: 궁전의 뒤와 양옆, 관문의 서쪽(가름)
    far = np.maximum.reduce([smooth(120, 190, np.abs(X + n2 * 18)) * smooth(-20, -80, Z + n2 * 20), smooth(-345, -385, Z + n2 * 14), smooth(170, 235, np.hypot(X * .8, Z) - 40 + n2 * 24) * smooth(20, 70, np.abs(Z + 30) + n3 * 4)])
    H = H + far * (34 + 52 * np.clip(ridge + .25, 0, 1.3) + n2 * 9)
    rk = np.maximum(np.abs(X - GARM[0] + 4) / 50, np.where(Z < GARM[1], -(Z - GARM[1]) / 40, (Z - GARM[1]) / 44)) + (n3 * .10 + n2 * .06) * smooth(-126, -108, Z)
    ek = np.maximum(np.abs(X - 122) / 40, np.abs(Z + 100) / 34) + n3 * .10; H = lerp(H, np.maximum(H, 96 + n2 * 10 + n3 * 4), 1 - smooth(.7, 1.05, ek))
    # 강가의 층진 바위
    river = curve([o.p(*q) for q in RIVER]); H = flat_box(w, H, *o.p(-30, -12), *o.p(30, 26), G, 16); H = flat_box(w, H, *o.p(-34, -106), *o.p(34, -62), G, 10)
    H = flat_box(w, H, *o.p(-78, -222), *o.p(78, -124), F1, 12); H = flat_box(w, H, *o.p(-78, -330), *o.p(78, -222), F2, 14); H = flat_box(w, H, *o.p(-34, -124), *o.p(34, -104), F1, 6); H = flat_box(w, H, *o.p(-34, -103), *o.p(34, -62), G, 2)
    H = lerp(H, np.maximum(H, 104 + n2 * 9 + n3 * 5), 1 - smooth(.86, 1.0, rk))
    H = np.where((far < .1) & (rk > 1.05) & (ek > 1.1) & (np.abs(X) > 34) & (Z > -110), np.floor(H / 2) * 2 + .2, H)
    R = {}
    for k, pts, ends in (("main", [(0, 12), (8, 2), (9, -14), (4, -18)], (G, G)), ("garm", [(0, -63), (-20, -61), (-44, -52), (-68, -42), (-88, -42), (-95, -50), (-95, -58)], (G, GY)), ("bank", [(8, 4), (34, 8), (70, 0), (104, 12), (140, 32), (160, 34)], (G, 67))):
        c = curve([o.p(*q) for q in pts]); H, d = grade(w, H, c, 3.2, 6, ends=ends, least=67); R[k] = (c, d)
    H, rv = dig(w, H, river, 17, W - 8, 9)
    sand = np.hypot((X - HIDE[0]) / 1.7, Z - HIDE[1]) + n3 * 2; H = np.where(sand < 20, np.maximum(np.minimum(H, 66), W + 1.4 - np.maximum(0, sand - 11) * .55), H)
    for a, c, r in ((-34, -20, 6), (40, -34, 8), (72, -50, 6), (-120, 2, 8), (132, -14, 7), (-150, 12, 5)): d = o.dist(a, c) + n3 * 2; H = np.where(d < r + 3, np.maximum(H, W + 3.4 - np.maximum(0, d - r + 2) * 1.5), H)
    road = np.minimum.reduce([v[1] for v in R.values()]); s = slope(H)
    # 가까운 산: 앞산의 재색 바위. 바닥은 응회암, 절벽은 안산암 한 가지에 심층암의 결
    top = layers(w, H, [(H < W + 1.5, "gravel"), (s > 1.25, "andesite")], "tuff"); sub = np.where(s > 1.0, B("andesite"), B("tuff")).astype(np.uint16)
    inside = (np.abs(X) < 90) & (Z < -96) & (Z > -340); guard = np.minimum.reduce([road, np.where(inside, 0, 99), o.dist(0, -8) - 20])
    w.terrain(H, top, sub, Mix("andesite", 1), 3, 6 * smooth(.9, 2, s) * smooth(4, 12, guard)); shade_rock(w, "andesite", "deepslate", "tuff", 0, 250, 3, 13)
    w.water(W, rv < 60, bottom=W - 14); w.rescan()
    for k in R: pave(w, R[k][1], 2.4, "polished_tuff" if k != "bank" else "gravel", "deepslate_bricks" if k != "bank" else "tuff", ["tuff", "andesite", "gravel", "deepslate"])
    arrival(w, o); bridge(w, o); gate(w, o); fence(w, o); palace(w, o, p); garm(w, o); naglfar(w, o); landing(w, o)
    keep = w.H.copy(); w.rescan(); dress(w, o, p, road, rv, s)
    m = (np.abs(X) < 71) & (Z < -124) & (Z > -326); w.H = np.where(m, np.where(Z > -216, F1, F2), w.H)
    for sp in p.spots: sp[4] = F1 if sp[0] == "outer_hall" else F2
    p.floor(w, {"outer_hall": ("deepslate_bricks", "polished_deepslate"), "hunger_hall": ("andesite", "polished_andesite")})
    p.sign(w, "outer_hall", *o.p(-6, -119), 0, "dark_oak", F1); p.sign(w, "hunger_hall", *o.p(-5, -208), 0, "dark_oak", F1)
    p.finish(w, dict(outer_hall=F1 - 1, hunger_hall=F2 - 1), dict(outer_hall=F1 + 24, hunger_hall=F2 + 40))
    pal = (np.abs(X) < 73) & (Z < -100) & (Z > -220); w.set_biome("helheim_palace", pal, F1 - 2, F1 + 60); w.set_biome("helheim_hunger", (np.abs(X) < 73) & (Z <= -220) & (Z > -330), F2 - 4, F2 + 64); w.set_biome("helheim_cave", o.dist(*GARM) < 44, GY - 4, GY + 26)
    o.point("arrival", 0, G + 1, 0, 180); o.point("portal_midgard", 0, G + 1, 14); return w


def fire(o, x, y, z, h=3, stone="tuff_bricks"):
    """청록 불을 올린 돌기둥."""
    o.box(x - 1, y - 3, z - 1, x + 1, y + h, z + 1, stone); o.box(x - 1, y + h, z - 1, x + 1, y + h, z + 1, "polished_deepslate"); o.set(x, y + h + 1, z, "soul_campfire")


def arrival(w, o):
    """도착한 곳과 불씨. 뒤에는 미드가르드로 가는 포털, 앞에는 다리가 있다."""
    X, Z = o.X, o.Z; d = np.maximum(np.abs(X) - 3, np.hypot(X, Z + 1) - 8); m = (np.hypot(X, Z + 6) < 12.4) | (np.abs(X) < 10) & (Z > -6) & (Z < 17)
    w.paint(m, "polished_tuff"); w.paint(rim(m, 1), "deepslate_bricks"); bl.portal(4, "deepslate_bricks", "lime_stained_glass", "sea_lantern", ("미드가르드",), "dark_oak").place(w, *[v for v in (o.ox, G, 14 + o.oz)], 2)
    altar(w, o.ox, G, -9 + o.oz, "tuff_bricks", "polished_deepslate", "tuff_brick_stairs", "soul_campfire"); o.point("ember_helheim", 0, G + 1, -6)
    for i, (a, c) in enumerate(((9, 4), (9, -1), (10, -6), (9, -11), (-9, -11), (-10, -6), (-9, -1), (-9, 4))):       # 이름을 새긴 돌 여덟
        o.box(a, G + 1, c, a, G + 2, c, "deepslate_bricks"); o.set(a, G + 3, c, "chiseled_deepslate"); o.point(f"modgud_stone_{i + 1}", a - (1 if a > 0 else -1), G + 1, c)
    o.point("modgud", 5, G + 1, -14)
    for a in (-13, 13): fire(o, a, G, 11, 2)


def gable_roof(o, x0, x1, z0, z1, y, ends=True, band=12, rise=2):
    """용마루가 남북으로 뻗은 금빛 지붕. rise는 한 칸 오르는 데 필요한 너비(1이면 45도). 처마의 높이가 y."""
    c = (x0 + x1) / 2; half = (x1 - x0) / 2
    for i in range(int(half) + 1):
        for x in {x0 + i, x1 - i}:
            yy = y + i // rise; low = rise == 2 and i % 2 == 0
            o.box(x, yy - 1, z0, x, yy - 1, z1, ROOF); o.box(x, yy, z0, x, yy, z1, "bamboo_slab" if low else ROOF)
            for z in list(range(z0 + 1, z1, band)) + [z1 - 1]: o.set(x, yy + (0 if low else 1), z, ROOF if low else "bamboo_slab"); o.set(x, yy - (1 if low else 0), z, RIDGE)
            if ends:
                for z in (z0, z1): o.box(x, yy - 2, z, x, yy, z, "dark_oak_wood")
    t = y + int(half) // rise; o.box(math.floor(c), t + 1, z0, math.ceil(c), t + 1, z1, RIDGE)
    return t


def horns(o, x, y, z, n, b="dark_oak_wood"):
    """용마루 끝에서 엇갈려 올라간 판자."""
    for i in range(-3, n + 1):
        for sg in (-1, 1): o.box(x + sg * i, y + i, z, x + sg * i, y + i + 1, z, b)
    for sg in (-1, 1): o.box(x + sg * n, y + n + 1, z, x + sg * (n + 1), y + n + 2, z, b)


def bridge(w, o):
    """걀라르브루. 폭 13칸, 금빛 지붕. 도착 지점의 북쪽에서 관문 앞까지 놓였다."""
    z0, z1 = -58, -18; y = G
    o.box(-6, y - 1, z0, 6, y - 1, z1, WOOD.replace("log", "planks")); o.box(-5, y, z0, 5, y, z1, "stripped_dark_oak_wood"); o.box(-1, y, z0, 1, y, z1, ROOF); o.box(-6, y + 1, z0, 6, y + 14, z1, "air")
    for x in (-6, 6):
        o.box(x, y, z0, x, y, z1, "dark_oak_wood"); o.box(x, y + 1, z0, x, y + 1, z1, "bamboo_fence"); o.box(x, y + 7, z0, x, y + 7, z1, "dark_oak_log[axis=z]")
        for z in range(z1, z0 - 1, -5):
            o.box(x, y - 1, z, x, y + 7, z, WOOD); o.set(x, y + 6, z + 1, "dark_oak_stairs[facing=south,half=top]"); o.set(x, y + 6, z - 1, "dark_oak_stairs[facing=north,half=top]")
    t = gable_roof(o, -8, 8, z0 - 1, z1 + 1, y + 7, band=10, rise=1)
    for z in (z0 - 1, z1 + 1): horns(o, 0, t, z, 3)
    for z in range(z1 - 5, z0, -10): o.line((-5, y + 9, z), (5, y + 9, z), "dark_oak_log[axis=x]"); o.set(0, y + 8, z, "soul_lantern[hanging=true]")
    for z in range(z1 - 5, z0 + 4, -10):       # 교각과 불
        o.box(-5, W - 10, z - 1, 5, y - 2, z + 1, "tuff_bricks"); o.box(-6, y - 3, z - 2, 6, y - 2, z + 2, "polished_deepslate", only="air")
        for sg in (-1, 1): o.box(sg * 8, W - 10, z - 1, sg * 10, W + 4, z + 1, "tuff_bricks"); o.box(sg * 8, W + 4, z - 1, sg * 10, W + 4, z + 1, "polished_deepslate"); o.set(sg * 9, W + 5, z, "soul_campfire")
    for sg in (-1, 1): fire(o, sg * 10, G, z1, 5); fire(o, sg * 10, G, z0 + 1, 5)


GX, GZ = 27, (-97, -69)     # 관문 55x29칸


def gate(w, o):
    """헬그린드. 벽 높이 25칸, 박공 18칸. 폭 15, 높이 18의 통로가 남북으로 뚫렸다."""
    y = G; za, zb = GZ; X, Z = o.X, o.Z
    m = (np.abs(X) < GX + 11) & (Z > za - 8) & (Z < zb + 9); w.paint(m & (np.abs(X) < 9), "polished_tuff"); w.paint(m & (np.abs(np.abs(X) - 9) < .6), "deepslate_bricks")
    o.box(-GX, y - 6, za, GX, y, zb, "deepslate_bricks"); o.box(-GX, y + 1, za, GX, y + 44, zb, "air"); o.walls = lambda *a: w.walls(a[0] + o.ox, a[1], a[2] + o.oz, a[3] + o.ox, a[4], a[5] + o.oz, a[6])
    o.walls(-GX, y + 1, za, GX, y + 25, zb, PLANK); o.walls(-GX, y + 1, za, GX, y + 2, zb, "deepslate_bricks")
    for x in (-8, 8): o.box(x, y + 1, za, x, y + 19, zb, PLANK)
    o.box(-8, y + 19, za, 8, y + 19, zb, PLANK); o.box(-GX, y + 25, za, GX, y + 25, zb, PLANK)
    for z in (za, zb):
        d = -1 if z == za else 1
        for q in range(0, 19):       # 박공
            r = GX - round(q * 1.5)
            if r >= 0: o.box(-r, y + 25 + q, z, r, y + 25 + q, z, PLANK)
        for x in (-27, -20, -13, 13, 20, 27): o.box(x, y + 1, z + d, x, y + 25, z + d, WOOD); o.set(x, y + 25, z + d * 2, "gold_block")
        for x in (-20, -13, -6, 0, 6, 13, 20): o.box(x, y + 25, z + d, x, y + 25 + int((GX - abs(x)) / 1.5) - 2, z + d, WOOD)
        for yy, r in ((y + 25, 28), (y + 33, 14), (y + 20, 28)): o.box(-r, yy, z + d, r, yy, z + d, "dark_oak_log[axis=x]")
        for x in (-8, 8): o.box(x, y + 1, z + d, x, y + 19, z + d, "polished_deepslate"); o.box(x, y + 1, z + d * 2, x, y + 17, z + d * 2, WOOD)
        o.box(-8, y + 19, z + d, 8, y + 19, z + d, "polished_deepslate")
        for i in range(4):
            for sg in (-1, 1): o.box(sg * (7 - i), y + 18, z, sg * (7 - i), y + 15 + i, z, PLANK)
    o.box(-7, y + 1, za, 7, y + 14, zb, "air"); o.box(-3, y + 15, za, 3, y + 18, zb, "air"); o.box(-7, y + 1, za + 1, 7, y + 18, zb - 1, "air"); o.box(-7, y, za - 2, 7, y, zb + 2, "polished_tuff")
    for z in range(za + 4, zb, 7):
        o.box(-7, y + 18, z, 7, y + 18, z, "dark_oak_log[axis=x]"); o.set(0, y + 17, z, "soul_lantern[hanging=true]")
        for x in (-7, 7): o.box(x, y + 1, z, x, y + 17, z, WOOD)
        for x in (-3, 3): o.box(x, y + 11, z, x, y + 17, z, "iron_chain")        # 수직 사슬
    # 지붕: 폭 3칸에 2칸씩 오른다
    for x in range(-GX - 3, GX + 4):
        h = y + 25 + (GX - abs(x)) / 1.5; q = math.floor(h); half = h - q >= .5
        o.box(x, q, za - 3, x, q + (1 if half else 0), zb + 3, ROOF)
        for z in range(za - 2, zb + 3, 8): o.set(x, q + (2 if half else 1), z, "gold_block")
        for z in (za - 4, zb + 4): o.box(x, q - 1, z, x, q + 1, z, "dark_oak_wood"); o.set(x, q + 2, z, "gold_block")
    o.box(-1, y + 44, za - 3, 1, y + 44, zb + 3, RIDGE)
    for z in (za - 4, zb + 4): horns(o, 0, y + 43, z, 7)
    for sg, a, b in ((-1, "cyan_terracotta", "warped_planks"), (1, "white_wool", "light_gray_wool")):       # 반반의 깃발: 서쪽은 검푸르고 동쪽은 희다
        for z, d in ((za, -1), (zb, 1)):
            s = Struct(); ha.banner(s, 0, 0, 0, 14, "cyan_wool" if sg < 0 else a, "white_wool" if sg < 0 else "cyan_wool", WOOD, 2); s.place(w, sg * 16 + sg * 0 + o.ox, y + 23, z + d * 2 + o.oz, 0)
    for sg in (-1, 1):       # 곁방: 서쪽은 창고, 동쪽은 문지기의 방
        o.box(sg * 8, y + 1, -84, sg * 8, y + 4, -82, "air"); o.box(sg * 9, y, za + 1, sg * 26, y, zb - 1, PLANK); o.box(sg * 9, y + 9, za + 1, sg * 26, y + 9, zb - 1, PLANK)
        for a, c in ((14, -92), (22, -92), (14, -74), (22, -74), (24, -83)): o.set(sg * a, y + 8, c, "soul_lantern[hanging=true]"); o.set(sg * a, y + 1, c + 1, "barrel[facing=up]" if sg < 0 else "dark_oak_stairs[facing=south]")
        for c in range(-94, -72, 5): o.box(sg * 25, y + 1, c, sg * 26, y + 1, c + 2, ("dark_oak_slab", "chest[facing=east]", "hay_block")[abs(c) % 3] if sg < 0 else "light_gray_carpet")
        fire(o, sg * 12, y, zb + 7, 5)


def fence(w, o):
    """관문에서 양쪽 바위산까지 이은 높은 통나무 담. 끝이 금색이다."""
    g = bl.rng(5)
    for sg, pts in ((-1, [(-29, -72), (-40, -76), (-52, -74), (-62, -76)]), (1, [(29, -72), (46, -78), (66, -76), (84, -84), (98, -88)])):
        c = curve(pts, 2); L = [math.dist(a[:2], b[:2]) for a, b in zip(c, c[1:])]; run = 0.0; k = 0
        for (a, b), q in zip(zip(c, c[1:]), L):
            while run < q:
                x, z = a[0] + (b[0] - a[0]) * run / q, a[1] + (b[1] - a[1]) * run / q; run += 2; k += 1; x, z = round(x), round(z); y = o.g(x, z); big = k % 6 == 0; h = max(y + 11, G + (22 if big else 12 + (0, 4, 1, 5, 2)[k % 5]))
                if y > G + 24: continue
                r = 1; o.box(x, y - 3, z, x + r, h, z + r, WOOD); o.box(x, h + 1, z, x + r, h + 1, z + r, ROOF); o.set(x + k % 2, h + 2, z, "gold_block")
                if big: o.box(x - 1, y - 3, z - 1, x + 2, y + 2, z + 2, "tuff_bricks"); o.box(x, h + 2, z, x + r, h + 2, z + r, "gold_block")
            run -= q
        for a, b in zip(c, c[1:]):
            for dy in (5, 10): o.line((round(a[0]), G + dy, round(a[1]) + 2), (round(b[0]), G + dy, round(b[1]) + 2), "dark_oak_log[axis=x]", only="air")


def shell(o, x1, za, zb, f, h, base, front=0, back=0):
    """궁전 한 채의 벽과 지붕. za가 북쪽, zb가 남쪽. 안쪽은 모두 비운다."""
    top = f + h; o.box(-x1 - 1, f - 14, za - 1, x1 + 1, f - 1, zb + 1, "deepslate_bricks", only="air"); o.box(-x1 - 1, f - 3, za - 1, x1 + 1, f, zb + 1, "deepslate_bricks"); o.box(-x1 - 1, f + 1, za - 1, x1 + 1, top + x1 // 2 + 6, zb + 1, "air")
    o.box(-x1, f, za, x1, f, zb, base)
    for x in (-x1 - 1, x1 + 1):
        o.box(x, f, za - 1, x, top, zb + 1, PLANK); o.box(x, f, za - 1, x, f + 2, zb + 1, "deepslate_bricks")
        for z in range(za - 1, zb + 2, 7): o.box(x + (1 if x > 0 else -1), f - 3, z, x, top, z, WOOD); o.set(x + (1 if x > 0 else -1), f + 14, z, "gold_block")
        o.box(x, top, za - 1, x, top, zb + 1, "dark_oak_log[axis=z]")
        for z in range(za + 3, zb, 14): o.box(x, f + 9, z - 1, x, f + 16, z + 1, "light_gray_stained_glass"); o.box(x, f + 9, z, x, f + 16, z, WOOD)
    for z in (za - 1, zb + 1):
        d = -1 if z < za else 1
        for i in range(x1 + 2): o.box(-(x1 + 1 - i), f, z, x1 + 1 - i, top + i // 2, z, PLANK) if i % 2 == 0 else None
        o.box(-x1 - 1, f, z, x1 + 1, f + 2, z, "deepslate_bricks")
        for x in range(-x1 - 1, x1 + 2, 1):
            if (x + x1 + 1) % 11 == 0 or x == 0: o.box(x, f - 3, z + d, x, top + (x1 + 1 - abs(x)) // 2, z + d, WOOD); o.set(x, top, z + d * 2, "gold_block")
        for yy in (top, top + 14, top + 24): r = x1 + 1 - (yy - top) * 2; o.box(-r, yy, z + d, r, yy, z + d, "dark_oak_log[axis=x]")
    return gable_roof(o, -x1 - 4, x1 + 4, za - 5, zb + 5, top, True, 13)


def windows(o, z, y, ys, w=9):
    """박공 가운데의 높고 좁은 창 여러 줄."""
    for i in range(-w // 2, w // 2 + 1):
        if i % 2 == 0: o.box(i * 2, y, z, i * 2 + 1 if i else i, y + ys - abs(i), z, "light_blue_stained_glass")


def brazier(o, x, y, z): o.box(x - 1, y + 1, z - 1, x + 1, y + 1, z + 1, "tuff_bricks"); o.box(x, y + 2, z, x, y + 3, z, "tuff_bricks"); o.set(x, y + 4, z, "soul_campfire")


def palace(w, o, p):
    """엘류드니르. 문간방, 1층의 바깥 홀, 2층의 식당."""
    X, Z = o.X, o.Z; busy = lambda x, z, r=11: p.busy(x + o.ox, z + o.oz, r)
    shell(o, 70, -215, -125, F1, CEIL, "tuff_bricks"); t2 = shell(o, 70, -325, -226, F2, CEIL, PLANK)
    # 홀과 식당 사이: 계단 셋이 오르는 벽
    o.box(-71, F1 - 2, -226, 71, F2, -216, "deepslate_bricks"); o.box(-70, F2, -226, 70, F2, -217, PLANK)
    for cx in (-45, 0, 45):
        for i in range(12):
            z = -213 - i; o.box(cx - 2, F1 + 1 + i, z, cx + 2, F1 + 1 + i, z, "tuff_brick_stairs[facing=north]"); o.box(cx - 2, F1, z, cx + 2, F1 + i, z, "deepslate_bricks"); o.box(cx - 2, F1 + 2 + i, z, cx + 2, F1 + 8 + i, z, "air")
            for a in (-3, 3): o.box(cx + a, F1, z, cx + a, F1 + 2 + i, z, "polished_deepslate")
        o.box(cx - 2, F2 + 1, -227, cx + 2, F2 + 8, -216, "air"); o.box(cx - 3, F1 + 1, -216, cx - 3, F2 + 9, -216, WOOD); o.box(cx + 3, F1 + 1, -216, cx + 3, F2 + 9, -216, WOOD); o.box(cx - 3, F2 + 9, -216, cx + 3, F2 + 9, -216, "dark_oak_log[axis=x]")
        for a in (-3, 3): o.set(cx + a, F1 + 3, -213, "soul_lantern")
        o.box(cx - 2, F2, -227, cx + 2, F2, -225, PLANK)
    # 1층: 격자 천장, 네 줄의 기둥
    c = F1 + CEIL; o.box(-70, c, -215, 70, c, -125, "dark_oak_planks")
    zs = list(range(-131, -212, -13))
    for z in zs: o.box(-70, c - 1, z, 70, c - 1, z, "dark_oak_log[axis=x]")
    for x in (-54, -26, 0, 26, 54): o.box(x, c - 1, -215, x, c - 1, -125, "dark_oak_log[axis=z]")
    for z in zs:
        for x in (-54, -26, 26, 54):
            if busy(x, z, 12): continue
            o.box(x - 1, F1 + 1, z - 1, x + 1, c - 1, z + 1, WOOD); o.box(x - 2, F1 + 1, z - 2, x + 2, F1 + 2, z + 2, "deepslate_bricks"); o.box(x - 1, F1 + 14, z - 1, x + 1, F1 + 14, z + 1, "gold_block"); o.box(x - 3, c - 2, z, x + 3, c - 2, z, "dark_oak_log[axis=x]")
            for sg in (-1, 1): o.set(x + sg * 2, F1 + 8, z, "soul_lantern")
        for x in (-40, -13, 13, 40):
            for q in range(3): o.set(x, c - 2 - q, z, "iron_chain")
            o.set(x, c - 5, z, "soul_lantern[hanging=true]")
    w.H = np.where((np.abs(X) < 71) & (Z > -216) & (Z < -124), F1, w.H); m = (np.abs(X) < 71) & (Z > -216) & (Z < -124)
    lane = m & ((np.abs(np.abs(X) - 5) < .6) & (Z > -134)); w.paint(m & ((np.abs(np.abs(X) - 62) < .6) | (np.abs(Z + 128) < .6) & (np.abs(X) < 62)), "deepslate_bricks"); w.paint(lane, "deepslate_bricks")
    for sg in (-1, 1):       # 벽을 따라 놓인 관과 이름이 지워진 돌, 불
        for i, z in enumerate(range(-138, -208, -13)):
            if i % 2: o.box(sg * 66, F1 + 1, z - 2, sg * 68, F1 + 2, z + 2, "polished_deepslate"); o.box(sg * 66, F1 + 3, z - 2, sg * 68, F1 + 3, z + 2, "deepslate_tile_slab"); o.set(sg * 67, F1 + 4, z, "candle[candles=3,lit=true]")
            else: brazier(o, sg * 66, F1, z)
        for i, z in enumerate(range(-131, -212, -13)):      # 죽은 이의 천. 흰 줄과 검푸른 줄이 번갈아 걸린다
            s = Struct(); ha.banner(s, 0, 0, 0, 9, ("white_wool", "cyan_wool")[i % 2], None, WOOD, 1); s.place(w, sg * 70 + o.ox, F1 + 17, z + o.oz, 3 if sg < 0 else 1)
    # 2층: 지붕까지 트인 홀. 트러스가 이어진다
    c = F2 + CEIL; zs = list(range(-233, -322, -13))
    for z in zs:
        o.box(-70, c, z, 70, c, z, "dark_oak_log[axis=x]"); o.box(-44, c + 13, z, 44, c + 13, z, "dark_oak_log[axis=x]"); o.box(0, c, z, 0, c + 35, z, WOOD)
        for x in (-26, 26): o.box(x, c, z, x, c + 22, z, WOOD); o.box(x - 1, c, z - 1, x + 1, c, z + 1, "gold_block"); o.set(x, c + 13, z, "gold_block")
        for sg in (-1, 1):
            o.line((sg * 27, c + 1, z), (sg * 40, c + 12, z), "dark_oak_wood"); o.line((sg * 25, c + 1, z), (sg * 14, c + 12, z), "dark_oak_wood"); o.line((sg * 1, c + 14, z), (sg * 13, c + 26, z), "dark_oak_wood")
        for x in (-54, -26, 26, 54):
            if busy(x, z, 12): continue
            o.box(x - 1, F2 + 1, z - 1, x + 1, c - 1, z + 1, WOOD); o.box(x - 1, F2 + 13, z - 1, x + 1, F2 + 13, z + 1, "gold_block"); o.box(x - 2, F2 + 1, z - 2, x + 2, F2 + 1, z + 2, "tuff_bricks")
            for sg in (-1, 1):
                if not busy(x + sg * 4, z, 11): brazier(o, x + sg * 4, F2, z)
        for x in (-40, -13, 13, 40):
            for q in range(1, 6): o.set(x, c - q, z, "iron_chain")
            o.set(x, c - 6, z, "soul_lantern[hanging=true]")
    for x in (-54, 54): o.box(x, c, -325, x, c, -226, "dark_oak_log[axis=z]")
    w.H = np.where((np.abs(X) < 71) & (Z > -326) & (Z < -216), F2, w.H)
    for sg in (-1, 1):       # 붉은 휘장
        for z in range(-240, -315, -13):
            s = Struct(); s.box(-3, 1, 0, 3, 1, 0, f"{WOOD}[axis=x]")
            for a in range(-2, 3): s.box(a, -13, 0, a, 0, 0, "red_wool"); s.box(a, -11, 0, a, -11, 0, "yellow_terracotta"); s.set(a, -13, 0, "yellow_terracotta" if a % 2 == 0 else "red_wool")
            s.place(w, sg * 70 + o.ox, F2 + 16, z + o.oz, 3 if sg < 0 else 1)
    # 서쪽 벽을 따라 놓인 긴 식탁. 빈 접시와 식칼뿐이다
    for z0, z1 in ((-310, -274), (-268, -236)):
        o.box(-65, F2 + 2, z0, -61, F2 + 2, z1, "spruce_planks"); [o.box(-64, F2 + 1, z, -62, F2 + 1, z, "stripped_spruce_log[axis=x]") for z in range(z0 + 1, z1, 7)]
        for z in range(z0 + 2, z1 - 1, 4): o.set(-65, F2 + 3, z, "heavy_weighted_pressure_plate"); o.set(-61, F2 + 3, z, "heavy_weighted_pressure_plate"); o.set(-61, F2 + 3, z + 1, "lightning_rod[facing=west]"); o.set(-67, F2 + 1, z, "spruce_stairs[facing=west]"); o.set(-59, F2 + 1, z, "spruce_stairs[facing=east]")
        for z in range(z0 + 6, z1 - 3, 8): o.set(-63, F2 + 3, z, "candle[candles=2,lit=true]")
    # 북쪽 방: 문턱 뒤의 병상
    o.box(-70, F2 + 1, -316, 70, F2 + 13, -316, PLANK); o.box(-70, F2 + 13, -316, 70, F2 + 13, -316, "dark_oak_log[axis=x]")
    for x in range(-68, 69, 8): o.box(x, F2 + 1, -315, x, F2 + 12, -315, WOOD) if not busy(x, -315) else o.box(x, F2 + 1, -316, x, F2 + 12, -316, WOOD)
    for cx in (-25, 25): o.box(cx - 2, F2 + 1, -316, cx + 2, F2 + 6, -316, "air"); o.box(cx - 2, F2 + 1, -316, cx + 2, F2 + 1, -316, "polished_deepslate_slab"); o.box(cx - 3, F2 + 1, -316, cx - 3, F2 + 7, -316, "polished_deepslate"); o.box(cx + 3, F2 + 1, -316, cx + 3, F2 + 7, -316, "polished_deepslate"); o.box(cx - 3, F2 + 7, -316, cx + 3, F2 + 7, -316, "polished_deepslate")
    for x in range(-64, 65, 8):
        if min(abs(x - 25), abs(x + 25)) < 4: continue
        o.box(x - 1, F2 + 1, -324, x + 1, F2 + 1, -321, "dark_oak_slab[type=top]"); o.box(x - 1, F2 + 2, -324, x + 1, F2 + 2, -321, "light_gray_carpet"); o.box(x - 1, F2 + 2, -324, x + 1, F2 + 2, -324, "white_carpet")
        o.box(x + 3, F2 + 1, -324, x + 3, F2 + 7, -321, "gray_wool" if (x // 8) % 2 else "light_gray_wool"); o.set(x, F2 + 6, -325, "soul_wall_torch[facing=south]") if False else o.set(x - 2, F2 + 1, -324, "soul_lantern")
    for z, y in ((-326, F2 + 24), (-124, F1 + 25)): windows(o, z, y, 14)
    windows(o, -326, F2 + 15, 22)
    for z, y in ((-329, F2 + CEIL + 37), (-331, F2 + CEIL + 37), (-120, F1 + CEIL + 37)): horns(o, 0, y, z, 8)
    foyer(w, o)
    ins = lambda a, b: True
    for x in range(-63, 64, 9):       # 어두운 곳을 메우는 빛
        for z in range(-211, -126, 9): o.set(x, F1 + 7, z, "light[level=13]") if o.get(x, F1 + 7, z) == "air" else None
        for z in range(-321, -228, 9):
            for yy in (F2 + 7, F2 + 24): o.set(x, yy, z, "light[level=13]") if o.get(x, yy, z) == "air" else None
    o.point("hunger_hall", 0, F2 + 1, -229)


def foyer(w, o):
    """문간방. 헬이 반은 희고 반은 검은 자리에 앉아 있다. 싸우지 않는 곳."""
    f = F1; za, zb = -123, -103
    o.box(-23, f - 8, za, 23, f, zb + 1, "deepslate_bricks"); o.box(-22, f + 1, za, 22, f + 34, zb, "air"); o.box(-20, f, za, 20, f, zb, "polished_tuff"); o.box(-5, f, za - 3, 5, f, zb, "tuff_bricks")
    for x in (-21, 21): o.box(x, f + 1, za, x, f + 12, zb, PLANK); [o.box(x + (1 if x > 0 else -1), f - 3, z, x, f + 12, z, WOOD) for z in range(zb, za, -6)]
    for i in range(0, 21):
        o.box(-(21 - i), f + 12 + i, zb, 21 - i, f + 12 + i, zb, PLANK)
    o.box(-21, f + 1, zb, 21, f + 12, zb, PLANK); o.box(-21, f + 1, zb, 21, f + 2, zb, "deepslate_bricks")
    for x in (-21, -14, -7, 7, 14, 21): o.box(x, f - 3, zb + 1, x, f + 12 + (21 - abs(x)), zb + 1, WOOD)
    for yy, r in ((f + 12, 22), (f + 21, 12)): o.box(-r, yy, zb + 1, r, yy, zb + 1, "dark_oak_log[axis=x]")
    t = gable_roof(o, -24, 24, za - 1, zb + 4, f + 10, True, 9, 1); horns(o, 0, t, zb + 4, 5)
    for z in range(za + 3, zb, 6): o.box(-20, f + 12, z, 20, f + 12, z, "dark_oak_log[axis=x]"); [o.set(x, f + 11, z, "soul_lantern[hanging=true]") for x in (-13, 0, 13)]
    o.box(-4, f + 1, zb, 4, f + 9, zb + 1, "air"); o.box(-5, f + 1, zb + 1, -5, f + 10, zb + 1, "polished_deepslate"); o.box(5, f + 1, zb + 1, 5, f + 10, zb + 1, "polished_deepslate"); o.box(-5, f + 10, zb + 1, 5, f + 10, zb + 1, "polished_deepslate")
    o.box(-5, f + 1, za - 3, 5, f + 13, za, "air"); o.box(-6, f + 1, -123, -6, f + 14, -123, "polished_deepslate"); o.box(6, f + 1, -123, 6, f + 14, -123, "polished_deepslate"); o.box(-6, f + 14, -123, 6, f + 14, -123, "polished_deepslate")
    for i in range(4): o.box(-9, f - i, zb + 2 + i, 9, f - i, zb + 2 + i, "tuff_brick_stairs[facing=north]"); o.box(-9, G - 2, zb + 2 + i, 9, f - i - 1, zb + 2 + i, "deepslate_bricks"); o.box(-9, f - i + 1, zb + 2 + i, 9, f + 4, zb + 2 + i, "air"); [o.box(x, G - 2, zb + 2 + i, x, f + 1, zb + 2 + i, "polished_deepslate") for x in (-10, 10)]
    # 헬의 자리: 북쪽 반은 희고 남쪽 반은 검다
    o.box(12, f + 1, -118, 20, f + 1, -108, "polished_deepslate"); o.box(11, f + 1, -117, 11, f + 1, -109, "polished_deepslate_stairs[facing=east]")
    o.box(17, f + 2, -115, 19, f + 9, -113, "calcite"); o.box(17, f + 2, -112, 19, f + 9, -111, "polished_blackstone"); o.box(15, f + 2, -115, 16, f + 2, -113, "calcite"); o.box(15, f + 2, -112, 16, f + 2, -111, "polished_blackstone"); o.box(15, f + 3, -116, 17, f + 3, -116, "calcite"); o.box(15, f + 3, -110, 17, f + 3, -110, "polished_blackstone"); o.box(15, f + 2, -116, 17, f + 2, -116, "calcite"); o.box(15, f + 2, -110, 17, f + 2, -110, "polished_blackstone")
    o.box(18, f + 10, -114, 19, f + 12, -113, "calcite"); o.box(18, f + 10, -112, 19, f + 12, -111, "polished_blackstone"); o.point("hel", 13, f + 2, -113, 90)
    for i, z in enumerate((-119, -113, -107)): bl.stall(("cyan", "white", "gray")[i], "light_gray", "dark_oak").place(w, -16 + o.ox, f, z + o.oz, 3)
    o.set(-20, f + 1, -122, "ender_chest[facing=east]"); o.point("foyer", 0, f + 1, -110)


def garm(w, o):
    """그니파헬리르. 71x63칸. 말뚝 여섯에 사슬이 세로로 내려오고, 뼈는 네 모서리에만 있다."""
    x, z = o.p(*GARM); y = GY; X, Z = w.X, w.Z; E = lambda a, c: room_edge("garm", a, c, 6, .10, 5)
    m = arena(w, x, y, z, E, "tuff", 10, 4, "andesite"); e = E(X - x, Z - z); hollow(w, m, np.full(e.shape, y, np.float32), y + 8 + 13 * np.sqrt(np.clip(1 - e ** 2, 0, 1)))
    w.paint(rim(m, 3), "deepslate"); w.paint(m & (np.abs(w.dist(x, z) - 20.5) < .6), "polished_deepslate")
    o.box(-99, y + 1, -62, -91, y + 7, -50, "air"); o.box(-98, y + 8, -62, -92, y + 9, -50, "air"); o.box(-99, y - 2, -62, -91, y, -52, "tuff")
    f = next(q for q in range(-44, -64, -1) if o.g(-104, q) > y + 9)      # 입: 앞으로 튀어나온 바위 이빨
    o.shape(-106, y + 1, f - 14, -84, y + 16, f + 6, lambda a, b, c: ((a + 95) / 9) ** 2 + ((b - y) / (14 - (f - c) * .35)) ** 2 < 1, "air")
    for a, h in ((-104, 9), (-101, 6), (-98, 4), (-92, 4), (-89, 6), (-86, 9)): o.tube([(a, y + 17, f - 1, 2.2), (a + .3, y + 16 - h * .7, f, .5)], 1.4, "deepslate")
    for sg in (-1, 1): fire(o, -95 + sg * 11, y, f + 4, 3)
    g = bl.rng(8)
    for i, (a, c) in enumerate(ROOMS["garm"]["stake"]):
        w.box(x + a - 1, y + 1, z + c - 1, x + a + 1, y + 1, z + c + 1, "polished_deepslate"); w.box(x + a, y + 2, z + c, x + a, y + 4, z + c, WOOD); w.set(x + a, y + 5, z + c, "gold_block"); q = y + 6
        while w.get(x + a, q, z + c) == "air" and q < y + 34: w.set(x + a, q, z + c, "iron_chain"); q += 1
        d = 1 if a > 0 else -1; [w.set(x + a + d * k, y + 4, z + c, "iron_chain[axis=x]") for k in range(1, 12) if w.get(x + a + d * k, y + 4, z + c) == "air"]      # 바닥 밖에서 꺾여 벽으로 들어간다
    for a, c in ROOMS["garm"]["shade"]:
        for k in range(4): t = g.random() * 6.3; no.rib(w, x + a + 2 * math.cos(t) * (k > 1), y, z + c + 2 * math.sin(t), 4, *((-1 if a > 0 else 1), 0), block="bone_block") if k < 2 else w.set(round(x + a + 3 * math.cos(t)), y + 1, round(z + c + 3 * math.sin(t)), "bone_block[axis=x]")
        w.cyl(x + a, z + c, 3, y, y, "deepslate")
    for i in range(70):         # 벽을 두른 밝은 종유석과 석순
        t = i * 2 * math.pi / 70; q = next((k for k in np.arange(14, 46, .5) if w.get(round(x + k * math.cos(t)), y + 5, round(z + k * math.sin(t))) != "air"), 40); px, pz = x + (q - .3) * math.cos(t), z + (q - .3) * math.sin(t)
        if abs(px - x) < 10 and pz > z: continue
        h = g.uniform(4, 9); w.tube([(px, y + 15, pz, 1.8), (px, y + 15 - h, pz, .4)], 1, "tuff", only="air")
        if i % 3 == 0: w.tube([(px, y - 1, pz, 1.6), (px, y + h * .6, pz, .4)], 1, "tuff", only="air")
        if i % 9 == 4: a, b = round(x + (q - 2) * math.cos(t)), round(z + (q - 2) * math.sin(t)); w.set(a, y + 1, b, "polished_deepslate"); w.set(a, y + 2, b, "soul_campfire")
    bl.glow(w, x - 34, y + 7, z - 30, x + 34, z + 30, 9, 10); mark(w, x, y, z, "garm", "garm"); o.point("gnipahellir", -95, y + 1, -61)


def naglfar(w, o):
    """강가에 누운 손톱배 나글파르의 선체. 짓다 만 늑재가 드러났다. 곁에 청록 불 제단 하나."""
    s = bl.ship(47, 13, "pale_oak", mast=0, shields=False); q = Struct(); g = bl.rng(7)
    for (a, b, c), v in s.d.items():
        if v == "spruce_planks": v = "stripped_pale_oak_wood"
        if a > 1 and b > 0 and c % 4 and c > -14 and abs(c) < 18: continue       # 물 쪽은 늑재만
        q.set(a, b, c, v)
    x, z = 62, -16; X, Z = o.X, o.Z; y = 66; m = np.hypot((X - x) / 1.7, Z - z) < 17
    j, i = np.nonzero(m)
    for a, b in zip(i - w.half, j - w.half):
        h = int(np.clip(w.g(a, b), y - 3, y + 1)) if w.g(a, b) > W else w.g(a, b)
        if h < w.g(a, b): w.box(a, h + 1, b, a, w.g(a, b) + 1, b, "air"); w.set(a, h, b, "gravel"); w.H[b + w.half, a + w.half] = h
    q.place(w, x + o.ox, y + 1, z + o.oz, 1)
    for i in range(-3, 4): o.line((x + i * 5, y - 4, z + 7), (x + i * 5, y + 3, z + 6), WOOD)
    ax, az = 38, 0; ay = o.g(ax, az); altar(w, ax + o.ox, ay, az + o.oz, "tuff_bricks", "polished_deepslate", "tuff_brick_stairs", "soul_campfire"); o.point("naglfar", ax, ay + 1, az + 4)


def landing(w, o):
    """히든: 강 하류의 배터. 모래톱에 빈 배 한 척. 발자국은 물가에서 끝난다."""
    X, Z = o.X, o.Z; x, z = HIDE; m = (np.hypot((X - x) / 1.7, Z - z) + w.noise(18, 3, 3) * 2 < 19) & (w.H >= W); w.paint(m, "sand"); w.paint(m & (w.H < W + 1), "gravel")
    s = bl.ship(17, 5, "dark_oak", mast=0, shields=False); y = o.g(x + 4, z - 6); s.place(w, x + 4 + o.ox, y + 1, z - 7 + o.oz, 1); o.set(x + 4, y + 3, z - 7, "soul_lantern")
    pts = [(x - 14, z + 9), (x - 8, z + 6), (x - 2, z + 4), (x + 5, z + 2), (x + 13, z - 1), (x + 18, z - 5), (x + 21, z - 10)]; c = curve(pts, 3)
    for i, a in enumerate(c):
        for k in range(3):      # 여러 사람의 발자국
            px, pz = round(a[0] + (k - 1) * 1.6 + i % 2), round(a[1] + (k - 1) * 1.4); g = o.g(px, pz)
            if g > W and o.get(px, g, pz) == "sand": o.set(px, g, pz, "soul_sand" if k != 1 else "light_gray_concrete_powder")
    for a, c_ in ((-10, 12), (12, 8)): y = o.g(x + a, z + c_); o.box(x + a, y + 1, z + c_, x + a, y + 4, z + c_, WOOD); o.set(x + a, y + 5, z + c_, "soul_lantern")
    o.point("last_landing", x, o.g(x, z + 3) + 1, z + 3)


def dress(w, o, p, road, rv, s0):
    X, Z = o.X, o.Z; s = slope(w.H); edge = np.maximum(np.abs(w.X), np.abs(w.Z)) < 370
    near = np.minimum.reduce([road, rv - 14, np.maximum(np.abs(X) - 82, np.abs(Z + 226) - 112), np.maximum(np.abs(X) - 38, np.abs(Z + 82) - 28), o.dist(0, 0) - 22, np.maximum(np.abs(X) - 14, np.abs(Z + 38) - 24), np.hypot((X - 62) / 1.7, Z + 16) - 20, np.hypot((X - HIDE[0]) / 1.7, Z - HIDE[1]) - 20, o.dist(38, 0) - 6, np.maximum(np.abs(X - GARM[0]) - 14, np.abs(Z + 50) - 12)])
    ok = (near > 3) & (s < 1.2) & edge & (w.H > W + 1)
    bl.sprinkle(w, [bl.dead_tree(i, 10 + i % 4 * 3, "dark_oak_wood", i % 2 == 0) for i in range(8)], w.scatter(ok & (w.H < 130) & (o.dist(6, -14) > 44) & (np.maximum(np.abs(X - GARM[0]), np.abs(Z + 46)) > 26) & (o.dist(-60, -48) > 16), 19, 1), 1)
    bl.sprinkle(w, [bl.rock(i, 1.8 + i % 3, "andesite") for i in range(5)], w.scatter(ok & (w.H < 100), 26, 2), 2, sink=1)
    for x, z in w.scatter(ok & (w.H < 112), 46, 3): y = w.g(x, z); w.box(x - 1, y - 2, z - 1, x + 1, y + 1, z + 1, "tuff_bricks"); w.set(x, y + 2, z, "soul_campfire")
    for x, z in w.scatter((rv < 16) & (w.H > W + 1) & (np.abs(X) > 16) & edge & (np.hypot(X - HIDE[0], Z - HIDE[1]) > 40) & (np.hypot((X - 62) / 1.7, Z + 16) > 20), 14, 4): y = w.g(x, z); w.box(x - 1, y - 2, z - 1, x + 1, y + 1, z + 1, "tuff_bricks"); w.set(x, y + 2, z, "soul_campfire")
    lamp = Struct(); lamp.box(0, 0, 0, 0, 2, 0, "polished_deepslate_wall"); lamp.set(0, 3, 0, "soul_lantern")
    c = curve([o.p(*q) for q in [(-20, -61), (-44, -52), (-68, -42), (-84, -42)]]); lamps(w, c, lamp, 16, 4.4); c = curve([o.p(*q) for q in [(20, 7), (34, 8), (70, 0), (104, 12), (140, 32)]]); lamps(w, c, lamp, 34, 4)
    for a in (-1, 1): [o.place(lamp, a * 14, o.g(a * 14, z), z) for z in (-101,)]
    # 붉은 풀: 무리를 지어 난다
    w.rescan(); n = w.noise(9, 2, 41); m = (near > 1.5) & (w.H > W + 1) & (s < 1.6) & (n > .34) & (w.H < 130); r = np.random.default_rng(4).random(m.shape) < .55; w.paint(m & r, "soul_soil", ["tuff", "andesite"]); w.grow(m & r, 1.0, "crimson_roots", ["soul_soil"])


SHOTS = [
    ("00_bird", (120, 210, 260), (10, 60, 60), {}), ("01_bridge", (62, 96, 196), (18, 78, 106), {}), ("02_gate", (64, 100, 142), (28, 90, 84), {}), ("03_palace", (110, 150, 100), (30, 100, -40), {}),
    ("04_foyer", (22, 82, 66), (44, 80, 56), {"biome": "helheim_palace", "gain": 1.3}), ("05_hall", (30, 84, 40), (18, 82, -40), {"biome": "helheim_palace", "gain": 1.3}), ("06_stairs", (30, 88, -12), (42, 84, -50), {"biome": "helheim_palace", "gain": 1.3}), ("07_dining", (30, 98, -60), (24, 100, -150), {"biome": "helheim_hunger", "gain": 1.3}),
    ("08_table", (-14, 96, -70), (-36, 90, -120), {"biome": "helheim_hunger", "gain": 1.3}), ("09_garmgate", (-44, 86, 146), (-65, 80, 106), {}), ("10_garm", (-65, 84, 106), (-65, 78, 70), {"biome": "helheim_cave", "gain": 1.4}), ("11_naglfar", (62, 86, 190), (96, 68, 152), {}), ("12_landing", (190, 78, 212), (212, 64, 184), {}), ("13_river", (-90, 110, 210), (20, 74, 110), {}),
]
