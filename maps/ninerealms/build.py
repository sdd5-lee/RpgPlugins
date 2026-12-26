"""나무, 바위, 집, 배처럼 여러 세계에서 함께 쓰는 것들. 따로 적지 않으면 앞은 남쪽(+z)이다."""
import math
import numpy as np
from vox import Struct, Mix, one, part, RING, B, PAL


def rng(seed): return np.random.default_rng(abs(int(seed)))


# ---------------------------------------------------------------- 나무

def spruce(seed, h=16, r=4, log="spruce_log", leaf="spruce_leaves", snow=False):
    s, g = Struct(), rng(seed)
    y0 = max(2, int(h * .16))
    for y in range(y0, h + 2):
        t = (y - y0) / (h + 1 - y0)
        rr = r * (1 - t) ** .85 * (1.0 if (y - y0) % 3 != 2 else .62) + .4
        R = math.ceil(rr)
        for x in range(-R, R + 1):
            for z in range(-R, R + 1):
                d = math.hypot(x, z)
                if d <= rr - .35 * g.random():
                    s.set(x, y - (1 if d > rr * .72 and rr > 2 else 0), z, leaf)
    s.box(0, 0, 0, 0, h - 1, 0, log)
    if h > 20:
        for x, z in ((1, 0), (0, 1), (1, 1)): s.box(x, 0, z, x, int(h * .7), z, log)
    s.set(0, h + 2, 0, leaf)
    if snow: snowcap(s, g, .8)
    return s


def snowcap(s, g, p=.8):
    top = {}
    for (x, y, z), b in s.d.items(): top[(x, z)] = max(top.get((x, z), -99), y)
    for (x, z), y in top.items():
        b = s.d[(x, y, z)]
        if g.random() < p and ("leaves" in b or "log" in b or "planks" in b or "bricks" in b): s.set(x, y + 1, z, f"snow[layers={1 + int(g.random() * 2)}]")


def pine(seed, h=20, r=4, log="spruce_log", leaf="spruce_leaves", snow=False):
    s, g = Struct(), rng(seed)
    lx, lz = g.uniform(-1.5, 1.5, 2)
    s.line((0, 0, 0), (lx, h, lz), log)
    for k in range(3):
        y = h - 1 - k * (h * .13); a = g.random() * 6.3
        rr = r * (.75 + .18 * k)
        cx, cz = lx * y / h, lz * y / h
        for q in range(3):
            aa = a + q * 2.1
            ex, ez = cx + math.cos(aa) * rr * .6, cz + math.sin(aa) * rr * .6
            s.line((cx, y - 2, cz), (ex, y, ez), log)
            s.ball(ex, y + .4, ez, rr * .62, leaf, ry=1.5, rough=.35, rng=g, only="air")
    s.ball(lx, h + 1, lz, r * .6, leaf, ry=1.8, rough=.3, rng=g, only="air")
    for k in range(3):
        a, y = g.random() * 6.3, int(h * g.uniform(.3, .6))
        s.line((lx * y / h, y, lz * y / h), (lx * y / h + math.cos(a) * 2, y + 1, lz * y / h + math.sin(a) * 2), log)
    if snow: snowcap(s, g)
    return s


def round_tree(seed, h=9, r=4, log="oak_log", leaf="oak_leaves", blobs=5, vines=False, ry=.72):
    s, g = Struct(), rng(seed)
    bx, bz = g.uniform(-1.4, 1.4, 2)
    s.line((0, 0, 0), (bx, h, bz), log, r=.5 if h < 13 else (1.5, .7))
    if h >= 13:
        for a in range(5):
            q = a * 1.26 + g.random()
            s.line((0, 2, 0), (math.cos(q) * 2.6, -1, math.sin(q) * 2.6), log, r=.7)
    for k in range(blobs):
        a = 6.28 * k / blobs + g.random(); d = r * g.uniform(.45, .8); y = h + g.uniform(-r * .45, r * .35)
        ex, ez = bx + math.cos(a) * d, bz + math.sin(a) * d
        s.line((bx * .6, h * .6, bz * .6), (ex, y, ez), log)
        s.ball(ex, y + .6, ez, r * g.uniform(.55, .75), leaf, ry=r * .55 * ry / .72, rough=.35, rng=g, only="air")
    s.ball(bx, h + r * .45, bz, r * .75, leaf, ry=r * .6 * ry / .72, rough=.3, rng=g, only="air")
    if vines: hang(s, g, leaf, "vine", .22, 5)
    return s


def hang(s, g, leaf, kind, p, most):
    """잎 아래로 늘어지는 것. vine이면 옆면에 붙인다."""
    leaf = leaf.names[0] if isinstance(leaf, Mix) else leaf
    low = {}
    for (x, y, z), b in s.d.items():
        if "leaves" in b: low[(x, z)] = min(low.get((x, z), 999), y)
    for (x, z), y in list(low.items()):
        if g.random() > p: continue
        n = 1 + int(g.random() * most)
        if kind == "vine":
            for f, (dx, dz) in (("south", (0, -1)), ("north", (0, 1)), ("west", (1, 0)), ("east", (-1, 0))):
                if (x + dx, y, z + dz) not in s.d:
                    for i in range(n): s.d.setdefault((x + dx, y - i, z + dz), f"vine[{f}=true]")
                    break
        else:
            for i in range(1, n + 1):
                if (x, y - i, z) in s.d: break
                s.d[(x, y - i, z)] = kind(i, n) if callable(kind) else kind


def willow(seed, h=9, r=6, log="mangrove_log", leaf="mangrove_leaves"):
    s = round_tree(seed, h, r, log, leaf, blobs=6, ry=.55)
    g = rng(seed + 1)
    hang(s, g, leaf, leaf, .3, 4)
    hang(s, g, leaf, "vine", .25, 5)
    for a in range(5):
        q = a * 1.26 + g.random()
        s.line((0, 2, 0), (math.cos(q) * 3, -2, math.sin(q) * 3), log)
    return s


def dead_tree(seed, h=10, log="spruce_wood", thick=False):
    s, g = Struct(), rng(seed)

    def grow(p, d, L, w, k):
        q = (p[0] + d[0] * L, p[1] + d[1] * L, p[2] + d[2] * L)
        s.line(p, q, log, r=(w, max(.4, w * .7)) if w > .7 else 0)
        if k == 0: return
        a0 = g.random() * 6.3
        for i in range(2):
            a = a0 + 3.14 * i + g.uniform(-.6, .6)
            n = (d[0] * .4 + math.cos(a) * .85, d[1] * .5 + g.uniform(.15, .55), d[2] * .4 + math.sin(a) * .85)
            m = math.sqrt(sum(v * v for v in n))
            grow(q, tuple(v / m for v in n), L * g.uniform(.5, .72), w * .65, k - 1)
    # 줄기 중간에서 뻗는 가지 하나, 꼭대기에서 갈라지는 가지들
    lean = (g.uniform(-.15, .15), 1, g.uniform(-.15, .15))
    grow((0, 0, 0), lean, h * .62, 1.3 if thick else .5, 2 if h < 18 else 3)
    a = g.random() * 6.3
    s.line((lean[0] * h * .35, h * .35, lean[2] * h * .35), (math.cos(a) * h * .3, h * .5, math.sin(a) * h * .3), log)
    if thick:
        for a in range(6):
            q = a * 1.05 + g.random() * .5
            s.line((0, 2, 0), (math.cos(q) * 3.4, -2, math.sin(q) * 3.4), log, r=.7)
    return s


def giant_tree(w, x, y, z, h=60, r=30, trunk=5, log="oak_wood", leaf="oak_leaves", seed=1, roots=9, root_len=22, levels=3, hang_kind=None, lamps=None, dead=False):
    """세계수만 한 나무. 캔버스에 바로 놓는다. 뿌리 끝의 자리를 돌려준다."""
    g = rng(seed)
    w.tube([(x, y - 6, z, trunk * 1.35), (x + 1, y + h * .12, z, trunk), (x - 1, y + h * .35, z + 1, trunk * .78), (x + 1, y + h * .62, z, trunk * .55)], trunk, log, rough=.16, seed=seed)
    ends = []
    for i in range(roots):
        a = 6.283 * i / roots + g.uniform(-.12, .12); L = root_len * g.uniform(.8, 1.15)
        p = []
        for t in np.linspace(0, 1, 9):
            q = a + math.sin(t * 4 + i) * .16
            px, pz = x + math.cos(q) * (trunk * .5 + L * t), z + math.sin(q) * (trunk * .5 + L * t)
            base = w.g(px, pz) if w.H is not None else y
            p.append((px, max(y + h * .10 * (1 - t) ** 3.2 + base * 0, base + .4 - 2.2 * t ** 3) if t > .25 else y + h * .10 * (1 - t) ** 3.2, pz, trunk * .55 * (1 - t) + .7))
        w.tube(p, 1, log, rough=.12, seed=seed + i)
        ends.append((a, p[-1]))
    tips = []

    def grow(p, a, el, L, rad, k):
        pts = [p + (rad,)]
        for t in (1 / 3, 2 / 3, 1):
            q = a + g.uniform(-.25, .25)
            pp = pts[-1]
            e = el + (1 - t) * .25
            pts.append((pp[0] + math.cos(q) * math.cos(e) * L / 3, pp[1] + math.sin(e) * L / 3, pp[2] + math.sin(q) * math.cos(e) * L / 3, rad * (1 - t * .5)))
        w.tube(pts, rad, log, rough=.1, seed=seed + k)
        if k == 0: tips.append(pts[-1]); tips.append(pts[-2]); return
        for j in range(3):
            grow(pts[-1 - (j == 2)][:3], a + (j - 1) * .75 + g.uniform(-.2, .2), max(-.1, el * .6 + g.uniform(-.1, .35)), L * .62, rad * .52, k - 1)
    n = 7
    for i in range(n):
        yy = y + h * (.38 + .26 * i / n)
        grow((x, yy, z), 6.283 * i * .382 + g.random() * .4, .5, r * .62, trunk * .42, levels - 1)
    if not dead:
        for i, t in enumerate(tips):
            w.ball(t[0], t[1] + 1.5, t[2], r * g.uniform(.17, .25), r * g.uniform(.10, .15), r * g.uniform(.17, .25), leaf, only="air", rough=.35, seed=seed + i)
        w.ball(x, y + h * .84, z, r * .42, r * .2, r * .42, leaf, only="air", rough=.4, seed=seed + 77)
    if hang_kind or lamps:
        for t in tips:
            for _ in range(5):
                a, c = int(t[0] + g.uniform(-4, 4)), int(t[2] + g.uniform(-4, 4))
                yy = int(t[1]) + 4
                while yy > t[1] - 12 and "leaves" not in w.get(a, yy, c): yy -= 1
                while "leaves" in w.get(a, yy, c): yy -= 1
                if w.get(a, yy, c) != "air" or w.get(a, yy + 1, c) == "air": continue
                L = 1 + int(g.random() * 5)
                if lamps and g.random() < .35:
                    for i in range(L): w.set(a, yy - i, c, "iron_chain")
                    w.set(a, yy - L, c, lamps)
                elif hang_kind:
                    for i in range(L): w.set(a, yy - i, c, hang_kind(i, L) if callable(hang_kind) else hang_kind)
    return ends


def mushroom(seed, h=8, r=4, cap="red_mushroom_block", stem="mushroom_stem", glow=None):
    s, g = Struct(), rng(seed)
    s.line((0, 0, 0), (g.uniform(-1, 1), h, 0), stem, r=.5 if r < 5 else 1.1)
    for y in range(0, max(2, r // 2) + 1):
        rr = r * math.cos(y / (max(2, r // 2) + 1) * 1.4)
        for x in range(-r, r + 1):
            for z in range(-r, r + 1):
                d = math.hypot(x, z)
                if d <= rr + .2 and (d > rr - 1.4 or y == max(2, r // 2)): s.set(x, h + y, z, cap)
                if glow and y == 0 and d < rr - 1 and g.random() < .12: s.set(x, h + 1, z, glow)
    return s


def rock(seed, r=3, block="stone", ry=None):
    s, g = Struct(), rng(seed)
    for _ in range(3):
        a, b, c = g.uniform(-r * .4, r * .4, 3)
        s.ball(a, b * .4, c, r * g.uniform(.6, .95), block, ry=(ry or r * .75) * g.uniform(.7, 1.1), rough=.25, rng=g)
    return s


def crystal(seed, h=8, block="amethyst_block", tip="amethyst_cluster[facing=up]", lean=.5, r=1.4):
    s, g = Struct(), rng(seed)
    for k in range(4):
        a = g.random() * 6.3; L = h * g.uniform(.45, 1) if k else h
        e = (math.cos(a) * L * lean * (.3 if k == 0 else 1), L, math.sin(a) * L * lean * (.3 if k == 0 else 1))
        s.line((0, -2, 0), e, block, r=(r * (1 if k == 0 else .75), .5))
        if tip:
            q = tuple(int(round(v)) for v in e)
            while (q[0], q[1], q[2]) in s.d: q = (q[0], q[1] + 1, q[2])
            if (q[0], q[1] - 1, q[2]) in s.d: s.set(*q, tip)
    return s


# ---------------------------------------------------------------- 지붕과 집

def gable(s, x0, x1, z0, z1, y, stair, full, steep=False, over=1, eave=1, wall=None, trim=None, slab=None):
    """z 방향으로 용마루가 놓이는 맞배지붕. s는 Struct나 World. 용마루의 높이를 돌려준다."""
    i, a, b = 0, x0 - eave, x1 + eave
    ys = y
    za, zb = z0 - over, z1 + over
    while a < b:
        for z in range(za, zb + 1):
            edge = z in (za, zb)
            st = trim if (trim and edge) else stair
            if steep:
                s.set(a, ys, z, full); s.set(b, ys, z, full)
                s.set(a, ys + 1, z, st + "[facing=east]"); s.set(b, ys + 1, z, st + "[facing=west]")
            else:
                s.set(a, ys, z, st + "[facing=east]"); s.set(b, ys, z, st + "[facing=west]")
                if edge and a - 1 >= x0 - eave:
                    pass
        if wall:
            for z in (z0, z1):
                for x in range(a + 1, b):
                    for q in range(ys, ys + (2 if steep else 1)): s.set(x, q, z, wall)
        a += 1; b -= 1; ys += 2 if steep else 1; i += 1
    if a == b:
        for z in range(za, zb + 1):
            if steep: s.set(a, ys, z, full)
            s.set(a, ys + (1 if steep else 0), z, slab or full)
            if steep: pass
        if wall:
            for z in (z0, z1): s.set(a, ys, z, wall)
        return ys + (1 if steep else 0)
    return ys - 1


WOOD = {"spruce": ("spruce_planks", "spruce_log", "spruce"), "oak": ("oak_planks", "oak_log", "oak"), "dark": ("dark_oak_planks", "dark_oak_log", "dark_oak"),
        "birch": ("birch_planks", "birch_log", "birch"), "pale": ("pale_oak_planks", "pale_oak_log", "pale_oak"), "cherry": ("cherry_planks", "cherry_log", "cherry")}
STONE_BASE = Mix("cobblestone", 5, "stone", 2, "mossy_cobblestone", 1, "andesite", 2)


def house(seed, W=9, L=11, h=4, wood="spruce", roof="dark_oak", base=STONE_BASE, wall=None, kind="home", chimney=True, steep=False, lamp="lantern", thatch=None, sign=None):
    """북유럽식 통나무집. 가운데가 원점, 바닥은 y=0(땅과 같은 높이), 문은 남쪽."""
    s, g = Struct(), rng(seed)
    pl, lg, nm = WOOD[wood]
    wall = wall or pl
    x0, x1, z0, z1 = -(W // 2), W // 2, -(L // 2), L // 2
    s.box(x0 - 1, 1, z0 - 1, x1 + 1, h + W + 6, z1 + 1, "air")
    s.box(x0, -4, z0, x1, 0, z1, base)
    s.box(x0 + 1, 0, z0 + 1, x1 - 1, 0, z1 - 1, pl)
    s.walls(x0, 1, z0, x1, 1, z1, base)
    s.walls(x0, 2, z0, x1, h, z1, wall)
    for x in (x0, x1):
        for z in range(z0, z1 + 1):
            if (z - z0) % 5 == 0 or z == z1: s.box(x, 1, z, x, h, z, lg)
    for x in (x0, x1, 0) if W >= 13 else (x0, x1):
        for z in (z0, z1): s.box(x, 1, z, x, h, z, lg)
    for z in (z0, z1): s.box(x0 - 1, h + 1, z, x1 + 1, h + 1, z, f"{lg}[axis=x]")
    for x in (x0, x1): s.box(x, h + 1, z0 - 1, x, h + 1, z1 + 1, f"{lg}[axis=z]")
    rs, rf = f"{roof}_stairs", f"{roof}_planks" if roof in ("spruce", "oak", "dark_oak", "birch", "cherry", "pale_oak", "mangrove", "acacia", "crimson", "warped") else roof
    top = gable(s, x0, x1, z0, z1, h + 1, rs, rf, steep, wall=wall, slab=f"{roof}_slab")
    s.box(x0 + 1, h + 1, z0 + 1, x1 - 1, h + 1, z1 - 1, "air")
    # 용머리 장식
    for z, f in ((z1 + 1, "south"), (z0 - 1, "north")):
        d = 1 if f == "south" else -1
        s.set(0, top + 1, z, f"{nm}_fence"); s.set(0, top + 1, z + d, f"{roof}_stairs[facing={'north' if d > 0 else 'south'}]" if "stairs" in rs else rf)
    # 창
    for z in range(z0 + 2, z1 - 1):
        if (z - z0) % 5 in (2, 3):
            for x, f in ((x0, "west"), (x1, "east")):
                s.set(x, 2 + (h > 3), z, "glass_pane")
                s.set(x + (-1 if x == x0 else 1), 1 + (h > 3), z, f"{nm}_trapdoor[facing={f},half=top,open=false]")
    # 문
    s.set(0, 1, z1, f"{nm}_door[facing=north,half=lower]"); s.set(0, 2, z1, f"{nm}_door[facing=north,half=upper]")
    s.box(-1, 0, z1 + 1, 1, 0, z1 + 2, base)
    s.box(-1, 1, z1 + 1, 1, 3, z1 + 2, "air")
    for x in (-2, 2): s.set(x, 3, z1 + 1, f"{lamp}[hanging=true]") if h > 3 and W >= 9 else None
    for x in (-2, 2):
        if W >= 9 and h > 3: s.set(x, 4, z1 + 1, f"{nm}_slab[type=top]")
    if h > 3:
        for x in (-3, 3):
            if x0 < x < x1: s.set(x, 3, z1, "glass_pane")
    if sign:
        s.set(1, 3, z1 + 1, f"{nm}_wall_sign[facing=south]", sign_data(*sign))
    # 굴뚝
    if chimney:
        cz = z0 + 2
        s.box(x1 - 1, 1, cz - 1, x1, top + 2, cz + 1, base)
        s.box(x1 - 1, 1, cz, x1 - 1, 2, cz, "air")
        s.set(x1 - 1, 0, cz, base); s.set(x1 - 1, 1, cz, "campfire")
        s.set(x1 - 1, top + 3, cz, "campfire[signal_fire=true]")
        for q in (-1, 1): s.set(x1 - 1, top + 3, cz + q, "cobblestone_wall"); s.set(x1, top + 3, cz + q, "cobblestone_wall")
        s.set(x1, top + 3, cz, "cobblestone_wall")
    furnish(s, g, kind, x0 + 1, x1 - 1, z0 + 1, z1 - 1, h, nm, lamp)
    # 들보에 단 등불
    for z in range(z0 + 3, z1 - 1, 5):
        s.box(x0 + 1, h + 1, z, x1 - 1, h + 1, z, f"{lg}[axis=x]")
        s.set(0, h, z, f"{lamp}[hanging=true]")
    return s


def furnish(s, g, kind, x0, x1, z0, z1, h, nm, lamp):
    def put(x, y, z, b, d=None):
        if s.get(x, y, z) == "air" and x0 <= x <= x1 and z0 <= z <= z1: s.set(x, y, z, b, d)
    if kind == "smith":
        for i, b in enumerate(("blast_furnace[facing=east,lit=true]", "furnace[facing=east]", "smithing_table", "anvil[facing=north]", "grindstone[face=floor,facing=east]", "cauldron", "stonecutter[facing=east]", "barrel[facing=up]")):
            if z0 + i <= z1: put(x0, 1, z0 + i, b)
        for z in range(z0, z1, 3): put(x1, 2, z, "iron_chain[axis=y]")
        for x in range(-1, 2): put(x, 1, z1 - 4, f"{nm}_slab[type=top]")
    elif kind == "shop":
        for x in range(x0, x1 + 1): put(x, 1, z0 + 3, "barrel[facing=up]" if (x - x0) % 3 == 0 else f"{nm}_planks")
        put(0, 1, z0 + 3, f"{nm}_slab[type=top]")
        for x in range(x0, x1 + 1):
            put(x, 1, z0, "bookshelf" if x % 2 else "barrel[facing=south]"); put(x, 2, z0, "barrel[facing=south]" if x % 2 else "bookshelf")
        for z in range(z0 + 4, z1): put(x0, 1, z, ("chest[facing=east]", "decorated_pot", "barrel[facing=up]")[z % 3])
    elif kind == "books":
        for z in range(z0, z1 + 1):
            for y in range(1, 4): put(x0, y, z, "bookshelf" if g.random() < .8 else "chiseled_bookshelf[facing=east,slot_0_occupied=true,slot_3_occupied=true,slot_4_occupied=true]")
        for x in range(x0 + 1, x1): put(x, 1, z0, "bookshelf"); put(x, 2, z0, "bookshelf")
        put(0, 1, z0 + 3, "lectern[facing=south]"); put(1, 1, z0 + 3, "enchanting_table"); put(-1, 1, z0 + 3, "candle[candles=3,lit=true]")
    elif kind == "inn":
        for z in range(z0 + 1, z1 - 2, 4):
            for x in (x0 + 2, x1 - 2):
                put(x, 1, z, f"{nm}_fence"); put(x, 2, z, f"{nm}_pressure_plate")
                put(x - 1, 1, z, f"{nm}_stairs[facing=west]"); put(x + 1, 1, z, f"{nm}_stairs[facing=east]")
        for x in range(-2, 3): put(x, 1, z0 + 2, f"{nm}_planks"); put(x, 1, z0, "barrel[facing=south]"); put(x, 2, z0, "barrel[facing=south]" if x % 2 else "decorated_pot")
    elif kind == "hall":
        for z in range(z0 + 4, z1 - 4):
            put(-3, 1, z, f"{nm}_slab[type=top]"); put(3, 1, z, f"{nm}_slab[type=top]")
            for x, f in ((-4, "west"), (-2, "east"), (2, "west"), (4, "east")): put(x, 1, z, f"{nm}_stairs[facing={f}]")
            if z % 4 == 0: put(-3, 2, z, "candle[candles=3,lit=true]"); put(3, 2, z, "candle[candles=3,lit=true]")
        for z in range(z0 + 5, z1 - 5): put(0, 1, z, "campfire" if z % 3 == 0 else "cobblestone_slab")
    else:
        put(x0, 1, z0 + 1, "red_bed[facing=north,part=foot]"); put(x0, 1, z0, "red_bed[facing=north,part=head]")
        put(x0 + 1, 1, z0, "chest[facing=south]"); put(x0, 1, z1, "crafting_table"); put(x0, 1, z1 - 1, "barrel[facing=up]")
        put(x0 + 2, 1, z1 - 3, f"{nm}_fence"); put(x0 + 2, 2, z1 - 3, f"{nm}_pressure_plate"); put(x0 + 1, 1, z1 - 3, f"{nm}_stairs[facing=west]")
        put(x1, 1, z1, "decorated_pot"); put(x1, 1, z1 - 1, "loom[facing=west]")
    for x in range(-1, 2):
        for z in range(z1 - 3, z1 - 1): put(x, 1, z, "red_carpet" if kind != "smith" else "gray_carpet")


def sign_data(*lines, glow=True, color="yellow"):
    t = {"messages": (list(lines) + [""] * 4)[:4], "color": color, "has_glowing_text": glow}
    return {"front_text": t, "back_text": {"messages": [""] * 4, "color": "black", "has_glowing_text": False}, "is_waxed": True}


def great_hall(seed, W=17, L=37, h=6, wood="spruce", roof="dark_oak", tiers=2, wall=None, base=STONE_BASE, kind="hall", lamp="lantern", banner="red"):
    """지붕이 겹으로 올라가는 큰 집회소."""
    s = house(seed, W, L, h, wood, roof, base, wall, kind, chimney=False, steep=False, lamp=lamp)
    pl, lg, nm = WOOD[wood]
    y = h + W // 2 + 2
    for t in range(1, tiers + 1):
        hw = W // 2 - 3 * t
        if hw < 2: break
        zz = L // 2 - 4 * t
        yb = h + 1 + (W // 2 + 1 - hw)
        s.box(-hw, yb, -zz, hw, yb + 3, zz, "air")
        s.walls(-hw, yb - 1, -zz, hw, yb + 2, zz, wall or pl)
        for z in range(-zz, zz + 1, 4):
            for x in (-hw, hw): s.box(x, yb - 1, z, x, yb + 2, z, lg)
        for z in range(-zz + 2, zz - 1, 4):
            for x in (-hw, hw): s.set(x, yb + 1, z, "glass_pane"); s.set(x, yb + 1, z + 1, "glass_pane")
        s.box(-hw + 1, yb - 1, -zz + 1, hw - 1, yb + 3, zz - 1, "air")
        y = gable(s, -hw, hw, -zz, zz, yb + 3, f"{roof}_stairs", f"{roof}_planks", False, wall=wall or pl, slab=f"{roof}_slab")
    for z, d in ((L // 2 + 2, 1), (-L // 2 - 1, -1)):
        s.line((0, y, z - d), (0, y + 3, z + d), f"{nm}_fence")
    z1 = L // 2
    s.box(-1, 1, z1, 1, 3, z1, "air"); s.box(-2, 1, z1, -2, 4, z1, lg); s.box(2, 1, z1, 2, 4, z1, lg)
    s.set(-1, 1, z1, f"{nm}_door[facing=north,half=lower,hinge=left]"); s.set(-1, 2, z1, f"{nm}_door[facing=north,half=upper,hinge=left]")
    s.set(1, 1, z1, f"{nm}_door[facing=north,half=lower,hinge=right]"); s.set(1, 2, z1, f"{nm}_door[facing=north,half=upper,hinge=right]")
    s.box(-1, 3, z1, 1, 3, z1, wall or pl)
    for x in (-4, 4): s.set(x, 4, z1 + 1, f"{banner}_wall_banner[facing=south]")
    # 현관
    for x in (-3, 3): s.box(x, 0, z1 + 3, x, 4, z1 + 3, lg)
    s.box(-3, 0, z1 + 1, 3, 0, z1 + 4, base)
    gable(s, -3, 3, z1 + 2, z1 + 3, 5, f"{roof}_stairs", f"{roof}_planks", wall=wall or pl, slab=f"{roof}_slab")
    s.set(0, 4, z1 + 3, f"{lamp}[hanging=true]"); s.set(0, 5, z1 + 3, pl)
    # 높은 자리
    s.box(-2, 1, -z1 + 2, 2, 1, -z1 + 3, pl)
    s.set(0, 2, -z1 + 2, f"{nm}_stairs[facing=north]"); s.set(-1, 2, -z1 + 2, f"{nm}_planks"); s.set(1, 2, -z1 + 2, f"{nm}_planks")
    for x in (-2, 2): s.set(x, 4, -z1 + 1, f"{banner}_wall_banner[facing=south]")
    return s


def tower(w, x, y, z, r, h, wall, roof=None, floors=6, window="glass_pane", lamp="lantern", crown=None, roof_h=None, door=None, floor="spruce_planks", ladder=True):
    """둥근 탑. roof를 적으면 뾰족지붕, crown을 적으면 성가퀴."""
    w.cyl(x, z, r + 1, y - 6, y, wall)
    w.cyl(x, z, r, y + 1, y + h, "air")
    w.cyl(x, z, r, y + 1, y + h, wall, inner=r - 1.2)
    w.cyl(x, z, r - 1.2, y, y, floor)
    for q in range(y + floors, y + h, floors):
        w.cyl(x, z, r - 1.2, q, q, floor)
        for a in range(4):
            dx, dz = [(1, 0), (0, 1), (-1, 0), (0, -1)][a]
            for k in (2, 3):
                if q + k < y + h: w.set(x + dx * r, q + k, z + dz * r, window)
        w.set(x, q - 1, z, f"{lamp}[hanging=true]")
    w.cyl(x, z, r + .6, y + h, y + h, wall, inner=r - .5) if crown else None
    if ladder:
        L = r - 2 if r > 3 else 1
        lx = x - int(r - 1.5)
        for q in range(y + 1, y + h + 1):
            w.set(lx, q, z, "ladder[facing=east]"); w.set(lx - 1, q, z, one(wall))
    if crown:
        w.cyl(x, z, r - .6, y + h, y + h, floor)
        if ladder: w.set(x - int(r - 1.5), y + h, z, "ladder[facing=east]")
        for a in np.arange(0, 6.283, 1 / (r + .6)):
            px, pz = round(x + math.cos(a) * (r + .3)), round(z + math.sin(a) * (r + .3))
            w.set(px, y + h + 1, pz, one(crown))
            if (px + pz) % 2 == 0: w.set(px, y + h + 2, pz, one(crown))
    if roof:
        H = roof_h or int(r * 2.2)
        for i in range(H + 1):
            rr = (r + 1.4) * (1 - i / H) ** 1.12
            w.cyl(x, z, rr, y + h + i, y + h + i, roof, inner=max(-1, rr - 2.2) if rr > 2.6 else None)
        w.set(x, y + h + H + 1, z, "lightning_rod[facing=up]")
    if door is not None:
        dx, dz = [(0, -1), (1, 0), (0, 1), (-1, 0)][door]
        for k in range(1, 4):
            for q in (-1, 0, 1):
                w.set(x + dx * r + dz * q, y + k, z + dz * r + dx * q, "air"); w.set(x + dx * (r - 1) + dz * q, y + k, z + dz * (r - 1) + dx * q, "air")
                w.set(x + dx * (r + 1) + dz * q, y + k, z + dz * (r + 1) + dx * q, "air")


# ---------------------------------------------------------------- 작은 것들

def ship(L=27, B_=7, wood="dark_oak", sail=("red_wool", "white_wool"), mast=16, shields=True, broken=False, seed=0):
    """긴 배. 뱃머리는 남쪽. 물 높이가 y=0."""
    s, g = Struct(), rng(seed)
    half = L // 2
    for z in range(-half, half + 1):
        t = abs(z) / half
        bw = B_ / 2 * (1 - t ** 2.6)
        keel = -2 + round(3.2 * t ** 3.2)
        rim = 1 + round(4.2 * t ** 3.4)
        R = int(round(bw))
        for x in range(-R, R + 1):
            q = abs(x) / max(bw, .5)
            yb = keel + int(round((rim - keel) * min(1, q) ** 2.4 * .75))
            top = rim if abs(x) == R else yb
            for y in range(yb, top + 1): s.set(x, y, z, f"{wood}_planks")
        if t < .82:
            for x in range(-R + 1, R): s.set(x, 0, z, "spruce_planks")
            if shields and z % 2 == 0 and R > 1:
                for x in (-R, R): s.set(x + (1 if x > 0 else -1), 1, z, one(Mix("red_wall_banner", 1, "yellow_wall_banner", 1, "white_wall_banner", 1)) + f"[facing={'east' if x > 0 else 'west'}]")
    for d in (1, -1):
        z = d * half
        for i in range(6): s.set(0, 5 + i, z + d * (i // 2 if i < 4 else 1), f"{wood}_wood")
        s.set(0, 10, z + d * 2, f"{wood}_stairs[facing={'north' if d > 0 else 'south'}]")
    if mast:
        s.box(0, 1, 0, 0, mast, 0, f"stripped_{wood}_log")
        if not broken:
            w2 = B_ + 1
            s.box(-w2, mast - 1, 0, w2, mast - 1, 0, f"stripped_{wood}_log[axis=x]")
            for y in range(4, mast - 1):
                bulge = round(1.7 * math.sin((y - 4) / (mast - 5) * 3.14))
                for x in range(-w2 + 1, w2): s.set(x, y, 1 + bulge, sail[(x + w2) // 2 % 2])
    return s


def tent(c="white", size=3, L=6, wood="spruce"):
    s = Struct()
    for i in range(size + 1):
        for z in range(-L // 2, L // 2 + 1):
            for x in (-size + i, size - i):
                s.set(x, i + 1, z, f"{c}_wool")
    for z in (-L // 2 - 1, L // 2 + 1): s.box(0, 1, z, 0, size + 2, z, f"{wood}_fence")
    s.set(0, size + 2, 0, f"{c}_carpet")
    s.set(-1, 1, 0, f"{c}_carpet"); s.set(1, 1, -1, "barrel[facing=up]"); s.set(0, 1, -1, "brown_bed[facing=north,part=foot]"); s.set(0, 1, -2, "brown_bed[facing=north,part=head]")
    return s


def stall(c="red", c2="white", wood="spruce", goods=("barrel[facing=up]", "decorated_pot", "composter")):
    s = Struct()
    for x in (-2, 2):
        for z in (-1, 1): s.box(x, 1, z, x, 3, z, f"{wood}_fence")
    for x in range(-3, 4):
        for z in range(-2, 3): s.set(x, 4 if abs(z) < 2 else 3, z, f"{(c if x % 2 else c2)}_wool" if abs(z) < 2 else f"{(c if x % 2 else c2)}_wool")
    for x in range(-2, 3): s.set(x, 1, 1, f"{wood}_slab[type=top]" if x % 2 else goods[0])
    s.set(-1, 1, -1, goods[1]); s.set(1, 1, -1, goods[2]); s.set(0, 3, 0, "lantern[hanging=true]")
    return s


def well(stone="cobblestone", wood="spruce"):
    s = Struct()
    s.box(-1, -5, -1, 1, 0, 1, stone); s.box(0, -4, 0, 0, 0, 0, "water")
    s.walls(-1, 1, -1, 1, 1, 1, f"{stone}_wall" if stone + "_wall" in ("cobblestone_wall",) else stone); s.set(0, 1, 0, "air")
    for x in (-1, 1):
        s.box(x, 1, 0, x, 3, 0, f"{wood}_fence")
    for x in range(-2, 3):
        s.set(x, 4, 0, f"{wood}_slab"); s.set(x, 4, 1, f"{wood}_stairs[facing=north]") if abs(x) < 3 else None; s.set(x, 4, -1, f"{wood}_stairs[facing=south]")
    s.set(0, 3, 0, "iron_chain"); s.set(0, 2, 0, "iron_chain")
    return s


def lamp_post(wood="spruce", h=4, lamp="lantern", base="cobblestone_wall"):
    s = Struct()
    s.set(0, 1, 0, base); s.box(0, 2, 0, 0, h, 0, f"{wood}_fence"); s.set(1, h, 0, f"{wood}_fence"); s.set(1, h - 1, 0, f"{lamp}[hanging=true]"); s.set(0, h + 1, 0, f"{wood}_slab")
    return s


def stone_lamp(wall="polished_blackstone_brick_wall", lamp="soul_lantern", h=3):
    s = Struct()
    s.box(0, 1, 0, 0, h, 0, wall); s.set(0, h + 1, 0, lamp)
    return s


def brazier(stone="stone_brick", fire="campfire", h=2):
    s = Struct()
    s.box(0, 1, 0, 0, h, 0, f"{stone}_wall"); s.set(0, h + 1, 0, f"{stone}s" if stone.endswith("brick") else stone); s.set(0, h + 2, 0, fire)
    for d, (dx, dz) in (("north", (0, 1)), ("south", (0, -1)), ("west", (1, 0)), ("east", (-1, 0))): s.set(dx, h + 1, dz, f"{stone}_stairs[facing={d},half=top]")
    return s


def standing_stone(seed, h=5, block=Mix("stone", 3, "andesite", 2, "mossy_cobblestone", 1), rune=None, wide=2):
    s, g = Struct(), rng(seed)
    tx, tz = g.uniform(-.12, .12, 2)
    for y in range(-2, h + 1):
        for x in range(wide):
            if y > h - 2 and x and g.random() < .7: continue
            s.set(x + round(y * tx), y, round(y * tz), block)
    if rune: s.set(round(tx * h * .6), int(h * .6), round(tz * h * .6), rune)
    return s


def grave(seed, stone="cobblestone", ice=False):
    s, g = Struct(), rng(seed)
    t = int(g.random() * 4)
    if t == 0: s.set(0, 1, 0, f"{stone}_wall"); s.set(0, 2, 0, f"{stone}_slab")
    elif t == 1: s.set(0, 1, 0, stone + "s" if stone.endswith("brick") else stone); s.set(0, 2, 0, f"{stone}_stairs[facing=north]")
    elif t == 2: s.box(0, 1, 0, 0, 3, 0, f"{stone}_wall"); s.set(1, 2, 0, f"{stone}_wall"); s.set(-1, 2, 0, f"{stone}_wall")
    else: s.set(0, 1, 0, f"{stone}_wall")
    for z in (1, 2): s.set(0, 0, z, "coarse_dirt" if not ice else "packed_ice")
    if g.random() < .3: s.set(0, 1, 2, "skeleton_skull[rotation=0]" if not ice else "snow[layers=2]")
    return s


def cart(wood="spruce"):
    s = Struct()
    s.box(-1, 1, -2, 1, 1, 1, f"{wood}_slab[type=top]")
    for x in (-2, 2):
        for z in (-1, 1): s.set(x, 1, z, f"{wood}_trapdoor[facing={'west' if x < 0 else 'east'},open=true]")
    s.set(0, 2, -1, "hay_block"); s.set(1, 2, -2, "barrel[facing=up]"); s.set(-1, 2, 0, "hay_block[axis=x]")
    s.set(0, 1, 2, f"{wood}_fence"); s.set(0, 1, 3, f"{wood}_fence")
    return s


def statue(h=14, block="stone_bricks", plinth="polished_andesite", weapon="sword", glow=None, seed=0, horns=False):
    """선 채로 무기를 짚은 사람. h는 머리끝까지의 높이."""
    s = Struct()
    k = h / 14
    R = lambda v: int(round(v * k))
    s.box(-R(4), 0, -R(3), R(4), 1, R(3), plinth); s.box(-R(3), 2, -R(2), R(3), 2, R(2), plinth)
    b = 3
    for x in (-R(1.6), R(1.6)): s.box(x - R(.8), b, -R(.8), x + R(.6), b + R(4.5), R(.8), block)
    s.box(-R(2.4), b + R(4.5), -R(1.2), R(2.4), b + R(9), R(1.2), block)
    s.box(-R(3.8), b + R(7), -R(1), -R(2.4), b + R(9), R(1), block); s.box(R(2.4), b + R(7), -R(1), R(3.8), b + R(9), R(1), block)
    for x in (-1, 1): s.line((x * R(3.4), b + R(7), 0), (x * R(1.2), b + R(5.6), R(2.6)), block, r=max(.5, .8 * k))
    s.ball(0, b + R(10.9), 0, max(1.5, 1.7 * k), block, ry=max(1.6, 2 * k))
    if horns:
        for x in (-1, 1): s.line((x * R(1.6), b + R(11.5), 0), (x * R(3), b + R(14), 0), "bone_block", r=.5)
    if glow:
        s.set(-max(1, R(.7)), b + R(11.2), max(2, R(1.9)), glow); s.set(max(1, R(.7)), b + R(11.2), max(2, R(1.9)), glow)
    if weapon == "sword":
        s.box(0, 3, R(3), 0, b + R(5.6), R(3), "polished_diorite"); s.box(-R(1.4), b + R(4.8), R(3), R(1.4), b + R(4.8), R(3), "chiseled_stone_bricks")
        s.set(0, b + R(6.4), R(3), "gold_block")
    elif weapon == "spear": s.box(R(3.6), 3, R(2), R(3.6), b + R(14), R(2), "dark_oak_log"); s.set(R(3.6), b + R(14) + 1, R(2), "pointed_dripstone")
    elif weapon == "hammer": s.box(0, 3, R(3), 0, b + R(6), R(3), "dark_oak_log"); s.box(-R(2), 3, R(2), R(2), 3 + R(2), R(4), "polished_andesite")
    return s


def portal(seed=0, stone=Mix("stone_bricks", 5, "mossy_stone_bricks", 2, "cracked_stone_bricks", 2), glow="purple_stained_glass", rune="sea_lantern", label=None, wood="dark_oak", small=False):
    """돌 고리 문. 안쪽을 지나가면 포털이 움직인다(위치는 RpgQuest의 portals.yml)."""
    s = Struct()
    r = 3 if small else 4
    cy = r + 1
    for x in range(-r - 2, r + 3):
        for z in range(-2, 3): s.set(x, 0, z, stone)
    for x in range(-r - 2, r + 3):
        for y in range(0, 2 * r + 4):
            d = math.hypot(x, y - cy)
            if r - .2 < d <= r + 1.5:
                for z in (-1, 0, 1) if d > r + .6 else (0,): s.set(x, y, z, stone)
            elif d <= r - .2 and y >= 1: s.set(x, y, 0, "air" if y < 1 else glow)
    for a in range(8):
        q = a * math.pi / 4 + .39
        x, y = round(math.cos(q) * (r + .9)), round(cy + math.sin(q) * (r + .9))
        if y > 1: s.set(x, y, 1, rune); s.set(x, y, -1, rune)
    if label:
        for z, f in ((3, "south"),):
            s.set(-r - 1, 1, z, f"{wood}_sign[rotation=0]", sign_data("", *label))
    return s


def arch(w, x, y, z, width, h, block, depth=2, axis="x"):
    """아치문. width는 안쪽 너비."""
    r = width / 2

    def f(X, Y, Z):
        a, d = (X - x, Z - z) if axis == "x" else (Z - z, X - x)
        body = (abs(a) <= r + 2) & (Y >= y) & (Y <= y + h + 2)
        hole = (abs(a) <= r) & (Y < y + h - r) | (np.hypot(a, Y - (y + h - r)) <= r)
        return body & ~hole & (abs(d) <= depth / 2)
    R = int(r + 3)
    if axis == "x": w.shape(x - R, y, z - depth, x + R, y + h + 3, z + depth, f, block)
    else: w.shape(x - depth, y, z - R, x + depth, y + h + 3, z + R, f, block)


def palisade(w, pts, h=5, log="spruce_log", gap=()):
    """뾰족한 통나무 울타리. gap은 [(x, z, 반지름)] 만큼 비운다."""
    seen = set()
    for a, b in zip(pts, pts[1:]):
        n = int(max(abs(b[0] - a[0]), abs(b[1] - a[1]))) or 1
        for i in range(n + 1):
            x, z = round(a[0] + (b[0] - a[0]) * i / n), round(a[1] + (b[1] - a[1]) * i / n)
            if (x, z) in seen or any(math.hypot(x - c[0], z - c[1]) < c[2] for c in gap): continue
            seen.add((x, z))
            y = w.g(x, z)
            k = h + (x * 7 + z * 13) % 2
            w.box(x, y - 2, z, x, y + k, z, log)
            w.set(x, y + k + 1, z, log.replace("_log", "_fence"))


def road(w, pts, width, block, edge=None, slab=None, seed=0):
    d, _ = w.path_dist(pts)
    n = w.noise(9, 2, seed + 31) * 1.1
    w.paint(d + n < width, block)
    if edge: w.paint((d + n >= width) & (d + n < width + 1.3) & (w.noise(3, 1, seed) > 0), edge)


def bridge(w, a, b, width=5, deck="spruce_planks", side="spruce_fence", rise=3, pier=None, arch_block=None, lamp=None, y=None, post="spruce_log"):
    """a에서 b까지의 다리. a, b는 (x, y, z). 가운데가 rise만큼 높다. 걸어서 오를 수 있게 반 칸씩 올린다."""
    L = math.hypot(b[0] - a[0], b[2] - a[2]); dx, dz = (b[0] - a[0]) / L, (b[2] - a[2]) / L
    slab = part(deck.names[0] if isinstance(deck, Mix) else deck, "slab")
    half = width / 2
    cells = {}
    for i in range(int(L * 2) + 1):
        t = i / (L * 2)
        yy = a[1] + (b[1] - a[1]) * t + rise * math.sin(t * math.pi)
        for j in range(int(-half * 2), int(half * 2) + 1):
            x, z = round(a[0] + dx * L * t - dz * j / 2), round(a[2] + dz * L * t + dx * j / 2)
            cells.setdefault((x, z), (yy, abs(j) / 2, t))
    top = {}
    for (x, z), (yy, j, t) in cells.items():
        f = yy - math.floor(yy); y0 = math.floor(yy)
        for q in range(1, 5):
            if "water" not in w.get(x, y0 + q, z): w.set(x, y0 + q, z, "air")
        w.set(x, y0, z, one(deck))
        if arch_block: w.set(x, y0 - 1, z, one(arch_block))
        if f >= .5 and j < half - .6: w.set(x, y0 + 1, z, slab)
        top[(x, z)] = y0 + (1 if f >= .5 else 0)
        if j >= half - .5 and .02 < t < .98:
            w.set(x, y0 + 1, z, side)
    if pier or lamp:
        n = max(2, int(L // 12))
        for i in range(1, n):
            t = i / n
            for sgn in (-1, 1):
                x, z = round(a[0] + dx * L * t - dz * sgn * half), round(a[2] + dz * L * t + dx * sgn * half)
                yy = math.floor(a[1] + (b[1] - a[1]) * t + rise * math.sin(t * math.pi))
                if pier:
                    q = yy
                    while q > w.ymin and (w.get(x, q, z) in ("air",) or "water" in w.get(x, q, z) or "lava" in w.get(x, q, z) or q >= yy - 1): w.set(x, q, z, one(pier)); q -= 1
                if lamp: w.set(x, yy + 1, z, one(pier or post)); w.set(x, yy + 2, z, lamp)


def ruin(s, keep, seed=0, moss=None):
    """건축물을 무너뜨린다. keep(높이의 비율) → 남을 확률."""
    g = rng(seed)
    top = max(p[1] for p in s.d)
    cut = {}
    r = Struct()
    for (x, y, z), b in s.d.items():
        k = cut.setdefault((x // 3, z // 3), g.random())
        if y > 1 and (y / top > keep + (k - .5) * .7): continue
        if any(t in b for t in ("door", "glass", "lantern", "carpet", "bed", "banner", "campfire")): b = "air"
        r.set(x, y, z, one(moss) if moss and "log" not in b and b != "air" and "planks" not in b and g.random() < .25 and "stairs" not in b and "slab" not in b else b)
    return r


def debris(w, x, z, r, n, block, seed=0):
    g = rng(seed)
    for _ in range(n):
        a, d = g.random() * 6.3, r * math.sqrt(g.random())
        px, pz = round(x + math.cos(a) * d), round(z + math.sin(a) * d)
        w.set(px, w.g(px, pz) + 1, pz, one(block))


def sprinkle(w, kinds, spots, seed=0, only="air", sink=0, rot=True):
    """자리마다 변형 하나를 골라 놓는다."""
    g = rng(seed)
    for x, z in spots:
        s = kinds[int(g.random() * len(kinds))]
        s.place(w, x, w.g(x, z) + 1 - sink, z, int(g.random() * 4) if rot else 0, only=only)


def glow(w, x0, y, z0, x1, z1, gap=8, level=11, inside=None):
    """보이지 않는 빛을 빈칸에 늘어놓는다. 넓은 실내가 너무 어둡지 않게 할 때 쓴다."""
    for i, x in enumerate(range(int(x0), int(x1) + 1, gap)):
        for z in range(int(z0) + (i % 2) * gap // 2, int(z1) + 1, gap):
            if (inside is None or inside(x, z)) and w.get(x, y, z) == "air": w.set(x, y, z, f"light[level={level}]")
