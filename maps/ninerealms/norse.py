"""디자인 PDF(Nine_Realms_v6)의 북유럽 건축. 재료를 무작위로 섞지 않는다.
한 면에는 주재료 하나만 쓰고, 다른 블록은 땅에 닿는 줄(이끼), 테두리, 그늘에만 쓴다. 따로 적지 않으면 앞은 남쪽(+z)이다."""
import math
import numpy as np
import build as bl
from vox import *

STONE, MOSS, EDGE = "stone_bricks", "mossy_stone_bricks", "polished_andesite"
PLANK, POST, BEAM = "spruce_planks", "dark_oak_log", "stripped_spruce_log"
bl.WOOD["norse"] = (PLANK, POST, "spruce")
LIT = "ochre_froglight"


# ---------------------------------------------------------------- 지붕과 집

def turf(s, g, cells):
    """이끼 지붕 위에 풀과 꽃을 심는다."""
    for x, y, z in cells:
        if (x, y + 1, z) in s.d and s.d[(x, y + 1, z)] != "air": continue
        t = g.random()
        if t < .30: s.set(x, y + 1, z, "short_grass")
        elif t < .37: s.set(x, y + 1, z, "azure_bluet")
        elif t < .40: s.set(x, y + 1, z, "oxeye_daisy")


def sod_roof(s, x0, x1, z0, z1, y, g, wall=PLANK, axis="z", eave=1, over=1, horn=True):
    """이끼로 덮은 맞배지붕. 처마와 박공의 테두리는 나무다. 용마루는 axis 방향. 용마루의 높이를 돌려준다."""
    def put(a, q, c, b):
        if axis == "z": s.set(a, q, c, b)
        else: s.set(c, q, a, turn(b, 1))
    a0, a1, c0, c1 = (x0, x1, z0, z1) if axis == "z" else (z0, z1, x0, x1)
    a, b, q = a0 - eave, a1 + eave, y
    top = []
    while a <= b:
        for c in range(c0 - over, c1 + over + 1):
            rim = c in (c0 - over, c1 + over)
            first = q == y
            if a == b:
                put(a, q, c, f"{BEAM}[axis=z]" if rim else "moss_block")
                if not rim: top.append((a, q, c))
            elif rim or first:
                put(a, q, c, "spruce_stairs[facing=east]"); put(b, q, c, "spruce_stairs[facing=west]")
                if rim and not first: put(a, q - 1, c, "spruce_stairs[facing=west,half=top]"); put(b, q - 1, c, "spruce_stairs[facing=east,half=top]")
            else:
                put(a, q, c, "moss_block"); put(b, q, c, "moss_block")
                put(a, q - 1, c, PLANK); put(b, q - 1, c, PLANK)
                top += [(a, q, c), (b, q, c)]
        if wall:
            for c in (c0, c1):
                for e in range(a + 1, b): put(e, q, c, wall)
        a += 1; b -= 1; q += 1
    ridge = q - 1
    if horn:
        mid = (a0 + a1) // 2
        for c, d in ((c0 - over, -1), (c1 + over, 1)):
            put(mid, ridge + 1, c, f"{POST}[axis=z]"); put(mid, ridge + 1, c + d, f"{POST}[axis=z]"); put(mid, ridge + 2, c + d, "spruce_stairs[facing=" + ("north" if d > 0 else "south") + "]")
            if (a1 - a0) % 2: put(mid + 1, ridge + 1, c, f"{POST}[axis=z]")
    turf(s, g, [p if axis == "z" else (p[2], p[1], p[0]) for p in top])
    return ridge


def sod_house(seed, W=9, L=11, h=4, kind="home", sign=None, chimney=True):
    """이끼 지붕을 얹은 통나무집. 안쪽 살림은 build.house와 같다."""
    s = bl.house(seed, W, L, h, "norse", "spruce", STONE, PLANK, kind, chimney=chimney, sign=sign)
    g = bl.rng(seed + 500)
    z0, z1 = -(L // 2), L // 2
    top = []
    for (x, y, z), b in list(s.d.items()):
        if y > h + 1 and z0 <= z <= z1 and (b.startswith("spruce_stairs") or b == "spruce_slab"): s.d[(x, y, z)] = "moss_block"; top.append((x, y, z))
        if y == 1 and b == STONE and (x in (-(W // 2), W // 2) or z in (z0, z1)): s.d[(x, y, z)] = MOSS if (x + z) % 5 == 0 else STONE
    turf(s, g, top)
    # 처마 밑 들보 머리와 긴 벽의 가새
    for x, f in ((-(W // 2) - 1, "east"), (W // 2 + 1, "west")):
        for z in range(z0, z1 + 1):
            if (z - z0) % 5 == 0 or z == z1: s.d.setdefault((x, h, z), f"spruce_stairs[facing={f},half=top]")
    return s


def sod_hall(seed, W=15, L=31, h=6):
    """마을에서 가장 큰 집. 지붕이 두 겹이다."""
    s = bl.great_hall(seed, W, L, h, "norse", "spruce", tiers=1, wall=PLANK, base=STONE)
    g = bl.rng(seed + 500)
    top = []
    for (x, y, z), b in list(s.d.items()):
        if y > h + 1 and (b.startswith("spruce_stairs") or b == "spruce_slab") and abs(z) <= L // 2 and not (abs(x) <= 3 and z > L // 2 - 1 and y < h + 6):
            if abs(z) == L // 2 - 3: continue
            s.d[(x, y, z)] = "moss_block"; top.append((x, y, z))
    turf(s, g, top)
    return s


# ---------------------------------------------------------------- 성문과 울타리

def banner(s, x, y, z, h=8):
    """붉은 양털 깃발. 흰 고리 무늬가 있고 끝이 뾰족하다. 앞은 +z."""
    s.box(x - 2, y + 1, z, x + 2, y + 1, z, f"{POST}[axis=x]")
    for i in range(h):
        for q in (-1, 0, 1):
            if i == h - 1 and q: continue
            s.set(x + q, y - i, z, "white_wool" if (q == 0 and i in (1, 3, 5)) or (q and i == 2) else "red_wool")


def village_gate(seed=1):
    """대표 성문. 너비 51, 깊이 19, 바닥에서 지붕 끝까지 25. 통로는 너비 11, 높이 9. y=0이 마을 바닥이고 바깥 땅은 5칸 낮다."""
    s, g = Struct(), bl.rng(seed)
    # 바닥과 세 단으로 쌓은 돌 기단
    s.box(-6, -7, -7, 6, 0, 8, STONE)
    for x in range(-5, 6):
        for z in range(-7, 9): s.set(x, 0, z, STONE)
    for z in range(-7, 9): s.set(-5, 0, z, EDGE); s.set(5, 0, z, EDGE)
    for sx in (-1, 1):
        cx = sx * 14
        for grow, y0, y1 in ((2, -7, -1), (1, 0, 2), (0, 3, 4)):
            for x in range(cx - 5 - grow, cx + 6 + grow):
                if abs(x) < 6: continue
                for z in range(-4 - grow, 7 + grow):
                    for y in range(y0, y1 + 1): s.set(x, y, z, MOSS if y in (-5, -4) else STONE)
            # 단마다 윗면에 밝은 테두리
            for x in range(cx - 5 - grow, cx + 6 + grow):
                for z in range(-4 - grow, 7 + grow):
                    if grow == 0 and (x in (cx - 5, cx + 5) or z in (-4, 6)): s.set(x, y1, z, EDGE)
        # 몸체: 기둥은 벽보다 한 칸 나오고 창은 한 칸 들어간다
        x0, x1, z0, z1 = cx - 5, cx + 5, -4, 6
        s.box(x0 + 1, 5, z0 + 1, x1 - 1, 12, z1 - 1, "air"); s.walls(x0 + 1, 5, z0 + 1, x1 - 1, 12, z1 - 1, PLANK)
        s.box(x0 + 1, 4, z0 + 1, x1 - 1, 4, z1 - 1, PLANK)
        for x in (x0, x1):
            for z in (z0, z1): s.box(x, 5, z, x, 17, z, POST)
        for z in (z0, z1):
            for y in (5, 11): s.box(x0 + 1, y, z, x1 - 1, y, z, f"{BEAM}[axis=x]")
            for i in range(5):       # X자 가새
                s.set(x0 + 3 + i, 6 + i, z, "stripped_spruce_wood"); s.set(x1 - 3 - i, 6 + i, z, "stripped_spruce_wood")
            s.box(cx - 1, 12, z, cx + 1, 12, z, "spruce_trapdoor[facing=" + ("south" if z > 0 else "north") + ",half=bottom,open=false]")
        for x in (x0, x1):
            for y in (5, 11): s.box(x, y, z0 + 1, x, y, z1 - 1, f"{BEAM}[axis=z]")
            for i in range(5): s.set(x, 6 + i, z0 + 3 + i, "stripped_spruce_wood"); s.set(x, 6 + i, z1 - 3 - i, "stripped_spruce_wood")
        # 난간이 있는 열린 꼭대기 층
        s.box(x0 - 1, 13, z0 - 1, x1 + 1, 13, z1 + 1, PLANK); s.walls(x0 - 1, 13, z0 - 1, x1 + 1, 13, z1 + 1, f"{BEAM}[axis=x]")
        for z in range(z0 - 1, z1 + 2):
            for x in (x0 - 1, x1 + 1): s.set(x, 13, z, f"{BEAM}[axis=z]")
        s.walls(x0, 14, z0, x1, 14, z1, "spruce_fence")
        for x in (x0, x1):
            for z in (z0, z1): s.box(x, 14, z, x, 17, z, POST)
        s.walls(x0, 17, z0, x1, 17, z1, f"{BEAM}[axis=x]")
        for z in range(z0 + 1, z1):
            for x in (x0, x1): s.set(x, 17, z, f"{BEAM}[axis=z]")
        top = sod_roof(s, x0, x1, z0, z1, 18, g, wall=PLANK, axis="z")
        for z in (z1 + 2, z0 - 2):
            s.set(cx, top, z, "iron_chain"); s.set(cx, top - 1, z, "lantern[hanging=true]")
        for z in (z0 + 2, z1 - 2): s.set(cx, 17, z, f"{BEAM}[axis=x]"); s.set(cx, 16, z, "lantern[hanging=true]")
        # 꼭대기로 오르는 사다리와 안쪽 문
        s.box(x1 - 1 if sx > 0 else x0 + 1, 5, 1, x1 - 1 if sx > 0 else x0 + 1, 12, 1, PLANK)
        lx = cx + sx * 3
        s.box(lx, 5, 1, lx, 13, 1, f"ladder[facing={'west' if sx > 0 else 'east'}]"); s.box(lx + sx, 5, 1, lx + sx, 12, 1, PLANK)
        s.box(cx - 1, 1, z0 - 2, cx + 1, 3, z0 + 3, "air"); s.box(cx - 1, 0, z0 - 2, cx + 1, 0, z0 + 3, STONE)
        s.box(cx - 1, 4, z0 - 2, cx + 1, 4, z0 - 1, "air")
        s.box(cx, 1, z0 + 3, cx, 4, z0 + 3, f"ladder[facing=north]"); s.set(cx, 4, z0 + 3, "ladder[facing=north]"); s.box(cx, 1, z0 + 4, cx, 4, z0 + 4, STONE)
        s.set(cx + 1, 3, z0 + 1, "lantern[hanging=true]"); s.set(cx, 11, 1, "lantern[hanging=true]"); s.set(cx, 12, 1, PLANK)
        # 바깥 날개: 돌담 위에 나무 울타리
        for i in range(6):
            x = cx + sx * (6 + i)
            s.box(x, -7, -1, x, 4, 3, STONE); s.box(x, -5, 3, x, -4, 3, MOSS)
            for z in (-1, 3): s.set(x, 5, z, EDGE)
            s.box(x, 5, 1, x, 8 if i % 2 else 9, 1, "spruce_log")
            s.set(x, 7, 2, f"{BEAM}[axis=x]")
        # 돌 버팀벽 (앞면)
        for x in (cx - 5, cx, cx + 5): s.box(x, -7, 9, x, 1, 9, STONE); s.set(x, 2, 9, "stone_brick_stairs[facing=north]")
    # 통로의 옆벽과 아치
    for sx in (-1, 1):
        s.box(sx * 6, 1, -5, sx * 6, 9, 6, PLANK); s.box(sx * 7, 1, -4, sx * 8, 9, 5, PLANK)
        for z in (-5, -1, 3, 7): s.box(sx * 6, 1, z, sx * 6, 9, z, POST)
        for z in (-5, 7):
            f = "west" if sx < 0 else "east"
            s.set(sx * 5, 9, z, f"spruce_stairs[facing={f},half=top]"); s.set(sx * 5, 8, z, f"spruce_stairs[facing={f},half=top]"); s.set(sx * 4, 9, z, f"spruce_stairs[facing={f},half=top]")
    # 통로 위의 회랑
    s.box(-8, 10, -5, 8, 10, 7, PLANK)
    for z in (-5, 7): s.box(-9, 10, z, 9, 10, z, f"{BEAM}[axis=x]"); s.set(-5, 10, z, STONE); s.set(5, 10, z, STONE)
    for x in range(-4, 5, 4): s.box(x, 10, -5, x, 10, 7, f"{BEAM}[axis=z]")
    s.walls(-9, 11, -4, 9, 14, 6, PLANK); s.box(-8, 11, -3, 8, 14, 5, "air")
    for z in (-4, 6):
        for x in (-9, -5, -2, 2, 5, 9): s.box(x, 11, z, x, 14, z, POST)
        for x in (-7, -4, -1, 0, 1, 4, 7) if z > 0 else (-7, -4, 0, 4, 7):
            s.box(x, 12, z, x, 13, z, "yellow_stained_glass_pane"); s.box(x, 12, z - (1 if z > 0 else -1), x, 12, z - (1 if z > 0 else -1), LIT)
    sod_roof(s, -8, 8, -4, 6, 15, g, wall=None, axis="x", over=0, horn=False)
    # 가운데 작은 박공
    for i in range(4):
        for z in (6, 7):
            s.set(-4 + i, 14 + i, z, "spruce_stairs[facing=east]"); s.set(4 - i, 14 + i, z, "spruce_stairs[facing=west]")
        s.box(-3 + i, 14 + i, 6, 3 - i, 14 + i, 6, PLANK)
    s.set(0, 18, 6, f"{BEAM}[axis=z]"); s.set(0, 18, 7, f"{BEAM}[axis=z]"); s.set(0, 19, 7, f"{POST}[axis=z]"); s.set(0, 15, 6, "yellow_stained_glass_pane"); s.set(0, 15, 5, LIT)
    for sx in (-1, 1): banner(s, sx * 7, 9, 8)
    for x in (-3, 3):
        s.set(x, 9, 1, "iron_chain"); s.set(x, 8, 1, "lantern[hanging=true]"); s.set(x, 9, 6, "iron_chain"); s.set(x, 8, 6, "lantern[hanging=true]")
    # 앞 계단 다섯 단과 양옆의 돌기둥 등불
    for i in range(6):
        for x in range(-5, 6):
            z = 9 + i
            s.box(x, -7, z, x, -i - 1, z, STONE)
            if i < 5: s.set(x, -i, z, "stone_brick_stairs[facing=north]") if i else s.set(x, 0, z, STONE)
            for y in range(1 - i if i else 1, 10): s.d.setdefault((x, y, z), "air")
    for sx in (-1, 1):
        for z, y in ((9, 2), (12, 0), (15, -3)):
            s.box(sx * 6, -7, z, sx * 7, y, z + 1, STONE); s.box(sx * 6, y, z, sx * 7, y, z + 1, EDGE)
            s.set(sx * 6, y + 1, z, "lantern")
        # 돌로 두른 화단
        for x in range(8, 24):
            for z in range(10, 13 if x > 16 else 14):
                rim = z == (12 if x > 16 else 13) or x in (8, 23)
                s.box(sx * x, -7, z, sx * x, -4, z, STONE if rim else "dirt")
                if not rim:
                    s.set(sx * x, -4, z, "grass_block")
                    s.set(sx * x, -3, z, ("azure_bluet", "short_grass", "allium", "oxeye_daisy", "short_grass")[(x * 3 + z) % 5])
                else: s.set(sx * x, -4, z, EDGE)
    return s


def small_gate():
    """사냥터로 바로 나가는 작은 문. 너비 9의 통로. 앞은 +z."""
    s, g = Struct(), bl.rng(3)
    for sx in (-1, 1):
        s.box(sx * 5, -6, -2, sx * 8, 3, 2, STONE); s.box(sx * 5, 1, -2, sx * 8, 1, 2, MOSS); s.walls(min(sx * 5, sx * 8), 3, -2, max(sx * 5, sx * 8), 3, 2, EDGE)
        for x in (5, 8):
            for z in (-2, 2): s.box(sx * x, 4, z, sx * x, 9, z, POST)
        s.box(sx * 6, 4, -1, sx * 7, 9, 1, PLANK)
        s.box(sx * 5, 6, -1, sx * 5, 6, 1, f"{BEAM}[axis=z]")
        s.set(sx * 6, 7, 2, f"{BEAM}[axis=x]"); s.set(sx * 7, 7, 2, f"{BEAM}[axis=x]"); s.set(sx * 6, 7, -2, f"{BEAM}[axis=x]"); s.set(sx * 7, 7, -2, f"{BEAM}[axis=x]")
    s.box(-8, 9, -2, 8, 9, 2, PLANK)
    for z in (-2, 2): s.box(-9, 9, z, 9, 9, z, f"{BEAM}[axis=x]")
    for sx in (-1, 1):
        for z in (-2, 2): s.set(sx * 4, 8, z, f"spruce_stairs[facing={'west' if sx < 0 else 'east'},half=top]")
        s.set(sx * 3, 8, 0, "lantern[hanging=true]")
    sod_roof(s, -8, 8, -2, 2, 10, g, wall=PLANK, axis="x", over=1)
    s.box(-4, 0, -2, 4, 0, 2, STONE)
    for z in range(-2, 3): s.set(-4, 0, z, EDGE); s.set(4, 0, z, EDGE)
    return s


def fire_tower(h=9):
    """울타리 사이의 돌 탑. 꼭대기에 화로가 있다."""
    s = Struct()
    s.box(-3, -8, -3, 3, 1, 3, STONE); s.box(-3, 1, -3, 3, 1, 3, MOSS); s.box(-2, 2, -2, 2, h, 2, STONE)
    for a in (-2, 2):
        for c in (-2, 2): s.box(a, 2, c, a, h, c, EDGE)
    s.box(-3, h, -3, 3, h, 3, f"{BEAM}[axis=x]")
    for z in range(-2, 3):
        for x in (-3, 3): s.set(x, h, z, f"{BEAM}[axis=z]")
    s.box(-2, h, -2, 2, h, 2, STONE)
    for x in range(-3, 4):
        for z in range(-3, 4):
            if max(abs(x), abs(z)) == 3 and (x + z) % 2 == 0: s.set(x, h + 1, z, "stone_brick_wall")
    s.box(-1, h + 1, -1, 1, h + 1, 1, EDGE); s.set(0, h + 2, 0, "campfire")
    for x, z in ((1, 0), (-1, 0), (0, 1), (0, -1)): s.set(x, h + 2, z, "campfire")
    return s


def watchtower(h=18):
    """이끼 지붕을 얹은 나무 망루."""
    s, g = Struct(), bl.rng(8)
    s.box(-4, -6, -4, 4, 2, 4, STONE); s.walls(-4, 1, -4, 4, 1, 4, MOSS); s.walls(-4, 3, -4, 4, 3, 4, EDGE); s.box(-3, 3, -3, 3, 3, 3, PLANK)
    s.box(-2, 1, -2, 2, 2, 2, "air"); s.box(-2, 0, -2, 2, 0, 2, STONE); s.box(-1, 1, 3, 1, 3, 4, "air")
    s.walls(-3, 4, -3, 3, h - 5, 3, PLANK); s.box(-2, 3, -2, 2, h - 5, 2, "air")
    for x in (-3, 3):
        for z in (-3, 3): s.box(x, 3, z, x, h, z, POST)
    for y in (4, 9): s.walls(-3, y, -3, 3, y, 3, f"{BEAM}[axis=x]")
    for x, z in ((0, 3), (0, -3), (3, 0), (-3, 0)):
        s.set(x, 7, z, "yellow_stained_glass_pane"); s.set(x, 12, z, "yellow_stained_glass_pane")
    s.box(-4, h - 4, -4, 4, h - 4, 4, PLANK); s.walls(-4, h - 4, -4, 4, h - 4, 4, f"{BEAM}[axis=x]"); s.walls(-4, h - 3, -4, 4, h - 3, 4, "spruce_fence")
    s.walls(-3, h, -3, 3, h, 3, f"{BEAM}[axis=x]")
    for x in (-3, 3):
        for z in (-3, 3): s.box(x, h - 3, z, x, h, z, POST)
    sod_roof(s, -3, 3, -3, 3, h + 1, g, axis="z")
    s.box(2, 1, 0, 2, h - 4, 0, "ladder[facing=west]"); s.box(3, 1, 0, 3, h - 5, 0, PLANK); s.box(3, 1, 0, 3, 2, 0, STONE)
    s.set(0, h - 1, 0, "lantern[hanging=true]"); s.set(0, h, 0, PLANK); s.set(-1, 2, -1, "lantern[hanging=true]"); s.set(-1, 8, 1, "lantern[hanging=true]"); s.set(-1, 9, 1, PLANK)
    banner(s, 0, 12, 4, 7)
    return s


def palisade(w, pts, gaps, base):
    """통나무 울타리. 안쪽에 가로 들보 하나, 땅에 닿는 곳에 돌 한 줄."""
    seen = {}
    for a, b in zip(pts, pts[1:]):
        n = int(max(abs(b[0] - a[0]), abs(b[1] - a[1])) * 2) or 1
        for i in range(n + 1):
            x, z = round(a[0] + (b[0] - a[0]) * i / n), round(a[1] + (b[1] - a[1]) * i / n)
            if any(math.hypot(x - c[0], z - c[1]) < c[2] for c in gaps): continue
            seen.setdefault((x, z), len(seen))
    for (x, z), i in seen.items():
        w.box(x, base - 7, z, x, base + 1, z, STONE)
        k = 7 + (i // 2) % 2
        w.box(x, base + 2, z, x, base + k, z, "spruce_log"); w.set(x, base + k + 1, z, "spruce_fence")
    R = lambda x, z: math.hypot(x, z)
    for (x, z) in seen:
        d = R(x, z)
        px, pz = round(x - x / d * 1.2), round(z - z / d * 1.2)
        if (px, pz) not in seen: w.set(px, base + 6, pz, "stripped_spruce_wood")


# ---------------------------------------------------------------- 팔각 포탈

def oct_norm(a, b):
    """팔각형의 반지름. 네 변과 네 빗변의 거리 가운데 큰 것."""
    a, b = np.abs(a), np.abs(b)
    return np.maximum(np.maximum(a, b), (a + b) / math.sqrt(2))


def oct_portal(w, x, y, z, ang, color, rune, name):
    """팔각 문. ang는 문의 앞이 보는 쪽(라디안, 0이 동쪽, 90도가 남쪽). y는 바닥 블록의 높이.
    넓은 축을 한 칸씩 세고 나머지 축으로 비스듬히 밀어서, 어느 각도로 돌려도 팔각형이 이지러지지 않는다."""
    nx, nz = math.cos(ang), math.sin(ang)          # 앞
    ux, uz = -nz, nx                               # 옆
    wide = abs(ux) >= abs(uz)                      # 문이 x를 따라 넓은가
    tan = uz / ux if wide else ux / uz
    front = 1 if (nz if wide else nx) > 0 else -1
    cy = y + 5

    def put(a, b, m, blk, data=None):
        k = round(a * tan) + m * front
        w.set(x + (a if wide else k), cy + b, z + (k if wide else a), blk, data)
    # 문턱: 팔각 돌판
    w.shape(x - 9, y, z - 9, x + 9, y, z + 9, lambda X, Y, Z: oct_norm((X - x) * ux + (Z - z) * uz, (X - x) * nx + (Z - z) * nz) <= 7.2, EDGE)
    w.shape(x - 9, y, z - 9, x + 9, y, z + 9, lambda X, Y, Z: oct_norm((X - x) * ux + (Z - z) * uz, (X - x) * nx + (Z - z) * nz) <= 6.2, STONE)
    for a in range(-7, 8):
        for b in range(-4, 9):
            p, q = abs(a), abs(b); d = p + q
            for m in range(-3, 4): put(a, b, m, "air")
            if max(p, q) <= 4 and d <= 6:          # 빛나는 면: 색 콘크리트를 앞뒤로 색유리가 덮는다
                put(a, b, 0, f"{color}_concrete")
                for m in (-1, 1): put(a, b, m, f"{color}_stained_glass")
                for m in (-2, 2): put(a, b, m, "light[level=15]")
            elif max(p, q) <= 5 and d <= 8:        # 어두운 안쪽 테
                for m in (-1, 0, 1): put(a, b, m, "polished_deepslate")
            elif max(p, q) <= 7 and d <= 10:       # 겉틀
                for m in (-2, -1, 0, 1, 2): put(a, b, m, MOSS if b == -4 else STONE)
    for a, b in ((3, 7), (-3, 7), (7, 3), (-7, 3), (7, -3), (-7, -3)):     # 모서리의 룬
        for m in (-2, 2): put(a, b, m, rune)
    # 양옆의 등불과 이름표
    for a in (-9, 9):
        put(a, -4, 2, "stone_brick_wall"); put(a, -3, 2, "stone_brick_wall"); put(a, -2, 2, "lantern")
    # 표지판의 rotation은 0이 남쪽을 보고 시계 방향으로 22.5도씩
    put(6, -4, 4, f"dark_oak_sign[rotation={round((math.degrees(ang) - 90) / 22.5) % 16}]", bl.sign_data("", name))


# ---------------------------------------------------------------- 자연물과 조각

def shade_tree(w, x0, y0, z0, x1, y1, z1, dark, light=None, leaf="oak_leaves"):
    """잎의 아랫면은 어두운 잎, 맨 윗면은 밝은 잎으로 바꿔 덩어리가 보이게 한다."""
    a = w.b[y0 - w.ymin:y1 - w.ymin, z0 + w.half:z1 + w.half, x0 + w.half:x1 + w.half]
    L = B(leaf)
    m = a == L
    below = np.zeros_like(m); below[1:] = ~np.isin(a[:-1], [L]) ; below[0] = True
    deep = np.zeros_like(m); deep[2:] = ~np.isin(a[:-2], [L]); deep[:2] = True
    above = np.zeros_like(m); above[:-1] = a[1:] == 0; above[-1] = True
    a[m & (below | deep) & ~above] = B(dark)
    if light: a[m & above & ~below & ~deep] = B(light)


def bark(w, x, y, z, r, h, seed, dark="dark_oak_wood", log="oak_wood"):
    """줄기의 깊은 골만 어두운 나무로 새긴다."""
    x0, y0, z0 = int(x - r), int(y), int(z - r)
    a = w.b[y0 - w.ymin:y0 + h - w.ymin, z0 + w.half:int(z + r) + 1 + w.half, x0 + w.half:int(x + r) + 1 + w.half]
    ny, nz, nx = a.shape
    Y, Z, X = np.mgrid[0:ny, 0:nz, 0:nx]
    ang = np.arctan2(Z + z0 - z, X + x0 - x)
    t = np.sin(ang * 13 + np.sin(Y * .13 + seed) * 1.3 + np.sin(ang * 3) * 2)
    solid = a != 0
    edge = np.zeros_like(solid)
    edge[:, 1:-1, 1:-1] = ~(solid[:, :-2, 1:-1] & solid[:, 2:, 1:-1] & solid[:, 1:-1, :-2] & solid[:, 1:-1, 2:])
    a[(a == B(log)) & edge & (t > .9)] = B(dark)


def viking_sword(w, x, y, z, L=40, lean=.18, blade=3, axis="x"):
    """땅에 꽂힌 거대한 바이킹 검. 날밑이 짧고 손잡이 끝이 둥글다. (x, y, z)가 땅, 자루가 위. axis는 날의 넓은 쪽."""
    def put(t, u, d, b):
        a = round(lean * t) + u
        w.set(x + (a if axis == "x" else d), y + t, z + (d if axis == "x" else a), b)
    g0, g1 = round(L * .7), round(L * .9)
    # 날: 가운데 피 홈 한 줄은 어둡고 양날은 밝다
    for t in range(-4, g0):
        for u in range(-blade, blade + 1):
            for d in ((0,) if abs(u) == blade else (0, 1)): put(t, u, d, "white_concrete" if abs(u) == blade else "gray_concrete" if u == 0 else "light_gray_concrete")
    # 날밑
    for t in range(g0, g0 + (3 if blade > 2 else 2)):
        for u in range(-blade - 3, blade + 4):
            for d in (-1, 0, 1, 2): put(t, u, d, "gold_block" if abs(u) >= blade + 2 else "polished_blackstone")
    # 자루
    k = 1 if blade > 2 else 0
    for t in range(g0 + 2, g1):
        for u in range(-k, k + 1):
            for d in (0, 1): put(t, u, d, "gold_block" if (t - g0) % 4 == 0 else "brown_terracotta")
    # 손잡이 끝: 아래는 가로로 긴 받침, 위는 둥근 덩이
    cx = x + (round(lean * g1) if axis == "x" else .5); cz = z + (.5 if axis == "x" else round(lean * g1))
    rx, rz = (blade + .6, 1.7) if axis == "x" else (1.7, blade + .6)
    w.ball(cx, y + g1 + blade * .4, cz, rx, blade * .75 + .4, rz, "polished_blackstone"); w.ball(cx, y + g1 + blade * .9 + .6, cz, rx * .55, blade * .6, rz * .8, "gold_block")


def round_shield(w, x, y, z, r=4.5, ang=0.0, tilt=.45, colors=("red_wool", "white_wool"), wood="spruce_planks"):
    """비스듬히 기댄 둥근 방패. 가운데 쇠 돌기, 가장자리 쇠테."""
    nx, nz = math.cos(ang) * math.cos(tilt), math.sin(ang) * math.cos(tilt); ny = math.sin(tilt)
    ux, uz = -math.sin(ang), math.cos(ang)
    vx, vy, vz = -math.cos(ang) * math.sin(tilt), math.cos(tilt), -math.sin(ang) * math.sin(tilt)
    cy = y + r * math.cos(tilt)
    for a in np.arange(-r, r + .1, .4):
        for b in np.arange(-r, r + .1, .4):
            d = math.hypot(a, b)
            if d > r: continue
            k = int((math.atan2(b, a) + math.pi) / (math.pi / 4)) % 2
            blk = "polished_andesite" if d > r - .9 else "iron_block" if d < 1.1 else colors[k]
            w.set(round(x + ux * a + vx * b), round(cy + vy * b), round(z + uz * a + vz * b), blk)
    w.set(round(x + nx), round(cy + ny), round(z + nz), "iron_block")


def rib(w, x, y, z, h, dx, dz, bend=.62, block="bone_block", r=.8):
    """휘어 오른 갈비뼈 하나. (dx, dz) 쪽으로 굽는다."""
    p = []
    for t in np.linspace(0, 1, 9):
        a = t * 2.1
        p.append((x + dx * h * bend * (1 - math.cos(a)) * .62, y - 2 + (h + 2) * math.sin(a * .74), z + dz * h * bend * (1 - math.cos(a)) * .62, r * (1.15 - .6 * t)))
    w.tube(p, 1, block)


def fir(seed, h=14, r=4.0, snow=False):
    """층층이 치마를 두른 바늘잎나무. 줄기는 잎 속에 숨는다."""
    s, g = Struct(), bl.rng(seed)
    y0 = 2 + seed % 2
    n = max(3, round((h - y0) / 3))
    for i in range(n):
        t = i / n; R = r * (1 - t) ** .9 + .7; yb = y0 + round(i * (h - y0) / n)
        for k in range(3):
            rr = R * (1 - k * .27)
            for x in range(-math.ceil(rr), math.ceil(rr) + 1):
                for z in range(-math.ceil(rr), math.ceil(rr) + 1):
                    d = math.hypot(x, z)
                    if d <= rr + .2 - (.5 * g.random() if d > rr - .8 else 0): s.set(x, yb + k, z, "spruce_leaves")
    s.box(0, h, 0, 0, h + 1, 0, "spruce_leaves"); s.box(0, 0, 0, 0, h - 2, 0, "spruce_log")
    if snow: bl.snowcap(s, g, .85)
    return s


def slough(w, pts, r=2.6, seed=0):
    """뱀이 벗은 허물. 비늘은 밝은 면과 그늘진 골 두 가지로만 칠한다."""
    w.tube([(a, b, c, r * k) for a, b, c, k in pts], 1, "smooth_sandstone", flat=.75, rough=.12, seed=seed)
    n = len(pts)
    for i, (a, b) in enumerate(zip(pts, pts[1:])):
        L = math.dist(a[:3], b[:3])
        for t in np.arange(0, 1, 2.6 / max(L, 1)):
            c = [a[j] + (b[j] - a[j]) * t for j in range(4)]
            w.ball(c[0], c[1], c[2], r * c[3] * 1.04, r * c[3] * .8, r * c[3] * 1.04, "bone_block", only=["smooth_sandstone"], shell=.34)
    # 군데군데 찢어진 구멍
    g = bl.rng(seed)
    for a in pts[1:-1]:
        if g.random() < .5: w.ball(a[0] + g.uniform(-1, 1), a[1] + r * .7, a[2] + g.uniform(-1, 1), 1.2, 1, 1.2, "air")


def serpent_skull(w, x, y, z, k=1.0, jaw=True):
    """남쪽(+z)을 보고 입을 벌린 뱀의 머리뼈. y는 아래턱이 놓이는 높이."""
    b, d = "bone_block", "polished_blackstone"
    w.shape(x - 9 * k, y + 5 * k, z - 9 * k, x + 9 * k, y + 13 * k, z + 11 * k, lambda X, Y, Z: ((X - x) / (6.2 * k * np.clip(1 - np.maximum(Z - z, 0) / (17 * k), .3, 1))) ** 2 + ((Y - y - 6 * k) / (5.2 * k)) ** 2 + ((Z - z) / (10 * k)) ** 2 <= 1, b)
    w.shape(x - 9 * k, y + 4 * k, z - 6 * k, x + 9 * k, y + 6 * k, z + 11 * k, lambda X, Y, Z: ((X - x) / (4.6 * k)) ** 2 + ((Y - y - 4.4 * k) / (2.2 * k)) ** 2 + ((Z - z) / (9 * k)) ** 2 <= 1, "air")
    for sx in (-1, 1):
        w.ball(x + sx * 3.6 * k, y + 8.4 * k, z + 2.2 * k, 1.9 * k, 1.5 * k, 2.2 * k, d)                      # 눈구멍
        w.set(round(x + sx * 1.2 * k), round(y + 8 * k), round(z + 9 * k), d)                                   # 콧구멍
        if jaw: w.tube([(x + sx * 4.6 * k, y + 1, z - 6 * k, 1.1 * k), (x + sx * 4.4 * k, y + .5, z + 2 * k, 1.0 * k), (x + sx * 1.4 * k, y + .5, z + 9 * k, .8 * k)], 1, b)   # 아래턱
        for q, L in ((8, 4.5), (5, 2.6), (2.5, 2)):                                                              # 이빨
            px, pz = x + sx * (2.0 + (8 - q) * .28) * k, z + q * k
            w.tube([(px, y + 6 * k, pz, .8), (px, y + (6 - L) * k, pz + .6, .3)], 1, "quartz_block")
        for q in (-3, 0, 3): w.tube([(x + sx * 4.6 * k, y + 9.5 * k, z + (q - 3) * k, .9), (x + sx * 7.5 * k, y + 12.5 * k, z + (q - 7) * k, .4)], 1, b)   # 뒤로 누운 뿔


def boat_wreck(seed=0):
    """두 동강 난 작은 배."""
    s = bl.ship(23, 7, "spruce", mast=0, shields=False)
    r = Struct(); g = bl.rng(seed)
    for (x, y, z), b in s.d.items():
        if abs(z) < 2 + (x + y) % 3 * .5 or (g.random() < .12 and y > 0): continue
        r.set(x + (1 if z > 0 else -1), y - (1 if z < 0 else 0), z + (1 if z > 0 else 0), b)
    return r


def stone_pile(w, x, z, r, seed=0, block="stone", top=None):
    """모난 돌기둥이 모인 바위. 가운데로 갈수록 높다."""
    g = bl.rng(seed)
    for a in range(-math.ceil(r), math.ceil(r) + 1):
        for c in range(-math.ceil(r), math.ceil(r) + 1):
            d = math.hypot(a, c) + g.uniform(-.7, .7)
            if d > r: continue
            y = w.g(x + a, z + c); h = max(1, round((r - d) * 1.5 + g.uniform(-.4, 1)))
            w.box(x + a, y - 1, z + c, x + a, y + h, z + c, block)
            if d > r - 1.2: w.set(x + a, y + 1, z + c, "cobblestone")
            elif top and g.random() < .7: w.set(x + a, y + h, z + c, top)


def waterfall(w, x, z, dx, dz, width, ytop, ybot, back=7):
    """절벽에서 떨어지는 물. (x, z)는 물이 떨어지는 줄의 가운데, (dx, dz)는 산 쪽. 위의 물길과 양옆의 바위를 함께 만든다."""
    ux, uz = -dz, dx
    h = width / 2
    for i in np.arange(-h - 2.5, h + 2.6, .5):
        inside = abs(i) <= h
        for k in np.arange(0, back + .1, .5):
            px, pz = round(x + ux * i + dx * k), round(z + uz * i + dz * k)
            if k < .75 and inside: continue
            top = ytop - 1 if inside else ytop + 2 - (abs(i) > h + 1.4)
            q = ybot - 3
            while q <= top:
                if w.get(px, q, pz) in ("air",) or "water" in w.get(px, q, pz): w.set(px, q, pz, "stone")
                q += 1
            for q in range(top + 1, top + 5 if inside else top + 1): w.set(px, q, pz, "air")
            if inside:
                w.set(px, top, pz, "gravel" if k > 1.2 else "cobblestone")
                w.set(px, top + 1, pz, "water")
    for i in np.arange(-h, h + .1, .5):
        px, pz = round(x + ux * i), round(z + uz * i)
        for q in range(ybot, ytop + 1): w.set(px, q, pz, "water[level=8]")
        for q in range(ytop + 1, ytop + 4): w.set(px, q, pz, "air")


def find_cliff(w, x, z, dx, dz, up, far=40):
    """(x, z)에서 (dx, dz) 쪽으로 가다가 땅이 up보다 높아지기 바로 앞자리."""
    for k in range(far):
        if w.g(x + dx * (k + 1), z + dz * (k + 1)) >= up: return round(x + dx * k), round(z + dz * k)
    return round(x), round(z)


def tidy_cliffs(w, light=10, seed=3):
    """드러난 돌에 명암을 넣는다. 결은 안산암 한 줄, 절벽 아래쪽은 응회암으로 어둡게."""
    st, an, tu = B("stone"), B("andesite"), B("tuff")
    n = w.b.shape[1]
    j = (w.noise(60, 3, seed) * 5 + w.noise(14, 2, seed + 1) * 1.2)
    for k in range(w.b.shape[0]):
        y = k + w.ymin
        if y < 50: continue
        layer = w.b[k]
        t = np.floor(y + j)
        layer[(layer == st) & (t % 11 == 0)] = an
        layer[(layer == st) & (y < w.H - 14) & (t % 11 == 6)] = tu
