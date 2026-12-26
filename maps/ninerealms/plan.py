"""디자인 v7의 수치. 사냥터 자리, 보스방, 불씨의 좌표와, 그것을 땅에 옮기는 도구.

GROUNDS의 좌표는 도착 지점이 (0, 0)이고 동쪽이 +x, 남쪽이 +z다. 세계의 좌표는 ORIGIN을 더한 값이다.
몬스터는 자리의 가운데에서 3칸(7x7칸) 안에서만 나온다. 그 밖으로 한 칸의 테두리를 두르고, 19x19칸은 싸울 수 있게 비운다."""
import math
import numpy as np
from vox import *
from land import *
import build as bl

ORIGIN = dict(alfheim=(0, 120), nidavellir=(-30, 80), vanaheim=(0, 190), niflheim=(0, 190), helheim=(30, 170), jotunheim=(160, -110), muspelheim=(0, 215))

# 사냥터: 이름, 구역(x0, z0, x1, z1), 자리(x, z, 가장 낮은 레벨, 가장 높은 레벨, 몬스터), 정예
GROUNDS = {
    "alfheim": [
        ("dusk_forest", "저무는 숲", (50, -70, 185, 50), [(80, -15, 20, 22, "나비 4, 병사 4"), (125, 20, 22, 25, "나비 5, 병사 5"), (140, -40, 25, 27, "나비 5, 병사 5")], None),
        ("mirror_lake", "거울 호수", (-38, -140, 48, -45), [(-10, -65, 26, 29, "궁수 3, 골렘 5"), (30, -100, 29, 32, "궁수 4, 골렘 6"), (-25, -115, 32, 34, "궁수 4, 골렘 6")], None),
        ("smith_road", "대장장이의 길", (-160, -245, -40, -110), [(-85, -130, 33, 35, "병사 5, 골렘 3"), (-130, -165, 35, 38, "병사 6, 골렘 4"), (-95, -210, 38, 40, "병사 6, 골렘 4")], (-60, -185, "날개 단 파수꾼"))],
    "nidavellir": [
        ("abandoned_mine", "버려진 갱도", (25, -60, 155, 55), [(55, -10, 30, 32, "광부 4, 하이에나 4"), (100, 25, 32, 35, "광부 5, 하이에나 5"), (125, -30, 35, 37, "광부 5, 하이에나 5")], None),
        ("gnoll_wall", "놀 왕국 성벽", (45, -195, 155, -70), [(120, -95, 36, 39, "투창병 3, 갑옷 놀 5"), (75, -125, 39, 42, "투창병 4, 갑옷 놀 6"), (110, -165, 42, 44, "투창병 4, 갑옷 놀 6")], None),
        ("glowing_vein", "빛나는 광맥", (-105, -220, 40, -115), [(15, -175, 43, 45, "근위병 5, 갑옷 놀 3"), (-35, -145, 45, 48, "근위병 6, 갑옷 놀 4"), (-60, -195, 48, 50, "근위병 6, 갑옷 놀 4")], (-85, -150, "광맥 포식자"))],
    "vanaheim": [
        ("goblin_forest", "고블린 숲", (60, -165, 205, 5), [(80, -60, 20, 29, "칼잡이 4, 투척병 2, 기수 2"), (125, -25, 29, 38, "칼잡이 5, 투척병 2, 기수 3"), (170, -55, 38, 47, "칼잡이 5, 투척병 2, 기수 3"), (130, -85, 47, 56, "칼잡이 5, 투척병 2, 기수 3"), (180, -110, 56, 65, "칼잡이 5, 투척병 2, 기수 3")], (160, -150, "고블린 주술사")),
        ("orc_plain", "오크 평원", (-55, -290, 57, -125), [(0, -145, 30, 37, "전사 4, 투척병 2, 방패병 2"), (45, -180, 37, 45, "전사 5, 투척병 2, 방패병 3"), (-15, -205, 45, 53, "전사 5, 투척병 2, 방패병 3"), (35, -240, 53, 60, "전사 5, 투척병 2, 방패병 3")], (-15, -265, "오크 싸움대장")),
        ("troll_swamp", "트롤 늪", (-190, -115, -60, 15), [(-80, -50, 50, 57, "사냥꾼 5, 늪 트롤 3"), (-125, -10, 57, 64, "사냥꾼 6, 늪 트롤 4"), (-165, -55, 64, 70, "사냥꾼 6, 늪 트롤 4")], (-125, -90, "늙은 트롤")),
        ("ogre_plateau", "오거 고원", (-205, -285, -75, -140), [(-100, -160, 60, 65, "파괴자 3, 바위꾼 1"), (-150, -195, 65, 70, "파괴자 4, 바위꾼 2"), (-105, -235, 70, 75, "파괴자 4, 바위꾼 2")], (-155, -262, "오거 문지기"))],
    "niflheim": [
        ("mist_field", "안개 들판", (-85, -122, 80, -28), [(0, -50, 15, 20, "좀비 4, 사냥개 4"), (50, -80, 20, 25, "좀비 5, 사냥개 5"), (-5, -102, 25, 30, "좀비 5, 사냥개 5"), (-55, -75, 30, 35, "좀비 5, 사냥개 5")], None),
        ("ice_graveyard", "얼음 묘지", (-60, -225, 85, -125), [(-35, -140, 33, 38, "궁수 3, 얼음 좀비 5"), (20, -150, 38, 43, "궁수 4, 얼음 좀비 6"), (55, -195, 43, 48, "궁수 4, 얼음 좀비 6"), (0, -207, 48, 52, "궁수 4, 얼음 좀비 6")], None),
        ("elivagar_bank", "엘리바가르 강가", (-60, -325, 105, -235), [(-30, -255, 50, 57, "전사 5, 얼음 좀비 3"), (25, -275, 57, 64, "전사 6, 얼음 좀비 4"), (75, -250, 64, 70, "전사 6, 얼음 좀비 4")], (75, -303, "서리 거인의 시체"))],
    "helheim": [
        ("outer_hall", "궁전 바깥 홀", (-70, -215, 70, -125), [(0, -145, 60, 62, "망자 4, 망령 4"), (-40, -185, 62, 63, "망자 5, 망령 5"), (15, -200, 63, 65, "망자 5, 망령 5")], None),
        ("hunger_hall", "굶주림의 식당", (-70, -325, 70, -225), [(40, -245, 64, 66, "저주 2, 전사 4, 파수병 2"), (-15, -255, 66, 68, "저주 2, 전사 5, 파수병 3"), (30, -295, 68, 70, "저주 2, 전사 5, 파수병 3")], (-25, -305, "저승 사냥개"))],
    "jotunheim": [
        ("wolf_pass", "늑대 고개", (-180, -75, -35, 15), [(-60, -15, 70, 72, "거대 늑대 8"), (-105, -45, 72, 74, "거대 늑대 10"), (-155, -20, 74, 76, "거대 늑대 10")], None),
        ("tiger_valley", "산군의 골짜기", (-185, 205, -35, 295), [(-60, 235, 73, 75, "산군 6"), (-110, 265, 75, 77, "산군 8"), (-160, 235, 77, 79, "산군 8")], None),
        ("giant_stones", "거인의 돌밭", (-10, 45, 75, 190), [(20, 65, 75, 77, "전사 3, 바위꾼 1"), (45, 115, 77, 80, "전사 4, 바위꾼 2"), (15, 160, 80, 82, "전사 4, 바위꾼 2")], None),
        ("broken_road", "무너진 산길", (-310, 35, -210, 190), [(-235, 60, 80, 82, "곰 2, 늑대 2, 전사 2"), (-265, 110, 82, 84, "곰 2, 늑대 3, 전사 3"), (-235, 160, 84, 85, "곰 2, 늑대 3, 전사 3")], (-290, 170, "돌심장 거인"))],
    "muspelheim": [
        ("ash_plain", "잿빛 들판", (-60, -125, 85, -28), [(0, -50, 80, 82, "사냥개 4, 병사 4"), (50, -80, 82, 85, "사냥개 5, 병사 5"), (-5, -102, 85, 87, "사냥개 5, 병사 5")], None),
        ("lava_river", "용암 강", (-65, -215, 95, -138), [(-35, -155, 86, 88, "투척병 2, 흑요석 3"), (20, -170, 88, 91, "투척병 3, 흑요석 3"), (68, -195, 91, 93, "투척병 3, 흑요석 3")], None),
        ("volcano_foot", "화산 기슭", (-75, -330, 75, -225), [(15, -240, 92, 94, "검사 3, 흑요석 2"), (-40, -250, 94, 97, "검사 4, 흑요석 2"), (-15, -295, 97, 99, "검사 4, 흑요석 2")], (40, -305, "불의 기수"))],
}


class At:
    """도착 지점이 (0, 0)인 좌표로 쌓는 도구. 도면의 숫자를 그대로 적을 수 있다. 높이는 그대로다."""
    def __init__(self, w, ox, oz): self.w, self.ox, self.oz, self.X, self.Z = w, ox, oz, w.X - ox, w.Z - oz

    def p(self, x, z): return x + self.ox, z + self.oz

    def box(self, x0, y0, z0, x1, y1, z1, b, only=None): self.w.box(x0 + self.ox, y0, z0 + self.oz, x1 + self.ox, y1, z1 + self.oz, b, only)

    def set(self, x, y, z, b, data=None): self.w.set(x + self.ox, y, z + self.oz, b, data)

    def get(self, x, y, z): return self.w.get(x + self.ox, y, z + self.oz)

    def g(self, x, z): return self.w.g(x + self.ox, z + self.oz)

    def dist(self, x, z): return self.w.dist(x + self.ox, z + self.oz)

    def cyl(self, x, z, r, y0, y1, b, **k): self.w.cyl(x + self.ox, z + self.oz, r, y0, y1, b, **k)

    def ball(self, x, y, z, rx, ry, rz, b, **k): self.w.ball(x + self.ox, y, z + self.oz, rx, ry, rz, b, **k)

    def tube(self, pts, r, b, **k): self.w.tube([(p[0] + self.ox, p[1], p[2] + self.oz, *p[3:]) for p in pts], r, b, **k)

    def line(self, a, b, block, only=None): self.w.line((a[0] + self.ox, a[1], a[2] + self.oz), (b[0] + self.ox, b[1], b[2] + self.oz), block, only)

    def shape(self, x0, y0, z0, x1, y1, z1, f, b, only=None): self.w.shape(x0 + self.ox, y0, z0 + self.oz, x1 + self.ox, y1, z1 + self.oz, lambda X, Y, Z: f(X - self.ox, Y, Z - self.oz), b, only)

    def place(self, s, x, y, z, k=0, only=None): s.place(self.w, x + self.ox, y, z + self.oz, k, only)

    def point(self, name, x, y, z, *yaw): self.w.points[name] = (x + self.ox, y, z + self.oz, *yaw)


class Plan:
    """한 세계의 자리들. 세계의 좌표로 바꿔 두고, 땅을 고르고 바닥을 깐다."""

    def __init__(self, name):
        self.name, (self.ox, self.oz) = name, ORIGIN[name]
        self.spots = []        # [사냥터, 번호 또는 'elite', x, z, 바닥 높이]
        self.label = {}
        for g, label, box, ps, el in GROUNDS[name]:
            self.label[g] = (label, ps[0][2], ps[-1][3], box)
            self.spots += [[g, i + 1, *self.at(p[0], p[1]), None] for i, p in enumerate(ps)]
            if el: self.spots.append([g, "elite", *self.at(el[0], el[1]), None])

    def at(self, x, z): return x + self.ox, z + self.oz

    def busy(self, x, z, r=11): return any(max(abs(x - s[2]), abs(z - s[3])) < r for s in self.spots)

    def of(self, ground): return [s for s in self.spots if s[0] == ground]

    def spot(self, ground, i): return next(s for s in self.spots if s[0] == ground and s[1] == i)

    def near(self, w, *grounds):
        """가장 가까운 자리까지의 거리. 네모난 자리라서 네모로 잰다."""
        d = [np.maximum(np.abs(w.X - s[2]), np.abs(w.Z - s[3])) for s in self.spots if not grounds or s[0] in grounds]
        return np.minimum.reduce(d)

    def level(self, w, H, y=None, r=10, fall=9, least=None):
        """자리마다 19x19칸을 고른다. y는 숫자, {사냥터: 숫자}, 또는 None(그 자리의 땅 높이)."""
        for s in self.spots:
            v = y.get(s[0]) if isinstance(y, dict) else y
            if v is None:
                a, b = s[3] + w.half, s[2] + w.half
                v = int(round(float(np.median(H[a - 6:a + 7, b - 6:b + 7]))))
                if least is not None: v = max(v, least)
            s[4] = v
            H = flat_box(w, H, s[2] - r, s[3] - r, s[2] + r, s[3] + r, v, fall)
        return H

    def floor(self, w, skins, r=9):
        """skins: {사냥터: (바닥, 테두리)}. 19x19칸을 비우고 7x7칸과 한 줄의 테두리를 깐다."""
        for g, i, x, z, y in self.spots:
            if g not in skins: continue
            a, b = skins[g]
            w.box(x - r, y + 1, z - r, x + r, y + 7, z + r, "air")
            w.box(x - r, y - 2, z - r, x + r, y, z + r, "dirt", only=["air", "water", "lava"])
            w.box(x - 4, y, z - 4, x + 4, y, z + 4, b); w.box(x - 3, y, z - 3, x + 3, y, z + 3, a)
            w.H[z - r + w.half:z + r + 1 + w.half, x - r + w.half:x + r + 1 + w.half] = y

    def finish(self, w, y0, y1):
        """구역과 자리의 좌표를 적고, 자리가 비었는지 본다. y0, y1은 {사냥터: 높이} 또는 숫자."""
        solid = w.solid_table(); pick = lambda v, g: v[g] if isinstance(v, dict) else v
        for g, (_, _, _, (a, b, c, d)) in self.label.items():
            x0, z0 = self.at(a, b); x1, z1 = self.at(c, d); w.areas[g] = (x0, pick(y0, g), z0, x1, pick(y1, g), z1)
        for g, i, x, z, y in self.spots:
            w.points[f"spot_{g}_{i}"] = (x, y + 1, z)
            q = w.b[y - w.ymin:y - w.ymin + 5, z - 3 + w.half:z + 4 + w.half, x - 3 + w.half:x + 4 + w.half]
            bad = int((~solid[q[0]]).sum() + np.isin(q[1:], [0, B("light[level=15]")], invert=True).sum())
            if bad: print("  몬스터 자리가 막힘:", g, i, (x, y, z), bad)
            wide = w.b[y - w.ymin + 1:y - w.ymin + 5, z - 9 + w.half:z + 10 + w.half, x - 9 + w.half:x + 10 + w.half]
            n = int(solid[wide].any(0).sum())
            if n: print("  싸울 자리에 걸리는 기둥:", g, i, (x, y, z), n, sorted({PAL[k].split("[")[0] for k in np.unique(wide) if solid[k]}))

    def sign(self, w, ground, x, z, rot=0, wood="spruce", y=None):
        """갈림길의 레벨 표지. 돌 받침 위에 이름과 레벨을 적는다."""
        label, lo, hi, _ = self.label[ground]
        y = w.g(x, z) if y is None else y
        w.box(x, y - 1, z, x, y + 1, z, f"stripped_{wood}_" + ("stem" if wood in ("crimson", "warped") else "log"))
        w.set(x, y + 2, z, f"{wood}_sign[rotation={rot}]", bl.sign_data("", label, f"레벨 {lo}~{hi}"))


# ---------------------------------------------------------------- 보스방

# 장치의 자리. 전장의 가운데가 (0, 0)
ROOMS = {
    "volund": dict(size=(67, 67), chain=[(-26, 0), (26, 0), (-13, -22), (-13, 22), (13, -22), (13, 22)], anvil=[(-5, -28), (5, -28)]),
    "gnoll": dict(size=(71, 63), prop=[(-22, -12), (-22, 12), (22, -12), (22, 12)], powder=[(-9, 26), (9, 26)]),
    "fafnir": dict(size=(73, 69), pit=[(-23, -17), (-23, 17), (23, -17), (23, 17), (0, 27)], gate=[(-10, -28)], perch=[(11, -28)]),
    "orc": dict(size=(61, 61), flag=[(0, -26), (-26, 6), (26, 6)], stake=[(-18, -18), (-18, 18), (18, -18), (18, 18)]),
    "goblin": dict(size=(65, 61), lever=[(-26, 0), (26, 0), (-13, -22), (-13, 22), (13, -22), (13, 22)], chest=[(-24, -16), (-24, 16), (24, -16), (24, 16)]),
    "troll": dict(size=(73, 67), rope=[(-23, -16), (-23, 16), (23, -16), (23, 16)], brazier=[(-29, 0), (29, 0), (-13, -24), (13, -24), (0, 26)], torch=[(-16, 24)]),
    "ogre": dict(size=(79, 69), pot=[(-25, -19), (-25, 19), (25, -19), (25, 19)], board=[(-12, -29), (12, -29)]),
    "tomb": dict(size=(61, 77), pillar=[(-19, -18), (-19, 18), (19, -18), (19, 18), (-25, -6), (-25, 6), (25, -6), (25, 6)], brazier=[(-9, 26), (9, 26)]),
    "garm": dict(size=(71, 63), stake=[(-24, -14), (-24, 14), (24, -14), (24, 14), (-24, 0), (24, 0)], shade=[(-27, -23), (-27, 23), (27, -23), (27, 23)]),
    "hrungnir": dict(size=(71, 71), plate=[(-24, -14), (24, -14), (0, 28)], heart=[(0, -24), (-21, 12), (21, 12)]),
    "surtr": dict(size=(101, 101), root=[(-32, -26), (32, -26), (-32, 0), (32, 0), (-32, 26), (32, 26)], frost=[(-10, 43), (10, 43)]),
}


def room_edge(kind, a, c, lobes=0, amp=0.0, power=2.0):
    """방의 윤곽. 1보다 작으면 안이다. power가 크면 네모에 가깝고, lobes와 amp는 굴곡을 준다."""
    W, L = ROOMS[kind]["size"]; h, k = W / 2, L / 2
    r = (np.abs(a / h) ** power + np.abs(c / k) ** power) ** (1 / power)
    return r + (amp * (1 - np.cos(np.arctan2(c / k, a / h) * lobes)) / 2 if lobes else 0)


def arena(w, x, y, z, edge, block, height, deep=3, under=None):
    """edge(X, Z) <= 1인 곳에 바닥을 깔고 위를 비운다. 바닥의 참/거짓 지도를 돌려준다."""
    m = edge(w.X - x, w.Z - z) <= 1
    j, i = np.nonzero(m); a, b = j.min(), i.min(); c, d = j.max() + 1, i.max() + 1; q = m[a:c, b:d]; k = y - w.ymin
    v = w.b[:, a:c, b:d]
    v[k + 1:k + 1 + height][np.broadcast_to(q, (height, *q.shape))] = 0
    v[k - deep:k][np.broadcast_to(q, (deep, *q.shape))] = B(under or block)
    v[k][q] = B(block); w.H[m] = y
    return m


def fill(w, m, y0, y1, block, only=None):
    """m인 칸마다 y0에서 y1까지 채운다. y0, y1은 숫자이거나 칸마다 다른 높이."""
    j, i = np.nonzero(m)
    if not len(j): return
    s = np.s_[j.min():j.max() + 1, i.min():i.max() + 1]; q = m[s]; a = np.broadcast_to(np.asarray(y0), m.shape)[s]; b = np.broadcast_to(np.asarray(y1), m.shape)[s]
    lo, hi = int(np.floor(a[q].min())), int(np.floor(b[q].max())); Y = np.arange(lo, hi + 1)[:, None, None]
    w.put(i.min() - w.half, lo, j.min() - w.half, q[None] & (Y >= np.floor(a)) & (Y <= np.floor(b)), block, only)


def rim(m, n=1):
    """바닥의 가장자리 n줄."""
    e = m.copy()
    for _ in range(n): e[1:-1, 1:-1] &= e[:-2, 1:-1] & e[2:, 1:-1] & e[1:-1, :-2] & e[1:-1, 2:]
    return m & ~e


def mark(w, x, y, z, kind, prefix):
    """장치의 좌표를 적는다. y는 바닥 블록의 높이."""
    for part_, ps in ROOMS[kind].items():
        if part_ == "size": continue
        for i, (a, c) in enumerate(ps): w.points[f"{prefix}_{part_}_{i + 1}"] = (x + a, y + 1, z + c)
    w.points[f"boss_{prefix}"] = (x, y + 1, z)


def altar(w, x, y, z, stone, trim, stair, fire):
    """불씨를 놓는 봉헌대. 5칸, 3칸, 1칸의 세 단. 네 면에 계단이 있다. y는 바닥 블록의 높이."""
    w.box(x - 2, y + 1, z - 2, x + 2, y + 1, z + 2, stone); w.box(x - 1, y + 2, z - 1, x + 1, y + 2, z + 1, trim); w.set(x, y + 3, z, stone); w.set(x, y + 4, z, fire)
    for q in range(-1, 2):
        w.set(x + q, y + 1, z - 2, f"{stair}[facing=south]"); w.set(x + q, y + 1, z + 2, f"{stair}[facing=north]"); w.set(x - 2, y + 1, z + q, f"{stair}[facing=east]"); w.set(x + 2, y + 1, z + q, f"{stair}[facing=west]")
    for a in (-2, 2):
        for c in (-2, 2): w.set(x + a, y + 1, z + c, trim)


# ---------------------------------------------------------------- 길과 물, 절벽

def pave(w, d, width, block, edge, only=None):
    """길 하나에 재료 하나, 가장자리 한 줄."""
    m = np.abs(w.H) < 9999
    w.paint(m & (d >= width) & (d < width + 1.05), edge, only); w.paint(m & (d < width), block, only)


def lamps(w, pts, post, gap=26, side=4.6, seed=0, skip=None):
    """길을 따라 좌우를 번갈아 등불을 세운다. post는 Struct."""
    run = gap * .5; sgn = 1
    for a, b in zip(pts, pts[1:]):
        L = math.dist(a[:2], b[:2])
        if L < .01: continue
        ux, uz = (b[0] - a[0]) / L, (b[1] - a[1]) / L
        while run <= L:
            x, z = round(a[0] + ux * run - uz * side * sgn), round(a[1] + uz * run + ux * side * sgn); run += gap; sgn = -sgn
            if skip is None or not skip(x, z): post.place(w, x, w.g(x, z), z, 0, only="air")
        run -= L


def shade_rock(w, rock, dark, light=None, y0=-60, y1=400, seed=3, step=13, only=None):
    """한 가지 돌로 된 절벽에 결을 넣는다. 어두운 돌은 얇은 층으로만, 밝은 돌은 더 드물게."""
    a, d = B(rock), B(dark); l = B(light) if light else None
    j = w.noise(70, 3, seed) * 7 + w.noise(16, 2, seed + 1) * 1.6
    for k in range(max(0, y0 - w.ymin), min(w.b.shape[0], y1 - w.ymin)):
        t = np.floor(k + j) % step; v = w.b[k]; m = v == a
        v[m & (t < 2)] = d
        if light: v[m & (t == step // 2)] = l


def fall(w, x, z, dx, dz, width, top, bottom, only_sheet=True):
    """절벽 앞에 떨어지는 얇은 물. (dx, dz)는 물이 떨어지는 쪽. 땅 높이를 보고 절벽 바로 앞에 붙인다."""
    ux, uz = -dz, dx
    for i in np.arange(-width / 2, width / 2 + .1, .5):
        px, pz = x + ux * i, z + uz * i; land = False
        for k in range(60):
            a, b = round(px + dx * k), round(pz + dz * k); g = w.g(a, b)
            if g >= top - 2: land = True
            elif land: break
        else: continue
        for q in range(-4, 1):
            c, e = round(px + dx * (k + q - .5)), round(pz + dz * (k + q - .5))
            if w.g(c, e) >= top - 3:
                for yy in range(top + 1, top + 5): w.set(c, yy, e, "air")
                w.set(c, top, e, "water"); w.set(c, top - 1, e, "gravel")
        for yy in range(bottom, top + 1):
            if w.get(a, yy, b) == "air" or "water" in w.get(a, yy, b): w.set(a, yy, b, "water[level=8]")
