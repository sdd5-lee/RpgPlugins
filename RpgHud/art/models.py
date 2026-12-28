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
    blade(m, [(6.35, 1.12), (18.0, 0.92), (20.6, 0.78), (22.6, 0.03)], IRON, DARK, 18.0, 0.3, flat=0.55, rim=0.1)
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

    blade(m, [(7.1, 1.5), (9.0, 1.38), (21.5, 1.14), (25.2, 0.98), (28.6, 0.03)], STEEL, WELD, 21.5, 0.3, flat=0.62, rim=0.14, bright=0.03)
    runes(m, "hrolf", 0, 9.6, 1.38 * 0.3 - 0.14 + 0.015, 0.62, 1.9)  # 홈의 바닥보다 아주 조금 위
    lay(m, 4.0)
    return m, weapon(4.0, first=0.5, third=0.98, gui=0.74, center=14.0)


# ==========================================
# 왕의 투구 (견본): 눈만 보이는 북유럽 안경 투구와 사슬 목가리개
# ==========================================

def round_ring(y, half, power, sides=20):
    """둥근 네모 단면. power가 클수록 네모에 가깝다."""
    ring = []
    for i in range(sides):
        t = 2 * math.pi * (i + 0.5) / sides
        c, s = math.cos(t), math.sin(t)
        r = half / (abs(c) ** power + abs(s) ** power) ** (1 / power)
        ring.append((8 + r * c, y, 8 + r * s))
    return ring


def king_helmet():
    m = Mesh(5)
    # 머리(반쪽 4.5칸)를 덮는 둥근 윗부분
    m.loft([round_ring(9.0, 5.0, 7), round_ring(11.6, 4.98, 7), round_ring(12.7, 4.75, 5.5), round_ring(13.8, 3.9, 3.6), round_ring(14.5, 2.6, 2.6),
            round_ring(14.85, 1.1, 2)], STEEL, bright=-0.06)
    m.loft([round_ring(8.75, 5.2, 7), round_ring(9.75, 5.2, 7)], DARK)  # 테두리 띠
    for y in (8.7, 9.68):
        m.loft([round_ring(y, 5.28, 7), round_ring(y + 0.16, 5.28, 7)], BRONZE)

    # 앞에서 뒤로, 옆에서 옆으로 지나가는 낮은 능선
    arc = [(-5.05, 9.8), (-5.0, 11.7), (-4.75, 12.8), (-3.8, 14.0), (-2.4, 14.75), (0, 15.05), (2.4, 14.75), (3.8, 14.0), (4.75, 12.8), (5.0, 11.7), (5.05, 9.8)]

    def strip(half, rise, color, along):
        rings = []
        for a, y in arc:
            oa, oy = a * (1 + rise / 5), y + rise * max(0, (y - 11) / 4)
            ia, iy = a * 0.93, 8 + (y - 8) * 0.95
            quad = [(-half, ia, iy), (-half, oa, oy), (half, oa, oy), (half, ia, iy)]
            rings.append([(8 + s, h, 8 + d) if along else (8 + d, h, 8 + s) for s, d, h in quad])
        m.loft(rings, color)
    strip(0.75, 0.2, DARK, False)
    strip(0.75, 0.24, DARK, True)
    strip(0.28, 0.6, BRONZE, True)
    for i in (1, 3, 7, 9):  # 능선의 징
        for s in (-0.52, 0.52):
            m.box((8 + arc[i][0] * 1.05, arc[i][1] + 0.18 * max(0, (arc[i][1] - 11) / 4), 8 + s), (0.3, 0.3, 0.26), BRONZE, 0, bright=0.1)

    # 눈 구멍만 남긴 얼굴 판. 눈은 높이 7~8, 가운데에서 1~3칸에 있다
    def half_face():
        for points in ([(0, 9.0), (0, 7.8), (0.7, 7.85), (2.2, 8.1), (3.5, 7.95), (4.95, 7.9), (4.95, 9.0)],
                       [(3.45, 8.0), (3.55, 7.1), (4.95, 6.2), (4.95, 8.0)],
                       [(0.5, 7.0), (2.2, 6.75), (3.55, 7.1), (4.95, 6.2), (4.6, 4.9), (2.4, 4.4), (0.6, 5.0)]):
            m.loft([[(8 + x, y, z) for x, y in points] for z in (2.55, 3.2)], DARK)
        # 눈 구멍 안은 어둡다. 유저마다 다른 눈이 비치면 우스워 보인다
        m.face([(8 + x, y, 3.25) for x, y in ((0, 6.4), (0, 8.4), (3.9, 8.4), (3.9, 6.4))], BLACK)
        # 눈 위를 덮는 청동 눈썹
        brow = [(0.3, 8.2, 0.26), (1.3, 8.5, 0.32), (2.7, 8.65, 0.32), (4.0, 8.35, 0.26), (4.95, 7.7, 0.12)]
        m.loft([[(8 + x, y - h, 2.45), (8 + x, y, 2.05), (8 + x, y + h, 2.45), (8 + x, y, 2.9)] for x, y, h in brow], BRONZE)
        # 눈 구멍 아래의 얇은 테두리
        m.loft([[(8 + x, y - 0.13, 2.4), (8 + x, y + 0.13, 2.4), (8 + x, y + 0.13, 2.7), (8 + x, y - 0.13, 2.7)]
                for x, y in ((0.5, 6.98), (2.2, 6.73), (3.6, 7.1), (4.4, 6.6))], BRONZE)
        # 옆을 감싸는 볼 판
        m.loft([[(8 + x, y, 8 + z) for x, z in ((4.62, -5.2), (5.06, -4.8), (5.06, 3.6), (4.62, 3.6))] for y in (6.2, 8.9)], DARK)
        m.loft([[(8 + x, y, 8 + z) for x, z in ((0, 4.6), (4.6, 4.6), (5.06, 3.6), (5.06, 4.5), (4.5, 5.06), (0, 5.06))] for y in (6.2, 8.9)], DARK)
        m.loft([[(8 + x, y, 8 + z) for x, z in ((5.0, -2.0), (5.25, -1.9), (5.25, 1.2), (5.0, 1.3))] for y in (6.5, 8.6)], STEEL, bright=-0.08)
        for y in (6.9, 8.2):
            m.box((8 + 5.28, y, 8 - 0.35), (0.25, 0.32, 0.32), BRONZE, 0, bright=0.1)
    m.mirrored(0, 8, half_face)
    m.loft([[(8 - w, y, 2.75), (8, y, 2.75 - d), (8 + w, y, 2.75)] for y, w, d in ((9.1, 0.5, 0.75), (7.6, 0.5, 0.85), (6.2, 0.72, 1.0), (5.3, 0.45, 0.6))], BRONZE)  # 콧등

    # 아래로 퍼지는 사슬 목가리개. 안쪽에서도 보이게 뒤집은 면을 함께 둔다
    def both(points):
        m.face(points, MAIL)
        m.face([(8 + (x - 8) * 0.985, y, 8 + (z - 8) * 0.985) for x, y, z in points][::-1], BLACK)
    rings = [round_ring(6.6, 4.95, 7), round_ring(4.6, 5.1, 6), round_ring(3.2, 5.45, 5)]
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
