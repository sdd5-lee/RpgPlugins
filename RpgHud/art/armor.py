"""입은 갑옷의 그림. 실행: python3 RpgHud/art/armor.py

갑옷, 바지, 신발은 마인크래프트가 정한 몸 모양 그대로라서 그림으로만 꾸민다. 바닐라의 자리 그대로 SCALE배 크게 그린다.
  humanoid           갑옷(몸통, 팔)과 신발
  humanoid_leggings  바지
  wings              등에 붙는 겉날개 모양. 여기에 그려 망토로 쓴다
"""
import math
import random
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

from mesh import BLUE, DARK, GOLD, LEATHER, STEEL, ramp, save

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/pack/assets/rpghud"
SCALE = 16
OUTLINE = (24, 20, 24)
FUR = ((44, 28, 20), (82, 54, 36), (124, 86, 58), (176, 134, 96))

# 상자마다 (가로 시작, 세로 시작, 너비, 높이, 깊이). 바닐라 갑옷의 그림 자리다
BODY, ARM, LEG = (16, 16, 8, 12, 4), (40, 16, 4, 12, 4), (0, 16, 4, 12, 4)
WING = (22, 0, 10, 20, 2)


def side(box, name):
    """상자의 한 면이 그림에서 차지하는 자리(칸): 왼쪽, 위, 너비, 높이"""
    x, y, w, h, d = box
    return {"top": (x + d, y, w, d), "bottom": (x + d + w, y, w, d), "outer": (x, y + d, d, h), "front": (x + d, y + d, w, h),
            "inner": (x + d + w, y + d, d, h), "back": (x + 2 * d + w, y + d, w, h)}[name]


class Skin:
    def __init__(self, seed):
        self.image = Image.new("RGBA", (64 * SCALE, 32 * SCALE))
        self.random = random.Random(seed)

    def on(self, box, name):
        return Face(self, *side(box, name))


class Face:
    """그림의 한 면. 자리는 그 면의 왼쪽 위에서 잰 칸이다. 면의 바깥으로는 그려지지 않는다."""

    def __init__(self, skin, x, y, w, h):
        self.skin, self.x, self.y, self.w, self.h = skin, x, y, w, h

    def put(self, layer):
        spot = (self.x * SCALE, self.y * SCALE)
        under = self.skin.image.crop((*spot, spot[0] + layer.width, spot[1] + layer.height))
        self.skin.image.paste(Image.alpha_composite(under, layer), spot)

    def mask(self, draw):
        big = Image.new("L", (self.w * SCALE * 2, self.h * SCALE * 2))
        draw(ImageDraw.Draw(big), SCALE * 2)
        return big.resize((self.w * SCALE, self.h * SCALE), Image.BOX)

    def plate(self, points, color, light=0.62, outline=True):
        """판 하나. 왼쪽 위에서 빛을 받은 것처럼 가장자리를 밝고 어둡게 하고, 아래에 그림자를 드리운다."""
        shape = self.mask(lambda pen, s: pen.polygon([(x * s, y * s) for x, y in points], fill=255))
        self.relief(shape, color, light, outline)

    def round(self, x, y, r, color, light=0.66):
        self.relief(self.mask(lambda pen, s: pen.ellipse([(x - r) * s, (y - r) * s, (x + r) * s, (y + r) * s], fill=255)), color, light, True)

    def relief(self, shape, color, light, outline):
        w, h = shape.size
        edge = max(1, SCALE // 8)
        if outline:
            dark = shape.filter(ImageFilter.MaxFilter(2 * max(1, SCALE // 12) + 1))
            shadow = ImageChops.offset(dark, 0, edge)
            ImageDraw.Draw(shadow).rectangle((0, 0, w, edge - 1), fill=0)
            self.put(solid(shadow, OUTLINE, 110))
            self.put(solid(dark, OUTLINE, 255))
        box = shape.getbbox()
        if not box:
            return
        grade = Image.new("L", (w, h))
        pixels = grade.load()
        for y in range(box[1], box[3]):
            for x in range(box[0], box[2]):
                fall = (y - box[1]) / max(1, box[3] - box[1]) * 0.24 + (x - box[0]) / max(1, box[2] - box[0]) * 0.08
                pixels[x, y] = round(255 * min(1, max(0, light + 0.14 - fall + self.skin.random.uniform(-0.015, 0.015))))
        moved = lambda dx, dy: ImageChops.subtract(shape, shift(shape, dx, dy))
        grade = ImageChops.add(grade, moved(edge, edge).point(lambda a: a * 58 // 255))
        grade = ImageChops.subtract(grade, moved(-edge, -edge).point(lambda a: a * 62 // 255))
        table = [tuple(round(c) for c in ramp(color, i / 255)) for i in range(256)]
        picture = Image.merge("RGB", [grade.point([c[i] for c in table]) for i in range(3)]).convert("RGBA")
        picture.putalpha(shape)
        self.put(picture)

    def band(self, top, bottom, color, light=0.62):
        self.plate([(-1, top), (self.w + 1, top), (self.w + 1, bottom), (-1, bottom)], color, light)

    def mail(self, top, bottom):
        """사슬. 작은 고리를 엇갈려 놓는다."""
        self.fill(top, bottom, (46, 47, 58))
        layer = Image.new("RGBA", (self.w * SCALE, self.h * SCALE))
        pen = ImageDraw.Draw(layer)
        step = SCALE // 2
        for row, y in enumerate(range(round(top * SCALE), round(bottom * SCALE), step // 2)):
            for x in range(-step + (row % 2) * step // 2, layer.width, step):
                tone = ramp(DARK, 0.72 + self.skin.random.uniform(-0.12, 0.12))
                pen.arc((x, y, x + step - 1, y + step - 1), 180, 360, fill=tuple(round(c) for c in tone) + (255,), width=max(1, SCALE // 8))
        self.put(clip(layer, 0, bottom * SCALE))

    def fill(self, top, bottom, color):
        layer = Image.new("RGBA", (self.w * SCALE, self.h * SCALE))
        ImageDraw.Draw(layer).rectangle((0, top * SCALE, layer.width, bottom * SCALE - 1), fill=color + (255,))
        self.put(layer)

    def fur(self, top, bottom, ragged=1.0, color=FUR, light=0.5):
        """털. 아래 끝은 ragged칸만큼 들쭉날쭉하다."""
        rng, s = self.skin.random, SCALE
        layer = Image.new("RGBA", (self.w * s, self.h * s))
        pen = ImageDraw.Draw(layer)
        pen.rectangle((0, top * s, layer.width, (bottom - ragged) * s), fill=tuple(round(c) for c in ramp(color, light * 0.6)) + (255,))
        # 아래에서부터 심어 위의 털이 아래 털의 뿌리를 덮게 한다
        for row in range(int((bottom - 0.3 - top) / 0.45), -1, -1):
            y = top - 0.6 + row * 0.45
            for i in range(round(self.w * 4)):
                x = (i + rng.random()) / 4
                long = rng.uniform(1.3, 2.4)
                end = min(bottom, y + long)
                if y > bottom - ragged - 0.9 and rng.random() < 0.35:
                    continue
                tone = tuple(round(c) for c in ramp(color, light + rng.uniform(-0.26, 0.3) - 0.12 * (y - top) / max(1, bottom - top)))
                sway = rng.uniform(-0.25, 0.25)
                pen.polygon([((x - 0.22) * s, y * s), ((x + 0.22) * s, y * s), ((x + sway) * s, end * s)], fill=tone + (255,))
        self.put(clip(layer, max(0, top) * s, bottom * s))


def shift(mask, dx, dy):
    moved = Image.new("L", mask.size)
    moved.paste(mask, (dx, dy))
    return moved


def solid(mask, color, strength):
    layer = Image.new("RGBA", mask.size, color + (0,))
    layer.putalpha(mask.point(lambda a: a * strength // 255))
    return layer


def clip(layer, top, bottom):
    result = Image.new("RGBA", layer.size)
    box = (0, round(top), layer.width, min(layer.height, round(bottom)))
    result.paste(layer.crop(box), box[:2])
    return result


def finish(image):
    """비치는 점을 없앤다."""
    image.putalpha(image.getchannel("A").point(lambda a: 255 if a >= 128 else 0))
    return image


# ==========================================
# 곰 갑옷 (견본): 스코프눙과 같은 색의 전설 세트
# ==========================================

def bear(face, x, y, size):
    """금색 곰 얼굴. 스코프눙의 장식과 같은 모양"""
    p = lambda dx, dy: (x + dx * size, y + dy * size)
    for s in (-1, 1):
        face.round(*p(s * 0.78, -0.78), 0.34 * size, GOLD)
        face.round(*p(s * 0.78, -0.78), 0.12 * size, LEATHER)
    face.plate([p(-0.7, -0.9), p(0.7, -0.9), p(1.05, -0.4), p(1.0, 0.35), p(0.5, 1.0), p(-0.5, 1.0), p(-1.0, 0.35), p(-1.05, -0.4)], GOLD, 0.66)
    face.plate([p(-0.42, 0.02), p(0.42, 0.02), p(0.55, 0.45), p(0.3, 0.85), p(-0.3, 0.85), p(-0.55, 0.45)], GOLD, 0.8)
    face.plate([p(-0.22, 0.08), p(0.22, 0.08), p(0, 0.36)], DARK, 0.1, outline=False)
    for s in (-1, 1):
        face.plate([p(s * 0.24, -0.16), p(s * 0.72, -0.4), p(s * 0.66, -0.08)], BLUE, 0.85, outline=False)


def chest(skin):
    for name in ("front", "back", "outer", "inner"):
        face = skin.on(BODY, name)
        face.mail(0, 12)
    skin.on(BODY, "top").fur(0, 4, 0)
    front = skin.on(BODY, "front")
    front.plate([(0.1, 0), (7.9, 0), (7.9, 4.6), (6.6, 6.7), (4, 7.5), (1.4, 6.7), (0.1, 4.6)], GOLD, 0.6)
    front.plate([(0.45, 0.2), (3.8, 0.2), (3.8, 6.9), (1.7, 6.3), (0.45, 4.4)], STEEL, 0.72)
    front.plate([(7.55, 0.2), (4.2, 0.2), (4.2, 6.9), (6.3, 6.3), (7.55, 4.4)], STEEL, 0.62)
    front.plate([(0.6, 6.5), (4, 7.9), (7.4, 6.5), (7.4, 7.7), (4, 9.1), (0.6, 7.7)], STEEL, 0.52)
    front.fur(0, 1.9, 1.2)
    bear(front, 4, 4.1, 1.75)
    back = skin.on(BODY, "back")
    back.plate([(0.1, 0), (7.9, 0), (7.9, 6.2), (4, 8), (0.1, 6.2)], GOLD, 0.55)
    back.plate([(0.45, 0.2), (3.8, 0.2), (3.8, 7.4), (0.45, 5.9)], STEEL, 0.6)
    back.plate([(7.55, 0.2), (4.2, 0.2), (4.2, 7.4), (7.55, 5.9)], STEEL, 0.55)
    back.fur(0, 1.9, 1.2)
    for name in ("outer", "inner"):
        ribs = skin.on(BODY, name)
        for y in (0.6, 2.6, 4.6):
            ribs.band(y, y + 1.7, STEEL, 0.5)
    for name in ("front", "back", "outer", "inner"):  # 허리띠
        face = skin.on(BODY, name)
        face.band(9.4, 11.0, LEATHER, 0.5)
        if name in ("outer", "inner"):
            face.round(2, 10.2, 0.4, GOLD)
    front.plate([(2.7, 9.0), (5.3, 9.0), (5.7, 10.2), (5.3, 11.4), (2.7, 11.4), (2.3, 10.2)], GOLD, 0.66)
    front.round(4, 10.2, 0.62, BLUE, 0.8)

    top = skin.on(ARM, "top")
    top.fill(0, 4, (60, 62, 74))
    top.plate([(0, 0), (4, 0), (4, 4), (0, 4)], STEEL, 0.8)
    top.plate([(1.4, 0), (2.6, 0), (2.6, 4), (1.4, 4)], GOLD, 0.7)
    for name in ("outer", "front", "inner", "back"):
        arm = skin.on(ARM, name)
        arm.mail(3.5, 9)
        for y, light in ((3.6, 0.48), (1.9, 0.58), (0, 0.7)):  # 아래 판부터 그려 위 판이 덮게 한다
            low = y + 2.2
            arm.plate([(-1, y - 0.6), (5, y - 0.6), (5, low - 0.25), (2, low + 0.35), (-1, low - 0.25)], GOLD, light)
            arm.plate([(-1, y - 0.6), (5, y - 0.6), (5, low - 0.7), (2, low - 0.1), (-1, low - 0.7)], STEEL, light)
        arm.band(7.6, 11.4, STEEL, 0.6)  # 팔뚝 보호대
        arm.band(7.5, 8.2, GOLD, 0.62)
        arm.band(10.7, 11.5, GOLD, 0.55)
        if name in ("outer", "front"):
            arm.plate([(2, 8.5), (2.7, 9.45), (2, 10.4), (1.3, 9.45)], BLUE, 0.8)
        if name == "outer":
            arm.round(2, 0.9, 0.62, GOLD, 0.75)
    skin.on(ARM, "bottom").fill(0, 4, (58, 34, 22))


def boots(skin):
    for name in ("outer", "front", "inner", "back"):
        leg = skin.on(LEG, name)
        leg.band(6.4, 12.2, STEEL, 0.5)
        if name == "front":
            leg.plate([(0.7, 6.4), (3.3, 6.4), (3.0, 9.4), (2, 10.2), (1.0, 9.4)], STEEL, 0.76)
            leg.plate([(-1, 10.0), (5, 10.0), (5, 11.0), (-1, 11.0)], GOLD, 0.62)
            leg.plate([(0, 11.0), (4, 11.0), (4, 12.4), (0, 12.4)], STEEL, 0.7)
        else:
            leg.band(8.6, 9.3, LEATHER, 0.5)
            leg.band(10.2, 11.0, GOLD, 0.52)
        leg.fur(5.2, 7.6, 1.1)
    skin.on(LEG, "bottom").fill(0, 4, (40, 26, 20))


def leggings(skin):
    for name in ("front", "back", "outer", "inner"):
        skin.on(BODY, name).mail(8, 12)
        leg = skin.on(LEG, name)
        leg.mail(0, 12)
        if name == "inner":
            continue
        for y, light in ((3.2, 0.5), (1.4, 0.58), (0, 0.66)):  # 허벅지를 덮는 판
            leg.plate([(0.2, y - 0.8), (3.8, y - 0.8), (3.8, y + 1.6), (2, y + 2.3), (0.2, y + 1.6)], GOLD, light)
            leg.plate([(0.45, y - 0.8), (3.55, y - 0.8), (3.55, y + 1.3), (2, y + 1.9), (0.45, y + 1.3)], STEEL, light)
        if name == "front":
            leg.plate([(0.5, 5.8), (3.5, 5.8), (3.8, 7.2), (2, 8.6), (0.2, 7.2)], GOLD, 0.66)
            leg.round(2, 6.9, 0.55, BLUE, 0.8)


def cloak(skin):
    """겉날개 두 장이 등에 모이면 망토처럼 보인다. 바깥으로 갈수록 짧게 자른다."""
    for name in ("outer", "front", "inner", "back"):
        face = skin.on(WING, name)
        face.fur(0, 19.6, 3.2, light=0.42)
        face.fur(0, 4.2, 1.8, light=0.66)
    skin.on(WING, "top").fur(0, 2, 0, light=0.6)


def main():
    plate, legs, wing = Skin(1), Skin(2), Skin(3)
    chest(plate)
    boots(plate)
    leggings(legs)
    cloak(wing)
    for layer, skin in (("humanoid", plate), ("humanoid_leggings", legs), ("wings", wing)):
        path = ASSETS / f"textures/entity/equipment/{layer}/bear.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        finish(skin.image).save(path)
    armor = {"humanoid": [{"texture": "rpghud:bear"}], "humanoid_leggings": [{"texture": "rpghud:bear"}]}
    save(ASSETS / "equipment/bear.json", {"layers": armor})
    save(ASSETS / "equipment/bear_cloak.json", {"layers": {**armor, "wings": [{"texture": "rpghud:bear"}]}})


if __name__ == "__main__":
    main()
