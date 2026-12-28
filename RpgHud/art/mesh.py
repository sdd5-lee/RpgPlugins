"""3D 장비 모델을 만드는 도구. 평평한 다각형을 모아 마인크래프트 모델(json)과 그림 한 장으로 바꾼다.

마인크래프트 모델은 네모난 상자만 쓸 수 있지만, 상자를 어느 각도로든 돌릴 수 있다(26.3에서 확인).
그래서 다각형마다 두께가 없는 네모 한 장을 그 자리에 돌려 놓고, 다각형 바깥은 그림에서 투명하게 지운다.
"""
import json
import math
import random

import numpy as np
from PIL import Image, ImageDraw

# 색은 어두운 쪽에서 밝은 쪽으로 네 단계
STEEL = ((62, 66, 84), (118, 124, 144), (184, 190, 206), (244, 247, 252))
IRON = ((58, 60, 67), (106, 110, 118), (158, 162, 170), (214, 218, 224))
DARK = ((34, 34, 42), (54, 55, 66), (80, 82, 96), (116, 119, 134))
GOLD = ((134, 78, 20), (206, 136, 34), (246, 190, 62), (255, 232, 140))
LEATHER = ((58, 34, 22), (96, 58, 36), (134, 84, 52), (172, 116, 76))
IVORY = ((128, 106, 84), (186, 166, 136), (226, 212, 184), (252, 246, 228))
BLUE = ((10, 84, 190), (20, 132, 236), (60, 178, 255), (176, 232, 255))
BLACK = ((14, 12, 14), (24, 21, 24), (38, 34, 38), (70, 64, 70))

SLANTED = 2.5
GROW = 0.03
LIGHT = np.array([-0.42, 0.72, 0.55])
LIGHT = LIGHT / np.linalg.norm(LIGHT)


def ramp(colors, value):
    value = min(0.999, max(0.0, value)) * 3
    low, part = colors[int(value)], value - int(value)
    high = colors[min(3, int(value) + 1)]
    return tuple(low[i] + (high[i] - low[i]) * part for i in range(3))


class Mesh:
    def __init__(self, density):
        """density: 모델의 한 칸(16분의 1블록)에 넣을 그림의 점 수"""
        self.density = density
        self.faces = []  # (꼭짓점, 색, 빛나는 정도, 밝기 더하기)

    # ---- 모양 ----

    def face(self, points, color, glow=0, bright=0.0):
        """바깥에서 볼 때 시계 반대 방향으로 적은 평평한 다각형. 네 점이 한 평면에 없으면 삼각형 둘로 나눈다."""
        kept = []
        for p in map(lambda q: np.array(q, float), points):
            if not kept or np.linalg.norm(p - kept[-1]) > 1e-4:
                kept.append(p)
        if len(kept) > 1 and np.linalg.norm(kept[0] - kept[-1]) < 1e-4:
            kept.pop()
        if len(kept) < 3:
            return
        n = normal(kept)
        if len(kept) == 4 and max(abs(np.dot(p - kept[0], n)) for p in kept) > 0.02:
            self.face([kept[0], kept[1], kept[2]], color, glow, bright)
            self.face([kept[0], kept[2], kept[3]], color, glow, bright)
            return
        self.faces.append((kept, color, glow, bright))

    def loft(self, rings, color, caps=(True, True), glow=0, bright=0.0):
        """점의 수가 같은 단면들을 차례로 잇는다. color는 색 하나이거나 단면의 변마다의 색. 단면의 방향은 스스로 맞춘다."""
        rings = [[np.array(p, float) for p in ring] for ring in rings]
        ahead = np.mean(rings[-1], axis=0) - np.mean(rings[0], axis=0)
        widest = max(rings, key=lambda r: np.linalg.norm(area(r)))
        flip = np.dot(area(widest), ahead) < 0
        count = len(rings[0])
        colors = color if isinstance(color, list) else [color] * count
        for low, high in zip(rings, rings[1:]):
            for i in range(count):
                j = (i + 1) % count
                shape = [low[i], low[j], high[j], high[i]]
                self.face(shape[::-1] if flip else shape, colors[i], glow, bright)
        first = colors[0]
        if caps[0]:
            self.face(rings[0] if flip else rings[0][::-1], first, glow, bright)
        if caps[1]:
            self.face(rings[-1][::-1] if flip else rings[-1], first, glow, bright)

    def box(self, center, size, color, bevel=0.3, glow=0, turn=(0, 0, 0), bright=0.0):
        """모서리를 깎은 상자. 아주 작은 상자는 깎아도 보이지 않으므로 그대로 둔다."""
        half = np.array(size, float) / 2
        bevel = 0.0 if min(half) < 0.24 else min(bevel, *(half * 0.8))
        matrix, center = rotation(turn), np.array(center, float)
        at = lambda *p: matrix @ np.array(p) + center
        inner = half - bevel
        for axis in range(3):
            a, b = (axis + 1) % 3, (axis + 2) % 3
            for sign in (1, -1):
                def point(u, v, w=half[axis]):
                    p = [0.0] * 3
                    p[axis], p[a], p[b] = sign * w, u, v
                    return at(*p)
                quad = [point(-inner[a], -inner[b]), point(inner[a], -inner[b]), point(inner[a], inner[b]), point(-inner[a], inner[b])]
                self.face(quad if sign > 0 else quad[::-1], color, glow, bright)
        if bevel < 0.02:
            return
        middle = center
        for axis in range(3):  # 모서리 12개
            a, b = (axis + 1) % 3, (axis + 2) % 3
            for sa in (1, -1):
                for sb in (1, -1):
                    ring = []
                    for along, da, db in ((-inner[axis], half[a], inner[b]), (inner[axis], half[a], inner[b]),
                                          (inner[axis], inner[a], half[b]), (-inner[axis], inner[a], half[b])):
                        p = [0.0] * 3
                        p[axis], p[a], p[b] = along, sa * da, sb * db
                        ring.append(at(*p))
                    self.outward(ring, middle, color, glow, bright + 0.08)
        for sx in (1, -1):  # 꼭짓점 8개
            for sy in (1, -1):
                for sz in (1, -1):
                    s = np.array([sx, sy, sz])
                    self.outward([at(*(s * np.array([half[0], inner[1], inner[2]]))), at(*(s * np.array([inner[0], half[1], inner[2]]))),
                                  at(*(s * np.array([inner[0], inner[1], half[2]])))], middle, color, glow, bright + 0.08)

    def outward(self, points, middle, color, glow=0, bright=0.0):
        if np.dot(normal(points), np.mean(points, axis=0) - middle) < 0:
            points = points[::-1]
        self.face(points, color, glow, bright)

    def lathe(self, profile, color, sides=8, center=(0, 0), squash=1.0):
        """세로축을 도는 모양. profile은 (높이, 반지름)."""
        rings = [[(center[0] + r * math.cos(t), y, center[1] + r * squash * math.sin(t))
                  for t in (2 * math.pi * (i + 0.5) / sides for i in range(sides))] for y, r in profile]
        self.loft(rings, color)

    def mirrored(self, axis, middle, build):
        """build가 만든 것을 거울에 비춘 것까지 두 벌 넣는다."""
        start = len(self.faces)
        build()
        for points, color, glow, bright in self.faces[start:]:
            copy = [p.copy() for p in points]
            for p in copy:
                p[axis] = 2 * middle - p[axis]
            self.faces.append((copy[::-1], color, glow, bright))

    def move(self, turn=(0, 0, 0), shift=(0, 0, 0), scale=1.0):
        matrix, shift = rotation(turn) * scale, np.array(shift, float)
        self.shade()
        self.faces = [([matrix @ p + shift for p in points], color, glow, bright) for points, color, glow, bright in self.faces]

    # ---- 그림 ----

    def shade(self):
        """눕히기 전에 밝기를 정한다. 앞뒤가 같게 보이도록 앞뒤 방향은 크기만 쓴다."""
        done = []
        for points, color, glow, bright in self.faces:
            if isinstance(bright, tuple):
                done.append((points, color, glow, bright))
                continue
            n = normal(points)
            value = 0.3 + 0.44 * float(np.dot([n[0], n[1], abs(n[2])], LIGHT)) + 0.1 * abs(n[2]) + bright
            done.append((points, color, glow, (value,)))
        self.faces = done

    def build(self, texture, display, size=512, seed=1):
        """모델과 그림. 그림이 size에 다 들어가지 않으면 오류."""
        self.shade()
        rng = random.Random(seed)
        tiles, elements, known = [], [], {}
        for points, color, glow, (value,) in self.faces:
            n = normal(points)
            edges = [(np.linalg.norm(q - p), i) for i, (p, q) in enumerate(zip(points, points[1:] + points[:1]))]
            longest = max(edges)[1]
            u = points[(longest + 1) % len(points)] - points[longest]
            u = u / np.linalg.norm(u)
            v = np.cross(n, u)
            flat = [(float(np.dot(p, u)), float(np.dot(p, v))) for p in points]
            # 옆 다각형과 만나는 곳에 틈이 보이지 않도록 아주 조금 크게 둔다
            left, right = min(p[0] for p in flat) - GROW, max(p[0] for p in flat) + GROW
            low, high = min(p[1] for p in flat) - GROW, max(p[1] for p in flat) + GROW
            # 비스듬하게 잘리는 다각형은 그림을 더 촘촘하게 해야 잘린 변이 계단처럼 보이지 않는다
            square = len(flat) == 4 and all(min(abs(x - left), abs(x - right)) < GROW + 0.02 and min(abs(y - low), abs(y - high)) < GROW + 0.02 for x, y in flat)
            fine = 1 if square else SLANTED
            density = self.density * fine
            wide, tall = max(1, math.ceil((right - left) * density - 0.01)), max(1, math.ceil((high - low) * density - 0.01))
            shape = [((x - left) / (right - left) * wide, (high - y) / (high - low) * tall) for x, y in flat]
            # 모양과 밝기가 같은 다각형은 그림 하나를 함께 쓴다
            key = (tuple((round(x), round(y)) for x, y in shape), wide, tall, color, round(value, 2), round(v[1], 1), round(u[1], 1))
            if key not in known:
                known[key] = len(tiles)
                tiles.append(paint(shape, wide, tall, color, value, rng, v[1], u[1], fine))
            center = u * (left + right) / 2 + v * (low + high) / 2 + n * float(np.dot(points[0], n))
            elements.append((center, right - left, high - low, euler(np.column_stack([u, v, n])), glow, known[key]))
        atlas, spots = pack(tiles, size)
        out = []
        for center, wide, tall, angles, glow, index in elements:
            (x, y), tile = spots[index], tiles[index]
            c = [round(float(value), 4) for value in center]
            uv = [round(value * 16 / size, 5) for value in (x, y, x + tile.width, y + tile.height)]
            element = {"from": [round(c[0] - wide / 2, 4), round(c[1] - tall / 2, 4), c[2]], "to": [round(c[0] + wide / 2, 4), round(c[1] + tall / 2, 4), c[2]],
                       "rotation": {"origin": c, "x": angles[0], "y": angles[1], "z": angles[2]},
                       "faces": {"south": {"uv": uv, "texture": "#0"}}}
            if glow:
                element["light_emission"] = glow
                element["shade_direction_override"] = "up"  # 옆면이라고 어둡게 그리지 않는다
            out.append(element)
        model = {"textures": {"0": texture, "particle": texture}, "gui_light": "front", "elements": out, "display": display}
        return model, atlas


def area(points):
    total = np.zeros(3)
    for p, q in zip(points, points[1:] + points[:1]):
        total += np.cross(p, q)
    return total


def normal(points):
    n = area(list(points))
    # 원점에서 먼 다각형도 정확하도록 첫 점을 기준으로 다시 잰다
    n = area([p - points[0] for p in points])
    return n / (np.linalg.norm(n) or 1)


def rotation(turn):
    x, y, z = (math.radians(a) for a in turn)
    rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return rz @ ry @ rx


def euler(m):
    """rotation과 같은 순서(x, y, z)의 각도. 마인크래프트의 rotationZYX와 같다."""
    y = math.asin(max(-1.0, min(1.0, -m[2][0])))
    if abs(m[2][0]) < 0.99999:
        x, z = math.atan2(m[2][1], m[2][2]), math.atan2(m[1][0], m[0][0])
    else:
        x, z = 0.0, math.atan2(-m[0][1], m[1][1])
        if y < 0:
            z = math.atan2(-m[0][1], m[1][1])
    return [round(math.degrees(a), 4) for a in (x, y, z)]


def paint(shape, wide, tall, color, value, rng, up_v, up_u, fine):
    """다각형 한 장. 위쪽 모서리는 밝게, 아래쪽은 어둡게 해서 조각한 느낌을 낸다."""
    scale = 4 if fine == 1 else 2
    base = Image.new("RGB", (wide, tall))
    pixels = base.load()
    for y in range(tall):
        for x in range(wide):
            slope = ((0.5 - (y + 0.5) / tall) * up_v + ((x + 0.5) / wide - 0.5) * up_u) * 0.16
            pixels[x, y] = tuple(round(c) for c in ramp(color, value + slope + rng.uniform(-0.018, 0.018)))
    big = [(x * scale, y * scale) for x, y in shape]
    lines = Image.new("L", (wide * scale, tall * scale), 128)
    pen = ImageDraw.Draw(lines)
    middle = (sum(p[0] for p in big) / len(big), sum(p[1] for p in big) / len(big))
    if min(wide, tall) >= 5 * fine:
        for (ax, ay), (bx, by) in zip(big, big[1:] + big[:1]):
            # 이 변이 다각형의 어느 쪽에 있는지로 밝기를 정한다
            dx, dy = (ax + bx) / 2 - middle[0], (ay + by) / 2 - middle[1]
            length = math.hypot(dx, dy) or 1
            facing = (-dy * up_v + dx * up_u) / length
            pen.line([(ax, ay), (bx, by)], fill=round(128 + 52 * facing + 16), width=round(2 * scale * fine))
    lines = lines.resize((wide, tall), Image.BOX)
    result = Image.new("RGBA", (wide, tall))
    mask = Image.new("L", (wide * scale, tall * scale))
    ImageDraw.Draw(mask).polygon(big, fill=255, outline=255)
    mask = mask.resize((wide, tall), Image.BOX)
    target, light, cover = result.load(), lines.load(), mask.load()
    for y in range(tall):
        for x in range(wide):
            shift = (light[x, y] - 128) * 0.62
            r, g, b = pixels[x, y]
            # 투명한 점에도 색을 남긴다. 멀리서 줄여 그릴 때 테두리가 까매지지 않는다
            target[x, y] = tuple(max(0, min(255, round(c + shift))) for c in (r, g, b)) + (255 if cover[x, y] > 0 else 0,)
    return result


def pack(tiles, size):
    order = sorted(range(len(tiles)), key=lambda i: (-tiles[i].height, -tiles[i].width))
    atlas, spots = Image.new("RGBA", (size, size)), [None] * len(tiles)
    x = y = row = 0
    for i in order:
        tile = tiles[i]
        if x + tile.width + 2 > size:
            x, y, row = 0, y + row, 0
        if y + tile.height + 2 > size:
            raise SystemExit(f"그림 {size}칸에 다 들어가지 않습니다. density를 줄이거나 size를 키우세요.")
        # 둘레에 한 점씩 같은 색을 두른다. 옆 그림의 색이 새어 나오지 않는다
        padded = Image.new("RGBA", (tile.width + 2, tile.height + 2))
        for dx, dy in ((0, 0), (2, 0), (0, 2), (2, 2), (1, 0), (0, 1), (2, 1), (1, 2), (1, 1)):
            padded.paste(tile, (dx, dy))
        atlas.paste(padded, (x, y))
        spots[i] = (x + 1, y + 1)
        x, row = x + tile.width + 2, max(row, tile.height + 2)
    return atlas, spots


def save(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
