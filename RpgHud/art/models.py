"""3D 장비 모델. 실행: python3 RpgHud/art/models.py [이름 ...]

모양은 아래 함수에 숫자로 적는다. 무기는 손잡이가 아래, 날이 위로 가게 세워서 만들고 마지막에 바닐라처럼 45도로 눕힌다.
투구는 머리를 가운데(8, 8, 8)에 둔 8칸짜리 상자로 보고 만들며, 얼굴은 z가 작은 쪽이다.
"""
import math
import sys
from pathlib import Path

import equipment
from mesh import BLACK, BLUE, DARK, GOLD, IRON, IVORY, LEATHER, STEEL, Mesh, save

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


def weapon(grip, first=0.68, gui=0.7, center=9.0):
    """grip: 세워 놓았을 때 손으로 쥐는 높이. first: 내 시점에서의 크기. 긴 무기는 줄여야 화면 밖으로 나가지 않는다. center: 가방 그림의 가운데에 둘 높이."""
    display = hands(([0, -90, 25], [1.13, 3.2, 1.13], first), ([0, -90, 55], [0, 4, 0.5], 0.85))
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
    """x축을 따라가는 막대. path는 (x, 가운데 높이, 반쪽 높이, 반쪽 두께)."""
    mesh.loft([[(x, y - h, -d * 0.55), (x, y - h * 0.45, -d), (x, y + h * 0.45, -d), (x, y + h, -d * 0.55),
                (x, y + h, d * 0.55), (x, y + h * 0.45, d), (x, y - h * 0.45, d), (x, y - h, d * 0.55)] for x, y, h, d in path], color, bright=bright)


# ==========================================
# 여행자의 검: 일반 등급. 쇠와 가죽만 쓴 평범한 검
# ==========================================

def traveler_sword():
    m = Mesh(6)
    m.lathe([(0, 0.55), (0.45, 1.15), (1.35, 1.15), (1.8, 0.6)], IRON, squash=0.8)
    for i in range(5):  # 가죽 끈을 감은 손잡이
        y = 1.8 + i * 0.86
        m.lathe([(y, 0.56), (y + 0.2, 0.74), (y + 0.66, 0.74), (y + 0.86, 0.56)], LEATHER, squash=0.85)
    m.mirrored(0, 0, lambda: bar(m, [(0, 6.6, 0.55, 0.85), (2.2, 6.6, 0.5, 0.62), (3.3, 6.75, 0.62, 0.7), (3.7, 6.8, 0.4, 0.45)], IRON))
    m.box((0, 6.6, 0), (1.7, 1.5, 2.0), IRON, 0.3)
    blade(m, [(7.1, 1.32), (15.2, 1.18), (17.2, 1.1), (20.6, 0.03)], IRON, DARK, 15.2, 0.38, flat=0.5, rim=0.12, bright=0.08)
    lay(m, 4)
    return m, weapon(4, first=0.56, gui=0.66, center=10.3)


# ==========================================
# 스코프눙: 전설 등급. 곰 머리 장식과 빛나는 푸른 홈
# ==========================================

def skofnung():
    m = Mesh(5)
    m.lathe([(-0.4, 0.7), (0.5, 1.55), (1.5, 1.55), (2.3, 0.8)], GOLD, squash=0.9)
    for y0, wide, color in ((2.2, 0.72, DARK), (3.0, 1.0, GOLD), (3.5, 0.72, DARK), (4.3, 1.0, GOLD), (4.8, 0.72, DARK), (5.6, 1.0, GOLD), (6.1, 0.78, DARK)):
        m.lathe([(y0, wide * 0.86), (y0 + 0.12, wide), (y0 + 0.6, wide), (y0 + 0.8, wide * 0.86)], color, squash=0.9)

    def arm():  # 발톱처럼 위로 휘는 날개
        bar(m, [(0.6, 7.7, 0.75, 0.95), (2.4, 7.6, 0.72, 0.8), (3.6, 7.8, 0.95, 0.75), (4.7, 8.5, 1.0, 0.6), (5.3, 9.5, 0.7, 0.4), (5.5, 10.6, 0.05, 0.05)], GOLD)
        m.loft([[(3.7, 7.2, -0.45), (4.9, 7.4, -0.4), (4.9, 7.4, 0.4), (3.7, 7.2, 0.45)],
                [(4.6, 5.9, -0.05), (4.9, 6.0, -0.05), (4.9, 6.0, 0.05), (4.6, 5.9, 0.05)]], GOLD)
    m.mirrored(0, 0, arm)

    m.box((0, 7.9, 0), (4.6, 4.0, 3.0), GOLD, 0.9)  # 곰의 머리

    def face():
        m.box((0, 7.15, 1.75), (2.3, 1.9, 1.5), GOLD, 0.45, bright=0.1)  # 주둥이
        m.box((0, 7.75, 2.5), (1.15, 0.65, 0.5), BLACK, 0.18)  # 코
        m.box((0, 6.85, 2.42), (0.2, 0.9, 0.25), BLACK, 0.02)
        for side in (1, -1):
            m.box((side * 1.15, 8.45, 1.5), (0.72, 0.6, 0.4), BLUE, 0.12, glow=12)  # 눈
            m.box((side * 1.2, 9.05, 1.45), (1.5, 0.45, 0.6), GOLD, 0.15, turn=(0, 0, side * 16), bright=0.12)  # 눈썹
    m.mirrored(2, 0, face)
    for side in (1, -1):
        m.box((side * 1.95, 9.95, 0), (1.5, 1.4, 1.5), GOLD, 0.45)
        m.mirrored(2, 0, lambda: m.box((side * 1.95, 9.95, 0.75), (0.75, 0.7, 0.2), LEATHER, 0.08))

    m.lathe([(9.6, 1.9), (10.5, 1.9), (10.9, 1.5)], DARK, squash=0.55)
    blade(m, [(9.8, 2.1), (12.0, 1.9), (19.8, 2.2), (21.8, 2.6), (22.6, 2.5), (27.6, 0.04)],
          STEEL, BLUE, 19.8, 0.32, flat=0.56, glow=15, rim=0.22, bright=0.16)
    lay(m, 4.4)
    return m, weapon(4.4, first=0.46, gui=0.5, center=13.6)


# ==========================================
# 곰 투구 (견본): 뿔과 안경 모양 눈 가리개
# ==========================================

def ring_square(y, half, cut, front=None):
    """모서리를 깎은 네모 단면. front가 있으면 앞쪽(z가 작은 쪽)만 그 길이로 한다."""
    f = half if front is None else front
    return [(8 + x, y, 8 + z) for x, z in ((half, half - cut), (half - cut, half), (cut - half, half), (-half, half - cut),
                                           (-half, cut - f), (cut - half, -f), (half - cut, -f), (half, cut - f))]


def bear_helmet():
    m = Mesh(4)
    # 둥근 윗부분. 머리(반쪽 4.5칸)를 덮어야 하므로 그보다 조금 크다
    m.loft([ring_square(9.6, 5.05, 1.0), ring_square(12.4, 5.0, 1.1), ring_square(13.7, 4.2, 1.3), ring_square(14.5, 2.6, 1.0)], STEEL)

    def u_ring(y, grow=0.0):  # 얼굴이 열린 옆과 뒤
        o, i = 5.05 + grow, 4.55
        return [(8 + x, y, 8 + z) for x, z in ((o, -3.2), (o, o - 1), (o - 1, o), (1 - o, o), (-o, o - 1), (-o, -3.2),
                                               (-i, -3.2), (-i, i), (i, i), (i, -3.2))]
    m.loft([u_ring(5.2, 0.25), u_ring(9.6)], STEEL)
    m.loft([u_ring(4.7, 0.5), u_ring(5.5, 0.45)], GOLD)  # 아래 테두리

    m.loft([ring_square(9.3, 5.3, 1.0), ring_square(10.7, 5.3, 1.0)], GOLD)  # 이마의 띠
    m.loft([ring_square(9.65, 5.42, 1.0), ring_square(10.35, 5.42, 1.0)], DARK)
    for side in (1, -1):  # 띠의 징
        for z in (-2.6, 0, 2.6):
            m.box((8 + side * 5.42, 10, 8 + z), (0.5, 0.75, 0.75), GOLD, 0.22, bright=0.15)
        for z in (8 - 5.42, 8 + 5.42):
            m.box((8 + side * 2.7, 10, z), (0.75, 0.75, 0.5), GOLD, 0.22, bright=0.15)
        # 안경 모양의 눈 가리개: 눈을 둘러싼 네 막대
        x = 8 + side * 2.15
        m.box((x, 9.15, 2.75), (3.7, 0.8, 0.8), GOLD, 0.25)
        m.box((x, 6.35, 2.75), (3.3, 0.7, 0.75), GOLD, 0.25)
        m.box((x + side * 1.75, 7.7, 2.8), (0.75, 2.9, 0.8), GOLD, 0.25)
        # 볼을 덮는 판
        cheek = [(3.9, 9.4), (5.35, 9.4), (5.35, 5.0), (4.7, 3.3), (3.7, 3.9), (3.4, 5.6)]
        m.loft([[(8 + side * x, y, z) for x, y in cheek] for z in (2.45, 3.3)], STEEL, bright=0.04)
        m.box((8 + side * 4.5, 5.0, 2.45), (0.7, 0.7, 0.5), GOLD, 0.2, bright=0.15)
    m.box((8, 7.4, 2.5), (1.15, 4.2, 1.0), GOLD, 0.35, bright=0.05)  # 콧등
    m.box((8, 5.2, 2.55), (1.7, 0.9, 1.0), GOLD, 0.35)

    # 앞에서 뒤로 넘어가는 금색 능선
    ridge = [(2.55, 10.2), (2.75, 12.6), (3.9, 14.1), (5.6, 15.2), (8, 15.5), (10.4, 15.2), (12.1, 14.1), (13.2, 12.6), (13.35, 10.2)]
    inner = [(3.4, 10.2), (3.5, 12.2), (4.4, 13.4), (5.9, 14.2), (8, 14.4), (10.1, 14.2), (11.6, 13.4), (12.5, 12.2), (12.6, 10.2)]
    m.loft([[(8 - 0.65, iy, iz), (8 - 0.45, oy, oz), (8 + 0.45, oy, oz), (8 + 0.65, iy, iz)] for (oz, oy), (iz, iy) in zip(ridge, inner)], GOLD)

    # 이마의 곰 얼굴과 푸른 돌
    m.box((8, 11.5, 2.5), (3.0, 2.5, 1.5), GOLD, 0.6)
    m.box((8, 10.95, 1.65), (1.5, 1.2, 1.1), GOLD, 0.35, bright=0.1)
    m.box((8, 11.3, 1.1), (0.8, 0.45, 0.35), BLACK, 0.12)
    for side in (1, -1):
        m.box((8 + side * 0.85, 11.9, 1.75), (0.5, 0.42, 0.3), BLUE, 0.1, glow=12)
        m.box((8 + side * 1.35, 12.9, 2.6), (1.0, 0.95, 0.9), GOLD, 0.3)

    # 뿔. 옆으로 나와 위로 휜다
    def horn():
        rings = []
        for px, py, pz, r, lean in ((12.6, 11.6, 7.6, 1.55, 0), (14.4, 11.9, 7.5, 1.45, 18), (16.2, 13.0, 7.2, 1.25, 42),
                                    (17.3, 14.9, 6.8, 0.95, 66), (17.6, 17.0, 6.2, 0.6, 84), (17.2, 19.2, 5.5, 0.04, 96)):
            a = math.radians(lean)
            rings.append([(px - math.sin(a) * r * math.cos(t), py + math.cos(a) * r * math.cos(t), pz + r * math.sin(t))
                          for t in (2 * math.pi * i / 7 for i in range(7))])
        m.loft(rings, IVORY)
        for x, y, r in ((12.9, 11.6, 1.95), (13.9, 11.75, 1.75)):
            m.loft([[(x + dx, y + r * math.cos(t), 7.55 + r * math.sin(t)) for t in (2 * math.pi * i / 8 for i in range(8))] for dx in (0, 0.55)], GOLD)
    m.mirrored(0, 8, horn)

    display = {"head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.6] * 3},
               "gui": {"rotation": [18, 212, 0], "translation": [0, -1.6, 0], "scale": [0.72] * 3},
               "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5] * 3},
               "fixed": {"rotation": [0, 0, 0], "translation": [0, -1, 0], "scale": [0.9] * 3},
               **hands(([0, 45, 0], [0, 0, 0], 0.4), ([75, 45, 0], [0, 2.5, 0], 0.4))}
    return m, display


# 이름마다 만드는 함수와 그림의 크기
BUILDS = {"traveler_sword": (traveler_sword, 256), "skofnung": (skofnung, 512), "bear_helmet": (bear_helmet, 512)}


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
    save(ASSETS / "rpghud/items/bear_helmet.json", {"model": equipment.model("rpghud:item/equipment/bear_helmet_3d")})
    equipment.item_files()


if __name__ == "__main__":
    main()
