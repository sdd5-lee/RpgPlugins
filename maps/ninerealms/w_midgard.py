"""미드가르드. 디자인 PDF 1~6쪽과 검토 의견을 따른다.
가운데 이그드라실과 여덟 포탈을 두른 시작마을이 있고, 북쪽 앞산, 서쪽 안개 늪, 동쪽 옛 전장이 문 바로 밖에서 시작한다.
산맥과 그 위의 성벽(미드가르드의 울타리)이 땅을 두르고, 바깥은 바다다. 남동쪽 하구만 바다로 열려 있다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl
import norse as no

SEA = 62
V = 76                       # 마을 바닥
DRAGON, DY = (0, -262), 92   # 린드부름의 골짜기 가운데와 바닥
BARROW, BY = (236, 0), 84    # 돌무덤
HIDDEN = (322, 338)          # 세계뱀이 감싼 해안
HARBOR = (176, 196)

RIVER = [(70, -240), (74, -196), (66, -160), (90, -122), (98, -82), (96, -40), (99, 0), (101, 40), (112, 82), (128, 122), (146, 158), (172, 196), (206, 226), (240, 262), (280, 300)]
STREAM = [(-152, -186), (-140, -138), (-150, -104), (-158, -70)]

# 사냥터 자리. (이름, 가운데 x, z, 바닥 높이 또는 None). 가운데에서 3칸(7x7칸) 안이 몬스터 자리이고, 그 둘레까지 비운다
SPOTS = {
    "front_hill": [(-26, -112, None), (30, -136, None), (-34, -170, None)],
    "mist_swamp": [(-128, -26, SEA + 2), (-158, 44, SEA + 2), (-196, -18, SEA + 2)],
    "old_battlefield": [(140, 24, None), (166, -54, None), (190, 46, None)],
}
ELITE = (196, -26)


def ring_path():
    """산맥 위 성벽이 지나는 선. 남동쪽 하구만 끊는다."""
    out = []
    for a in np.radians(np.arange(62, 62 + 325, 3.0)):
        c, s = math.cos(a), math.sin(a)
        k = 1 + .025 * math.sin(a * 5 + 1) + .02 * math.sin(a * 9)
        out.append((round(270 * c * k, 1), round((236 if s > 0 else 326) * s * k, 1)))
    return out


def build():
    w = World("midgard", 1024, -64, 320, "midgard")
    X, Z = w.X, w.Z
    n1, n2, n3 = w.noise(120, 4, 1), w.noise(46, 4, 2), w.noise(70, 4, 14)
    ridge = w.noise(64, 5, 3, ridged=True, warp=(w.noise(60, 2, 8) * 16, w.noise(60, 2, 9) * 16))
    D0 = w.dist(0, 0)
    # ---------------- 높이
    H = 74 + n1 * 3 + n2 * 1.6
    H = H - 3.5 * smooth(70, 120, Z)                                                 # 남쪽 숲은 조금 낮다
    hill = smooth(-88, -150, Z) * (1 - smooth(120, 190, np.abs(X)))
    H = H + hill * (3 + 12 * smooth(-110, -215, Z) + n3 * 4)
    field = 1 - smooth(62, 96, np.hypot(X - 176, (Z + 2) * .92) + n1 * 14)
    H = lerp(H, 79 + n3 * 3.5 + n2 * 2 + 3 * smooth(150, 215, X), field)
    # 산맥
    path = ring_path()
    dp, along = w.path_dist(path)
    ang = np.arctan2(Z, X)
    north, south = np.clip(-np.sin(ang), 0, 1), np.clip(np.sin(ang), 0, 1)
    crest = 122 + 14 * north - 26 * south ** 1.5 + n1 * 5
    rn = np.hypot(X / 270, Z / np.where(Z > 0, 236, 326))
    inner = np.where(rn < 1, 1.0, 0.0)
    spur = w.noise(34, 3, 23)                                                        # 안쪽으로 뻗은 산줄기와 골
    wide = np.where(rn < 1, 46 + 14 * north - 12 * south + spur * 22, 19 + n3 * 7)
    prof = 1 - smooth(4, np.maximum(wide, 16), dp)
    bumps = np.clip(ridge * .8 + .25, 0, 1.2) * smooth(6, 16, dp) * (1 - smooth(24, 58, dp)) * (24 - 10 * south) * np.where(rn < 1, 1, .35)
    H = lerp(H, crest, prof ** 1.15) + bumps * prof ** .5
    H = np.where((rn > 1) & (dp > 14), lerp(H, SEA - 16 + n3 * 4, smooth(18, 27, dp + n2 * 5)), H)
    # 하구: 산맥이 끊기고 바다로 열린다
    mouth = 1 - smooth(26, 62, w.path_dist([(150, 172), (182, 204), (232, 252), (300, 320)])[0] + n2 * 6)
    H = lerp(H, np.minimum(H, SEA + 2.4 + n2 * 1.2), mouth * smooth(150, 185, X + Z * .5 - 40))
    out = np.maximum(rn - 1, 0) * 260
    H = np.where((rn > 1) & (dp > 40), np.minimum(H, SEA - 14 + n3 * 5), H)
    # 안개 늪
    sw = 1 - smooth(50, 78, np.hypot((X + 158) * .95, (Z - 6) * .86) + n1 * 9 + n3 * 9)
    H = lerp(H, SEA - 1.0 + w.noise(16, 3, 6) * 2.6, sw)
    # 빗물이 깎은 골
    H = erode(H, 90000, 3, mask=np.clip(prof * 1.3 * inner - sw, 0, 1))
    # 산비탈의 턱: 가파른 벽과 나무가 설 만한 평지가 번갈아 나온다
    def ledges(H, k):
        q = (H - V) / 11 + n2 * .55 + n1 * .4; f = q - np.floor(q)
        return lerp(H, (np.floor(q) + smooth(.58, 1.0, f) - n2 * .55 - n1 * .4) * 11 + V, k)
    H = ledges(H, smooth(.06, .2, prof) * inner * .9 * smooth(8, 14, dp))
    # 골짜기: 산속에 숨은 남북으로 긴 터. 남쪽 산등성이가 마을에서 보이지 않게 가린다
    dv = np.hypot((X - DRAGON[0]) / 30.5, (Z - DRAGON[1]) / 38.5)
    sd = (dv - 1) * 34
    H = np.where(sd < 60, np.maximum(H, 116 + n3 * 8 + ridge * 6 - 60 * smooth(24, 60, sd)), H)
    H = lerp(np.float32(DY), H, smooth(3, 22, sd + n2 * 3))
    H = np.where((sd > 3) & (sd < 34), ledges(H, .9 * (1 - smooth(20, 34, sd))), H)
    # 강과 개울. 물 높이가 다섯 번 낮아진다
    river, stream = curve(RIVER), curve(STREAM)
    dr, ar = w.path_dist(river); ds_, as_ = w.path_dist(stream)
    LV = [(0, 80), (.20, 77), (.33, 72), (.50, 67), (.62, SEA)]
    lvl = np.full(H.shape, 80.0, np.float32)
    for a, y in LV: lvl[ar >= a] = y
    rw = 4.2 + 2.2 * smooth(.3, .62, ar) + 8 * smooth(.72, .9, ar) + n2 * .8
    up = (ar < .66)
    H = np.where(up, np.maximum(H, (lvl + 2.2 + n2) * (dr < 15)), H)
    H = lerp(H, np.minimum(H, lvl + 2 + smooth(6, 16, dr - rw) * 9), (1 - smooth(8, 20, dr - rw)) * up)
    H = lerp(H, np.minimum(H, lvl - 3.5), 1 - smooth(-1.5, 1.6, dr - rw))
    slv = np.where(as_ < .45, 73.0, np.where(as_ < .8, 68.0, SEA)).astype(np.float32)
    H = np.where((ds_ < 11) & (as_ < .9), np.maximum(H, slv + 2), H)
    H = lerp(H, np.minimum(H, slv - 2.5), 1 - smooth(.8, 3.4, ds_ + n2 * .5))
    # 마을 터: 바깥보다 다섯 칸 높은 언덕 위
    H = flat(w, H, 0, 0, 84, V, 9, k=1.0)
    H = np.where((D0 > 82) & (D0 < 118) & (Z > 40), np.minimum(H, V - 5 + n2 * .8), H)
    H = np.where(D0 < 82, V, H)
    H = flat_box(w, H, -26, 86, 26, 100, V - 5, 8)
    H = np.where((np.abs(X) < 27) & (Z > 70) & (Z < 90), V, H)
    # 길
    roads = {}
    nr = curve([(0, -80), (4, -104), (-6, -128), (8, -156), (-6, -184), (14, -202), (6, -214), (0, -224)])
    H, roads["north"] = grade(w, H, nr, 3, 8, steep=.45, ends=(V, DY))
    er = curve([(80, 0), (94, 0), (108, 0), (124, 4), (150, -10), (178, 6), (192, 0)])
    H, roads["east"] = grade(w, H, er, 3, 8, ends=(V, BY))
    wr = curve([(-80, 0), (-96, 3), (-112, 0)])
    H, roads["west"] = grade(w, H, wr, 3, 8, ends=(V, SEA + 2), steep=.5)
    so = curve([(0, 94), (0, 112), (4, 124)])
    H, roads["south"] = grade(w, H, so, 4, 8, ends=(V - 5, V - 5))
    swr = curve([(2, 118), (-40, 128), (-84, 112), (-104, 74), (-106, 36), (-100, 4)])
    H, roads["southwest"] = grade(w, H, swr, 3, 7, ends=(V - 5, V - 6))
    ser = curve([(2, 118), (44, 122), (84, 126), (112, 150), (132, 178), (146, 194)])
    H, roads["harbor"] = grade(w, H, ser, 3, 7, ends=(V - 5, SEA + 3), least=SEA + 3)
    br = curve([(84, 126), (100, 116), (117, 110), (134, 100), (150, 74), (158, 40), (150, -8)])
    H, roads["bridge"] = grade(w, H, br, 3, 7, ends=(V - 5, 80))
    H = np.where((dr < 6.5) & up, np.minimum(H, lvl - 3.5 + np.maximum(dr - rw, 0) * 2.5), H)     # 길이 메운 강을 다시 판다
    H = lerp(np.float32(DY), H, smooth(1, 6, sd + (np.abs(X) < 5) * (Z > DRAGON[1] + 30) * -8))
    # 돌무덤 터와 사냥터 자리
    H = flat(w, H, BARROW[0] - 30, 0, 14, BY, 12)
    H = np.where(H > SEA, flat(w, H, HARBOR[0] - 36, HARBOR[1] - 2, 20, SEA + 3, 9), H)
    spots = []
    for name, ps in SPOTS.items():
        for i, (x, z, y) in enumerate(ps):
            y = y or int(round(float(np.median(H[z - 4 + w.half:z + 5 + w.half, x - 4 + w.half:x + 5 + w.half]))))
            H = flat(w, H, x, z, 7.5, y, 7 if name != "mist_swamp" else 3)
            spots.append((name, i, x, z, y))
    ey = int(round(float(np.median(H[ELITE[1] - 4 + w.half:ELITE[1] + 5 + w.half, ELITE[0] - 4 + w.half:ELITE[0] + 5 + w.half]))))
    H = flat(w, H, *ELITE, 6, ey, 7)
    # 산맥 위 성벽이 지나는 자리를 고른다
    H, _ = grade(w, H, path, 4, 9, sigma=16, steep=.4)
    # 히든: 바다 위 절벽 섬. 북쪽이 높고 남쪽이 물가로 열린다
    hx, hz = HIDDEN
    dh = np.hypot(X - hx, (Z - hz) * 1.06)
    wall_ = smooth(29, 38, dh + n2 * 4) * (1 - smooth(48, 56, dh + n2 * 5)) * np.clip((hz + 14 - Z) / 30 + .1 + n2 * .3, 0, 1)
    isle = SEA + 4 + (18 + n3 * 8 + 5 * np.round(n2 * 2)) * wall_
    H = np.where(dh < 72, lerp(isle, H, smooth(39 + 13 * np.clip((hz + 20 - Z) / 40, 0, 1), 47 + 14 * np.clip((hz + 20 - Z) / 40, 0, 1), dh + n2 * 5)), H)
    # ---------------- 땅의 겉모습. 바탕은 하나, 다른 블록은 그늘과 경계에만
    s = slope(H)
    snow = np.where(prof > .1, crest - 17 + n2 * 9 - 6 * north, 400)
    dspot = np.minimum.reduce([w.dist(x, z) for _, _, x, z, _ in spots] + [w.dist(*ELITE)])
    top = layers(w, H, [
        ((sw > .02) & (s > .28), "moss_block"),
        ((sw > .45) & (H < SEA + 1.6), "moss_block"),
        ((sw > .3) & (H < SEA + .2), "mud"),
        ((H < SEA + 1.0) & (sw <= .3), "sand"),
        ((H < SEA - 1.5) & (sw <= .3), "gravel"),
        ((dr < rw + .6) & up, "gravel"),
        (s > 1.05, "stone"),
        ((H > snow) & (s < 1.9), "snow_block"),
        ((dh < 30 + n2 * 5) & (H < SEA + 6), "gravel"),
    ], "grass_block")
    sub = np.where(s > 1.05, B("stone"), np.where(H > snow, B("snow_block"), B("dirt"))).astype(np.uint16)
    near_road = np.minimum.reduce(list(roads.values()) + [D0 - 78, dspot - 8, np.maximum(sd, 0) + 4, dp - 2])
    amp = 5.0 * smooth(.8, 1.8, s) * smooth(5, 12, near_road)
    w.terrain(H, top, sub, Mix("stone", 1), 3, amp)
    w.rescan(); no.tidy_cliffs(w)
    # ---------------- 물
    for m, L in ((up & (dr < 13), lvl), (~up & (dr < 60), np.full_like(lvl, SEA)), ((ds_ < 8) & (as_ < .8), slv)):
        for y in np.unique(L[m]):
            q = m & (L == y) & (w.H < y)
            w.water(int(y), q, bottom=int(y) - 9)
    w.water(SEA, bottom=36)
    cascade(w, river, LV, 6.5); cascade(w, stream, [(0, 73), (.45, 68), (.8, SEA)], 3.2)
    for (a, c), ex, wd, yt, yb in (((68, -224), .1, 6, 118, 80), ((-150, -170), -.15, 5, 106, 73)):
        a, c = no.find_cliff(w, a, c, ex, -1, yt - 8); no.waterfall(w, a, c, 0, -1, wd, yt, yb)
    w.rescan()
    # ---------------- 생물 군계
    w.set_biome("midgard_hill", (hill > .35) | ((prof > .15) & (rn < 1)))
    w.set_biome("midgard_swamp", sw > .3)
    w.set_biome("midgard_field", field > .5)
    w.set_biome("midgard_peak", (w.H > 118) & (sd > 14))
    # ---------------- 길. 흙길 하나에 가장자리 한 줄
    for k, d in roads.items():
        if k in ("west",): continue
        lay_road(w, d, 2.4)
    for _, _, x, z, _ in spots: pass
    bl.bridge(w, (86, V, 0), (110, V, 1), 5, rise=2, pier="spruce_log", lamp="lantern")
    bl.bridge(w, (108, w.g(107, 113), 113), (128, w.g(129, 104), 104), 5, rise=2, pier="spruce_log", lamp="lantern")
    rampart(w, path)
    village(w)
    yggdrasil(w)
    front_hill(w, [q for q in spots if q[0] == "front_hill"])
    swamp(w, [q for q in spots if q[0] == "mist_swamp"], sw)
    battlefield(w, [q for q in spots if q[0] == "old_battlefield"], ey, field)
    barrow_mound(w, BARROW[0], BARROW[1])
    lindwurm(w, sd)
    south_forest(w)
    harbor(w)
    hidden(w)
    # ---------------- 숲. 바늘잎나무 밑은 그늘진 회백토
    keep = np.minimum.reduce([roads["north"] - 4, roads["south"] - 6, roads["southwest"] - 4.5, roads["harbor"] - 4.5, roads["bridge"] - 4.5, roads["east"] - 5, D0 - 88, sd - 9, dp - 6, dr - rw - 3, ds_ - 5,
                              w.dist(*BARROW) - 42, dspot - 13, w.dist(88, -52) - 8, w.dist(-58, 152) - 13, w.dist(60, 158) - 13, w.dist(HARBOR[0] - 26, HARBOR[1] - 4) - 30, w.dist(0, 96) - 34, w.dist(0, 116) - 26, w.dist(0, -96) - 15, w.dist(-98, 0) - 15, w.dist(4, 165) - 12])
    s = slope(w.H); dry = w.H > SEA
    base = (keep > 0) & dry & (s < 1.0) & (sw < .15) & (field < .25) & (dh > 60)
    dens = w.noise(44, 3, 41)
    conifer = [no.fir(i, 10 + i % 6 * 2, 3.2 + i % 3 * .5) for i in range(12)] + [no.fir(20 + i, 23 + i * 2, 4.8) for i in range(2)]
    white = [no.fir(50 + i, 8 + i, 3.0, snow=True) for i in range(6)]
    leafy = [bl.round_tree(i, 7 + i % 4, 3.6) for i in range(5)] + [bl.round_tree(30 + i, 14 + i, 5.4, blobs=7) for i in range(2)]
    low = w.H < snow - 2
    a = w.scatter(base & low & (dens > -.28) & (hill + prof + (Z > 80) > .2), np.where(dens > .15, 6.2, 8.5))
    b = w.scatter(base & ~low & (rn < 1) & (dp > 11), 8, 2)
    c = w.scatter(base & (w.H < 90) & (prof < .3) & (hill < .5) & (dens <= .1), 9, 3)
    near_tree = np.zeros(H.shape, bool)
    for x, z in a:
        i, j = x + w.half, z + w.half
        near_tree[j - 2:j + 3, i - 2:i + 3] = True
    w.paint(near_tree & (keep > -2), "podzol", ["grass_block"])
    bl.sprinkle(w, conifer, a, 1); bl.sprinkle(w, white, b, 2); bl.sprinkle(w, leafy, c, 3)
    bl.sprinkle(w, conifer, [(x, z) for x, z in w.scatter((dh > 33) & (dh < 52) & (w.dist(hx + 18, hz - 28) > 11) & (w.H > SEA + 14) & (slope(w.H) < 1.4), 6, 7)], 5)
    for i, (x, z) in enumerate(w.scatter((keep > 3) & dry & (sw < .1) & (s < .8) & (w.H < 112) & (dh > 60), 40, 6)): no.stone_pile(w, x, z, 2.2 + i % 3 * .8, i)
    # 풀과 꽃
    g = keep > -3
    w.grow(g & (field < .3) & (sw < .3), .20, Mix("short_grass", 9, "fern", 3, "tall_grass", 1), ["grass_block", "podzol"])
    w.grow(g & (field < .2) & (sw < .2) & (hill < .4) & (w.noise(26, 2, 51) > .2), .12, Mix("oxeye_daisy", 2, "azure_bluet", 3, "cornflower", 1), ["grass_block"])
    w.grow(g & (hill > .4), .015, Mix("sweet_berry_bush[age=3]", 1, "brown_mushroom", 1), ["podzol"])
    w.grow(g & (field > .3) & (dspot > 5), .12, Mix("short_grass", 12, "short_dry_grass", 2, "tall_dry_grass", .5), ["grass_block"])
    w.grow((sw > .3) & (dspot > 5), .30, Mix("short_grass", 5, "fern", 3, "tall_grass", 2, "blue_orchid", .5, "firefly_bush", .5), ["moss_block", "grass_block"])
    w.grow((sd < 1) & (dv < .74), .10, Mix("short_grass", 6, "azure_bluet", 1), ["grass_block"])
    w.grow((D0 < 78) & (D0 > 38), .10, Mix("short_grass", 6, "oxeye_daisy", 1, "azure_bluet", 1), ["grass_block"])
    w.grow(dh < 60, .16, Mix("short_grass", 6, "fern", 1), ["grass_block"])
    # ---------------- 좌표
    def area(name, pad):
        q = [(x, z) for n, _, x, z, _ in spots if n == name] + ([ELITE] if name == "old_battlefield" else [])
        x0, x1 = min(p[0] for p in q) - pad, max(p[0] for p in q) + pad; z0, z1 = min(p[1] for p in q) - pad, max(p[1] for p in q) + pad
        return (x0, 50, z0, x1, 160, z1)
    w.areas["front_hill"] = (-70, 50, -200, 70, 200, -88)
    w.areas["mist_swamp"] = (-232, 50, -62, -101, 160, 84)
    w.areas["old_battlefield"] = (117, 50, -90, 226, 160, 84)
    for n, i, x, z, y in spots: w.points[f"spot_{n}_{i + 1}"] = (x, y + 1, z)
    check_spots(w, spots)
    w.points["spot_elite"] = (ELITE[0], ey + 1, ELITE[1])
    w.points.update(arrival=(0, V + 1, 56, 180), start_village=(0, V + 1, 44), halvar=(10, V + 1, 46), odin=(-12, V + 4, 26), big_tree=(0, V + 4, 22), south_gate=(0, V + 1, 80),
                    lindwurm_valley=(0, w.g(0, -221) + 1, -221), boss_lindwurm=(0, DY + 1, DRAGON[1]), barrow=(BARROW[0] - 44, BY + 1, 0), harbor=(HARBOR[0] - 26, SEA + 4, HARBOR[1] - 4))
    return w


def check_spots(w, spots):
    """몬스터 자리의 7x7칸이 평평하고 비어 있는지 본다. 막혔으면 몬스터가 벽에 끼거나 자리 밖에서 나온다."""
    solid = w.solid_table()
    for n, i, x, z, y in spots:
        a = w.b[y - w.ymin:y - w.ymin + 5, z - 3 + w.half:z + 4 + w.half, x - 3 + w.half:x + 4 + w.half]
        bad = int((~solid[a[0]]).sum() + (a[1:] != 0).sum())
        if bad: print("  몬스터 자리가 막힘:", n, i + 1, (x, y, z), bad)


# ---------------------------------------------------------------- 길, 물, 성벽

def lay_road(w, d, width):
    ok = w.H > SEA
    w.paint((d >= width) & (d < width + 1.05) & ok, "coarse_dirt", ["grass_block", "dirt", "podzol", "stone", "sand", "gravel", "snow_block"])
    w.paint((d < width) & ok, "dirt_path", ["grass_block", "dirt", "podzol", "coarse_dirt", "stone", "sand", "snow_block", "andesite"])


def cascade(w, pts, levels, half):
    """물 높이가 낮아지는 곳마다 바위 턱과 떨어지는 물을 놓는다."""
    p = np.array([q[:2] for q in pts], float)
    seg = np.hypot(*np.diff(p, axis=0).T); c = np.concatenate([[0], np.cumsum(seg)]) / seg.sum()
    for (a0, y0), (a, y1) in zip(levels, levels[1:]):
        x, z = np.interp(a, c, p[:, 0]), np.interp(a, c, p[:, 1])
        x2, z2 = np.interp(a + .012, c, p[:, 0]), np.interp(a + .012, c, p[:, 1])
        L = math.hypot(x2 - x, z2 - z); dx, dz = (x2 - x) / L, (z2 - z) / L
        for i in np.arange(-half - 5, half + 5.1, .5):
            for k in np.arange(-2.5, 2.6, .5):
                px, pz = round(x - dz * i + dx * k), round(z + dx * i + dz * k)
                wet = "water" in w.get(px, y0 if k < 0 else y1, pz)
                if k < 0 and wet:                                   # 위쪽 물 밑의 바위 턱
                    for q in range(y1 - 5, y0): w.set(px, q, pz, "stone")
                    w.set(px, y0 - 1, pz, "cobblestone"); w.set(px, y0, pz, "water")
                elif 0 <= k < 1 and wet:
                    for q in range(y1 + 1, y0 + 1): w.set(px, q, pz, "water[level=8]")
        for sgn in (-1, 1): no.stone_pile(w, round(x - dz * sgn * (half + 1)), round(z + dx * sgn * (half + 1)), 2.4, int(a * 100) + sgn)


def rampart(w, path):
    """산맥 위의 성벽. 석재 벽돌 한 가지로 쌓고, 바깥 윗줄에 나무 띠를 두른다."""
    d, along = w.path_dist(path)
    p = np.array(path); seg = np.hypot(*np.diff(p, axis=0).T); c = np.concatenate([[0], np.cumsum(seg)]); n = int(c[-1])
    t = np.linspace(0, c[-1], n); px, pz = np.interp(t, c, p[:, 0]), np.interp(t, c, p[:, 1])
    h = np.array([w.g(a, b) for a, b in zip(px, pz)], float)
    from scipy.ndimage import gaussian_filter1d
    h = np.round(gaussian_filter1d(h, 7, mode="nearest")) + 7
    m = d < 3.4
    z, x = np.nonzero(m & (along > .004) & (along < .996))
    for j, i in zip(z, x):
        a, b = i - w.half, j - w.half
        k = int(along[j, i] * (n - 1)); top = int(h[k]); q = d[j, i]
        g0 = int(w.H[j, i])
        w.box(a, min(g0, top - 4), b, a, top, b, no.STONE); w.box(a, top + 1, b, a, top + 4, b, "air")
        if q > 2.4:
            w.set(a, top - 1, b, no.BEAM); w.set(a, top + 1, b, no.STONE)
            if k // 2 % 2: w.set(a, top + 2, b, no.STONE)
        elif q > 1.5: w.set(a, top, b, no.EDGE)
    # 탑
    for k in np.linspace(14, n - 15, 34).astype(int):
        x, z, y = round(px[k]), round(pz[k]), int(h[k])
        low = min(w.g(x + a, z + b) for a in (-5, 5) for b in (-5, 5))
        w.box(x - 4, min(low, y - 6), z - 4, x + 4, y + 7, z + 4, no.STONE)
        for a in (-4, 4):
            for b in (-4, 4): w.box(x + a, y, z + b, x + a, y + 7, z + b, no.EDGE)
        w.box(x - 5, y + 7, z - 5, x + 5, y + 7, z + 5, no.PLANK); w.walls(x - 5, y + 7, z - 5, x + 5, y + 7, z + 5, no.BEAM + "[axis=x]")
        for a in range(-5, 6):
            for b in range(-5, 6):
                if max(abs(a), abs(b)) == 5: w.set(x + a, y + 8, z + b, no.STONE if (a + b) % 2 else "stone_brick_slab")
        for a in (-4, 4):
            for b in (-4, 4): w.box(x + a, y + 8, z + b, x + a, y + 10, z + b, "spruce_log"); w.set(x + a, y + 11, z + b, "spruce_fence")
        w.box(x - 1, y + 8, z - 1, x + 1, y + 8, z + 1, no.EDGE); w.box(x - 1, y + 9, z - 1, x + 1, y + 9, z + 1, "campfire")
        for a, b in ((-4, 0), (4, 0), (0, -4), (0, 4)):
            w.set(x + a, y + 4, z + b, no.LIT); w.set(x + a, y + 3, z + b, no.LIT)
            w.set(x + a + (a > 0) - (a < 0), y + 2, z + b + (b > 0) - (b < 0), "stone_brick_slab[type=top]")


# ---------------------------------------------------------------- 마을

def village(w):
    # 남문에서 나무까지 폭 7칸의 돌길. 양옆 한 줄은 테두리
    for d, r in ((np.where(w.Z > 0, np.abs(w.X), 99), 3.5), ):
        m = (w.Z > 30) & (w.Z < 74)
        w.paint(m & (d <= 3), no.STONE); w.paint(m & (d > 3) & (d <= 4), no.EDGE)
    D0 = w.dist(0, 0)
    ring = np.abs(D0 - 47)
    for a, b in (((0, -40), (0, -80)), ((40, 0), (82, 0)), ((-40, 0), (-82, 0))):
        d = w.path_dist([a, b])[0]
        w.paint(d <= 2.5, no.STONE); w.paint((d > 2.5) & (d <= 3.5), no.EDGE)
    side = np.minimum.reduce([np.where(w.Z > 0, np.abs(w.X) - 1.5, 99), np.where(w.Z < 0, np.abs(w.X), 99), np.abs(w.Z)])
    w.paint((ring <= 1.6) & (side > 3.5), "dirt_path"); w.paint((ring > 1.6) & (ring <= 2.6) & (side > 3.5), "coarse_dirt")
    # 집과 가게. (x, z, 돌리는 수, 건물). 문은 모두 가운데 길 쪽
    spots = [
        (50, -42, 1, no.sod_hall(1, 13, 25, 6)),
        (62, -14, 1, no.sod_house(2, 11, 13, 5, "smith", ("대장간", "무기와 방어구"))),
        (62, 16, 1, no.sod_house(4, 9, 13, 5, "books", ("스킬북 상점",), chimney=False)),
        (32, 60, 2, no.sod_house(5, 11, 13, 4, "inn", ("여관", "파티 찾기"))),
        (-30, 60, 2, no.sod_house(3, 9, 13, 4, "shop", ("잡화점", "물약과 음식"))),
        (-62, -16, 3, no.sod_house(6, 9, 13, 4)), (-60, 14, 3, no.sod_house(7, 9, 11, 4)),
        (-44, -46, 0, no.sod_house(8, 11, 13, 4)), (-22, -62, 0, no.sod_house(9, 9, 11, 4)), (22, -64, 0, no.sod_house(10, 9, 9, 4)),
        (50, 42, 2, no.sod_house(11, 9, 11, 4)),
    ]
    for x, z, k, s in spots:
        s.place(w, x, V, z, k)
        # 문 앞에서 고리 길까지 짧은 흙길
        dx, dz = [(0, 1), (-1, 0), (0, -1), (1, 0)][k]
        for i in range(6, 14):
            a, b = x + dx * i, z + dz * i
            if abs(math.hypot(a, b) - 47) < 2.6 or math.hypot(a, b) < 47: break
            for q in (-1, 0, 1):
                if w.get(a + dz * q, V, b + dx * q) == "grass_block[snowy=false]": w.set(a + dz * q, V, b + dx * q, "dirt_path")
    for x, z, k, c in ((-36, -36, 3, "red"), (12, 58, 1, "red"), (37, 34, 2, "blue"), (-13, 62, 3, "yellow")): bl.stall(c, "white").place(w, x, V, z, k)
    bl.well().place(w, 18, V, 48); bl.cart().place(w, -46, V, 58, 1); bl.cart().place(w, 62, V, 30, 0); bl.cart().place(w, 30, V, -52, 1)
    # 밀밭: 서쪽
    for x in range(-62, -40):
        for z in range(28, 45):
            rim = x in (-62, -41) or z in (28, 44)
            w.box(x, V + 1, z, x, V + 3, z, "air")
            if rim: w.set(x, V, z, "coarse_dirt"); w.set(x, V + 1, z, "spruce_fence")
            elif (x + 62) % 7 == 3: w.set(x, V, z, "water")
            else: w.set(x, V, z, "farmland[moisture=7]"); w.set(x, V + 1, z, "wheat[age=7]")
    w.set(-41, V + 1, 36, "spruce_fence_gate[facing=east]"); w.set(-52, V + 1, 36, "hay_block"); w.set(-52, V + 2, 36, "carved_pumpkin[facing=east]")
    for x, z in ((-64, 34), (-64, 36), (-64, 40)): w.box(x, V + 1, z, x + 1, V + 1, z, "hay_block")
    lamp = bl.lamp_post()
    for i, (x, z) in enumerate(((5, 50), (-5, 50), (5, 64), (-5, 64), (5, -52), (-5, -66), (54, 5), (68, -5), (-54, -5), (-68, 5), (35, 41), (-32, 43), (37, -30), (-34, -30))): lamp.place(w, x, V, z, i % 4)
    # 울타리와 문, 돌 탑
    pts = [(80 * math.cos(a), 80 * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 97)]
    no.palisade(w, pts, [(0, 80, 24), (0, -80, 8.6), (80, 0, 8.6), (-80, 0, 8.6)], V)
    for a in (24, 44, 136, 156, 204, 228, 250, 290, 312, 336):
        no.fire_tower(9).place(w, round(80 * math.cos(math.radians(a))), V, round(80 * math.sin(math.radians(a))))
    no.village_gate().place(w, 0, V, 79)
    for x, z, k in ((0, -80, 2), (80, 0, 3), (-80, 0, 1)): no.small_gate().place(w, x, V, z, k)
    no.watchtower().place(w, 88, w.g(88, -52), -52, 1)


def yggdrasil(w):
    """팔각 돌 단 위에 선 이그드라실. 팔각형의 꼭짓점마다 포탈이 나무를 바라보고 선다."""
    y = V + 3
    o = no.oct_norm(w.X, w.Z)
    up = np.hypot(w.X, w.Z)
    # 세 단의 돌 단. 네 길에는 넓은 계단
    for i, r in enumerate((38, 36.8, 35.6)):
        z, x = np.nonzero(o <= r)
        for a, b in zip(x - w.half, z - w.half): w.set(a, V + 1 + i, b, no.STONE)
        rim = (o <= r) & (o > r - 1.2)
        z, x = np.nonzero(rim)
        for a, b in zip(x - w.half, z - w.half): w.set(a, V + 1 + i, b, no.EDGE if i == 2 else no.STONE)
    z, x = np.nonzero((o <= 38) & (o > 34.4))
    for a, b, q in zip(x - w.half, z - w.half, o[z, x]):
        side = abs(a) if abs(b) > abs(a) else abs(b)
        if min(abs(a), abs(b)) <= 5:
            f = ("north" if b > 0 else "south") if abs(b) > abs(a) else ("west" if a > 0 else "east")
            i = 0 if q > 36.8 else 1 if q > 35.6 else 2
            if i < 2 or True:
                w.set(a, V + 1 + i, b, f"stone_brick_stairs[facing={f}]")
    # 바닥: 나무 둘레는 이끼 땅, 포탈이 선 고리는 돌, 사이에 팔각 테두리 두 줄
    w.H[o <= 35.6] = y
    w.H[(o > 35.6) & (o <= 38)] = V + 1
    w.paint(o <= 20, "moss_block"); w.paint(np.abs(o - 20.6) < .8, no.EDGE); w.paint(np.abs(o - 25) < .7, no.EDGE)
    for d in (np.abs(w.X), np.abs(w.Z)): w.paint((o < 35) & (o > 11) & (d <= 2), no.STONE); w.paint((o < 20) & (o > 11) & (d > 2) & (d <= 3), no.EDGE)
    # 나무
    bl.giant_tree(w, 0, y, 0, h=70, r=40, trunk=6.6, seed=5, roots=8, root_len=15, lamps="lantern[hanging=true]", log="oak_wood")
    no.bark(w, 0, y + 1, 0, 24, 46, 5)
    no.shade_tree(w, -62, y + 14, -62, 62, y + 92, 62, "dark_oak_leaves")
    # 네 길로 뻗은 뿌리는 걸어서 지나가게 비운다
    for k in range(4):
        dx, dz = [(0, 1), (1, 0), (0, -1), (-1, 0)][k]
        for i in range(12, 36):
            for q in range(-2, 3): w.box(dx * i + dz * q, y + 1, dz * i + dx * q, dx * i + dz * q, y + 5, dz * i + dx * q, "air")
    names = [("vanaheim", "바나헤임", "lime", "verdant_froglight"), ("niflheim", "니플헤임", "light_blue", "sea_lantern"), ("helheim", "헬", "cyan", "sea_lantern"),
             ("jotunheim", "요툰헤임", "white", "sea_lantern"), ("muspelheim", "무스펠헤임", "red", "shroomlight"), ("asgard", "아스가르드", "yellow", "ochre_froglight"),
             ("alfheim", "알브헤임", "magenta", "pearlescent_froglight"), ("nidavellir", "니다벨리르", "orange", "shroomlight")]
    for i, (k, name, color, rune) in enumerate(names):
        a = math.radians(22.5 + 45 * i)
        x, z = round(30.5 * math.cos(a)), round(30.5 * math.sin(a))
        no.oct_portal(w, x, y, z, a + math.pi, color, rune, name)
        # 표지판과 발판이 있는 안쪽 두 칸 앞이 서는 자리
        w.points[f"portal_{k}"] = (x, y + 1, z)
    # 팔각 변의 가운데에는 화로
    for i in range(8):
        a = math.radians(45 * i)
        if i % 2: bl.brazier().place(w, round(33 * math.cos(a)), y, round(33 * math.sin(a)))
        else:
            for q in (-7, 7): bl.brazier().place(w, round(34 * math.cos(a) - q * math.sin(a)), y, round(34 * math.sin(a) + q * math.cos(a)))
    for q, r0 in ((2, 9), (13, 12), (24, 12)): bl.glow(w, -40, y + q, -40, 40, 40, r0, 14, lambda a, b: 9 < math.hypot(a, b) < 42)


# ---------------------------------------------------------------- 사냥터

def clearing(w, x, z, y, ground, edge, r=6.2):
    """몬스터 자리. 가운데 7x7칸은 늘 비어 있고, 바닥 색으로 알아볼 수 있다."""
    d = w.dist(x, z)
    w.paint(d <= r, ground); w.paint((d > r) & (d <= r + 1.1), edge)


def front_hill(w, spots):
    """늑대 굴 앞, 도적의 천막, 도적의 소굴."""
    (_, _, x, z, y), b, c = spots
    clearing(w, x, z, y, "coarse_dirt", "podzol")
    no.stone_pile(w, x - 11, z - 8, 6, 3, top="moss_carpet"); w.ball(x - 8, y + 2, z - 6, 2.8, 2.2, 2.8, "air"); w.box(x - 11, y, z - 9, x - 6, y, z - 4, "stone")
    for a, d in ((9, 5), (-9, 6), (8, -7)): w.set(x + a, w.g(x + a, z + d) + 1, z + d, "bone_block[axis=x]"); w.set(x + a + 1, w.g(x + a + 1, z + d) + 1, z + d, "skeleton_skull[rotation=3]")
    for n, (_, _, x, z, y) in enumerate((b, c)):
        clearing(w, x, z, y, "coarse_dirt", "podzol")
        for i, (a, d, k) in enumerate(((10, 2, 1), (-10, 0, 3), (3, -10, 0), (-6, 9, 2))):
            if i < 3: bl.tent(("brown", "gray", "green")[i], 2, 5).place(w, x + a, w.g(x + a, z + d), z + d, k)
            else: bl.cart().place(w, x + a, w.g(x + a, z + d), z + d, k)
        w.set(x + 8, w.g(x + 8, z - 7) + 1, z - 7, "campfire")
        if n:
            tx, tz = x - 11, z - 11; no.watchtower(14).place(w, tx, w.g(tx, tz), tz, 0)
        for a in range(-13, 14, 1):       # 뒤쪽에 뾰족한 말뚝
            yy = w.g(x + a, z - 14)
            if n and abs(a) > 3: w.box(x + a, yy + 1, z - 14, x + a, yy + 2 + a % 2, z - 14, "spruce_log")


def deck(w, a, b, y, half=1.3, lamps=9):
    """늪을 건너는 나무 길. 가장자리 한 줄은 어두운 나무."""
    n = int(math.dist(a, b) * 2); cells = {}
    dx, dz = (b[0] - a[0]) / max(1, n), (b[1] - a[1]) / max(1, n); L = math.hypot(dx, dz) or 1
    for i in range(n + 1):
        for q in np.arange(-half - 1, half + 1.1, .5):
            p = (round(a[0] + dx * i - dz / L * q), round(a[1] + dz * i + dx / L * q)); cells[p] = min(cells.get(p, 9), abs(q))
        if i % (lamps * 2) == lamps:
            for sg in (-1, 1):
                px, pz = round(a[0] + dx * i - dz / L * (half + 1.4) * sg), round(a[1] + dz * i + dx / L * (half + 1.4) * sg)
                w.box(px, y - 7, pz, px, y + 1, pz, "spruce_log")
                w.set(px, y + 2, pz, "lantern" if sg > 0 else "spruce_fence")
    for (x, z), q in cells.items():
        if w.get(x, y, z) == no.PLANK: continue
        w.set(x, y, z, no.PLANK if q <= half else "dark_oak_planks"); w.box(x, y + 1, z, x, y + 4, z, "air", only=None)
        w.H[z + w.half, x + w.half] = y


def stilt_hut(seed):
    s = no.sod_house(seed, 7, 9, 3, chimney=False)
    r = Struct()
    for (x, y, z), b in s.d.items():
        if y < 0: continue
        r.set(x, y, z, no.PLANK if y in (0, 1) and b in (no.STONE, no.MOSS) else b)
    r.e = s.e
    r.box(-5, 0, -6, 5, 0, 7, no.PLANK, only="air"); r.walls(-5, 0, -6, 5, 0, 7, "dark_oak_planks")
    for x in (-5, 0, 5):
        for z in (-6, 0, 7): r.box(x, -8, z, x, -1, z, "spruce_log")
    for x in range(-5, 6):
        for z in (-6, 7):
            if z < 0 or abs(x) > 1: r.set(x, 1, z, "spruce_fence")
    for z in range(-6, 8):
        for x in (-5, 5): r.set(x, 1, z, "spruce_fence")
    return r


def swamp(w, spots, sw):
    y = SEA + 2
    # 나무 길이 문에서 세 자리와 오두막을 잇는다
    line = [(-104, 2), (-112, 0), (-122, -8), (-128, -16)]
    A, Bb, C = [(q[2], q[3]) for q in spots]
    ways = [[(-110, 0), (-120, -4), (-128, -18)], [(-120, -4), (-132, 14), (-146, 24), (-152, 36)], [(-146, 24), (-166, 10), (-178, -6), (-188, -16)], [(-128, -34), (-148, -44), (-172, -38), (-190, -26)], [(-164, 50), (-186, 40), (-200, 20), (-198, -10)]]
    for p in ways:
        for a, b in zip(p, p[1:]): deck(w, a, b, y)
    for (_, _, x, z, _) in spots:
        # 몬스터 자리: 이끼 낀 섬. 테두리는 통나무
        d = w.dist(x, z)
        w.cyl(x, z, 8, SEA - 6, SEA + 1, "dirt"); w.cyl(x, z, 8, SEA + 2, SEA + 2, "moss_block"); w.cyl(x, z, 8, SEA + 3, SEA + 7, "air")
        w.cyl(x, z, 9, SEA - 3, SEA + 1, "mud", inner=8)
        w.H[d <= 8.3] = SEA + 2
        clearing(w, x, z, y, "coarse_dirt", "moss_block", 5.2)
    for i, (x, z, k) in enumerate(((-146, 6, 1), (-178, 22, 3), (-160, -26, 0))): stilt_hut(70 + i).place(w, x, y, z, k)
    deck(w, (-139, 6), (-134, 12), y); deck(w, (-171, 22), (-166, 12), y); deck(w, (-160, -34), (-160, -41), y)
    w.rescan()
    near = np.minimum.reduce([w.path_dist(p)[0] for p in ways]); near = np.minimum.reduce([near - 1] + [w.dist(q[2], q[3]) - 8 for q in spots] + [w.dist(a, b) - 5 for a, b in ((-146, 6), (-178, 22), (-160, -26))])
    # 버드나무: 물 위의 작은 뿌리 섬
    for i, (x, z) in enumerate(w.scatter((sw > .55) & (near > 7), 25, 3)):
        w.cyl(x, z, 3.4, SEA - 5, SEA + 1, "dirt"); w.cyl(x, z, 3.4, SEA + 1, SEA + 1, "moss_block")
        w.H[w.dist(x, z) <= 3.7] = SEA + 1
        bl.willow(i, 8 + i % 3, 5.2).place(w, x, SEA + 2, z, i % 4, only=["air", "water"])
    # 이끼 트롤의 다리: 무너진 돌다리와 그 밑의 굴
    x, z = -214, -42
    for i in range(-12, 13):
        t = SEA + 2 + round(5 * (1 - (i / 12) ** 2))
        if abs(i) in (4, 5): continue
        w.box(x + i, SEA - 5 if abs(i) > 8 else t - 1, z - 2, x + i, t, z + 2, no.MOSS); w.box(x + i, t + 1, z - 2, x + i, t + 1, z - 2, "mossy_stone_brick_wall"); w.box(x + i, t + 1, z + 2, x + i, t + 1, z + 2, "mossy_stone_brick_wall")
    w.rescan()
    for x, z in w.scatter((sw > .4) & (w.H < SEA) & (near > 1) & (w.noise(12, 2, 71) > .05), 2.8, 9):
        if w.get(x, SEA + 1, z) == "air" and w.get(x, SEA, z).startswith("water"): w.set(x, SEA + 1, z, "lily_pad")
    for x, z in w.scatter((sw > .3) & (w.H >= SEA - 2) & (w.H < SEA) & (near > 1) & (w.noise(10, 2, 72) > .3), 2.0, 10, 160):
        if w.get(x, SEA, z).startswith("water"):
            w.box(x, w.g(x, z) + 1, z, x, SEA, z, "mangrove_roots[waterlogged=true]") if (x + z) % 5 == 0 else w.box(x, w.g(x, z) + 1, z, x, SEA + 1 + (x * z) % 2, z, "bamboo[age=1,leaves=small]")


def battlefield(w, spots, ey, field):
    g = bl.rng(5)
    for i, (_, _, x, z, y) in enumerate(spots): clearing(w, x, z, y, "coarse_dirt", "gravel")
    x, z = ELITE
    d = w.dist(x, z); w.paint(d <= 5, "gravel"); w.paint((d > 5) & (d < 6.2), "cobblestone")
    for i in range(7):       # 정예의 자리: 룬 돌이 둘러섰다
        a = i * .9 + .4; px, pz = round(x + 9 * math.cos(a)), round(z + 9 * math.sin(a))
        bl.standing_stone(i, 4 + i % 3, "stone", rune="chiseled_stone_bricks").place(w, px, w.g(px, pz), pz, i)
    # 거인의 검과 방패
    no.stone_pile(w, 172, -18, 7, 4); no.viking_sword(w, 172, w.g(172, -18) + 4, -18, 44, .16, 3)
    no.stone_pile(w, 146, 60, 3.6, 5); no.viking_sword(w, 146, w.g(146, 60) + 2, 60, 24, -.2, 2)
    no.stone_pile(w, 208, 26, 3.6, 6); no.viking_sword(w, 208, w.g(208, 26) + 2, 26, 21, .2, 2, "z")
    for x, z, a, t in ((158, 2, 2.4, .5), (152, -28, .6, .35), (180, 66, 4.0, .45), (212, -6, 3.4, .55)): no.round_shield(w, x, w.g(x, z), z, 4.6, a, t)
    # 붉은 깃발
    for x, z in ((130, -14), (184, -40), (154, 32), (204, 60), (128, 44)):
        y = w.g(x, z); w.box(x, y - 1, z, x, y + 12, z, "spruce_log"); w.box(x - 1, y + 12, z, x + 4, y + 12, z, "stripped_spruce_log[axis=x]")
        for i in range(8):
            for q in range(1, 4):
                if i == 7 and q != 2: continue
                w.set(x + q, y + 11 - i, z, "white_wool" if q == 2 and i in (2, 4) else "red_wool")
    # 무너진 돌 아치와 돌무더기
    y = w.g(160, -78); bl.arch(w, 160, y + 1, -78, 9, 11, no.STONE, 3)
    w.ball(167, y + 13, -78, 5, 5, 4, "air", rough=.4, seed=2)
    for x, z in ((150, -80), (170, -76), (172, -80)): w.box(x, w.g(x, z), z, x + 1, w.g(x, z) + 3 + (x % 3), z + 1, no.STONE)
    bl.debris(w, 168, -74, 7, 16, no.STONE, 3)
    near = np.minimum.reduce([w.dist(q[2], q[3]) for q in spots] + [w.dist(*ELITE)])
    ok = (field > .55) & (near > 12) & (w.H > 74)
    for i, (x, z) in enumerate(w.scatter(ok & (w.dist(*BARROW) > 44), 24, 12)): no.stone_pile(w, x, z, 2 + i % 3 * .7, i + 30)
    w_ = w.scatter(ok & (w.dist(*BARROW) > 44), 13, 11)
    for x, z in w_:
        if w.get(x, w.g(x, z) + 1, z) != "air" or not w.get(x, w.g(x, z), z).startswith("grass"): continue
        y = w.g(x, z); t = g.random()
        if t < .4: w.set(x, y + 1, z, "iron_bars"); w.set(x, y + 2, z, "lightning_rod[facing=up]")
        elif t < .7: w.set(x, y + 1, z, f"skeleton_skull[rotation={int(g.random() * 16)}]"); w.set(x + 1, w.g(x + 1, z) + 1, z, "bone_block[axis=x]")
        else: w.box(x, y + 1, z, x, y + 3, z, "spruce_fence")


def barrow_mound(w, x, z):
    """돌무덤. 계획서 11-3의 크기: 73x27x73, 안쪽 방은 지름 40과 높이 14, 룬석은 가운데에서 14블록에 여섯. 입구는 서쪽."""
    y = BY
    st, fl = no.STONE, "polished_andesite"
    w.shape(x - 38, y - 6, z - 38, x + 38, y + 24, z + 38, lambda X, Y, Z: ((X - x) ** 2 + (Z - z) ** 2) / 36 ** 2 + (np.maximum(Y - y + 2, 0) / 24) ** 2 <= 1, "dirt")
    w.rescan()
    w.shape(x - 38, y + 1, z - 38, x + 38, y + 24, z + 38, lambda X, Y, Z: (X - x) ** 2 + (Z - z) ** 2 <= 37.5 ** 2, "moss_block", only=["dirt"])
    w.paint(w.dist(x, z) < 37.5, "moss_block", ["dirt", "grass_block"])      # 풀 블록은 옆면이 흙빛이라 비탈이 줄져 보인다
    # 무덤을 두른 둘레돌. 땅에 닿는 한 줄만 이끼
    for i in range(46):
        a = i * 2 * math.pi / 46; px, pz = round(x + 35 * math.cos(a)), round(z + 35 * math.sin(a))
        if px < x and abs(pz - z) < 9 or w.g(px, pz) > y + 8: continue
        yy = w.g(px, pz); w.box(px, yy - 1, pz, px + 1, yy + 1, pz + 1, "stone"); w.box(px, yy + 1, pz, px + 1, yy + 1, pz + 1, "mossy_cobblestone")
    w.shape(x - 24, y - 4, z - 24, x + 24, y + 18, z + 24, lambda X, Y, Z: ((X - x) ** 2 + (Z - z) ** 2) / 23 ** 2 + (np.maximum(Y - y, 0) / 16.5) ** 2 <= 1, st)
    w.shape(x - 22, y + 1, z - 22, x + 22, y + 15, z + 22, lambda X, Y, Z: ((X - x) ** 2 + (Z - z) ** 2) / 20.3 ** 2 + ((Y - y) / 14.6) ** 2 <= 1, "air")
    # 바닥: 석재 벽돌에 두 줄의 테두리, 벽 밑은 이끼
    w.cyl(x, z, 20, y, y, st); w.cyl(x, z, 20, y, y, no.MOSS, inner=18.6); w.cyl(x, z, 15.4, y, y, fl, inner=14.4); w.cyl(x, z, 8.4, y, y, fl, inner=7.4)
    # 통로
    w.box(x - 40, y - 1, z - 4, x - 18, y + 7, z + 4, st, only="solid"); w.box(x - 42, y + 1, z - 2, x - 17, y + 5, z + 2, "air"); w.box(x - 40, y, z - 2, x - 18, y, z + 2, st)
    for q in (-2, 2): w.box(x - 40, y, z + q, x - 20, y, z + q, fl)
    for i in range(3):
        px = x - 36 + i * 7
        for q in (-3, 3): w.box(px, y + 1, z + q, px, y + 5, z + q, "stripped_dark_oak_log")
        w.box(px, y + 6, z - 3, px, y + 6, z + 3, "stripped_dark_oak_log[axis=z]"); w.set(px, y + 5, z, "soul_lantern[hanging=true]")
    # 입구
    w.box(x - 44, y - 3, z - 7, x - 38, y, z + 7, st); w.box(x - 46, y + 1, z - 5, x - 39, y + 12, z + 5, "air")
    for q in (-5, 5): bl.standing_stone(int(q + 9), 9, "stone", rune="chiseled_stone_bricks", wide=2).place(w, x - 40, y, z + q)
    w.box(x - 41, y + 6, z - 4, x - 38, y + 8, z + 4, st); w.box(x - 41, y + 8, z - 4, x - 41, y + 8, z + 4, fl)
    for q in (-4, 4): bl.brazier(fire="soul_campfire").place(w, x - 44, y, z + q)
    # 바깥의 룬 돌 여섯: 불씨가 있는 무덤을 멀리서 알아보게 한다
    for i, (a, b) in enumerate(((-50, -14), (-54, -20), (-50, 14), (-54, 20), (-46, -24), (-46, 24))):
        px, pz = x + a, z + b; bl.standing_stone(i + 60, 6 + i % 3, "stone", rune="chiseled_deepslate").place(w, px, w.g(px, pz), pz, i); w.set(px, w.g(px, pz) + 1, pz + 1, "soul_lantern")
    # 돌배와 보물 상자
    for i in range(-7, 8):
        r = 3.6 * (1 - (abs(i) / 7.6) ** 2.2)
        for sgn in (-1, 1): w.box(x + i, y + 1, round(z + sgn * r), x + i, y + 1 + (abs(i) > 5) + (abs(i) > 6), round(z + sgn * r), "deepslate_bricks")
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


# ---------------------------------------------------------------- 보스의 자리

def lindwurm(w, sd):
    """린드부름의 골짜기. 남북으로 긴 61x77칸의 터. 사람이 지은 것은 부서진 울타리뿐이고, 나머지는 뱀이 남긴 자국이다."""
    x, z = DRAGON; y = DY
    X, Z = w.X - x, w.Z - z
    e = np.hypot(X / 30.5, Z / 38.5); a = np.arctan2(Z / 38.5, X / 30.5)
    floor = (e <= 1.02) & (np.abs(w.H - y) <= 3)
    j, i = np.nonzero(floor)
    for p, q in zip(i - w.half, j - w.half): w.set(p, y, q, "grass_block"); w.box(p, y - 2, q, p, y - 1, q, "dirt"); w.box(p, y + 1, q, p, y + 3, q, "air")
    w.H[floor] = y
    # 가장자리 돌길과 뱀 무늬: 주황 띠를 어두운 테가 두른다
    r = e * 34.5
    w.paint(floor & (r > 26.2) & (r <= 34.4), no.STONE); w.paint(floor & (r > 25.4) & (r <= 26.2), no.EDGE); w.paint(floor & (r > 33.6), no.EDGE)
    wave = 30 + 1.9 * np.sin(a * 11)
    w.paint(floor & (np.abs(r - wave) < 2.0), "polished_deepslate"); w.paint(floor & (np.abs(r - wave) < 1.05), "orange_terracotta")
    for px, pz in ((-9, -12), (11, -4), (-12, 9), (6, 17), (0, 2)):       # 땅이 패인 자국
        d = w.dist(x + px, z + pz); w.paint(d < 2.2, "coarse_dirt")
    # 뱀이 숨는 바위 넷. 가운데는 비워 둔다
    for px in (-20, 20):
        for pz in (-22, 22):
            w.box(x + px - 1, y + 1, z + pz - 1, x + px + 1, y + 2, z + pz + 1, "stone"); w.box(x + px - 1, y + 3, z + pz, x + px, y + 3, z + pz + 1, "stone"); w.set(x + px, y + 1, z + pz + (1 if pz < 0 else -1), "mossy_cobblestone")
    # 부서진 울타리와 돌기둥 화로. 남쪽은 들어오는 길이라 비운다
    n = 30
    for k in range(n):
        t = 2 * math.pi * k / n + .1; px, pz = round(x + 31.6 * math.cos(t)), round(z + 39.6 * math.sin(t))
        if pz > z + 33 and abs(px) < 9 or pz < z - 30 and abs(px) < 11: continue
        if k % 3 == 0:
            w.box(px, y - 1, pz, px, y + 3, pz, no.STONE); w.set(px, y + 4, pz, no.EDGE); w.set(px, y + 5, pz, "campfire" if k % 2 else "campfire[lit=false]")
        elif k % 3 == 1:
            t2 = t + 2 * math.pi / n * .8
            for s in np.linspace(0, 1, 8):
                qx, qz = round(x + 31.6 * math.cos(t + (t2 - t) * s)), round(z + 39.6 * math.sin(t + (t2 - t) * s))
                if (k + int(s * 7)) % 4: w.set(qx, y + 1, qz, "spruce_fence")
    # 갈비뼈와 허물
    for sgn, z0, n in ((-1, -20, 5), (1, 2, 4)):
        for q in range(n): no.rib(w, x + sgn * 34, y, z + z0 + q * 6, 15 - abs(q - 1.5) * 1.5, -sgn, 0)
    no.slough(w, [(x - 33, y + 3, z + 16, .9), (x - 30, y + 2, z + 22, 1.0), (x - 26, y + 1.5, z + 27, .9), (x - 20, y + 1, z + 31, .5)], 2.6, 1)
    no.slough(w, [(x + 34, y + 5, z - 26, .5), (x + 32, y + 3, z - 20, .9), (x + 31, y + 2, z - 13, 1.0), (x + 32, y + 2, z - 6, .7)], 2.6, 2)
    # 북쪽 굴. 입구 위에 큰 뱀의 머리뼈
    gx, gz = x - 2, z - 40
    w.ball(gx, y + 5, gz - 5, 9, 8, 11, "air", rough=.12, seed=4); w.box(gx - 9, y - 1, gz - 16, gx + 9, y, gz + 6, "stone", only=None)
    w.box(gx - 7, y + 1, gz + 2, gx + 7, y + 6, gz + 6, "air")
    w.box(gx - 6, y, gz + 3, gx + 6, y, gz + 6, no.STONE)
    for q in range(3): w.set(gx - 5 + q * 5, y + 1, gz - 9, ("bone_block", "skeleton_skull[rotation=2]", "bone_block[axis=x]")[q])
    w.box(gx - 9, y + 9, gz - 8, gx + 9, y + 12, gz + 1, "stone", only="air")
    no.serpent_skull(w, gx, y + 1, gz + 2, 1.7, jaw=False)
    # 갈라진 절벽의 물줄기: 굴 옆에서 떨어져 바닥에 닿기 전에 틈으로 사라진다
    fx, fz = no.find_cliff(w, x + 19, z - 24, .35, -.94, y + 12, 24)
    no.waterfall(w, fx, fz, .35, -.94, 4, y + 24, y + 1, 5)
    for p in range(-4, 5):
        for q in range(-1, 5):
            if math.hypot(p, (q - 1) * 1.4) < 4: w.set(fx + p, y, fz + q, "water"); w.set(fx + p, y - 1, fz + q, "gravel")
    # 부러진 나무
    for px, pz, k in ((-24, -30, 1), (26, 26, 2), (-27, 4, 3)):
        w.box(x + px, y + 1, z + pz, x + px, y + 3 + k % 2, z + pz, "spruce_log")
        for t in range(2, 9): w.set(x + px + (t if k == 1 else -t), y + 1, z + pz + t // 3, "spruce_log[axis=x]")
    # 골짜기 어귀: 뼈로 만든 표식
    ex, ez = x, z + 41
    for sgn in (-1, 1): no.rib(w, ex + sgn * 6, w.g(ex + sgn * 6, ez), ez, 11, -sgn, 0, .5); bl.standing_stone(30 + sgn, 6, "stone", rune="chiseled_stone_bricks").place(w, ex + sgn * 8, w.g(ex + sgn * 8, ez + 4), ez + 4)


def hidden(w):
    """세계뱀이 감싼 해안. 자갈 바닥의 전장, 부서진 배, 토르가 던진 낚싯바늘. 누가 나올지는 정해지지 않아 자리만 짓는다."""
    x, z = HIDDEN; y = SEA + 4
    d = w.dist(x, z); n = w.noise(9, 2, 90) * 3
    w.paint((d < 26 + n) & (w.H < y + 2), "gravel", ["grass_block", "sand", "dirt", "gravel"]); w.paint((d >= 26 + n) & (d < 33 + n * .6) & (np.abs(w.H - y) < 2), "grass_block")
    # 부서진 배
    no.boat_wreck(4).place(w, x - 14, y + 2, z - 22, 1)
    # 낚싯바늘: 자루, 굽이, 미늘, 고리
    hx, hz = x + 13, z - 23; hy = y
    pts = [(hx + 6, hy + 27, hz - 3, 1.5), (hx + 3, hy + 16, hz - 1, 1.6), (hx, hy + 6, hz, 1.8), (hx - 3, hy + 2, hz, 1.8), (hx - 7, hy + 2, hz, 1.6), (hx - 10, hy + 6, hz, 1.3), (hx - 11, hy + 11, hz, .8)]
    w.tube(pts, 1, "polished_deepslate"); w.tube([(p[0] - .8, p[1] + .8, p[2] + 1, .5) for p in pts], 1, "polished_andesite", only=["polished_deepslate"])
    w.tube([(hx - 11, hy + 11, hz, .7), (hx - 7, hy + 8, hz, .4)], 1, "polished_deepslate")
    for t in np.arange(0, 6.3, .2): w.ball(hx + 7 + 3.2 * math.cos(t), hy + 30 + 3.2 * math.sin(t), hz - 3, 1, 1, 1, "polished_deepslate")
    # 밧줄
    rope = [(hx + 6, hy + 25, hz - 1), (hx + 9, hy + 18, hz + 2), (hx + 13, hy + 9, hz + 4), (hx + 12, hy + 1, hz + 7), (hx + 8, hy + 1, hz + 9), (hx + 13, hy + 1, hz + 11)]
    for a, b in zip(rope, rope[1:]): w.line(a, b, "stripped_oak_wood", only="air")
    for q in range(3): w.cyl(hx + 5, hz - 2, 2.4, hy + 21 + q, hy + 21 + q, "stripped_oak_wood", inner=1.6)
    # 바늘 끝의 황소 머리(히미르의 황소)
    bx, by, bz = hx - 11, hy + 13, hz
    w.ball(bx, by, bz, 2, 1.8, 2.4, "brown_terracotta"); w.ball(bx, by - .6, bz + 2, 1.3, 1.1, 1.4, "terracotta")
    for sgn in (-1, 1): w.tube([(bx + sgn * 1.6, by + 1, bz, .7), (bx + sgn * 3.6, by + 1.6, bz, .6), (bx + sgn * 4.2, by + 3.6, bz, .4)], 1, "bone_block"); w.set(bx + sgn, by + 1, bz + 2, "black_concrete")
    # 물속의 세계뱀. 등은 밝고 배 쪽은 어둡다
    P = []
    for t in np.linspace(math.radians(-150), math.radians(118), 60):
        P.append((x + 62 * math.cos(-t + math.pi / 2), SEA - 5.0 + 1.6 * math.sin(t * 5), z + 62 * math.sin(-t + math.pi / 2), 5.4 * min(1, .25 + (t + 2.62) / 1.4)))
    wet = ["water", "gravel", "sand", "stone", "dirt", "air", "andesite", "tuff"]
    w.tube(P, 1, "dark_prismarine", only=wet)
    w.tube([(a, b + 1.6, c, r * .86) for a, b, c, r in P], 1, "green_concrete", only=["dark_prismarine"])
    for i, (a, b, c, r) in enumerate(P):
        if i % 2 == 0: w.ball(a, b + 2.4, c, r * .72, r * .72, r * .72, "lime_terracotta", only=["green_concrete"], shell=.35)
        if i % 5 == 2: w.set(round(a), round(b + r + 1), round(c), "emerald_block") if b + r + 1 < SEA else None
    # 머리: 물 위로 반쯤 나와 이빨을 드러내고 전장을 본다
    hx, hz = P[-1][0], P[-1][2]
    q = math.atan2(z - hz, x - hx); ux, uz = math.cos(q), math.sin(q)
    head = [(hx - ux * 2, SEA - 1, hz - uz * 2, 6.2), (hx + ux * 6, SEA + 2.5, hz + uz * 6, 6.4), (hx + ux * 14, SEA + 2, hz + uz * 14, 3.6)]
    w.tube(head, 1, "dark_prismarine"); w.tube([(a, b + 1.8, c, r * .85) for a, b, c, r in head], 1, "green_concrete", only=["dark_prismarine"])
    w.tube([(hx + ux * 5, SEA + .5, hz + uz * 5, 3.4), (hx + ux * 17, SEA + .2, hz + uz * 17, 2.4)], 1, "air", flat=.5); w.tube([(hx + ux * 4, SEA - 1.6, hz + uz * 4, 3.0), (hx + ux * 14, SEA - 2, hz + uz * 14, 2.2)], 1, "red_terracotta", only=["dark_prismarine", "green_concrete", "water", "air"], flat=.5)
    for k in range(5):
        for sgn in (-1, 1):
            a = 6 + k * 2; b = 3.9 - k * .45
            px, pz = hx + ux * a - uz * b * sgn, hz + uz * a + ux * b * sgn
            w.tube([(px, SEA + 2.4, pz, .7), (px, SEA - .4, pz, .3)], 1, "quartz_block")
    for sgn in (-1, 1):
        px, pz = hx + ux * 7 - uz * 4.6 * sgn, hz + uz * 7 + ux * 4.6 * sgn
        w.ball(px, SEA + 5, pz, 1.6, 1.4, 1.6, "ochre_froglight"); w.set(round(px + ux - uz * sgn), SEA + 5, round(pz + uz + ux * sgn), "black_concrete")
        for k in range(4): w.tube([(hx - ux * (k * 2) - uz * 4 * sgn, SEA + 4, hz - uz * (k * 2) + ux * 4 * sgn, .8), (hx - ux * (k * 2 + 5) - uz * 6 * sgn, SEA + 8 - k, hz - uz * (k * 2 + 5) + ux * 6 * sgn, .3)], 1, "warped_wart_block")
    w.points["hidden_coast"] = (x, y + 1, z)


# ---------------------------------------------------------------- 남쪽 숲과 항구

def south_forest(w):
    """남쪽 길가의 작은 볼거리: 나무꾼의 오두막, 쓰러진 룬 돌, 사냥꾼의 덫."""
    x, z = -58, 152; y = w.g(x, z)
    no.sod_house(80, 9, 9, 4).place(w, x, y, z, 1)
    for i in range(4): w.box(x + 8, w.g(x + 8, z + 4) + 1 + i // 2, z + 3 + i % 2, x + 12, w.g(x + 8, z + 4) + 1 + i // 2, z + 3 + i % 2, "spruce_log[axis=x]")
    w.set(x + 9, w.g(x + 9, z) + 1, z, "stripped_spruce_log"); w.set(x + 9, w.g(x + 9, z) + 2, z, "iron_bars")
    for a, b in ((-9, 4), (-10, -5), (4, 10), (11, -7)): w.set(x + a, w.g(x + a, z + b) + 1, z + b, "spruce_log")
    # 쓰러진 룬 돌: 땅에 누운 큰 비석과 서 있는 두 개
    x, z = 4, 165; y = w.g(x, z)
    w.box(x - 6, y, z - 1, x + 6, y + 1, z + 2, "stone"); w.box(x + 7, y, z, x + 7, y + 1, z + 1, "stone"); w.box(x - 5, y + 1, z, x + 5, y + 1, z + 1, no.EDGE)
    for i in range(-4, 5, 2): w.set(x + i, y + 1, z + (i // 2) % 2, "chiseled_stone_bricks")
    for a, b, s in ((-10, -4, 1), (9, -5, 2)): bl.standing_stone(s, 6, "stone", rune="chiseled_stone_bricks").place(w, x + a, w.g(x + a, z + b), z + b, s)
    # 사냥꾼의 덫: 구덩이 위의 나뭇가지, 매달린 그물
    x, z = 60, 158; y = w.g(x, z)
    w.box(x - 2, y - 3, z - 2, x + 2, y, z + 2, "air"); w.box(x - 2, y - 4, z - 2, x + 2, y - 4, z + 2, "coarse_dirt"); w.walls(x - 3, y, z - 3, x + 3, y, z + 3, "coarse_dirt")
    for a in range(-2, 3): w.set(x + a, y - 3, z + a, "pointed_dripstone"); w.set(x + a, y, z, "spruce_trapdoor[half=top]"); w.set(x, y, z + a, "spruce_trapdoor[half=top]")
    w.box(x + 1, y - 3, z + 2, x + 1, y, z + 2, "ladder[facing=north]")
    bl.tent("brown", 2, 5).place(w, x - 8, w.g(x - 8, z + 6), z + 6, 1); w.set(x - 8, w.g(x - 8, z + 1) + 1, z + 1, "campfire")


def harbor(w):
    """남동쪽 하구의 작은 항구. 문에서 내려온 길이 바다와 만난다."""
    x, z = HARBOR; y = SEA + 1
    for a, b, c, e in ((x - 22, z - 2, x + 4, z + 10), (x - 8, z + 5, x - 22, z + 20)):
        n = int(math.dist((a, b), (c, e)) * 2)
        dx, dz = (c - a) / n, (e - b) / n; L = math.hypot(dx, dz)
        for i in range(n + 1):
            for q in np.arange(-2.5, 2.6, .5):
                px, pz = round(a + dx * i - dz / L * q), round(b + dz * i + dx / L * q)
                w.set(px, y, pz, no.PLANK if abs(q) < 1.6 else "dark_oak_planks"); w.box(px, y + 1, pz, px, y + 4, pz, "air")
            if i % 12 == 6:
                for s in (-1, 1):
                    px, pz = round(a + dx * i - dz / L * 3 * s), round(b + dz * i + dx / L * 3 * s)
                    w.box(px, y - 9, pz, px, y + 1, pz, "spruce_log"); w.set(px, y + 2, pz, "lantern" if s > 0 else "spruce_fence")
    bl.ship(29, 7, "dark_oak").place(w, x + 10, SEA, z + 26, 3); bl.ship(19, 5, "spruce", ("blue_wool", "white_wool"), 12).place(w, x + 16, SEA, z + 2, 0)
    for i, (a, b, k) in enumerate(((-36, -14, 0), (-46, 6, 3), (-32, 14, 2))):
        no.sod_house(90 + i, 9, 11, 4).place(w, x + a, SEA + 3, z + b, k)
    for a, b in ((-24, -8), (-23, -7), (-24, -6), (-26, 6)): w.set(x + a, w.g(x + a, z + b) + 1, z + b, "barrel[facing=up]")


SHOTS = [
    ("00_bird", (0, 330, 330), (0, 60, -30), {"fog": 1 / 4000}),
    ("01_gate", (-30, 90, 116), (4, 84, 78), {}), ("01b_gate_front", (0, 74, 126), (0, 88, 78), {}), ("01c_north_gate", (0, 80, -104), (0, 82, -78), {}), ("01d_tower", (74, 96, -84), (88, 88, -52), {}),
    ("02_plaza", (0, 83, 62), (0, 92, 0), {}), ("03_portals", (-44, 104, 46), (6, 82, -6), {}), ("04_village", (-96, 132, 96), (10, 76, -6), {}), ("04b_street", (-42, 80, 24), (-56, 79, -20), {}), ("04c_hall", (30, 84, -20), (52, 82, -44), {}),
    ("05_portal_near", (10, 82, 6), (28, 84, 12), {}), ("06_hill", (50, 118, -86), (-8, 84, -160), {}), ("06b_camp", (-26, 90, -159), (-37, 84, -174), {}), ("06c_wolves", (-20, 84, -102), (-30, 78, -116), {}), ("07_swamp", (-96, 92, 60), (-168, 62, -10), {}), ("08_battle", (118, 104, 84), (176, 84, -20), {}),
    ("09_valley", (8, 150, -222), (-2, 90, -270), {}), ("10_valley_in", (0, 96, -226), (-2, 100, -290), {}), ("10b_valley_back", (-10, 100, -278), (6, 92, -236), {}), ("11_barrow", (176, 104, 40), (232, 88, 0), {}), ("12_barrow_in", (221, 91, 0), (238, 88, 0), {"gain": 1.5}),
    ("13_harbor", (196, 88, 236), (150, 64, 188), {}), ("14_hidden", (322, 112, 432), (322, 64, 330), {}), ("14b_serpent", (366, 90, 350), (376, 62, 306), {}), ("15_hidden_in", (322, 74, 366), (326, 76, 308), {}), ("16_wall", (-196, 150, 60), (-262, 120, -30), {}), ("17_river", (120, 96, 60), (92, 72, -60), {}),
]
