"""땅속을 파는 도구. 굴마다 바닥은 재료 하나이고, w.H에는 지금 다루는 굴의 바닥 높이를 적는다.
굴이 위아래로 겹치므로, 굴 하나를 파고 꾸민 다음에 다음 굴을 판다."""
import math
import numpy as np
import build as bl
from vox import *


def hollow(w, m, F, C):
    """m인 칸마다 F 위에서 C까지 비운다."""
    F, C = np.floor(F), np.floor(C); zz, xx = np.nonzero(m); s = np.s_[zz.min():zz.max() + 1, xx.min():xx.max() + 1]
    k0, k1 = max(1, int(F[m].min()) - w.ymin), min(w.b.shape[0] - 2, int(C[m].max()) + 1 - w.ymin)
    for k in range(k0, k1 + 1):
        y = k + w.ymin; v = w.b[k][s]; v[m[s] & (y > F[s]) & (y <= C[s])] = 0
    w.H[m] = F[m]


class Cave:
    """벽이 울퉁불퉁한 굴. D는 가운데가 0, 벽이 1이다."""
    def __init__(self, w, x, y, z, rx, rz, h, floor, seed=0, wall=.14, power=.5, low=3, amp=0.0):
        self.x, self.y, self.z = x, y, z
        n = w.noise(46, 4, seed + 11) * wall + w.noise(15, 3, seed + 12) * wall * .35
        self.D = np.hypot((w.X - x) / rx, (w.Z - z) / rz) + n; self.m = self.D < 1
        F = y + smooth(.84, 1.0, self.D) * 5 + w.noise(38, 3, seed + 13) * amp * smooth(.2, .5, self.D)
        self.C = y + low + h * np.clip(1 - self.D ** 2, 0, 1) ** power * (1 + .2 * w.noise(30, 4, seed + 14))
        hollow(w, self.m, F, self.C); w.paint(self.m & (self.D < .86), floor)

    def inside(self, w, lim=.9): return lambda a, b: self.D[int(b) + w.half, int(a) + w.half] < lim


def ceiling(w, x, z, y):
    """y 위에서 처음 만나는 천장의 높이."""
    col = w.b[y + 2 - w.ymin:, int(z) + w.half, int(x) + w.half]; q = np.flatnonzero(col)
    return w.ymax if len(q) == 0 else y + 2 + int(q[0])


def drip(w, cave, gap, seed, block, most=14, lamp=None, near=None):
    """천장에 달린 돌. 싸우는 자리에는 내려오지 않게 짧게 만든다."""
    g = bl.rng(seed)
    for x, z in w.scatter((cave.D < .95) & (cave.D > .15), gap, seed):
        y = cave.y; c = ceiling(w, x, z, y); L = min(most, (c - y - 9) * g.uniform(.3, .8))
        if L < 3: continue
        w.tube([(x, c + 2, z, 1 + L * .12), (x + g.uniform(-1, 1), c - L, z + g.uniform(-1, 1), .3)], 1, block, rough=.2, seed=seed)
        if lamp and g.random() < .5: q = int(c - L) - 1; w.box(x, q - 2, z, x, q, z, "iron_chain"); w.set(x, q - 3, z, lamp)


def half_step(F):
    """반 칸씩 오르내리는 높이: (꽉 찬 블록의 높이, 반 블록을 얹을지)."""
    q = np.round(F * 2) / 2; base = np.floor(q); return base, q > base


def way(w, pts, r, rock, floor, slab, seed=0, h=1.3, edge=None):
    """(x, z, y)를 잇는 굴. 반 블록으로 이어져 뛰지 않고 걸어간다."""
    seg = [math.dist(p[:2], q[:2]) for p, q in zip(pts, pts[1:])]; t = np.concatenate([[0], np.cumsum(seg)]) / sum(seg)
    d, a = w.path_dist([p[:2] for p in pts]); Fy = np.interp(a.ravel(), t, [p[2] for p in pts]).reshape(a.shape)
    rr = r * (1 + .16 * w.noise(11, 2, seed + 50)); m = d < rr; base, half = half_step(Fy)
    C = base + 2 + r * h * np.sqrt(np.clip(1 - (d / rr) ** 2, 0, 1)); hollow(w, m, base, C)
    lo, hi = int(base[m].min()), int(base[m].max())
    for y in range(lo - 4, hi + 1):       # 굴 바닥이 허공이면 메운다
        v = w.b[y - w.ymin]; v[m & (y <= base) & (y > base - 4) & (v == 0)] = B(rock)
    w.paint(m, floor)
    if edge: w.paint(m & (d > rr - 1.2), edge)
    k = np.nonzero(m & half); w.b[base[k].astype(int) + 1 - w.ymin, k[0], k[1]] = B(slab)
    return d


def frames(w, pts, r, log, plank, gap=14, lamp="lantern[hanging=true]", skip=None):
    """굴을 받치는 나무 틀. 기둥은 길의 바깥에 선다."""
    run = gap * .6
    for p, q in zip(pts, pts[1:]):
        L = math.dist(p[:2], q[:2])
        if L < .01: continue
        ux, uz = (q[0] - p[0]) / L, (q[1] - p[1]) / L
        while run < L:
            x, z = p[0] + ux * run, p[1] + uz * run; run += gap
            if skip and skip(round(x), round(z)): continue
            y = w.g(x, z); e = [(round(x - uz * r * s), round(z + ux * r * s)) for s in (-1, 1)]; top = y + r + 2
            for a, b in e: w.box(a, w.g(a, b), b, a, top, b, log)
            w.line((e[0][0], top + 1, e[0][1]), (e[1][0], top + 1, e[1][1]), plank); w.set(round(x), top, round(z), lamp) if lamp else None
        run -= L


def spiral(w, x, z, y1, y0, r0, r1, turns, a0, block, slab, rail, wall, turn=1):
    """가운데가 뚫린 나선 비탈. a0은 맨 위가 시작하는 방향(라디안), turn은 도는 방향."""
    d = w.dist(x, z); m = d <= r1 + .3; k = y1 - w.ymin; ring = (d > r1 + .3) & (d <= r1 + 2.3)
    for y in range(y0 - 2, y1 + 1): v = w.b[y - w.ymin]; v[ring & (v != 0)] = B(wall)
    for y in range(y0 + 1, y1 + 1): w.b[y - w.ymin][m] = 0
    w.b[y0 - w.ymin][m] = B(block); drop = (y1 - y0) / turns
    t = ((np.arctan2(w.Z - z, w.X - x) - a0) * turn / (2 * math.pi)) % 1
    on = m & (d >= r0)
    for n in range(int(math.ceil(turns))):
        s = t + n; q = on & (s <= turns); base, half = half_step(y1 - s * drop); j, i = np.nonzero(q); b = base[j, i].astype(int) - w.ymin
        for u in range(2): w.b[b - u, j, i] = B(block)
        h = half[j, i]; w.b[b[h] + 1, j[h], i[h]] = B(slab)
        e = q & (d < r0 + 1); j, i = np.nonzero(e); w.b[base[j, i].astype(int) + 1 - w.ymin, j, i] = B(block); w.b[base[j, i].astype(int) + 2 - w.ymin, j, i] = B(rail)
    w.H[m] = y0


def columns(w, cave, spots, gap, seed, block, r=(2.6, 4.4), top=None):
    """바닥에서 천장까지 이어진 돌기둥. 넓은 굴을 나누고 시야를 가린다. spots는 비워 둘 곳(참/거짓 지도)."""
    g = bl.rng(seed)
    for i, (x, z) in enumerate(w.scatter(spots & (cave.D < .86), gap, seed)):
        c = ceiling(w, x, z, cave.y); a = g.uniform(*r); q = (cave.y + c) / 2
        w.tube([(x, cave.y - 1, z, a * 1.35), (x + g.uniform(-1, 1), q, z + g.uniform(-1, 1), a * .72), (x, c + 2, z, a * 1.7)], a, block, rough=.22, seed=seed + i)
        w.H[int(z) + w.half - 5:int(z) + w.half + 6, int(x) + w.half - 5:int(x) + w.half + 6] = cave.y
