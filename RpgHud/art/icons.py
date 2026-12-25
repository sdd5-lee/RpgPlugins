"""버프와 디버프 아이콘을 그린다. 좌표는 16x16 칸이고, 크게 그린 뒤 32x32로 줄인다."""
import math

from PIL import Image, ImageChops, ImageDraw, ImageFilter

SCALE = 32  # 한 칸을 그릴 때의 픽셀
OUT = 32  # 저장하는 크기

WHITE, STEEL, GOLD = (255, 255, 255), (205, 220, 235), (255, 214, 92)
RED, PINK, GREEN, LIME = (240, 70, 70), (255, 140, 150), (90, 210, 90), (170, 245, 110)
BLUE, SKY, PURPLE, ORANGE = (80, 150, 255), (160, 225, 255), (190, 120, 255), (255, 150, 50)
BROWN, DARK = (150, 100, 60), (25, 22, 35)

TILES = {  # 테두리, 위쪽 바탕, 아래쪽 바탕
    "good": ((120, 235, 150), (52, 128, 178), (22, 52, 98)),
    "bad": ((255, 105, 90), (150, 42, 52), (62, 14, 30)),
    "boss": ((255, 196, 70), (82, 40, 104), (28, 14, 44)),
}


class Pen:
    """그림 한 장. 색을 칠한 모양마다 어두운 테두리가 생긴다."""

    def __init__(self):
        self.image = Image.new("RGBA", (16 * SCALE, 16 * SCALE))

    def _add(self, draw_shape, color, outline=0.55):
        mask = Image.new("L", self.image.size)
        draw_shape(ImageDraw.Draw(mask))
        if outline:
            size = int(outline * SCALE) * 2 + 1
            small = mask.resize((mask.width // 4, mask.height // 4))
            edge = small.filter(ImageFilter.MaxFilter(max(3, size // 4 | 1))).resize(mask.size)
            self.image.paste(DARK + (255,), mask=edge)
        # 위는 밝고 아래는 어둡게
        light = tuple(min(255, int(c * 1.12) + 8) for c in color)
        dark = tuple(int(c * 0.74) for c in color)
        self.image.paste(gradient(self.image.size, light, dark), mask=mask)

    def poly(self, points, color, outline=0.55):
        self._add(lambda d: d.polygon([(x * SCALE, y * SCALE) for x, y in points], fill=255), color, outline)

    def circle(self, x, y, r, color, outline=0.55):
        self._add(lambda d: d.ellipse([(x - r) * SCALE, (y - r) * SCALE, (x + r) * SCALE, (y + r) * SCALE], fill=255), color, outline)

    def ring(self, x, y, r, width, color, start=0, end=360, outline=0.55):
        box = [(x - r) * SCALE, (y - r) * SCALE, (x + r) * SCALE, (y + r) * SCALE]
        self._add(lambda d: d.arc(box, start, end, fill=255, width=int(width * SCALE)), color, outline)

    def line(self, points, width, color, outline=0.55):
        def shape(d):
            scaled = [(x * SCALE, y * SCALE) for x, y in points]
            d.line(scaled, fill=255, width=int(width * SCALE), joint="curve")
            r = width * SCALE / 2
            for x, y in scaled:
                d.ellipse([x - r, y - r, x + r, y + r], fill=255)
        self._add(shape, color, outline)

    def rect(self, x1, y1, x2, y2, color, outline=0.55, radius=0.4):
        self._add(lambda d: d.rounded_rectangle([x1 * SCALE, y1 * SCALE, x2 * SCALE, y2 * SCALE], radius * SCALE, fill=255), color, outline)


def gradient(size, top, bottom):
    column = Image.new("RGB", (1, 64))
    for y in range(64):
        t = y / 63
        column.putpixel((0, y), tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)))
    return column.resize(size, Image.BILINEAR)


def tile(kind):
    border, top, bottom = TILES[kind]
    size = 16 * SCALE
    image = Image.new("RGBA", (size, size))

    def layer(inset, radius, fill):
        mask = Image.new("L", (size, size))
        i = int(inset * SCALE)
        ImageDraw.Draw(mask).rounded_rectangle([i, i, size - 1 - i, size - 1 - i], radius * SCALE, fill=255)
        image.paste(fill if isinstance(fill, Image.Image) else fill + (255,), mask=mask)

    layer(0, 2.6, (12, 12, 20))
    layer(0.5, 2.2, border)
    layer(1.25, 1.6, gradient((size, size), top, bottom))
    return image


# ---- 그림 ----

def sword(p, color=STEEL):
    p.poly([(12.9, 2.2), (13.6, 2.9), (13.2, 5.0), (7.2, 11.0), (4.9, 8.7), (10.9, 2.7)], color)
    p.line([(3.9, 8.6), (7.4, 12.1)], 1.3, GOLD)
    p.line([(5.0, 11.0), (3.0, 13.0)], 1.4, BROWN)


def wing(p, color=SKY):
    for y, x, w in ((4.6, 13.2, 2.0), (7.4, 12.0, 1.9), (10.2, 10.4, 1.8)):
        p.line([(3.0, y + 1.6), (x - 3, y + 1.0), (x, y - 1.4)], w, color)


def heart(p, color=RED, scale=1.0, x=8, y=8.3):
    points = []
    for i in range(80):
        t = i / 80 * 2 * math.pi
        hx = 16 * math.sin(t) ** 3
        hy = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        points.append((x + hx * 0.315 * scale, y + hy * 0.315 * scale))
    p.poly(points, color)


def eye(p, color=WHITE, iris=PURPLE):
    top = [(1.9 + i * 0.61, 8 - 4.0 * math.sin(i / 20 * math.pi)) for i in range(21)]
    low = [(14.1 - i * 0.61, 8 + 4.0 * math.sin(i / 20 * math.pi)) for i in range(21)]
    p.poly(top + low, color)
    p.circle(8, 8, 2.5, iris)
    p.circle(8, 8, 1.1, DARK, 0)
    p.circle(8.9, 7.0, 0.6, WHITE, 0)


def shield(p, color=STEEL, trim=BLUE):
    p.poly([(8, 2.0), (13.0, 3.7), (12.6, 9.0), (8, 14.0), (3.4, 9.0), (3.0, 3.7)], color)
    p.poly([(8, 3.9), (11.4, 5.0), (11.1, 8.4), (8, 11.8), (4.9, 8.4), (4.6, 5.0)], trim, 0.2)


def arrow(p, up):
    """오른쪽 아래의 오름, 내림 표시."""
    color = LIME if up else (255, 90, 70)
    if up:
        p.poly([(11.6, 8.6), (14.6, 11.6), (12.8, 11.6), (12.8, 14.2), (10.4, 14.2), (10.4, 11.6), (8.6, 11.6)], color, 0.7)
    else:
        p.poly([(11.6, 14.6), (14.6, 11.6), (12.8, 11.6), (12.8, 9.0), (10.4, 9.0), (10.4, 11.6), (8.6, 11.6)], color, 0.7)


def drop(p, color, x=8, y=8, s=1.0):
    points = [(x, y - 6.0 * s)]
    for i in range(41):
        a = math.radians(-35 + i / 40 * 250)
        points.append((x + math.cos(a) * 3.9 * s, y + 1.8 * s + math.sin(a) * 3.9 * s))
    p.poly(points, color)
    p.ring(x, y + 1.6 * s, 2.5 * s, 0.7 * s, WHITE, 100, 165, 0)


def flame(p, outer=ORANGE, inner=GOLD):
    p.poly([(8.2, 1.8), (10.0, 4.6), (11.0, 4.2), (12.8, 8.4), (12.2, 11.8), (9.6, 14.0), (6.2, 14.0), (3.7, 11.6), (3.3, 8.2), (5.0, 5.4), (6.2, 6.6)], outer)
    p.poly([(8.3, 6.8), (10.2, 9.8), (9.8, 12.4), (8.2, 13.4), (6.4, 12.4), (6.0, 9.9), (7.2, 9.4)], inner, 0)


def skull(p, color=WHITE, eyes=DARK):
    p.rect(5.2, 9.5, 10.8, 13.4, color, radius=0.8)
    p.circle(8, 7.0, 4.7, color)
    p.rect(5.6, 9.0, 10.4, 12.9, color, 0, radius=0.6)
    p.circle(6.2, 7.4, 1.35, eyes, 0)
    p.circle(9.8, 7.4, 1.35, eyes, 0)
    p.poly([(8, 8.7), (8.7, 10.1), (7.3, 10.1)], eyes, 0)
    for x in (7.0, 9.0):
        p.line([(x, 11.6), (x, 12.9)], 0.45, eyes, 0)


def spikes(p, count, inner, outer, color, x=8, y=8, turn=0):
    points = []
    for i in range(count * 2):
        a = math.pi * i / count + turn
        r = outer if i % 2 == 0 else inner
        points.append((x + math.sin(a) * r, y - math.cos(a) * r))
    p.poly(points, color)


def cross(p, x, y, r, width, color):
    p.line([(x - r, y - r), (x + r, y + r)], width, color)
    p.line([(x + r, y - r), (x - r, y + r)], width, color)


def stat(symbol, up):
    def paint(p):
        symbol(p)
        arrow(p, up)
    return paint


def barrier(p):
    p.circle(8, 8, 5.9, (70, 150, 235))
    p.circle(8, 8, 4.7, (125, 200, 255), 0)
    p.ring(8, 8, 4.0, 0.9, WHITE, 190, 260, 0)
    p.circle(10.6, 10.6, 0.8, WHITE, 0)


def regeneration(p):
    p.poly([(6.1, 2.4), (9.9, 2.4), (9.9, 6.1), (13.6, 6.1), (13.6, 9.9), (9.9, 9.9), (9.9, 13.6), (6.1, 13.6), (6.1, 9.9), (2.4, 9.9), (2.4, 6.1), (6.1, 6.1)], GREEN)


def fortitude(p):
    p.rect(3.6, 6.2, 12.4, 13.8, STEEL)
    for x in (3.0, 6.6, 10.2):
        p.rect(x, 2.6, x + 2.8, 6.6, STEEL)
    p.rect(3.9, 5.8, 12.1, 7.6, STEEL, 0)
    p.rect(6.5, 9.0, 9.5, 13.8, DARK, 0, radius=1.4)


def frenzy(p):
    p.line([(8, 3.0), (8, 14.0)], 1.5, BROWN)
    p.poly([(7.4, 3.8), (7.4, 9.4), (4.0, 11.0), (2.0, 6.6), (4.0, 2.2)], RED)
    p.poly([(8.6, 3.8), (8.6, 9.4), (12.0, 11.0), (14.0, 6.6), (12.0, 2.2)], RED)


def thorns(p):
    spikes(p, 8, 3.7, 6.7, STEEL)
    p.circle(8, 8, 2.6, (110, 125, 150), 0.3)


def bloodthirst(p):
    drop(p, RED)


def blessing(p):
    p.line([(8.4, 8.6), (10.4, 14.0)], 1.1, (60, 150, 60))
    for x, y, angle in ((8, 4.9, 0), (11.1, 8, 90), (8, 11.1, 180), (4.9, 8, 270)):
        points = []
        for i in range(60):
            t = i / 60 * 2 * math.pi
            hx = 16 * math.sin(t) ** 3 * 0.155
            hy = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)) * 0.155
            a = math.radians(angle)
            points.append((x + hx * math.cos(a) - hy * math.sin(a), y + hx * math.sin(a) + hy * math.cos(a)))
        p.poly(points, GREEN, 0.4)


def poison(p):
    skull(p, (165, 240, 110), (30, 60, 20))


def bleed(p):
    for x in (0, 3.4, 6.8):
        p.poly([(6.0 + x, 2.4), (6.6 + x, 3.0), (3.6 + x * 0.95, 13.4), (2.6 + x * 0.95, 13.2)], (255, 190, 180), 0.6)


def wound(p):
    heart(p, (215, 95, 120))
    p.line([(9.4, 3.8), (6.8, 6.8), (9.4, 9.0), (7.4, 12.6)], 1.0, DARK, 0)


def mark(p):
    p.ring(8, 8, 5.0, 1.3, RED)
    for a, b in (((8, 1.8), (8, 5.4)), ((8, 10.6), (8, 14.2)), ((1.8, 8), (5.4, 8)), ((10.6, 8), (14.2, 8))):
        p.line([a, b], 1.1, RED)
    p.circle(8, 8, 1.2, GOLD)


def silence(p):
    p.rect(2.4, 3.0, 13.6, 10.6, WHITE, radius=2.2)
    p.poly([(5.0, 10.0), (8.2, 10.0), (4.8, 13.6)], WHITE)
    p.rect(3.0, 3.6, 13.0, 10.0, WHITE, 0, radius=1.8)
    cross(p, 8, 6.8, 1.9, 1.2, RED)


def root(p):
    for x, y in ((5.2, 5.2), (10.8, 10.8)):
        p.ring(x, y, 3.3, 1.4, STEEL)
    p.line([(6.4, 6.4), (9.6, 9.6)], 1.5, STEEL)


def stun(p):
    spikes(p, 5, 2.0, 4.9, GOLD, 7.4, 9.0)
    spikes(p, 5, 1.0, 2.4, GOLD, 12.6, 4.4, 0.3)
    spikes(p, 5, 0.8, 1.9, GOLD, 3.6, 3.6, -0.2)


def battle(p):
    p.line([(3.0, 3.0), (11.4, 11.4)], 1.7, STEEL)
    p.line([(13.0, 3.0), (4.6, 11.4)], 1.7, STEEL)
    p.line([(9.4, 12.6), (12.6, 9.4)], 1.2, GOLD)
    p.line([(3.4, 9.4), (6.6, 12.6)], 1.2, GOLD)
    p.line([(11.8, 11.8), (13.2, 13.2)], 1.4, BROWN)
    p.line([(4.2, 11.8), (2.8, 13.2)], 1.4, BROWN)


def cold(p):
    for i in range(3):
        a = math.pi / 3 * i + math.pi / 2
        dx, dy = math.cos(a), math.sin(a)
        p.line([(8 - dx * 5.8, 8 - dy * 5.8), (8 + dx * 5.8, 8 + dy * 5.8)], 1.1, SKY, 0.5)
    for i in range(6):
        a = math.pi / 3 * i + math.pi / 2
        x, y = 8 + math.cos(a) * 3.6, 8 + math.sin(a) * 3.6
        for turn in (-0.8, 0.8):
            p.line([(x, y), (x + math.cos(a + turn) * 2.0, y + math.sin(a + turn) * 2.0)], 0.8, WHITE, 0)


def chevrons(p, up, color):
    for y in (0, 4.2):
        if up:
            p.line([(4.0, 8.4 + y), (8, 4.4 + y), (12.0, 8.4 + y)], 1.9, color)
        else:
            p.line([(4.0, 3.8 + y), (8, 7.8 + y), (12.0, 3.8 + y)], 1.9, color)


ICONS = {
    "might": ("good", stat(sword, True)), "gale": ("good", stat(wing, True)), "vigor": ("good", stat(heart, True)),
    "insight": ("good", stat(eye, True)), "bulwark": ("good", stat(shield, True)),
    "feeble": ("bad", stat(sword, False)), "sluggish": ("bad", stat(wing, False)), "frail": ("bad", stat(heart, False)),
    "daze": ("bad", stat(eye, False)), "fracture": ("bad", stat(shield, False)),
    "barrier": ("good", barrier), "regeneration": ("good", regeneration), "fortitude": ("good", fortitude),
    "frenzy": ("good", frenzy), "thorns": ("good", thorns), "bloodthirst": ("good", bloodthirst), "blessing": ("good", blessing),
    "poison": ("bad", poison), "bleed": ("bad", bleed), "wound": ("bad", wound), "mark": ("bad", mark),
    "silence": ("bad", silence), "root": ("bad", root), "stun": ("bad", stun),
    "boss-battle": ("boss", battle), "boss-venom": ("boss", poison), "boss-cold": ("boss", cold), "boss-flame": ("boss", flame),
    "good": ("good", lambda p: chevrons(p, True, LIME)), "bad": ("bad", lambda p: chevrons(p, False, PINK)),
}


def draw(name):
    kind, paint = ICONS[name]
    image, pen = tile(kind), Pen()
    paint(pen)
    # 타일 밖으로 나간 부분은 자른다
    pen.image.putalpha(ImageChops.multiply(pen.image.getchannel("A"), image.getchannel("A")))
    image.alpha_composite(pen.image)
    return image.resize((OUT, OUT), Image.LANCZOS)
