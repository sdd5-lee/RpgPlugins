"""받은 장비 그림을 하나씩 잘라 아이템의 모양으로 만든다. 실행: python3 RpgHud/art/equipment.py <그림 폴더>

그림에는 여러 장비가 SHEETS의 순서로 들어 있다. 폴더에 없는 그림은 건너뛰고 전에 만든 것을 그대로 쓴다.
RpgItem은 장비마다 `rpgitem:<장비 ID>`를 아이템의 custom_model_data에 적는다. 여기서는 바탕이 되는 바닐라 아이템의 모양에
그 이름일 때만 우리 그림을 쓰라고 적는다. 그래서 리소스팩이 없는 유저에게는 바닐라 모양으로 보인다.
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/pack/assets"
TEXTURES = ASSETS / "rpghud/textures/item/equipment"
MODELS = ASSETS / "rpghud/models/item/equipment"
ITEMS = ASSETS / "minecraft/items"

SIZE = 128
FAINT = 24
OUTLINE = (12, 10, 10, 255)

# 그림마다 가로 칸, 세로 칸, 장비(ID, 종류, 손잡이가 45도로 눕도록 시계 방향으로 돌릴 각도)
SHEETS = {
    "legendary_weapons": (4, 2, [
        ("skofnung", "sword", 4), ("kvernbitr", "greatsword", 1), ("eirik_axe", "axe", 13), ("einar_bow", "bow", 7),
        ("thorbjorg_staff", "staff", 7), ("asbjorn_spear", "spear", 7), ("hrungnir_shield", "shield", 0), ("lyfjaberg", "mace", 9)]),
}

# 받은 그림 없이 3D 모델만 있는 무기
SOLID_ONLY = ("traveler_sword",)

# 우리 그림을 쓸 수 있는 바닐라 아이템. 관리자가 장비의 바탕 아이템을 이 가운데서 바꿔도 그림은 그대로다
SIMPLE = ("diamond_sword", "diamond_axe", "breeze_rod", "mace", "iron_sword")
VANILLA_SHIELD = {"translation": [0.0, 0.0, 0.0], "left_rotation": [0.0, 0.0, 0.0, 1.0], "right_rotation": [0.0, 0.0, 0.0, 1.0],
                  "scale": [1.0, -1.0, -1.0]}


# ==========================================
# 자르기
# ==========================================

def clean(image):
    """그림을 만드는 도구가 남긴 옅은 얼룩을 지우고, 조금 비치는 곳은 불투명하게 한다."""
    image.putalpha(image.getchannel("A").point(lambda a: 0 if a < FAINT else 255 if a > 240 else a))
    return image


def cells(sheet, columns, rows):
    """떨어져 있는 덩어리마다 가운데가 놓인 칸을 찾아 나눈다. 칸의 선을 조금 넘은 그림도 잘리지 않는다."""
    step = 4
    small = sheet.getchannel("A").resize((sheet.width // step, sheet.height // step), Image.BOX).point(lambda a: 255 if a else 0)
    parts = [Image.new("L", small.size) for _ in range(columns * rows)]
    left = small.copy()
    pixels = left.load()
    for y in range(left.height):
        for x in range(left.width):
            if pixels[x, y] != 255:
                continue
            ImageDraw.floodfill(left, (x, y), 128)
            blob = left.point(lambda a: 255 if a == 128 else 0)
            left.paste(0, mask=blob)
            box = blob.getbbox()
            column = (box[0] + box[2]) * columns // (2 * left.width)
            row = (box[1] + box[3]) * rows // (2 * left.height)
            parts[row * columns + column].paste(255, mask=blob)
    result = []
    for part in parts:
        image = sheet.copy()
        image.putalpha(ImageChops.multiply(sheet.getchannel("A"), part.resize(sheet.size, Image.NEAREST)))
        result.append(image.crop(image.getbbox()) if image.getbbox() else None)
    return result


def turn(image, degrees):
    """시계 방향으로 돌리고 둘레를 자른다."""
    side = math.ceil(math.hypot(*image.size)) + 4
    canvas = Image.new("RGBA", (side, side))
    canvas.paste(image, ((side - image.width) // 2, (side - image.height) // 2))
    turned = canvas.convert("RGBa").rotate(-degrees, Image.BICUBIC).convert("RGBA")
    return turned.crop(turned.getchannel("A").point(lambda a: 255 if a >= FAINT else 0).getbbox())


def fit(image, size, inside=None):
    inside = inside or size
    scale = inside / max(image.size)
    image = image.convert("RGBa").resize((max(1, round(image.width * scale)), max(1, round(image.height * scale))), Image.LANCZOS).convert("RGBA")
    result = Image.new("RGBA", (size, size))
    result.paste(image, ((size - image.width) // 2, (size - image.height) // 2))
    return solid(result)


def solid(image):
    """비치는 점을 없앤다. 손에 든 그림은 점마다 두께가 생겨서, 테두리에 비치는 점이 있으면 옆면에 줄무늬가 보인다."""
    image.putalpha(image.getchannel("A").point(lambda a: 255 if a >= 128 else 0))
    return image


# ==========================================
# 활과 창
# ==========================================

def bow_frames(rest):
    """시위를 지우고, 당긴 만큼 꺾인 시위와 화살을 다시 그린다. 세 장이고 뒤로 갈수록 많이 당긴 것이다."""
    scale = 4
    big = rest.resize((SIZE * scale, SIZE * scale), Image.LANCZOS)
    pixels = big.load()
    # 시위는 밝은 상아색이다. 양 끝은 가장 오른쪽 위와 가장 왼쪽 아래의 상아색 점이다
    cream = [(x, y) for y in range(big.height) for x in range(big.width)
             if pixels[x, y][3] > 200 and min(pixels[x, y][:3]) > 175 and pixels[x, y][0] > 215]
    top, bottom = max(cream, key=lambda p: p[0] - p[1]), min(cream, key=lambda p: p[0] - p[1])
    length = math.dist(top, bottom)
    along = ((bottom[0] - top[0]) / length, (bottom[1] - top[1]) / length)
    out = (-along[1], along[0]) if -along[1] + along[0] > 0 else (along[1], -along[0])  # 오른쪽 아래, 시위를 당기는 쪽

    def at(distance, pull):
        return top[0] + along[0] * distance + out[0] * pull, top[1] + along[1] * distance + out[1] * pull

    string = Image.new("L", big.size)
    ImageDraw.Draw(string).polygon([at(0, -8 * scale), at(0, 8 * scale), at(length, 8 * scale), at(length, -8 * scale)], fill=255)
    # 나무 부분은 시위의 띠 안에 있어도 남긴다. 시위와 그 검은 테두리만 지운다
    wood = Image.new("L", big.size)
    wood.putdata([255 if a > 200 and r > 60 and r - b > r * 0.4 else 0 for r, g, b, a in
                  (pixels[x, y] for y in range(big.height) for x in range(big.width))])
    for _ in range(3):
        wood = wood.filter(ImageFilter.MaxFilter(2 * scale + 1))
    empty = big.copy()
    empty.putalpha(ImageChops.subtract(big.getchannel("A"), ImageChops.subtract(string, wood)))

    frames = []
    for pull in (0.14, 0.24, 0.34):
        frame = empty.copy()
        pen = ImageDraw.Draw(frame)
        nock = at(length / 2, length * pull)
        tip = at(length / 2, length * (pull - 0.86))
        for width, color in ((4 * scale, OUTLINE), (int(1.6 * scale), (244, 230, 200, 255))):
            pen.line([top, nock, bottom], fill=color, width=width, joint="curve")
        for width, color in ((6 * scale, OUTLINE), (3 * scale, (170, 112, 62, 255))):
            pen.line([nock, tip], fill=color, width=width)
        for size, color in ((8, OUTLINE), (5, (226, 230, 236, 255))):
            size *= scale
            pen.polygon([(tip[0] - out[0] * size, tip[1] - out[1] * size),
                         (tip[0] + along[0] * size * 0.75 + out[0] * size * 0.6, tip[1] + along[1] * size * 0.75 + out[1] * size * 0.6),
                         (tip[0] - along[0] * size * 0.75 + out[0] * size * 0.6, tip[1] - along[1] * size * 0.75 + out[1] * size * 0.6)], fill=color)
        frames.append(solid(frame.convert("RGBa").resize((SIZE, SIZE), Image.LANCZOS).convert("RGBA")))
    return frames


# 세워 놓은 창에서 촉이 끝나는 곳과, 가로로 나무 자루만 보이는 곳 (위에서부터의 비율). 이 두 곳에 자루를 끼워 넣는다
SPEAR_SHAFT = (0.585, 0.865)


def spear_in_hand(image, degrees):
    """손에 드는 창은 화면에서 두 배로 커지는 그림을 쓴다. 자루를 늘여 바닐라의 창만큼 길게 하고, 촉이 왼쪽 위로 가게 눕힌다."""
    size = 2 * SIZE
    upright = turn(image, degrees - 45)
    upright = upright.resize((round(upright.width * 0.34), round(upright.height * 0.34)), Image.LANCZOS)
    collar, shaft = (round(upright.height * part) for part in SPEAR_SHAFT)
    wood = upright.crop((0, shaft, upright.width, shaft + 1))
    extra = round(size * 1.41) - 10 - upright.height
    long = Image.new("RGBA", (upright.width, upright.height + extra))
    y = 0
    for piece in (upright.crop((0, 0, upright.width, collar)), wood.resize((upright.width, extra // 2)),
                  upright.crop((0, collar, upright.width, shaft)), wood.resize((upright.width, extra - extra // 2)),
                  upright.crop((0, shaft, upright.width, upright.height))):
        long.paste(piece, (0, y))
        y += piece.height
    canvas = Image.new("RGBA", (2 * size, 2 * size))
    canvas.paste(long, (size - long.width // 2, size - long.height // 2))
    canvas = canvas.convert("RGBa").rotate(45, Image.BICUBIC).convert("RGBA")
    return solid(canvas.crop((size // 2, size // 2, size // 2 + size, size // 2 + size)))


# ==========================================
# 모양 파일
# ==========================================

def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def flat(name, held, texture=None):
    """texture: 모델과 이름이 다른 그림을 쓸 때. held: 손에 들었을 때의 각도, 자리, 크기. 오른손의 값이고 왼손은 뒤집어 만든다."""
    display = {}
    for view, (rotation, translation, scale) in held.items():
        x, y, z = rotation
        for hand, turned in (("righthand", [x, y, z]), ("lefthand", [x, -y, -z])):
            display[f"{view}_{hand}"] = {"rotation": turned, "translation": translation, "scale": scale}
    write(MODELS / f"{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"rpghud:item/equipment/{texture or name}"}, "display": display})


def thin(scale):
    """그림의 테두리가 검은색이라, 바닐라의 두께로 두면 옆에서 볼 때 까만 덩어리가 된다."""
    return [scale, scale, round(scale * 0.35, 3)]


# 바닐라의 모델과 같은 값에서 두께만 줄였다. 대검은 검보다 크게, 방패는 둥근 판이라 새로 정했다
FIRST = ([0, -90, 25], [1.13, 3.2, 1.13], thin(0.68))
HANDHELD = {"thirdperson": ([0, -90, 55], [0, 4, 0.5], thin(0.85)), "firstperson": FIRST}
HELD = {
    "sword": HANDHELD,
    "axe": HANDHELD,
    "staff": HANDHELD,
    "greatsword": {"thirdperson": ([0, -90, 55], [0, 6, 0.5], thin(1.15)), "firstperson": FIRST},
    "mace": {"thirdperson": ([0, -90, 55], [0, 4, 1], thin(1)), "firstperson": ([0, -90, 25], [0, 3, 0.8], thin(0.9))},
    "bow": {"thirdperson": ([-80, 260, -40], [-1, -2, 2.5], thin(0.9)), "firstperson": FIRST},
    "spear": HANDHELD,  # 손에서는 _in_hand를 쓴다
    "spear_in_hand": {"thirdperson": ([5, 270, -40], [0, 2, 2], thin(1.7)), "firstperson": ([-20, 90, -35], [3.13, 2, 0.13], thin(1.36))},
    "shield": {"thirdperson": ([0, -90, 0], [0, 4, 1.5], [1, 1, 1]), "firstperson": ([0, 0, 5], [-1, -2, 0], [0.9, 0.9, 0.9])},
    "shield_blocking": {"thirdperson": ([0, -90, 0], [0, 4, 1.5], [1, 1, 1]), "firstperson": ([0, 0, 0], [-4, 2, 0], [0.95, 0.95, 0.95])},
}


def model(name):
    return {"type": "minecraft:model", "model": name}


def bow(idle, pulling):
    return {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": model(idle),
            "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 0.05, "fallback": model(pulling + "_0"),
                        "entries": [{"threshold": 0.65, "model": model(pulling + "_1")}, {"threshold": 0.9, "model": model(pulling + "_2")}]}}


def spear(name):
    return {"type": "minecraft:select", "property": "minecraft:display_context", "fallback": model(name + "_in_hand"),
            "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": model(name)}]}


def solid_look(name):
    """models.py로 만든 3D 모델. 받은 그림이 있으면 가방에서는 그림을, 손과 바닥에서는 모델을 쓴다."""
    solid_model = model(f"rpghud:item/equipment/{name}_3d")
    if not (TEXTURES / f"{name}.png").exists():
        return solid_model
    return {"type": "minecraft:select", "property": "minecraft:display_context", "fallback": solid_model,
            "cases": [{"when": "gui", "model": model(f"rpghud:item/equipment/{name}")}]}


def look(name, kind):
    path = f"rpghud:item/equipment/{name}"
    if (MODELS / f"{name}_3d.json").exists():
        return solid_look(name)
    if kind == "bow":
        return bow(path, path + "_pulling")
    if kind == "spear":
        return spear(path)
    if kind == "shield":
        return {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": model(path), "on_true": model(path + "_blocking")}
    return model(path)


def vanilla_shield():
    special = lambda base: {"type": "minecraft:special", "base": f"minecraft:item/{base}", "model": {"type": "minecraft:shield"}}
    return {"type": "minecraft:condition", "property": "minecraft:using_item", "transformation": VANILLA_SHIELD,
            "on_false": special("shield"), "on_true": special("shield_blocking")}


def item_files():
    made = [(name, kind) for _, _, items in SHEETS.values() for name, kind, _ in items if (TEXTURES / f"{name}.png").exists()]
    made += [(name, "sword") for name in SOLID_ONLY if (MODELS / f"{name}_3d.json").exists()]
    cases = [{"when": f"rpgitem:{name}", "model": look(name, kind)} for name, kind in made]
    vanilla = {name: {"model": model(f"minecraft:item/{name}")} for name in SIMPLE}
    vanilla["bow"] = {"model": bow("minecraft:item/bow", "minecraft:item/bow_pulling")}
    vanilla["diamond_spear"] = {"model": spear("minecraft:item/diamond_spear"), "swap_animation_scale": 1.95}
    vanilla["shield"] = {"model": vanilla_shield()}
    for name, file in vanilla.items():
        file["model"] = {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0, "cases": cases, "fallback": file["model"]}
        write(ITEMS / f"{name}.json", file)


def make(name, kind, degrees, image):
    TEXTURES.mkdir(parents=True, exist_ok=True)
    icon = fit(turn(image, degrees), SIZE)
    icon.save(TEXTURES / f"{name}.png")
    flat(name, HELD[kind])
    if kind == "bow":
        for index, frame in enumerate(bow_frames(icon)):
            frame.save(TEXTURES / f"{name}_pulling_{index}.png")
            flat(f"{name}_pulling_{index}", HELD["bow"])
    if kind == "shield":
        flat(f"{name}_blocking", HELD["shield_blocking"], name)
    if kind == "spear":
        spear_in_hand(image, degrees).save(TEXTURES / f"{name}_in_hand.png")
        flat(f"{name}_in_hand", HELD["spear_in_hand"])


def main():
    for sheet, (columns, rows, items) in SHEETS.items():
        found = sorted(Path(sys.argv[1]).rglob(sheet + ".png"))
        if not found:
            print("없는 그림:", sheet)
            continue
        images = cells(clean(Image.open(found[0]).convert("RGBA")), columns, rows)
        for (name, kind, degrees), image in zip(items, images):
            if image is None:
                raise SystemExit(f"{sheet}: {name}의 칸이 비어 있습니다.")
            make(name, kind, degrees, image)
        print("넣은 그림:", sheet, len(items))
    item_files()


if __name__ == "__main__":
    main()
