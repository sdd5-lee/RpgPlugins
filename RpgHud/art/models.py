"""3D 장비 모델. 실행: python3 RpgHud/art/models.py [이름 ...]

모양은 아래 함수에 숫자로 적는다. 무기는 손잡이가 아래, 날이 위로 가게 세워서 만들고 마지막에 바닐라처럼 45도로 눕힌다.
투구는 머리를 가운데(8, 8, 8)에 둔 8칸짜리 상자로 보고 만들며, 얼굴은 z가 작은 쪽이다.
"""
import math
import sys
from pathlib import Path

import equipment
from mesh import BLACK, BRONZE, DARK, ICE, IRON, LEATHER, MAIL, STEEL, WELD, Mesh, save

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/pack/assets"
TEXTURES = ASSETS / "rpghud/textures/item/equipment"
MODELS = ASSETS / "rpghud/models/item/equipment"


def hands(first, third):
    """오른손의 각도, 자리, 크기로 왼손까지 만든다."""
    display = {}
    for view, ((x, y, z), move, scale) in (("firstperson", first), ("thirdperson", third)):
        display[f"{view}_righthand"] = {"rotation": [x, y, z], "translation": move, "scale": [scale] * 3}
        display[f"{view}_lefthand"] = {"rotation": [x, -y, -z], "translation": move, "scale": [scale] * 3}
    return display


def weapon(grip, first=0.68, third=0.85, gui=0.7, center=9.0):
    """grip: 세워 놓았을 때 손으로 쥐는 높이. first, third: 내 시점과 남의 시점에서의 크기. 긴 무기는 줄여야 화면 밖으로 나가지 않는다. center: 가방 그림의 가운데에 둘 높이."""
    display = hands(([0, -90, 25], [1.13, 3.2, 1.13], first), ([0, -90, 55], [0, 4, 0.5], third))
    off = (center - grip) * 0.7071 - 4.5  # 쥐는 곳은 (3.5, 3.5)에 온다
    display["gui"] = {"rotation": [0, 0, 0], "translation": [round(-off * gui, 2), round(-off * gui, 2), 0], "scale": [gui] * 3}
    display["ground"] = {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5] * 3}
    display["fixed"] = {"rotation": [0, 180, 0], "translation": [round(off, 2), round(-off, 2), 0], "scale": [1, 1, 1]}
    return display


def lay(mesh, grip):
    """세운 무기를 눕힌다. 쥐는 곳이 바닐라 검의 손잡이 자리로 간다."""
    mesh.move((0, 0, -45), (3.5 - grip * 0.7071, 3.5 - grip * 0.7071, 8))


def blade(mesh, profile, steel, groove, groove_top, thick, flat=0.42, glow=0, rim=0.16, bright=0.0):
    """양날. profile은 (높이, 반쪽 너비), 두께는 너비의 thick배(그래야 면이 평평하다). 가운데에 groove 색의 홈을 판다. 홈은 groove_top 높이까지."""
    def ring(y, wide, open_):
        f, g, t = wide * flat, wide * flat * 0.62 * open_, wide * thick
        deep = t - rim * open_
        front = [(wide, y, 0), (f, y, t), (g, y, t), (g, y, deep), (-g, y, deep), (-g, y, t), (-f, y, t)]
        return front + [(-x, y, -z) for x, y, z in front]
    for (y0, w0), (y1, w1) in zip(profile, profile[1:]):
        if abs(y1 - groove_top) < 1e-6 and y1 - y0 > 2:  # 홈은 끝의 한 칸 반에서만 좁아진다
            part = (y1 - 1.5 - y0) / (y1 - y0)
            profile = sorted([*profile, (y1 - 1.5, w0 + (w1 - w0) * part)])
            break
    half = [steel, steel, DARK, groove, DARK, steel, steel]
    for (y0, w0), (y1, w1) in zip(profile, profile[1:]):
        open_ = 1 if y1 <= groove_top + 1e-6 else 0
        end = 0.0 if not open_ or abs(y1 - groove_top) < 1e-6 else 1.0
        start = len(mesh.faces)
        mesh.loft([ring(y0, w0, open_), ring(y1, w1, end)], half * 2, caps=(False, False), bright=bright)
        if glow:
            mesh.faces[start:] = [(p, c, glow if c is groove else g, b) for p, c, g, b in mesh.faces[start:]]


def bar(mesh, path, color, bright=0.0):
    """x축을 따라가는 막대. path는 (x, 가운데 높이, 반쪽 높이, 반쪽 두께). 앞뒤로 능선이 있다."""
    mesh.loft([[(x, y - h, -d * 0.45), (x, y, -d), (x, y + h, -d * 0.45), (x, y + h, d * 0.45), (x, y, d), (x, y - h, d * 0.45)]
               for x, y, h, d in path], color, bright=bright)


def wrap(mesh, low, high, wide, turns, color=LEATHER):
    """가죽 끈을 감은 손잡이. 가운데가 조금 굵다."""
    step = (high - low) / turns
    for i in range(turns):
        y = low + i * step
        r = wide * (1 + 0.1 * math.sin(math.pi * (i + 0.5) / turns))
        mesh.lathe([(y, r * 0.88), (y + step * 0.25, r), (y + step * 0.8, r), (y + step, r * 0.88)], color, sides=8, squash=0.78)


# 룬은 짧은 막대로 그린다. 한 글자가 너비 1, 높이 2
RUNES = {"h": [((0, 0), (0, 2)), ((1, 0), (1, 2)), ((0, 1.35), (1, 0.7))], "r": [((0, 0), (0, 2)), ((0, 2), (0.85, 1.5)), ((0.85, 1.5), (0, 1.0)), ((0, 1.0), (0.9, 0))],
         "o": [((0, 0), (1, 1.2)), ((1, 0), (0, 1.2)), ((0, 1.2), (0.5, 2)), ((1, 1.2), (0.5, 2))], "l": [((0.2, 0), (0.2, 2)), ((0.2, 2), (0.95, 1.4))],
         "f": [((0.1, 0), (0.1, 2)), ((0.1, 1.2), (0.9, 1.8)), ((0.1, 0.6), (0.9, 1.2))]}


def runes(mesh, text, x, y, z, size, gap, color=ICE, glow=15, line=0.13):
    """z의 앞면에 아래에서 위로 새긴 글자. 뒷면에는 거울에 비친 것이 생긴다."""
    def write():
        for i, letter in enumerate(text):
            for (ax, ay), (bx, by) in RUNES[letter]:
                a, b = (x + (ax - 0.5) * size, y + i * gap + ay * size), (x + (bx - 0.5) * size, y + i * gap + by * size)
                length = math.dist(a, b)
                sx, sy = (b[1] - a[1]) / length * line / 2, (a[0] - b[0]) / length * line / 2
                mesh.face([(a[0] + sx, a[1] + sy, z), (b[0] + sx, b[1] + sy, z), (b[0] - sx, b[1] - sy, z), (a[0] - sx, a[1] - sy, z)], color, glow, 0.2)
    mesh.mirrored(2, 0, write)


# ==========================================
# 여행자의 검: 일반 등급. 오래 쓴 쇠와 가죽만으로 된 검
# ==========================================

def traveler_sword():
    m = Mesh(7)
    m.lathe([(0.1, 0.7), (0.35, 1.0), (1.15, 1.0), (1.4, 0.6)], IRON, sides=10, squash=0.6)
    wrap(m, 1.4, 5.5, 0.52, 7)
    m.mirrored(0, 0, lambda: bar(m, [(0, 5.95, 0.45, 0.62), (2.0, 5.95, 0.4, 0.48), (2.9, 5.95, 0.46, 0.46)], IRON))
    blade(m, [(6.35, 1.12), (18.0, 0.92), (20.6, 0.78), (22.6, 0.03)], IRON, DARK, 18.0, 0.2, flat=0.55, rim=0.1)
    lay(m, 3.6)
    return m, weapon(3.6, first=0.52, gui=0.92, center=11.3)


# ==========================================
# 스코프눙: 전설 등급. 접쇠 날의 홈에 룬이 희미하게 빛나는 왕의 검
# ==========================================

def skofnung():
    m = Mesh(7)
    # 세 갈래로 나뉜 바이킹 칼자루 끝
    m.mirrored(0, 0, lambda: bar(m, [(0, 1.25, 0.32, 0.72), (1.35, 1.3, 0.3, 0.6), (1.7, 1.4, 0.2, 0.4)], DARK))
    for x, r, low in ((0, 0.72, -0.75), (-0.95, 0.5, -0.05), (0.95, 0.5, -0.05)):
        m.loft([[(x + math.cos(t) * r * k, y, math.sin(t) * 0.62 * k) for t in (math.pi * i / 4 for i in range(8))]
                for y, k in ((1.0, 1.0), (low + 0.4, 0.95), (low, 0.5))], DARK, bright=0.04)
    for x in (-0.48, 0.48):
        m.box((x, 0.55, 0), (0.13, 0.95, 1.12), BRONZE, 0)
    m.box((0, 1.62, 0), (2.5, 0.16, 0.95), BRONZE, 0)

    wrap(m, 1.7, 6.0, 0.56, 8)
    for y in (2.9, 4.55):
        m.lathe([(y, 0.6), (y + 0.08, 0.69), (y + 0.2, 0.69), (y + 0.28, 0.6)], BRONZE, squash=0.8)

    # 날 쪽으로 조금 휘고 끝이 갈고리처럼 뾰족한 코등이
    def arm():
        bar(m, [(0, 6.6, 0.62, 0.85), (1.6, 6.6, 0.5, 0.66), (2.9, 6.8, 0.46, 0.52), (3.8, 7.25, 0.4, 0.4), (4.25, 8.0, 0.05, 0.08)], DARK, 0.04)
        bar(m, [(2.55, 6.73, 0.54, 0.62), (2.75, 6.77, 0.54, 0.6)], BRONZE)
    m.mirrored(0, 0, arm)
    # 날을 물고 있는 마름모
    for points, deep, color in ((((0, 5.75), (1.15, 6.6), (0, 8.7), (-1.15, 6.6)), 0.98, DARK), (((0, 6.0), (0.78, 6.6), (0, 8.0), (-0.78, 6.6)), 1.06, BRONZE),
                                (((0, 6.2), (0.52, 6.62), (0, 7.6), (-0.52, 6.62)), 1.12, BLACK)):
        m.loft([[(x, y, z) for x, y in points] for z in (-deep, deep)], color)

    blade(m, [(7.1, 1.5), (9.0, 1.38), (21.5, 1.14), (25.2, 0.98), (28.6, 0.03)], STEEL, WELD, 21.5, 0.2, flat=0.62, rim=0.14, bright=0.03)
    runes(m, "hrolf", 0, 9.6, 1.38 * 0.2 - 0.14 + 0.015, 0.62, 1.9)  # 홈의 바닥보다 아주 조금 위
    lay(m, 4.0)
    return m, weapon(4.0, first=0.5, third=0.98, gui=0.74, center=14.0)


# ==========================================
# 왕의 투구 (견본): 얼굴이 다 보이는 바이킹 투구. 볼 가리개와 옆과 뒤를 덮는 사슬이 있다
# ==========================================

def head_ring(y, half, corner=1.957, sides=20):
    """머리를 따라가는 네모 단면. corner가 2에 가까울수록 모서리가 뾰족하다. 스킨의 겉머리(반쪽 4.5칸)가 뚫고 나오지 않는 값이 기본이다."""
    ring = []
    for i in range(sides):
        t = 2 * math.pi * (i + 0.5) / sides
        c, s = abs(math.cos(t)), abs(math.sin(t))
        r = half * min(1 / max(c, s), corner / (c + s))
        ring.append((8 + r * math.cos(t), y, 8 + r * math.sin(t)))
    return ring


def king_helmet():
    m = Mesh(5)
    # 스킨의 겉머리(반쪽 4.5칸, 높이 12.5)에 바짝 붙는 얇은 윗부분
    m.loft([head_ring(9.0, 4.7, 1.92), head_ring(12.4, 4.7, 1.92), head_ring(12.95, 4.4, 1.75), head_ring(13.5, 3.7, 1.6), head_ring(13.95, 2.5, 1.5), head_ring(14.2, 1.1, 1.45)], STEEL, bright=-0.06)
    m.loft([head_ring(8.75, 4.76, 1.92), head_ring(9.55, 4.76, 1.92)], DARK)  # 테두리 띠
    for y in (8.7, 9.5):
        m.loft([head_ring(y, 4.81, 1.92), head_ring(y + 0.12, 4.81, 1.92)], BRONZE)

    # 앞에서 뒤로, 옆에서 옆으로 지나가는 낮은 능선
    arc = [(-4.74, 9.6), (-4.74, 11.4), (-4.73, 12.42), (-4.44, 12.99), (-3.73, 13.56), (-2.5, 14.02), (0, 14.3), (2.5, 14.02), (3.73, 13.56), (4.44, 12.99), (4.73, 12.42), (4.74, 11.4), (4.74, 9.6)]

    def strip(half, rise, color, along):
        rings = []
        for a, y in arc:
            oa, oy = a * (1 + rise / 5), y + rise * max(0, (y - 11) / 2.5)
            ia, iy = a * 0.93, 8 + (y - 8) * 0.95
            quad = [(-half, ia, iy), (-half, oa, oy), (half, oa, oy), (half, ia, iy)]
            rings.append([(8 + s, h, 8 + d) if along else (8 + d, h, 8 + s) for s, d, h in quad])
        m.loft(rings, color)
    strip(0.6, 0.03, DARK, False)
    strip(0.6, 0.06, DARK, True)
    strip(0.22, 0.2, BRONZE, True)
    for i in (1, 3, 9, 11):  # 능선의 징
        for s in (-0.41, 0.41):
            m.box((8 + arc[i][0] * 1.01, arc[i][1], 8 + s), (0.2, 0.24, 0.2), BRONZE, 0, bright=0.1)

    # 얼굴은 가리지 않는다(사용자 결정). 눈은 높이 7~8이고 얼굴의 너비는 가운데에서 4칸까지다
    def side():
        # 이마 띠의 앞을 두르는 청동 장식
        brow = [(0, 8.8, 0.32), (1.6, 9.05, 0.26), (3.2, 9.15, 0.22), (4.78, 9.12, 0.16)]
        m.loft([[(8 + x, y - h, 3.2), (8 + x, y, 3.08), (8 + x, y + h, 3.2), (8 + x, y, 3.4)] for x, y, h in brow], BRONZE)
        # 경첩으로 매단 볼 가리개. (앞뒤, 높이)
        cheek = [(3.35, 8.9), (6.7, 8.9), (6.4, 6.4), (5.2, 4.4), (4.0, 4.1), (3.45, 5.2), (3.9, 6.7)]
        inner = [(3.75, 8.7), (6.3, 8.7), (6.05, 6.5), (5.05, 4.8), (4.2, 4.55), (3.85, 5.3), (4.3, 6.7)]
        for points, near, far, color in ((cheek, 4.53, 4.7, BRONZE), (inner, 4.6, 4.74, DARK)):
            m.loft([[(8 + x, y, z) for z, y in points] for x in (near, far)], color)
        for z, y in ((4.5, 8.3), (5.7, 8.3), (4.75, 5.2)):
            m.box((8 + 4.75, y, z), (0.12, 0.24, 0.24), BRONZE, 0, bright=0.1)
        # 귀 뒤와 뒤통수를 덮는 판
        m.loft([[(8 + x, y, 8 + z) for x, z in ((4.53, -1.4), (4.66, -1.4), (4.66, 4.55), (4.55, 4.66), (0, 4.66), (0, 4.53), (4.53, 4.53))] for y in (6.4, 8.9)], DARK)
    m.mirrored(0, 8, side)
    # 두 눈 사이까지만 내려오는 짧은 콧등
    m.loft([[(8 - w, y, 3.35), (8, y, 3.35 - d), (8 + w, y, 3.35), (8, y, 3.48)] for y, w, d in ((9.0, 0.42, 0.3), (7.9, 0.28, 0.28), (7.2, 0.05, 0.1))], BRONZE)

    # 아래로 퍼지는 사슬 목가리개. 얼굴 앞은 비우고, 안쪽에서도 보이게 뒤집은 면을 함께 둔다
    def both(points):
        if sum(z for _, _, z in points) / len(points) < 5.2:
            return
        m.face(points, MAIL)
        m.face([(8 + (x - 8) * 0.985, y, 8 + (z - 8) * 0.985) for x, y, z in points][::-1], BLACK)
    rings = [head_ring(6.6, 4.62), head_ring(4.6, 4.66), head_ring(3.3, 4.85)]
    for high, low in zip(rings, rings[1:]):
        for i in range(20):
            j = (i + 1) % 20
            both([low[j], low[i], high[i], high[j]])
    for i in range(20):  # 끝이 들쭉날쭉하다
        (x, y, z), (nx, _, nz) = rings[2][i], rings[2][(i + 1) % 20]
        both([(nx, y, nz), ((x + nx) / 2, y - 0.7, (z + nz) / 2), (x, y, z)])

    display = {"head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.6] * 3},
               "gui": {"rotation": [14, 215, 0], "translation": [0, -0.6, 0], "scale": [0.98] * 3},
               "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5] * 3},
               "fixed": {"rotation": [0, 0, 0], "translation": [0, -1, 0], "scale": [0.9] * 3},
               **hands(([0, 45, 0], [0, 0, 0], 0.4), ([75, 45, 0], [0, 2.5, 0], 0.4))}
    return m, display


# 이름마다 만드는 함수와 그림의 크기
BUILDS = {"traveler_sword": (traveler_sword, 512), "skofnung": (skofnung, 512), "king_helmet": (king_helmet, 1024)}


def main():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[1:] or BUILDS:
        build, size = BUILDS[name]
        mesh, display = build()
        model, atlas = mesh.build(f"rpghud:item/equipment/{name}_3d", display, size)
        save(MODELS / f"{name}_3d.json", model)
        atlas.save(TEXTURES / f"{name}_3d.png")
        print(name, "면", len(mesh.faces))
    # 투구는 머리에 쓰는 모양까지 바꿔야 해서 item_model로 고른다
    save(ASSETS / "rpghud/items/king_helmet.json", {"model": equipment.model("rpghud:item/equipment/king_helmet_3d")})
    equipment.item_files()


if __name__ == "__main__":
    main()
