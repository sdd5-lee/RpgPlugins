"""니다벨리르. 디자인 v7 17~24쪽. 산 위의 분지에는 암벽과 황금문만 보이고, 문 안쪽부터 땅속이다.
도시(y150)에서 갱도(100), 놀 왕국 성벽(60), 빛나는 광맥(20), 놀 왕의 왕좌(0)로 내려간다. 멈춘 용광로(92)와 파프니르의 보물굴(100)은 갱도의 옆이다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no
import halls as ha
from plan import *
from caves import *

AX, AZ, CY = -30, 80, 150               # 도착점, 도시의 바닥
CX, CZ, RX, RZ = -30, -62, 112, 84      # 도시 굴
GZ = 40                                 # 황금문의 앞
T1, T2 = 163, 177                       # 도시의 두 층
SPX, SPZ = 22, 8                        # 갱도로 내려가는 나선 비탈
FURN, FY = (20, 160), 92
KING = (-180, -85)
FAF, FA = (170, 90), 100


def build():
    w = World("nidavellir", 768, -64, 256, "nidavellir"); p = Plan("nidavellir"); X, Z = w.X, w.Z
    surface(w)
    for s in p.spots: s[4] = {"abandoned_mine": 100, "gnoll_wall": 60, "glowing_vein": 20}[s[0]]
    city(w); mine(w, p); furnace(w); gnolls(w, p); vein(w, p); throne(w); hoard(w)
    under = lambda m, a, b, name: w.set_biome(name, m, a, b)
    under(np.hypot((X - CX) / (RX * 1.25), (Z - CZ) / (RZ * 1.25)) < 1, 140, 236, "nidavellir_city"); under(w.dist(SPX, SPZ) < 22, 96, 236, "nidavellir_city")
    under(np.maximum(np.abs(X - 60) / 96, np.abs(Z - 85) / 112) < 1, 80, 138, "nidavellir_mine"); under(np.maximum(np.abs(X - 170) / 44, np.abs(Z - 90) / 42) < 1, 90, 140, "nidavellir_fafnir")
    under(np.maximum(np.abs(X - 75) / 90, np.abs(Z + 55) / 90) < 1, 44, 96, "nidavellir_gnoll"); under(np.maximum(np.abs(X + 62) / 92, np.abs(Z + 90) / 90) < 1, 8, 64, "nidavellir_vein"); under(np.maximum(np.abs(X + 180) / 48, np.abs(Z + 80) / 50) < 1, -16, 40, "nidavellir_gnoll")
    p.finish(w, dict(abandoned_mine=92, gnoll_wall=54, glowing_vein=12), dict(abandoned_mine=136, gnoll_wall=92, glowing_vein=54))
    w.points.update(arrival=(AX, CY + 1, AZ, 180), portal_midgard=(AX, CY + 1, 103), underground_city=(CX, CY + 1, -24), smith_street=(CX, CY + 1, -68), dwarf_door=(AX, CY + 1, 46))
    return w


# ---------------------------------------------------------------- 땅 위

def surface(w):
    X, Z = w.X, w.Z; n1, n2 = w.noise(110, 4, 1), w.noise(38, 4, 2); ridge = w.noise(80, 5, 7, ridged=True)
    d = np.hypot((X - AX) / 82, (Z - 104) / 62) + n2 * .10
    H = 218 + n1 * 14 + ridge * 26 + n2 * 4
    H = np.minimum(H, 246); H = lerp(np.float32(150) + np.maximum(0, n2) * 3 * smooth(.45, .8, d), H, smooth(.86, 1.5, d) ** .8)
    H = np.maximum(H, lerp(np.float32(0), 226 + n2 * 6, 1 - smooth(1.05, 1.35, np.hypot((X - CX) / RX, (Z - CZ + 10) / (RZ - 6)))))
    H = flat_box(w, H, AX - 26, GZ - 2, AX + 26, 112, CY, 10)
    s = slope(H)
    top = layers(w, H, [(s > 1.05, "stone"), ((H > 184 + n2 * 9) & (s < 2.2), "snow_block")], "grass_block")
    sub = np.where(s > .95, B("stone"), B("dirt")).astype(np.uint16)
    keep = np.maximum(np.abs(X - AX) - 27, np.abs(Z - 76) - 37)
    w.terrain(H, top, sub, Mix("stone", 1), 3, 5 * smooth(.9, 2, s) * smooth(2, 9, keep))
    v = w.b[:112]; j = w.noise(60, 4, 3) * 9      # 아래는 심층암
    for k in range(112): q = v[k]; q[(q == B("stone")) & (k - 64 < 34 + j)] = B("deepslate")
    w.b[0] = B("bedrock"); shade_rock(w, "stone", "andesite", "calcite", 146, 256); shade_rock(w, "stone", "andesite", None, 40, 146, 5, 19); shade_rock(w, "deepslate", "tuff", None, -60, 60, 9, 17)
    w.rescan(); y = CY
    # 문 앞 10칸은 응회암 벽돌에 심층암 한 줄, 그 앞은 도착하는 길
    gate(w)
    r = curve([(AX, 50), (AX + 2, 66), (AX, 80), (AX - 1, 96), (AX, 108)]); dr = w.path_dist(r)[0]; pave(w, dr, 3.2, "tuff_bricks", "polished_deepslate", ["grass_block", "stone", "dirt"])
    near = (np.abs(X - AX) <= 14) & (Z >= GZ + 1) & (Z <= GZ + 11); w.paint(near, "tuff_bricks"); w.paint(near & ((np.abs(X - AX) == 13) | (Z == GZ + 10)), "polished_deepslate")
    k = np.abs(X - AX) + np.abs(Z - GZ - 5); w.paint(near & (k == 4), "gold_block")
    w.paint(w.dist(AX, AZ) < 7, "tuff_bricks"); w.paint(np.abs(w.dist(AX, AZ) - 6.6) < .6, "polished_deepslate")
    bl.portal(2, "polished_deepslate", "lime_stained_glass", "ochre_froglight", ("미드가르드",)).place(w, AX, y, 103, 2)
    lamp = Struct(); lamp.box(0, 0, 0, 0, 2, 0, "polished_deepslate_wall"); lamp.set(0, 3, 0, "lantern")
    lamps(w, r, lamp, 18, 5.4)
    s = slope(w.H); ok = (dr > 9) & (s < .9) & (keep > -20) & (w.H < 176) & (np.maximum(np.abs(X - AX) - 24, Z - GZ - 34) > 0) & (Z > GZ + 4)
    bl.sprinkle(w, [no.fir(i, 9 + i * 2, 3 + i * .3) for i in range(5)], w.scatter(ok, 11, 2), 2)
    bl.sprinkle(w, [no.fir(10 + i, 10 + i * 2, 3 + i * .2, snow=True) for i in range(4)], w.scatter((s < 1) & (w.H >= 176) & (w.H < 216) & (d < 2.2), 13, 3), 3)
    for i, (x, z) in enumerate(w.scatter(ok, 21, 4)): no.stone_pile(w, x, z, 1.8 + i % 3 * .8, i, "stone")
    w.grow((s < 1) & (d < 1.3), .22, Mix("short_grass", 8, "allium", 1.2, "fern", 1.5, "azure_bluet", .6), ["grass_block"])


def gate(w):
    """드워프 황금문. 너비 53칸, 깊이 21칸, 높이 32칸. 앞이 남쪽이다."""
    s = Struct(); D, L, G, P = "deepslate_bricks", "tuff_bricks", "gold_block", "polished_deepslate"
    top = lambda a: 31 - a // 4 if a < 9 else 28 if a < 17 else 24 if a < 20 else 20 if a < 23 else 0
    for x in range(-22, 23):
        a = abs(x); s.box(x, -6, -20, x, top(a), -6 if a < 17 else -7, D); s.box(x, top(a), -20, x, top(a), -6 if a < 17 else -7, P)
    for sg in (-1, 1):                      # 바깥으로 벌어지는 버팀벽
        for i, a in enumerate((18, 21)):
            for q in range(4): s.box(sg * a, -4, -6 + q, sg * a, 17 - i * 3 - q * 4, -6 + q, P)
        for q, a in ((0, 20), (0, 17)): s.box(sg * a, 9, -6, sg * a, 15 if a > 18 else 21, -6, "ochre_froglight") if a > 18 else None
    arch = lambda a: 11.4 + math.sqrt(max(0, 50 - a * a)) * .62
    for x in range(-12, 13):                # 문틀: 응회암 벽돌, 심층암, 금의 세 겹
        a = abs(x)
        for yy in range(0, 27):
            e = max(a - 7, 0) if yy < 12 else math.hypot(a, (yy - 11.4) / .66) - 7.4
            if e <= .5: s.box(x, yy, -20, x, yy, -4, "air") if yy else None
            elif e <= 1.5: s.box(x, yy, -8, x, yy, -4, G)
            elif e <= 3.4: s.box(x, yy, -7, x, yy, -5, L)
            elif e <= 4.6: s.box(x, yy, -7, x, yy, -4, P)
    for x in range(-7, 8): s.box(x, 0, -20, x, 0, -4, L if abs(x) < 7 else P)
    # 문짝: 짙은 참나무에 금 테두리와 겹친 화살촉. 오른쪽 짝은 안으로 열려 있다
    def leaf(u, yy):
        if u in (0, 6) or yy in (1, 2, 6): return G
        if yy in (3, 5) or u in (1, 5) and yy < 7: return "stripped_dark_oak_log"
        k = yy - (4 - abs(u - 3)) if u != 3 else yy - 4
        return G if k in (6, 10) else "dark_oak_planks"
    for u in range(7):
        for yy in range(1, 17):
            if yy <= arch(7 - u): s.set(-7 + u, yy, -6, leaf(u, yy)); s.set(-7 + u, yy, -7, "dark_oak_planks")
    for u in range(3):
        for yy in range(1, 17):
            if yy <= arch(7 - u): s.set(7 - u, yy, -6, leaf(u, yy))
    for q in range(4):
        for yy in range(1, 15): s.set(5, yy, -7 - q, leaf(q + 3, yy))
    # 문 위의 망치. 머리와 자루가 금이다
    s.box(-4, 23, -4, 4, 26, -4, G); s.box(-3, 24, -3, 3, 25, -3, G); s.box(-1, 18, -4, 1, 22, -4, G); s.box(-5, 24, -4, -5, 25, -4, "raw_gold_block"); s.box(5, 24, -4, 5, 25, -4, "raw_gold_block")
    for sg in (-1, 1):                      # 망치에서 뻗은 금띠
        for i in range(9): s.box(sg * (6 + i), 25 - i // 2, -5, sg * (6 + i), 26 - i // 2, -5, G)
        s.box(sg * 8, 28, -6, sg * 14, 28, -6, G); s.box(sg * 14, 26, -6, sg * 14, 28, -6, G)
        c = sg * 14                         # 기둥탑과 집게 문양
        s.box(c - 2, -4, -6, c + 2, 26, -3, P); s.box(c - 3, 26, -7, c + 3, 27, -2, D); s.box(c - 2, 28, -6, c + 2, 29, -3, G); s.box(c - 1, 30, -5, c + 1, 30, -4, G); s.set(c, 31, -4, "lantern"); s.set(c, 31, -5, "lantern")
        for yy, xs in ((24, (-1, 1)), (23, (-1, 1)), (22, (-1, 1)), (21, (0,)), (20, (-1, 1)), (19, (-1, 1)), (18, (-1, 1)), (17, (0,)), (16, (0,)), (15, (0,)), (14, (0,))):
            for q in xs: s.set(c + q, yy, -2, G); s.set(c + q, yy, -3, G)
        # 양옆의 화로 처마. 산화 구리는 여기에만 쓴다
        x0, x1 = c + (0 if sg > 0 else -7), c + (7 if sg > 0 else 0); x0, x1 = (sg * 11, sg * 20) if sg > 0 else (sg * 20, sg * 11); m = (x0 + x1) // 2
        s.box(x0, -4, -3, x1, 2, 0, L); s.box(x0, 3, -3, x1, 8, 0, "air"); s.box(x0, 3, -3, x1, 9, -3, D)
        for a in (x0, x1): s.box(a, 3, 0, a, 8, 0, "dark_oak_log"); s.set(a, 6, 1, "lantern[hanging=true]"); s.set(a, 7, 1, "dark_oak_log[axis=z]")
        s.box(x0, 8, 0, x1, 8, 0, "stripped_dark_oak_log[axis=x]")
        for i in range(6): s.box(x0 - 1 + i, 9 + i, -3, x1 + 1 - i, 9 + i, 1, "waxed_oxidized_cut_copper"); s.set(x0 - 1 + i, 9 + i, 2, "waxed_oxidized_cut_copper"); s.set(x1 + 1 - i, 9 + i, 2, "waxed_oxidized_cut_copper"); s.set(x0 + i, 9 + i, 2, "waxed_oxidized_cut_copper"); s.set(x1 - i, 9 + i, 2, "waxed_oxidized_cut_copper")
        s.box(m - 1, 1, 0, m + 2, 4, 1, L); s.box(m, 4, 0, m + 1, 4, 1, "campfire"); s.box(m, 2, 2, m + 1, 2, 2, G)
        for a in (m - 3, m + 4): ha.banner(s, a, 7, -2, 4, "blue_wool", "yellow_wool", "dark_oak_log", 0)
        # 낮은 담
        o = sg * 22; s.box(sg * 21, -4, -4, sg * 26, 7, -2, D); s.box(sg * 21, 6, -4, sg * 26, 6, -2, G); s.box(sg * 24, -4, -5, sg * 26, 9, 0, P); s.box(sg * 25, 2, 1, sg * 25, 7, 1, G); s.set(sg * 25, 10, -2, "lantern")
    s.place(w, AX, CY, GZ)
    w.box(AX - 7, CY + 1, 8, AX + 7, CY + 14, GZ - 20, "air")


# ---------------------------------------------------------------- 도시

def home(seed, W=11, L=12, h=5, wall="tuff_bricks", roof="deepslate_tiles", lit="ochre_froglight", inside="home"):
    s, top = ha.longhall(W, L, h, wall, "polished_deepslate", "polished_deepslate", roof, "deepslate_tile_stairs", "waxed_cut_copper", "polished_tuff", "deepslate_bricks", up=1, step=5, eave=1, over=1, ridge_cap="gold_block", base_h=0)
    R = W // 2; s.box(-1, 1, 0, 1, 3, 0, "air"); s.box(-2, 1, 0, -2, 4, 0, "polished_deepslate"); s.box(2, 1, 0, 2, 4, 0, "polished_deepslate"); s.box(-2, 4, 0, 2, 4, 0, "gold_block")
    for x in (-R + 2, R - 2) if W < 13 else (-R + 2, -R + 3, R - 3, R - 2): s.box(x, 2, 0, x, 3, 0, lit)
    s.box(-1, h + 2, 0, -1, h + 2, 0, lit); s.box(1, h + 2, 0, 1, h + 2, 0, lit)
    for z in range(-3, -L + 2, -5):
        for x in (-R, R): s.box(x, 2, z, x, 3, z, lit)
    s.set(0, h, -L // 2, "lantern[hanging=true]"); s.box(-R + 1, h + 1, -L // 2, R - 1, h + 1, -L // 2, "stripped_dark_oak_log[axis=x]")
    b = 2 - L; g = bl.rng(seed)
    goods = dict(home=("red_bed[facing=south,part=head]", "chest[facing=south]", "crafting_table", "bookshelf"), smith=("blast_furnace[lit=true,facing=south]", "anvil[facing=east]", "smithing_table", "grindstone[face=floor]"), gem=("amethyst_block", "diamond_block", "emerald_block", "lapis_block"), cup=("barrel[facing=up]", "brewing_stand", "barrel[facing=south]", "smoker[lit=true,facing=south]"))[inside]
    for i, x in enumerate((-R + 1, -R + 2, R - 2, R - 1)):
        if inside == "home" and i == 0: s.set(x, 1, b, "red_bed[facing=north,part=head]"); s.set(x, 1, b + 1, "red_bed[facing=north,part=foot]"); continue
        s.set(x, 1, b, goods[i] if inside != "home" else goods[i]); s.set(x, 1, b + 4, goods[(i + 1) % 4] if inside not in ("home",) else "decorated_pot") if i in (0, 3) else None
    if inside == "cup":
        for x in (-2, 2): s.set(x, 1, -5, "dark_oak_fence"); s.set(x, 2, -5, "brown_carpet"); s.set(x, 1, -6, "dark_oak_stairs[facing=south]")
    return s


ICONS = dict(smith=["..#..", ".###.", ".###.", "#####", "#####"], gem=[".###.", "#####", "#####", ".###.", "..#.."], cup=["####.", "#####", "####.", "####.", ".##.."])


def icon(w, x, y, z, kind, axis="x"):
    """거리 이름을 대신하는 간판. 화로, 보석, 잔."""
    col = dict(smith="orange_concrete", gem="light_blue_concrete", cup="yellow_concrete")[kind]
    for r, row in enumerate(ICONS[kind]):
        for q in range(-1, 6):
            c = col if 0 <= q < 5 and row[q] == "#" else "black_concrete"
            a = q - 2; w.set(x + (a if axis == "x" else 0), y + 4 - r, z + (0 if axis == "x" else a), c)
    for a in range(-3, 4):
        for yy in (y - 1, y + 5): w.set(x + (a if axis == "x" else 0), yy, z + (0 if axis == "x" else a), "gold_block")


def street_arch(w, x, z, kind, axis="x", half=5):
    y = CY
    for sg in (-1, 1):
        a, c = (x + sg * half, z) if axis == "x" else (x, z + sg * half); w.box(a, y + 1, c, a, y + 11, c, "polished_deepslate"); w.set(a, y + 1, c, "gold_block"); w.set(a, y + 12, c, "lantern")
    if axis == "x": w.box(x - half, y + 11, z, x + half, y + 11, z, "polished_deepslate")
    else: w.box(x, y + 11, z - half, x, y + 11, z + half, "polished_deepslate")
    icon(w, x, y + 6, z, kind, axis)


def city(w):
    X, Z = w.X, w.Z; y = CY; a, c = (X - CX) / RX, (Z - CZ) / RZ; D = np.hypot(a, c); n = w.noise(22, 3, 21) * .035
    th = np.arctan2(a, c); south = np.abs(th) < .78; E = D + n
    m = np.where(south, E < .97, E < 1.12)
    F = np.where(south | (D < .72), y, np.where(D < .97, T1, T2)).astype(np.float32)
    C = 152 + 54 * np.clip(1 - (E / 1.14) ** 2, 0, 1) ** .34
    C = np.where(south, np.minimum(C, 154 + 50 * np.clip(1 - (E / 1.0) ** 2, 0, 1) ** .42), C)
    w.box(CX - 116, y - 8, CZ - 92, CX + 116, y, CZ + 84, "tuff", only=["stone", "andesite", "deepslate"])
    hollow(w, m, F, C)
    # 층의 앞면: 기둥 사이의 아치. 안쪽에 불을 켠 벽감이 있다
    t = np.linspace(-math.pi, math.pi, 2001); L = np.concatenate([[0], np.cumsum(np.hypot(np.diff(np.sin(t) * RX), np.diff(np.cos(t) * RZ)))]) * .8
    arc = np.interp(th.ravel(), t, L).reshape(th.shape); u = np.abs(arc % 11 - 5.5); r0 = np.hypot(X - CX, Z - CZ)
    for lo, hi, at in ((y, T1, .72), (T1, T2, .97)):
        rim_ = r0 / np.maximum(D, .01) * at; back = r0 - rim_; band = ~south & (back >= 0) & (back < 7)
        for yy in range(lo + 1, hi + 1):
            v = w.b[yy - w.ymin]; on = band & (v != 0) & (yy <= F); v[on & (back < 1.6)] = B("tuff_bricks"); v[on & (back < 1.6) & (u > 4.4)] = B("polished_deepslate")
            if yy == hi: v[on] = B("polished_tuff"); v[on & (back < 1.6)] = B("polished_deepslate")
            if yy == hi - 1: v[on & (back < 1.6)] = B("waxed_cut_copper"); continue
            hh = lo + 4.5 + np.sqrt(np.maximum(0, 16 - u * u)) * 1.1; hole = on & (u < 4) & (yy <= hh)
            if yy < hi - 1: v[hole & (back < 4.5)] = 0; v[hole & (back >= 4.5) & (back < 5.6)] = B("ochre_froglight") if yy == lo + 3 else B("deepslate_bricks")
    w.H[m] = F[m]
    edge = ~south & m & (((D >= .72) & (r0 - r0 / np.maximum(D, .01) * .72 < 1.0)) | ((D >= .97) & (r0 - r0 / np.maximum(D, .01) * .97 < 1.0)))
    j, i = np.nonzero(edge); w.b[F[j, i].astype(int) + 1 - w.ymin, j, i] = B("polished_deepslate_wall")
    st, _ = Struct(), 0
    for (x, z, k, h, base) in ((CX - round(.72 * RX) - 1, CZ, 3, 13, y), (CX + round(.72 * RX) + 1, CZ, 1, 13, y), (CX - 34, CZ - round(RZ * .97 * math.cos(math.asin(34 / RX / .97))) - 1, 0, 14, T1)):
        st = Struct(); st.box(-3, h + 1, -1, 3, h + 4, 3, "air"); ha.stairs(st, -3, 3, 1, h, 0, "deepslate_tile_stairs", "polished_deepslate"); 
        for q in range(h):
            for v in range(1, h - q): st.box(-3, 1 if h - q > 1 else 0, 1 + q, 3, h - q - 1, 1 + q, "tuff_bricks") if h - q > 1 else None
        st.place(w, x, base, z, k)
    # 길과 광장
    main = np.abs(X - CX) < 5; w.paint(m & (F == y) & (D < .97), "tuff")
    cross = (np.abs(Z + 40) < 4) & (np.abs(X - CX) < 74)
    for q, e in ((main & (Z > -88) & (Z < 21), np.abs(np.abs(X - CX) - 4) < .6), (cross, np.abs(np.abs(Z + 40) - 3) < .6)): w.paint(q & (F == y), "polished_deepslate"); w.paint(q & e & (F == y), "tuff_bricks")
    dp = w.dist(CX, -40); w.paint(dp < 16, "tuff_bricks"); w.paint(np.abs(dp - 15.4) < .6, "polished_deepslate"); w.paint(np.abs(dp - 9) < .6, "gold_block")
    bl.statue(26, "polished_tuff", "polished_deepslate", "hammer").place(w, CX, y, -40, 0)
    # 집과 가게
    P = [(-39, 6, 3, "cup"), (-21, 6, 1, "gem"), (-39, -11, 3, "cup"), (-21, -11, 1, "gem"), (-39, -66, 3, "smith"), (-21, -66, 1, "smith"), (-62, -46, 0, "cup"), (-62, -34, 2, "cup"), (-79, -46, 0, "home"), (-79, -34, 2, "home"), (2, -46, 0, "gem"), (2, -34, 2, "gem"), (19, -46, 0, "home"), (19, -34, 2, "home")]
    for i, (x, z, k, kind) in enumerate(P): home(i, 11, 13, 5, ("tuff_bricks", "deepslate_bricks")[i % 2], inside=kind).place(w, x, y, z, k)
    street_arch(w, CX, -60, "smith"); street_arch(w, CX - 20, -40, "cup", "z"); street_arch(w, CX + 20, -40, "gem", "z")
    big = [home(40 + i, 11, 11, 5 + i % 2 * 2, ("tuff_bricks", "deepslate_bricks")[i % 2]) for i in range(4)]; small = [home(50 + i, 9, 7, 5 + i % 2, ("deepslate_bricks", "tuff_bricks")[i % 2]) for i in range(4)]
    fallx, fallz = CX + 57, CZ - 43
    for kinds, at, yy, gap in ((big, .845, T1, 17.5), (small, 1.045, T2, 13)):
        s = -1e9
        for q in np.arange(.92, 2 * math.pi - .92, .01):
            x, z = CX + RX * at * math.sin(q), CZ + RZ * at * math.cos(q); arc_ = np.interp((q + math.pi) % (2 * math.pi) - math.pi, t, L) / .8 * at + (L[-1] / .8 * at if q > math.pi else 0)
            if arc_ - s < gap or math.hypot(x - fallx, z - fallz) < 17 or abs(z - CZ) < 11 or yy == T1 and abs(x - CX + 34) < 11 and z < CZ or yy == T2 and abs(x - CX + 34) < 8 and z < CZ: continue
            s = arc_; k = (3 if x < CX else 1) if abs(math.sin(q)) * RZ > abs(math.cos(q)) * RX * .9 else (0 if z < CZ else 2)
            fx, fz = {0: (0, 5), 1: (-5, 0), 2: (0, -5), 3: (5, 0)}[k] if yy == T1 else {0: (0, 3), 1: (-3, 0), 2: (0, -3), 3: (3, 0)}[k]
            kinds[int(q * 10) % 4].place(w, round(x) + fx, yy, round(z) + fz, k)
    # 두 물줄기: 북동쪽의 폭포, 북서쪽의 쇳물
    top = ceiling(w, fallx, fallz, T2 + 6); w.cyl(fallx, fallz, 9, y + 1, T2 + 8, "air"); w.cyl(fallx, fallz, 9, y - 2, y, "tuff_bricks"); w.cyl(fallx, fallz, 9.3, y + 1, y + 1, "polished_deepslate", inner=8); w.cyl(fallx, fallz, 8, y - 1, y, "water")
    w.box(fallx - 3, y + 1, fallz - 1, fallx + 3, top, fallz, "water[level=8]"); w.box(fallx - 4, top - 2, fallz - 2, fallx + 4, top + 2, fallz + 1, "stone"); w.box(fallx - 3, top - 2, fallz - 1, fallx + 3, top - 1, fallz, "water")
    for yy in (T1, T2): w.cyl(fallx, fallz, 10.4, yy, yy, "polished_deepslate", inner=9, only="solid"); w.cyl(fallx, fallz, 10.4, yy + 1, yy + 1, "polished_deepslate_wall", inner=9.4, only="air")
    sindri(w)
    # 갱도로 내려가는 나선 비탈
    w.box(-6, y + 1, SPZ - 3, SPX - 8, y + 7, SPZ + 3, "air"); w.box(-6, y, SPZ - 3, SPX - 14, y, SPZ + 3, "polished_deepslate"); w.box(-25, y, SPZ - 13, -6, y, SPZ - 13, "tuff")
    spiral(w, SPX, SPZ, y, 100, 9.5, 16, 1.25, math.pi, "tuff_bricks", "tuff_brick_slab", "polished_deepslate_wall", "deepslate_bricks", -1)
    m2 = w.dist(SPX, SPZ) <= 16.3; w.b[y + 1 - w.ymin:y + 12 - w.ymin, m2] = 0
    for q in range(12): w.b[y + 12 + q - w.ymin][w.dist(SPX, SPZ) <= 16.3 - q * 1.4] = 0
    for q in range(5):          # 벽등
        for i in range(8): an = i * .785 + q * .4; px, pz = round(SPX + 17 * math.cos(an)), round(SPZ + 17 * math.sin(an)); w.set(px, 106 + q * 9, pz, "ochre_froglight")
    w.box(SPX, 112, SPZ, SPX, y + 22, SPZ, "iron_chain"); w.box(SPX - 3, 110, SPZ - 3, SPX + 3, 110, SPZ + 3, "dark_oak_planks"); w.box(SPX - 1, 111, SPZ - 1, SPX + 1, 111, SPZ + 1, "raw_iron_block")
    for yy in (y + 8, y + 24, y + 42): bl.glow(w, CX - 118, yy, CZ - 92, CX + 118, CZ + 80, 11, 13, lambda q, r: D[r + w.half, q + w.half] < 1.1)
    street = Struct(); street.box(0, 1, 0, 0, 3, 0, "polished_deepslate_wall"); street.set(0, 4, 0, "lantern")
    for z in (14, -2, -19): [street.place(w, CX + e, y, z, 0, "air") for e in (-6, 6)]
    for x in (-54, -71, 11, 28): street.place(w, CX + (x + 30), y, -36, 0, "air"); street.place(w, CX + (x + 30), y, -44, 0, "air")


def sindri(w):
    """신드리와 브로크의 공방. 도시에서 누구나 들어가는 큰 대장간이다."""
    y, z = CY, -88
    s, top = ha.longhall(27, 31, 8, "deepslate_bricks", "polished_deepslate", "polished_deepslate", "deepslate_tiles", "deepslate_tile_stairs", "gold_block", "polished_tuff", "tuff_bricks", up=1, step=6, eave=1, over=2, ridge_cap="gold_block", front_open=17, base_h=0, horns=0)
    s.box(-8, 1, 0, 8, 7, 0, "air"); s.box(-9, 8, 0, 9, 8, 0, "gold_block")
    for x in (-6, 6):
        for zz in range(-6, -28, -7): s.box(x, 1, zz, x, 12, zz, "polished_deepslate"); s.set(x, 1, zz, "gold_block"); s.set(x + (1 if x < 0 else -1), 5, zz, "lantern[hanging=true]"); s.set(x + (1 if x < 0 else -1), 6, zz, "polished_deepslate")
    s.box(-4, 1, -28, 4, 16, -25, "tuff_bricks"); s.box(-3, 1, -25, 3, 5, -25, "air"); s.box(-3, 0, -27, 3, 0, -25, "magma_block"); s.box(-3, 1, -27, 3, 4, -26, "lava"); s.box(-3, 1, -25, 3, 1, -25, "iron_bars"); s.box(-4, 6, -24, 4, 6, -24, "gold_block")
    for sg in (-1, 1):
        s.box(sg * 11, 0, -26, sg * 10, 0, -3, "orange_stained_glass"); s.box(sg * 11, -1, -26, sg * 10, -1, -3, "shroomlight")
        for i, zz in enumerate((-8, -15, -22)): s.set(sg * 8, 1, zz, ("anvil[facing=north]", "smithing_table", "blast_furnace[facing=%s,lit=true]" % ("east" if sg < 0 else "west"))[i])
    s.box(-1, 1, -16, 1, 1, -14, "polished_deepslate"); s.set(0, 2, -15, "anvil[facing=east]")
    s.box(-4, 11, 1, 4, 13, 1, "gold_block"); s.box(-1, 9, 1, 1, 10, 1, "gold_block")
    s.place(w, CX, y, z)
    w.points["brokk"] = (CX - 3, y + 1, z - 12); w.points["sindri"] = (CX + 3, y + 1, z - 12)


# ---------------------------------------------------------------- 갱도

def mine(w, p):
    y = 100; X, Z = w.X, w.Z
    c = Cave(w, 60, y, 78, 74, 64, 26, "stone", 2, .10, .5, 5)
    way(w, [(SPX, SPZ + 14, y), (24, 34, y), (26, 52, y)], 5, "stone", "stone", "stone_brick_slab", 21, 1.3)
    main = curve([(24, 28), (40, 56), (46, 84), (56, 122), (84, 122), (106, 100), (112, 76), (113, 54), (112, 38)]); d = w.path_dist(main)[0]
    w.paint((d < 2.6) & (c.D < .97), "gravel"); w.paint((np.abs(d - 3) < .55) & (c.D < .97), "coarse_dirt")
    g = bl.rng(3)
    for i in range(46):         # 벽에 드러난 광맥. 한 덩이는 한 가지 광석이다
        a = i * .1366 * 2; t = 1.0; x, z = 60 + 74 * t * math.cos(a), 78 + 64 * t * math.sin(a); r = g.uniform(1.6, 3.2)
        w.ball(x, y + g.uniform(3, 14), z, r * 1.3, r, r * 1.3, ("coal_ore", "iron_ore", "copper_ore", "gold_ore")[i % 4], only="solid", rough=.4, seed=i)
    columns(w, c, (d > 9) & (p.near(w) > 14.5) & (w.dist(118, 90) > 14) & (w.dist(24, 40) > 14), 25, 6, "stone")
    frames(w, main, 5, "oak_log", "oak_planks", 15, skip=lambda a, b: p.busy(a, b, 16))
    for i, (a, b) in enumerate(zip(main[2:-2], main[3:-1])):      # 끊긴 철길
        if i % 5 == 4: continue
        for t in np.linspace(0, 1, 7):
            x, z = round(a[0] + (b[0] - a[0]) * t), round(a[1] + (b[1] - a[1]) * t)
            if abs(b[1] - a[1]) > abs(b[0] - a[0]) * 3 and w.get(x, y + 1, z) == "air": w.set(x, y + 1, z, "rail[shape=north_south]")
    # 벽 쪽의 나무 작업대와 광석 수레
    for x, z in ((2, 104), (30, 124), (122, 112), (8, 46), (70, 26)):
        if c.D[z + w.half, x + w.half] > .97 or p.busy(x, z, 15): continue
        for a in (-4, 4):
            for b in (-3, 3): w.box(x + a, y + 1, z + b, x + a, y + 11, z + b, "oak_log")
        for q in (5, 10): w.box(x - 4, y + q, z - 3, x + 4, y + q, z + 3, "oak_planks"); w.walls(x - 4, y + q + 1, z - 3, x + 4, y + q + 1, z + 3, "oak_fence")
        w.box(x, y + 1, z + 3, x, y + 9, z + 3, "oak_planks"); w.box(x, y + 1, z + 4, x, y + 11, z + 4, "ladder[facing=south]"); w.box(x, y + 11, z + 3, x, y + 12, z + 3, "air"); w.set(x + 2, y + 6, z, "lantern"); w.set(x - 2, y + 11, z, "lantern")
    for i, (x, z) in enumerate(w.scatter((c.D < .9) & (d > 6) & (p.near(w, "abandoned_mine") > 11) & (w.b[y + 1 - w.ymin] == 0), 17, 4)):
        if i % 3 == 0: no.stone_pile(w, x, z, 2, i, "raw_iron_block" if i % 2 else "coal_block")
        elif i % 3 == 1: bl.cart("oak").place(w, x, y, z, i % 4, "air")
        else: w.box(x, y + 1, z, x + 1, y + 1, z, "barrel[facing=up]"); w.set(x, y + 2, z, "lantern")
    p.floor(w, {"abandoned_mine": ("smooth_stone", "oak_planks")})
    drip(w, c, 16, 8, "dripstone_block", 9, "lantern[hanging=true]"); bl.glow(w, -14, y + 7, 14, 134, 142, 9, 11, c.inside(w)); bl.glow(w, -14, y + 17, 14, 134, 142, 14, 11, c.inside(w, .7))
    p.sign(w, "abandoned_mine", 30, 44, 8, "oak", y)
    # 막힌 벽 뒤의 좁은 틈: 파프니르의 보물굴
    w.box(118, y, 88, 140, y, 91, "cobbled_deepslate"); w.box(118, y + 1, 88, 140, y + 4, 91, "air")
    w.box(119, y + 1, 92, 122, y + 5, 95, "cobbled_deepslate"); w.box(119, y + 1, 84, 122, y + 5, 87, "cobbled_deepslate"); w.box(118, y + 5, 86, 122, y + 5, 93, "oak_log[axis=z]"); w.tube([(117, y + 1, 86, .7), (121, y + 5, 92, .7)], .7, "oak_log", only="air")
    w.set(118, y + 4, 88, "cobweb"); w.set(120, y + 4, 91, "cobweb"); w.box(126, y + 1, 85, 131, y + 4, 87, "air"); w.box(126, y, 85, 131, y, 87, "cobbled_deepslate"); w.box(126, y + 1, 84, 131, y + 4, 84, "chiseled_deepslate"); w.set(126, y + 1, 85, "candle[candles=3,lit=true]"); w.set(131, y + 1, 85, "candle[candles=2,lit=true]")
    w.set(128, y + 2, 85, "dark_oak_wall_sign[facing=south]", bl.sign_data("구덩이를", "여러 개 파라.", "피가 흘러가게", "")); w.points["hidden_writing"] = (128, y + 1, 87)


def furnace(w):
    """멈춘 용광로. 북벽의 큰 용광로 앞에 냉각 수문 셋과 봉헌대가 있다. 들어오는 곳은 남쪽이다."""
    x, z = FURN; y = FY; X, Z = w.X, w.Z
    pts = [(38, 118, 100), (6, 128, 99), (-14, 144, 96), (-14, 172, 93), (2, 188, 92), (20, 186, 92), (20, 176, 92)]; way(w, pts, 4.6, "stone", "stone", "stone_brick_slab", 22, 1.3)
    d = np.hypot(X - x, (Z - z) * .95); m = d < 20 + w.noise(16, 3, 5) * 1.5; hollow(w, m, np.full(d.shape, y, np.float32), y + 12 + 20 * np.sqrt(np.clip(1 - (d / 23) ** 2, 0, 1))); w.paint(m, "deepslate")
    w.paint(m & (d < 11.5), "polished_blackstone"); w.paint(m & (np.abs(d - 11.5) < .6), "waxed_cut_copper"); w.paint((np.abs(X - x) < 3) & (Z > z + 10) & (Z < z + 20) & m, "polished_blackstone")
    # 북벽의 용광로 몸체와 구리 관
    f = z - 17; w.cyl(x, f - 3, 10, y + 1, y + 14, "polished_blackstone_bricks", r1=8); w.cyl(x, f - 3, 8, y + 15, y + 34, "polished_blackstone_bricks", r1=5)
    for q in (y + 5, y + 14, y + 22): w.cyl(x, f - 3, 10.4 - (q - y) * .16, q, q, "waxed_cut_copper", only="solid")
    w.shape(x - 5, y + 5, f + 2, x + 5, y + 13, f + 8, lambda a, b, c: np.hypot(a - x, (b - y - 6) * .9) < 4.4, "air"); w.box(x - 4, y + 5, f + 1, x + 4, y + 5, f + 6, "magma_block"); w.box(x - 4, y + 6, f + 1, x + 4, y + 6, f + 2, "coal_block")
    for i, a in enumerate((-6, 0, 6)):       # 물길 폭 3칸, 문은 z-8
        gx, gz = x + a, z - 8
        w.box(gx - 1, y, z - 13, gx + 1, y, z - 4, "water"); w.box(gx - 1, y - 1, z - 13, gx + 1, y - 1, z - 4, "prismarine"); w.box(gx - 1, y, z - 13, gx + 1, y + 4, z - 13, "waxed_cut_copper"); w.box(gx, y + 1, z - 13, gx, y + 3, z - 13, "water")
        for sx in (-2, 2): w.box(gx + sx, y, z - 13, gx + sx, y, z - 3, "waxed_cut_copper"); w.box(gx + sx, y + 1, gz, gx + sx, y + 4, gz, "polished_blackstone")
        w.box(gx - 2, y + 5, gz, gx + 2, y + 5, gz, "waxed_cut_copper"); w.box(gx - 1, y + 3, gz, gx + 1, y + 4, gz, "iron_bars"); w.set(gx + 2, y + 2, gz + 1, "lever[face=wall,facing=south]"); w.points[f"sluice_{i + 1}"] = (gx, y + 1, gz + 2)
    altar(w, x, y, z, "polished_blackstone", "waxed_cut_copper", "polished_blackstone_stairs", "campfire")
    for i in range(6):
        a = .3 + i * .5; w.box(round(x + 17 * math.cos(a)), y + 1, round(z + 16 * math.sin(a)), round(x + 17 * math.cos(a)), y + 2, round(z + 16 * math.sin(a)), "polished_blackstone"); w.set(round(x + 17 * math.cos(a)), y + 3, round(z + 16 * math.sin(a)), "lantern")
    bl.glow(w, x - 18, y + 8, z - 18, x + 18, z + 18, 9, 11); w.points["ember_nidavellir"] = (x + 4, y + 1, z + 2)


# ---------------------------------------------------------------- 놀 왕국

def gnolls(w, p):
    y = 60; X, Z = w.X, w.Z
    pts = [(108, 40, 100), (136, 24, 95), (156, -6, 85), (152, -38, 73), (134, -44, 65), (112, -30, 60)]; way(w, pts, 5, "stone", "stone", "stone_brick_slab", 23, 1.3); frames(w, pts, 4, "oak_log", "oak_planks", 17)
    c = Cave(w, 70, y, -50, 68, 70, 28, "tuff", 4, .10, .5, 6)
    main = curve([(118, -34), (108, -36), (76, -22), (66, -30), (62, -62), (50, -72), (40, -84), (38, -112)]); d = w.path_dist(main)[0]; w.paint((d < 2.6) & (c.D < .98), "polished_tuff"); w.paint((np.abs(d - 3) < .55) & (c.D < .98), "deepslate")
    columns(w, c, (d > 9) & (p.near(w) > 14.5) & (Z > -92), 27, 7, "stone")
    # 북쪽 한 면에만 선 성벽
    z0 = -104; W, T = "deepslate_bricks", "tuff_bricks"
    for x in range(6, 138):
        if c.D[z0 + w.half, x + w.half] > 1.1: continue
        h = 17 + (2 if x % 6 < 3 else 0); w.box(x, y - 3, z0 - 3, x, y + 15, z0 + 1, W); w.box(x, y + 15, z0 - 3, x, y + 15, z0 + 1, T); w.box(x, y + 16, z0 + 1, x, y + h, z0 + 1, W); w.box(x, y - 3, z0 + 2, x, y + 2, z0 + 2, T)
        if (x - 38) % 14 == 7 and abs(x - 38) > 9:
            w.box(x - 1, y - 2, z0 + 2, x + 1, y + 13, z0 + 3, T); 
    w.box(33, y + 1, z0 - 4, 43, y + 9, z0 + 3, "air"); w.shape(33, y + 9, z0 - 4, 43, y + 13, z0 + 3, lambda a, b, e: np.hypot(a - 38, (b - y - 8) * 1.2) < 5.6, "air"); w.box(33, y, z0 - 4, 43, y, z0 + 3, "polished_tuff")
    for sg in (-1, 1): w.box(38 + sg * 8 - 2, y - 2, z0 - 3, 38 + sg * 8 + 2, y + 21, z0 + 4, W); w.box(38 + sg * 8 - 3, y + 21, z0 - 4, 38 + sg * 8 + 3, y + 22, z0 + 5, T); no.rib(w, 38 + sg * 5, y + 1, z0 + 5, 13, -sg, 0)
    for x in (59, 73, 87, 101, 115):      # 뼈 깃발
        s = Struct(); ha.banner(s, 0, 0, 0, 9, "brown_wool", "bone_block", "spruce_log", 2); s.place(w, x - 7, y + 12, z0 + 3, 0, "air")
        w.set(x, y + 14, z0 + 4, "skeleton_skull")
    g = bl.rng(5)
    for i, (x, z) in enumerate(w.scatter((c.D < .9) & (d > 7) & (p.near(w, "gnoll_wall") > 13) & (Z > z0 + 10) & (w.b[y + 1 - w.ymin] == 0), 16, 3)):
        t = i % 4
        if t == 0: bl.tent("brown", 3, 6).place(w, x, y, z, i % 4, "air")
        elif t == 1: no.stone_pile(w, x, z, 2.4, i, "raw_iron_block" if i % 8 else "raw_copper_block")
        elif t == 2: w.box(x, y + 1, z, x, y + 9, z, "stripped_spruce_log"); w.box(x - 2, y + 8, z, x + 2, y + 8, z, "bone_block[axis=x]"); w.set(x, y + 10, z, "skeleton_skull"); [w.set(x + e, y + 7, z, "lantern[hanging=true]") for e in (-2, 2)]
        else: w.set(x, y + 1, z, "campfire"); [w.set(x + a, y + 1, z + b, "spruce_log[axis=%s]" % ("z" if a else "x")) for a, b in ((2, 0), (-2, 0), (0, 2), (0, -2))]
    p.floor(w, {"gnoll_wall": ("tuff_bricks", "deepslate_bricks")})
    drip(w, c, 17, 11, "stone", 10, "lantern[hanging=true]"); bl.glow(w, 0, y + 7, -122, 140, 22, 9, 11, c.inside(w)); bl.glow(w, 0, y + 18, -122, 140, 22, 14, 11, c.inside(w, .7)); p.sign(w, "gnoll_wall", 104, -28, 4, "oak", y)


# ---------------------------------------------------------------- 빛나는 광맥

def vein(w, p):
    y = 20; X, Z = w.X, w.Z
    pts = [(38, -110, 60), (34, -132, 56), (12, -156, 46), (-18, -164, 34), (-34, -152, 26), (-30, -134, 20), (-28, -124, 20)]; way(w, pts, 5, "deepslate", "deepslate", "cobbled_deepslate_slab", 24, 1.3)
    c = Cave(w, -62, y, -88, 80, 58, 30, "deepslate", 5, .10, .5, 6)
    main = curve([(-28, -130), (-40, -112), (-38, -92), (-44, -84), (-86, -90), (-94, -84), (-98, -54), (-120, -52)]); d = w.path_dist(main)[0]; w.paint((d < 2.6) & (c.D < .98), "polished_deepslate"); w.paint((np.abs(d - 3) < .55) & (c.D < .98), "tuff")
    columns(w, c, (d > 9) & (p.near(w) > 14.5), 34, 8, "deepslate")
    # 수정은 벽과 천장에서만 튀어나온다
    g = bl.rng(7)
    for i in range(34):
        a = i * 2 * math.pi / 34 + g.uniform(-.06, .06); ux, uz = math.cos(a), math.sin(a)
        for t in np.arange(.5, 1.3, .01):
            x, z = -62 + 80 * t * ux, -88 + 58 * t * uz
            if c.D[int(z) + w.half, int(x) + w.half] > .985: break
        h = y + g.uniform(5, 20)
        if min(math.hypot(x - q[0], z - q[1]) for q in ((-30, -134), (-125, -52), (-28, -124))) < 13: h = y + 16
        for q in range(3): L = g.uniform(6, 13) * (1 if q == 0 else .6); b = a + g.uniform(-.6, .6); w.tube([(x + ux * 3, h, z + uz * 3, 2.2 if q == 0 else 1.5), (x - math.cos(b) * L * .8, h + g.uniform(1, 7), z - math.sin(b) * L * .8, .4)], 1, "amethyst_block")
        w.ball(x + ux, h - 1, z + uz, 3, 2.4, 3, "pearlescent_froglight", only=["deepslate", "tuff"]); w.set(round(x - ux * 5), int(h - 2), round(z - uz * 5), "light[level=15]")
    for i, (x, z) in enumerate(w.scatter(c.D < .8, 13, 9)):
        t = ceiling(w, x, z, y); L = min(12, t - y - 11)
        if L < 4: continue
        w.tube([(x, t + 2, z, 1.9), (x + g.uniform(-3, 3), t - L, z + g.uniform(-3, 3), .3)], 1, "amethyst_block")
        if i % 2 == 0: w.ball(x + 2, t + 1, z, 2.6, 2.4, 2.6, "pearlescent_froglight", only=["deepslate", "tuff"])
    j, i = np.nonzero((c.D > .72) & (c.D < .9) & (d > 5) & (p.near(w, "glowing_vein") > 11) & (w.noise(17, 3, 81) > .22))      # 벽 밑의 얕은 물
    for a, b in zip(i - w.half, j - w.half):
        if w.g(a, b) == y: w.set(a, y, b, "water"); w.set(a, y - 1, b, "sea_lantern" if (a * 7 + b * 3) % 13 == 0 else "calcite")
    p.floor(w, {"glowing_vein": ("tuff_bricks", "amethyst_block")})
    bl.glow(w, -146, y + 7, -150, 22, -26, 9, 13, c.inside(w)); bl.glow(w, -146, y + 20, -150, 22, -26, 12, 14, c.inside(w, .7)); p.sign(w, "glowing_vein", -36, -116, 8, "oak", y)


def throne(w):
    """놀 왕의 왕좌. 71x63칸, 천장 24칸. 응회암 벽돌 바닥, 북벽에 판 왕좌, 철창 뒤의 용암."""
    x, z = KING; y = 0; X, Z = w.X, w.Z
    way(w, [(-116, -50, 20), (-132, -40, 15), (-150, -34, 9), (-168, -36, 3), (-180, -42, 0), (-180, -54, 0)], 5, "deepslate", "deepslate", "cobbled_deepslate_slab", 25, 1.3)
    m = arena(w, x, y, z, lambda a, c: room_edge("gnoll", a, c, 8, .09, 5), "tuff_bricks", 24, 4, "deepslate"); w.H[~m] = np.minimum(w.H[~m], 300)
    w.paint(rim(m, 2), "deepslate_bricks"); r = w.dist(x, z); w.paint(m & (np.abs(r - 20.5) < .6), "deepslate_bricks")
    e = room_edge("gnoll", X - x, Z - z, 8, .09, 5); wall = (e > 1) & (np.maximum(np.abs(X - x) - 38, np.abs(Z - z) - 34) < 0)
    for q in range(0, 25): v = w.b[y + q - w.ymin]; v[wall & (e < 1.07) & (v != 0)] = B("deepslate_bricks" if q not in (6, 18) else "tuff_bricks")
    w.box(x - 5, y + 1, z + 28, x + 5, y + 8, z + 34, "air"); w.box(x - 5, y, z + 28, x + 5, y, z + 34, "deepslate_bricks")
    for sg in (-1, 1):                       # 철창 뒤의 용암
        for c in (-20, 0, 20):
            a0 = next(a for a in range(26, 40) if w.get(x + sg * a, y + 3, z + c) != "air")
            w.box(x + sg * a0, y + 1, z + c - 3, x + sg * (a0 + 3), y + 10, z + c + 3, "deepslate_bricks"); w.box(x + sg * a0, y + 2, z + c - 2, x + sg * a0, y + 9, z + c + 2, "iron_bars"); w.box(x + sg * (a0 + 1), y + 2, z + c - 2, x + sg * (a0 + 2), y + 9, z + c + 2, "lava")
    for a, c in ROOMS["gnoll"]["prop"]:      # 버팀목 넷
        w.box(x + a - 1, y + 1, z + c - 1, x + a + 1, y + 24, z + c + 1, "stripped_dark_oak_log"); w.box(x + a - 2, y, z + c - 2, x + a + 2, y, z + c + 2, "deepslate_bricks")
        for q in (4, 14): w.box(x + a - 1, y + q, z + c - 1, x + a + 1, y + q, z + c + 1, "iron_block")
        for i in range(1, 5): w.box(x + a - 1 - i, y + 20 + i, z + c, x + a + 1 + i, y + 20 + i, z + c, "stripped_dark_oak_log[axis=x]")
    for a, c in ROOMS["gnoll"]["powder"]: w.box(x + a - 1, y, z + c - 1, x + a + 1, y, z + c + 1, "coal_block"); w.set(x + a, y, z + c, "redstone_block")
    # 북벽의 왕좌
    f = z - 27; w.box(x - 11, y + 1, f - 13, x + 11, y + 22, f - 1, "deepslate"); w.shape(x - 9, y + 1, f - 11, x + 9, y + 20, f + 4, lambda a, b, c: (np.abs(a - x) <= 9) & (b <= y + 12) | (np.hypot(a - x, (b - y - 12) * 1.2) <= 9.4), "air")
    for i in range(4): w.box(x - 8 + i, y + 1 + i, f - 10, x + 8 - i, y + 1 + i, f - 1 - i * 2, "tuff_bricks"); w.box(x - 8 + i, y + 1 + i, f - 1 - i * 2, x + 8 - i, y + 1 + i, f - 1 - i * 2, "tuff_brick_stairs[facing=north]")
    w.box(x - 4, y + 5, f - 10, x + 4, y + 16, f - 9, "deepslate_bricks"); w.box(x - 4, y + 5, f - 8, x + 4, y + 7, f - 7, "deepslate_bricks"); w.box(x - 2, y + 7, f - 8, x + 2, y + 7, f - 7, "brown_wool"); w.box(x - 4, y + 8, f - 8, x - 3, y + 9, f - 7, "deepslate_bricks"); w.box(x + 3, y + 8, f - 8, x + 4, y + 9, f - 7, "deepslate_bricks"); w.box(x - 3, y + 16, f - 9, x + 3, y + 16, f - 9, "gold_block")
    for sg in (-1, 1): no.rib(w, x + sg * 6, y + 5, f - 8, 13, -sg, 0); w.set(x + sg * 8, y + 2, f - 1, "deepslate_bricks"); w.set(x + sg * 8, y + 3, f - 1, "campfire")
    for i, sg in enumerate((-1, 1)):
        s = Struct(); ha.banner(s, 0, 0, 0, 11, "brown_wool", "bone_block", "dark_oak_log", 2); s.place(w, x + sg * 15, y + 16, next(c for c in range(z - 20, z - 40, -1) if w.get(x + sg * 15, y + 9, c) != "air") + 1, 0, "air")
    bl.glow(w, x - 34, y + 9, z - 30, x + 34, z + 30, 8, 12); bl.glow(w, x - 34, y + 19, z - 30, x + 34, z + 30, 12, 11); mark(w, x, y, z, "gnoll", "gnoll"); w.points["gnoll_throne"] = (x, y + 1, z + 28)
    w.points["powder_barrels"] = (x - 9, y + 1, z + 26)


def hoard(w):
    """파프니르의 보물굴. 73x69칸. 숨는 구덩이 다섯, 북쪽의 물길. 금은 벽 쪽에만 쌓인다."""
    x, z = FAF; y = FA; X, Z = w.X, w.Z; E = lambda a, c: room_edge("fafnir", a, c, 8, .09, 4)
    m = arena(w, x, y, z, E, "cobbled_deepslate", 13, 5, "deepslate"); e = E(X - x, Z - z); hollow(w, m, np.full(e.shape, y, np.float32), y + 12 + 16 * np.sqrt(np.clip(1 - e ** 2, 0, 1)))
    w.paint(m & (w.dist(x, z) < 20.5), "deepslate_tiles")
    g = bl.rng(8); inside = [(x + a, z + c) for a, c in ROOMS["fafnir"]["pit"]] + [(x - 10, z - 28), (x + 11, z - 28), (x - 34, z)]
    for i in range(58):          # 외벽의 금 더미
        a = i * 2 * math.pi / 58; c = next((t for t in np.arange(10, 60, .5) if w.b[y + 2 - w.ymin, int(z + t * math.sin(a)) + w.half, int(x + t * math.cos(a)) + w.half] != 0), 36); r = g.uniform(3, 5.4); px, pz = x + (c + .8) * math.cos(a), z + (c + .8) * math.sin(a)
        if min(math.hypot(px - q[0], pz - q[1]) for q in inside) < r + 5: continue
        w.ball(px, y, pz, r, r * 1.2, r, "gold_block" if i % 5 else "raw_gold_block", only="air", rough=.35, seed=i)
        if i % 9 == 4: w.ball(px, y + 7, pz, 2, 3, 2, "amethyst_block", only="solid")
        if i % 7 == 3: w.set(round(x + (c - 3) * math.cos(a)), y + 1, round(z + (c - 3) * math.sin(a)), "decorated_pot")
    for a, c in ROOMS["fafnir"]["pit"]:
        px, pz = x + a, z + c; w.box(px - 3, y - 4, pz - 3, px + 3, y, pz + 3, "polished_deepslate"); w.box(px - 2, y - 2, pz - 2, px + 2, y + 1, pz + 2, "air")
        for sg, f in ((-1, "east"), (1, "west")): w.box(px + sg * 2, y - 2, pz, px + sg * 2, y, pz, f"ladder[facing={f}]")
    a, c = -10, -28; w.box(x + a - 1, y - 1, z + c - 8, x + a + 1, y - 1, z + c + 3, "deepslate"); w.box(x + a - 1, y, z + c - 6, x + a + 1, y, z + c + 3, "water"); w.box(x + a - 2, y + 1, z + c - 8, x + a + 2, y + 6, z + c - 3, "deepslate_bricks"); w.box(x + a - 1, y + 1, z + c - 6, x + a + 1, y + 5, z + c - 3, "air"); w.box(x + a - 1, y + 1, z + c - 6, x + a + 1, y + 5, z + c - 6, "water[level=8]"); w.box(x + a - 1, y + 3, z + c - 3, x + a + 1, y + 5, z + c - 3, "iron_bars")
    a = 11; w.box(x + a, y + 1, z + c, x + a, y + 5, z + c, "stripped_dark_oak_log"); w.box(x + a - 2, y + 6, z + c, x + a + 2, y + 6, z + c, "stripped_dark_oak_log[axis=x]"); w.set(x + a - 2, y + 5, z + c, "lantern[hanging=true]")
    bl.glow(w, x - 34, y + 8, z - 32, x + 34, z + 32, 8, 12); bl.glow(w, x - 26, y + 18, z - 24, x + 26, z + 24, 12, 12); mark(w, x, y, z, "fafnir", "fafnir"); w.points["fafnir_den"] = (x - 32, y + 1, z)


SHOTS = [
    ("00_top", (-30, 200, 150), (-30, 158, 30), {}), ("01_gate", (-44, 156, 74), (-28, 163, 34), {}), ("02_street", (-30, 164, 20), (-30, 158, -60), {"biome": "nidavellir_city"}), ("03_city", (-22, 190, -20), (-50, 162, -120), {"biome": "nidavellir_city"}),
    ("04_fall", (-76, 176, -20), (22, 166, -100), {"biome": "nidavellir_city"}), ("05_sindri", (-30, 157, -72), (-30, 156, -104), {"biome": "nidavellir_city"}), ("06_spiral", (14, 156, 12), (30, 120, 6), {"biome": "nidavellir_city"}),
    ("07_mine", (22, 112, 46), (80, 101, 96), {"biome": "nidavellir_mine", "gain": 1.3}), ("08_furnace", (20, 104, 178), (20, 98, 146), {"biome": "nidavellir_mine", "gain": 1.3}), ("09_gnoll", (84, 78, -14), (64, 64, -104), {"biome": "nidavellir_gnoll", "gain": 1.3}),
    ("10_vein", (-14, 36, -84), (-90, 28, -84), {"biome": "nidavellir_vein"}), ("11_king", (-180, 13, -58), (-180, 9, -120), {"biome": "nidavellir_gnoll", "gain": 1.3}), ("12_fafnir", (140, 115, 100), (184, 101, 80), {"biome": "nidavellir_fafnir", "gain": 1.3}),
]
MAP = {"cut": 157}
