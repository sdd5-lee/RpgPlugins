"""입은 갑옷의 그림. 실행: python3 RpgHud/art/armor.py

갑옷, 바지, 신발은 마인크래프트가 정한 몸 모양 그대로라서 그림으로만 꾸민다. 바닐라의 자리 그대로 SCALE배 크게 그린다.
  humanoid           갑옷(몸통, 팔)과 신발
  humanoid_leggings  바지
  wings              등에 붙는 겉날개 모양. 여기에 그려 망토로 쓴다
"""
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

from mesh import BLACK, BRONZE, DARK, LEATHER, MAIL, STEEL, noise, ramp, save

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/pack/assets/rpghud"
SCALE = 16
OUTLINE = (9, 9, 11)
FUR = ((14, 12, 11), (36, 31, 28), (68, 60, 54), (124, 113, 102))
WOOL = ((12, 13, 18), (25, 28, 37), (42, 47, 60), (70, 77, 94))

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
        grade = ImageChops.add(grade, moved(edge // 2, edge // 2).point(lambda a: a * 46 // 255))
        grade = ImageChops.subtract(grade, moved(-edge, -edge).point(lambda a: a * 62 // 255))
        table = [tuple(round(c) for c in ramp(color, i / 255)) for i in range(256)]
        picture = Image.merge("RGB", [grade.point([c[i] for c in table]) for i in range(3)]).convert("RGBA")
        picture.putalpha(shape)
        self.put(picture)

    def band(self, top, bottom, color, light=0.62):
        self.plate([(-1, top), (self.w + 1, top), (self.w + 1, bottom), (-1, bottom)], color, light)

    def mail(self, top, bottom):
        """사슬. 작은 고리를 엇갈려 놓는다."""
        self.fill(top, bottom, (14, 14, 17))
        layer = Image.new("RGBA", (self.w * SCALE, self.h * SCALE))
        pen = ImageDraw.Draw(layer)
        step = SCALE // 2
        for row, y in enumerate(range(round(top * SCALE), round(bottom * SCALE), step // 2)):
            for x in range(-step + (row % 2) * step // 2, layer.width, step):
                tone = ramp(MAIL, 0.5 + self.skin.random.uniform(-0.2, 0.2))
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
    """때와 긁힌 자국을 입히고 비치는 점을 없앤다."""
    ys, xs = np.mgrid[0:image.height, 0:image.width] / SCALE
    at = lambda sx, sy, z: noise(np.dstack([xs * sx, ys * sy, np.full(xs.shape, z)]))
    grime = 0.74 + 0.3 * at(0.7, 0.7, 3.5) + 0.2 * at(2.3, 2.3, 9.5) + 0.12 * at(7, 7, 1.5)
    scratch = at(1.2, 9, 20.5) * at(3, 3, 40.5)
    grime += np.where(scratch > 0.62, 0.3, 0)
    pixels = np.array(image).astype(float)
    pixels[..., :3] *= grime[..., None]
    image = Image.fromarray(np.clip(pixels, 0, 255).astype(np.uint8), "RGBA")
    image.putalpha(image.getchannel("A").point(lambda a: 255 if a >= 128 else 0))
    return image


# ==========================================
# 왕의 갑옷 (견본): 검은 쇠와 낡은 청동, 늑대 털
# ==========================================

def studs(face, points, r=0.16):
    for x, y in points:
        face.round(x, y, r, BRONZE, 0.7)


def scales(face, top, bottom, wide=1.0, tall=1.15, color=DARK, light=0.5):
    """비늘처럼 겹친 작은 쇠판. 아래 줄부터 그려 위 줄이 덮게 한다."""
    rows = round((bottom - top) / (tall * 0.72))
    for row in range(rows - 1, -1, -1):
        y = top + row * tall * 0.72
        x = -wide / 2 * (row % 2)
        while x < face.w:
            shine = light + face.skin.random.uniform(-0.12, 0.12)
            face.plate([(x + 0.03, y), (x + wide - 0.03, y), (x + wide - 0.03, y + tall * 0.7), (x + wide / 2, y + tall), (x + 0.03, y + tall * 0.7)], color, shine)
            x += wide


def knot(face, x, y, size):
    """둥근 청동 매듭 문양"""
    face.round(x, y, size, BRONZE, 0.5)
    face.round(x, y, size * 0.84, BLACK, 0.5)
    for dx, dy in ((0, -0.4), (0.36, 0.22), (-0.36, 0.22)):
        face.round(x + dx * size, y + dy * size, size * 0.4, BRONZE, 0.62)
        face.round(x + dx * size, y + dy * size, size * 0.24, BLACK, 0.4)
    face.round(x, y, size * 0.2, STEEL, 0.75)


def chest(skin):
    sides = ("front", "back", "outer", "inner")
    for name in sides:
        face = skin.on(BODY, name)
        face.mail(0, 12)
        scales(face, 4.4, 9.2, 1.0, 1.2)
    skin.on(BODY, "top").fur(0, 4, 0)
    front = skin.on(BODY, "front")
    # 가슴을 덮는 두 장의 쇠판
    for flip in (lambda x: x, lambda x: 8 - x):
        front.plate([(flip(x), y) for x, y in ((0.2, 0), (3.92, 0), (3.92, 6.6), (2.2, 6.0), (0.5, 4.6))], DARK, 0.74)
        front.plate([(flip(x), y) for x, y in ((0.75, 0), (3.5, 0), (3.5, 5.7), (2.3, 5.2), (1.0, 4.1))], STEEL, 0.44)
        studs(front, [(flip(x), y) for x, y in ((0.5, 3.4), (1.55, 5.2), (3.7, 6.2))])
    # 어깨에서 허리로 지나가는 가죽 띠
    front.plate([(0.2, 0.6), (1.5, 0.6), (8.2, 8.0), (8.2, 9.4), (7.4, 9.4)], LEATHER, 0.62)
    studs(front, [(2.0, 1.9), (3.1, 3.1), (5.6, 5.9), (6.7, 7.1)], 0.13)
    knot(front, 4.3, 4.4, 1.25)
    back = skin.on(BODY, "back")
    back.plate([(0.3, 0), (7.7, 0), (7.4, 4.8), (4, 6.2), (0.6, 4.8)], DARK, 0.62)
    for name in ("front", "back"):
        skin.on(BODY, name).fur(0, 2.3, 1.4, light=0.56)
    for name in ("outer", "inner"):
        ribs = skin.on(BODY, name)
        ribs.plate([(0.3, 0), (3.7, 0), (3.7, 4.4), (0.3, 4.4)], LEATHER, 0.5)
        for y in (1.0, 2.7):
            ribs.band(y, y + 0.5, LEATHER, 0.7)
            studs(ribs, [(2, y + 0.25)], 0.14)
    for name in sides:  # 허리띠와 갑옷 자락
        face = skin.on(BODY, name)
        face.band(9.1, 10.5, LEATHER, 0.66)
        face.band(10.7, 11.2, LEATHER, 0.5)
        studs(face, [(x + 0.5, 9.8) for x in range(face.w)], 0.12)
    front.plate([(3.1, 8.9), (4.9, 8.9), (4.9, 10.7), (3.1, 10.7)], BRONZE, 0.56)
    front.plate([(3.5, 9.3), (4.5, 9.3), (4.5, 10.3), (3.5, 10.3)], BLACK, 0.5)

    skin.on(ARM, "top").fur(0, 4, 0, light=0.6)
    for name in ("outer", "front", "inner", "back"):
        arm = skin.on(ARM, name)
        arm.mail(0, 12)
        for y, light in ((3.7, 0.5), (2.4, 0.58)):  # 어깨 아래로 겹친 쇠판
            arm.plate([(-1, y), (5, y), (5, y + 1.5), (2, y + 2.0), (-1, y + 1.5)], DARK, light + 0.12)
            studs(arm, [(0.5, y + 1.15), (3.5, y + 1.15)], 0.13)
        arm.fur(0, 3.9, 1.7, light=0.55)
        # 가죽 팔 보호대에 세로로 덧댄 쇠막대
        arm.band(7.0, 11.6, LEATHER, 0.55)
        for x in (0.25, 1.55, 2.85):
            arm.plate([(x, 7.5), (x + 0.9, 7.5), (x + 0.9, 11.1), (x, 11.1)], STEEL, 0.5)
        for y in (7.0, 8.9, 10.9):
            arm.band(y, y + 0.55, LEATHER, 0.74)
            studs(arm, [(0.7, y + 0.27), (2.0, y + 0.27), (3.3, y + 0.27)], 0.11)
    skin.on(ARM, "bottom").fill(0, 4, (24, 18, 15))


def boots(skin):
    for name in ("outer", "front", "inner", "back"):
        leg = skin.on(LEG, name)
        leg.band(5.8, 12.4, LEATHER, 0.52)
        if name == "front":
            leg.plate([(0.6, 5.8), (3.4, 5.8), (3.2, 9.2), (2, 10.0), (0.8, 9.2)], DARK, 0.76)
            leg.plate([(1.75, 5.8), (2.25, 5.8), (2.15, 9.4), (1.85, 9.4)], STEEL, 0.6)
            leg.plate([(0.3, 10.8), (3.7, 10.8), (3.7, 12.4), (0.3, 12.4)], DARK, 0.7)
        for y in (7.4, 8.8, 10.2):
            leg.band(y, y + 0.5, LEATHER, 0.78)
            studs(leg, [(2, y + 0.25)], 0.14)
        leg.fur(4.8, 7.0, 1.2, light=0.5)
    skin.on(LEG, "bottom").fill(0, 4, (18, 14, 12))


def leggings(skin):
    for name in ("front", "back", "outer", "inner"):
        skin.on(BODY, name).mail(7, 12)
        leg = skin.on(LEG, name)
        leg.band(-1, 13, LEATHER, 0.36)
        for y in range(1, 12, 2):  # 누빈 바지
            leg.band(y, y + 0.12, BLACK, 0.4)
        if name == "inner":
            continue
        leg.plate([(0.1, -1), (3.9, -1), (3.9, 5.2), (0.1, 5.2)], LEATHER, 0.62)
        scales(leg, 0, 4.9, 1.0, 1.25, DARK, 0.52)
        leg.band(4.9, 5.4, LEATHER, 0.7)
        if name == "front":
            leg.plate([(0.6, 5.9), (3.4, 5.9), (3.6, 7.1), (2, 8.5), (0.4, 7.1)], DARK, 0.78)
            leg.round(2, 6.95, 0.42, BRONZE, 0.58)


def cloak(skin):
    """겉날개 두 장이 등에 모이면 망토처럼 보인다. 짙은 모직 위에 늑대 털을 두른다."""
    rng = skin.random
    for name in ("outer", "front", "inner", "back"):
        face = skin.on(WING, name)
        # 끝이 해진 천
        hem, x = [], 0.0
        while x <= face.w + 0.5:
            hem.append((x, rng.uniform(16.6, 19.6)))
            x += rng.uniform(0.25, 0.7)
        cloth = face.mask(lambda pen, s: pen.polygon([(0, 0), *((px * s, py * s) for px, py in hem), (face.w * s, 0)], fill=255))
        ys, xs = np.mgrid[0:cloth.height, 0:cloth.width] / SCALE
        fold = 0.46 + 0.2 * np.sin(xs * 1.7 + 0.6 * np.sin(ys * 0.3)) + 0.06 * np.sin(xs * SCALE * 2.1) * np.sin(ys * SCALE * 1.6) - ys * 0.009
        table = np.array(WOOL, float)
        tone = np.clip(fold, 0, 0.999) * 3
        low = tone.astype(int)
        rgb = table[low] + (table[np.minimum(low + 1, 3)] - table[low]) * (tone - low)[..., None]
        face.put(Image.fromarray(np.dstack([rgb, np.array(cloth)]).astype(np.uint8), "RGBA"))
        face.fur(0, 5.4, 2.0, light=0.54)
    skin.on(WING, "top").fur(0, 2, 0, light=0.6)


def main():
    plate, legs, wing = Skin(1), Skin(2), Skin(3)
    chest(plate)
    boots(plate)
    leggings(legs)
    cloak(wing)
    for layer, skin in (("humanoid", plate), ("humanoid_leggings", legs), ("wings", wing)):
        path = ASSETS / f"textures/entity/equipment/{layer}/king.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        finish(skin.image).save(path)
    armor = {"humanoid": [{"texture": "rpghud:king"}], "humanoid_leggings": [{"texture": "rpghud:king"}]}
    save(ASSETS / "equipment/king.json", {"layers": armor})
    save(ASSETS / "equipment/king_cloak.json", {"layers": {**armor, "wings": [{"texture": "rpghud:king"}]}})


if __name__ == "__main__":
    main()
