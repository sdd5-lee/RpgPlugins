"""여러 세계가 함께 쓰는 큰 건물의 뼈대. 앞은 남쪽(+z)이고 앞벽이 z=0, 뒤로 -z 방향이다.
한 면에는 주재료 하나만 쓴다. 다른 블록은 기둥, 들보, 테두리에만 온다."""
import math
import numpy as np
import build as bl
from vox import *


def longhall(W, L, h, wall, post, beam, roof, stair, barge, floor, base, up=1, step=5, eave=2, over=2, lit="ochre_froglight", glass=None, horns=None, front_open=0, back=True, base_h=1, ridge_cap=None, y0=0):
    """긴 집. W는 홀수인 너비, h는 벽 높이. up은 지붕이 한 칸 들어갈 때 오르는 높이(1이면 45도, 2면 가파름).
    front_open은 앞벽을 가운데에서 비우는 너비. (Struct, 용마루의 높이)를 돌려준다."""
    s = Struct(); R = W // 2; B0 = y0 + base_h
    s.box(-R - 1, y0 - 4, -L, R + 1, B0 - 1, 1, base); s.box(-R, B0, 1 - L, R, B0, 0, floor)
    s.box(-R + 1, B0 + 1, 2 - L, R - 1, B0 + h, -1, "air")
    y1 = B0 + h
    s.walls(-R, B0 + 1, 1 - L, R, y1, 0, wall)
    for z in range(0, -L, -1):
        k = -z % step == 0 or z == 1 - L
        for x in (-R, R):
            if k: s.box(x, B0, z, x, y1, z, post)
            elif glass and -z % step in (step // 2, (step + 1) // 2) and h >= 4:
                s.box(x, B0 + 2, z, x, B0 + max(3, h - 2), z, glass)
        for x in (-R, R): s.set(x, y1, z, f"{beam}[axis=z]" if beam.endswith(("log", "wood")) else beam)
    for x in range(-R, R + 1):
        if (x + R) % step == 0 or x == R:
            s.box(x, B0, 0, x, y1, 0, post); s.box(x, B0, 1 - L, x, y1, 1 - L, post)
    # 지붕
    a = R + eave; y = y1 + 1 - eave * up; zs, ze = over, 1 - L - over
    while a >= 0:
        for z in range(ze, zs + 1):
            edge = z in (zs, ze)
            for q in range(up):
                b = barge if edge else roof
                last = q == up - 1
                for sg, f in ((-1, "east"), (1, "west")):
                    if a == 0: s.set(0, y + q, z, b); continue
                    s.set(sg * a, y + q, z, b if edge or not last or not stair else f"{stair}[facing={f}]")
                    if not edge and a < R + eave: s.d.setdefault((sg * a, y - 1, z), roof)
        for z in (0, 1 - L):
            for q in range(up):
                if a > 0 and y + q > y1: s.box(-min(a - 1, R), y + q, z, min(a - 1, R), y + q, z, wall)
        a -= 1; y += up
    top = y - 1
    if ridge_cap:
        for z in range(ze, zs + 1): s.set(0, top + 1, z, ridge_cap)
    # 박공의 들보: 가로 두 줄과 가운데 기둥
    for z, d in ((0, 1), (1 - L, -1)):
        if z != 0 and not back: continue
        for yy in (y1, y1 + max(4, (top - y1) // 2)):
            r = R - max(0, (yy - y1) // up) - 1
            if r > 1: s.box(-r, yy, z, r, yy, z, f"{beam}[axis=x]" if beam.endswith(("log", "wood")) else beam)
        s.box(0, y1, z, 0, top - 1, z, post)
    if horns:      # 앞뒤 용마루 끝에서 엇갈려 올라간 판자
        for z in (zs, ze):
            for i in range(1, horns + 1):
                for sg in (-1, 1): s.set(sg * i, top + i, z, barge); s.set(sg * i, top + i - 1, z, barge)
    if front_open:
        o = front_open // 2; s.box(-o, B0 + 1, 0, o, y1 - 1, 0, "air")
    return s, top


def stairs(s, x0, x1, z, y1, y0, stair, side=None, f="north", dz=1):
    """(z, y1)에서 앞으로 한 칸씩 내려가는 계단."""
    n = y1 - y0
    for i in range(n):
        for x in range(x0, x1 + 1):
            s.set(x, y1 - i, z + dz * i, f"{stair}[facing={f}]")
            for q in range(1, 5): s.d.setdefault((x, y1 - i + q, z + dz * i), "air")
        if side:
            for x in (x0 - 1, x1 + 1): s.box(x, y0 - 2, z + dz * i, x, y1 - i, z + dz * i, side)


def ring3(w, x, y, z, r, block, thick=1.0, ang=0.0, wide=.7, node=None, gems=8):
    """세워진 고리. ang는 고리의 앞이 보는 쪽(라디안). (x, y, z)는 가운데."""
    nx, nz = math.cos(ang), math.sin(ang)

    def f(X, Y, Z):
        d = (X - x) * nx + (Z - z) * nz; u = -(X - x) * nz + (Z - z) * nx
        return (np.abs(d) <= wide) & (np.abs(np.hypot(u, Y - y) - r) <= thick)
    R = r + 2; w.shape(x - R, y - R, z - R, x + R, y + R, z + R, f, block)
    if node:
        for i in range(gems):
            t = i * 2 * math.pi / gems; w.set(round(x - nz * r * math.cos(t)), round(y + r * math.sin(t)), round(z + nx * r * math.cos(t)), node)


def banner(s, x, y, z, h, cloth, mark, bar="spruce_log", wide=2):
    """벽 앞에 거는 천 하나에 문양 하나. 끝이 뾰족하다. wide는 한쪽 너비."""
    s.box(x - wide - 1, y + 1, z, x + wide + 1, y + 1, z, f"{bar}[axis=x]")
    for i in range(h):
        for q in range(-wide, wide + 1):
            if i > h - 1 - wide and abs(q) > h - 1 - i: continue
            d = abs(q) + abs(i - h // 2 + 1)
            on = (q == 0 and i in (1, 3, 5)) if wide == 1 else d in (0, wide)      # 좁은 천에는 점 세 개, 넓은 천에는 마름모
            s.set(x + q, y - i, z, mark if mark and on else cloth)


def pillar(w, x, z, y0, y1, block, cap=None, r=1, base=None):
    w.box(x - r, y0, z - r, x + r, y1, z + r, block)
    if cap: w.box(x - r - 1, y1, z - r - 1, x + r + 1, y1, z + r + 1, cap)
    if base: w.box(x - r - 1, y0, z - r - 1, x + r + 1, y0, z + r + 1, base)


def boat_house(L=17, W=9, h=3, wall="spruce_planks", post="spruce_log", hull="dark_oak_planks", keel="stripped_spruce_wood", floor="oak_planks", base="cobblestone", lit="ochre_froglight", rise=6):
    """배를 뒤집어 지붕으로 얹은 집. 앞은 +z, 가운데가 원점이다."""
    s = Struct(); R, half = W // 2, L // 2; H2 = half + 2
    s.box(-R, -4, -half + 1, R, 0, half - 1, base); s.box(-R + 1, 0, -half + 2, R - 1, 0, half - 2, floor)
    s.walls(-R, 1, -half + 1, R, h, half - 1, wall)
    for x in (-R, R):
        for z in range(-half + 1, half, 4): s.box(x, 0, z, x, h, z, post)
        s.box(x, 0, half - 1, x, h, half - 1, post)
        for z in range(-half + 3, half - 1, 4): s.set(x, 2, z, lit)
    for z in range(-H2, H2 + 1):         # 뒤집힌 선체. 끝으로 갈수록 좁고 낮다
        t = abs(z) / H2; bw = (R + 1.6) * (1 - t ** 3.2); top = h + rise - 1.6 * t ** 2
        if bw < .5: continue
        for x in range(-math.ceil(bw), math.ceil(bw) + 1):
            q = abs(x) / bw
            if q > 1.02: continue
            y1 = h + (top - h) * math.sqrt(max(0, 1 - q ** 2.2)); q2 = min(1, (abs(x) + 1) / bw); y0 = h + (top - h) * math.sqrt(max(0, 1 - q2 ** 2.2))
            b = "stripped_spruce_wood" if z in (-half + 1, 0, half - 1) else hull
            for y in range(min(int(y1), int(y0) + 1), int(y1) + 1): s.set(x, y, z, b)
            if abs(z) == half - 1 and abs(x) <= R:
                for y in range(h + 1, int(y1)): s.set(x, y, z, wall)
    for z in range(-H2 + 1, H2): s.set(0, int(h + rise - 1.6 * (abs(z) / H2) ** 2) + 1, z, keel)
    for d in (-1, 1):
        for i in range(5): s.set(0, int(h + rise - 1.4) + 1 - i, d * (H2 + (1 if i < 3 else 0)), keel)
        s.set(0, int(h + rise), d * (H2 + 1), keel); s.set(0, int(h + rise) + 1, d * (H2 + 2), keel)
    s.box(-1, 1, half - 1, 1, 3, half - 1, "air"); s.box(-2, 1, half - 1, -2, 3, half - 1, post); s.box(2, 1, half - 1, 2, 3, half - 1, post); s.set(0, h + 1, half, "lantern[hanging=true]"); s.set(0, h + 2, half, keel)
    s.set(0, h + 1, 0, "lantern[hanging=true]"); s.box(-R + 1, h + 2, 0, R - 1, h + 2, 0, "stripped_spruce_log[axis=x]")
    for i, (x, z, b) in enumerate(((-R + 1, -half + 2, "barrel[facing=up]"), (R - 1, -half + 2, "crafting_table"), (-R + 1, -half + 3, "chest[facing=east]"), (R - 1, 0, "loom[facing=west]"))): s.set(x, 1, z, b)
    return s


def flagpole(w, x, z, cloth, mark, art, h=11, wood="spruce", y=None):
    """장대에 매단 깃발. art는 문양 한 줄씩(#가 문양). 남북 어느 쪽에서도 보인다."""
    y = w.g(x, z) if y is None else y; n = len(art[0]); w.box(x, y, z, x, y + h, z, f"{wood}_log"); w.box(x, y + h, z, x + n + 1, y + h, z, f"{wood}_log[axis=x]")
    for r in range(len(art) + 2):
        for q in range(n):
            on = 1 <= r <= len(art) and art[r - 1][q] == "#"
            if r == len(art) + 1 and q % 2: continue
            w.set(x + 1 + q, y + h - 1 - r, z, mark if on else cloth)
