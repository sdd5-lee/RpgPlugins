"""리소스팩의 그림을 모두 만든다. 실행: python3 RpgHud/art/hud.py

그림은 화면의 한 칸을 2픽셀로 그린다. 어디에 놓을지는 코드(Sprites.java)가 정한다.

창, 설명창, 메뉴 버튼, 바의 테두리, 레벨 문양은 여기서 그리지 않는다. pictures 폴더의 그림을 Pictures.java가 켤 때 맞춘다.
그 그림은 받은 원본을 art/pictures.py로 줄인 것이다.
"""
from pathlib import Path

from PIL import Image, ImageDraw

import icons

PACK = Path(__file__).resolve().parent.parent / "src/main/resources/pack"
HUD = PACK / "assets/rpghud/textures/hud"
ICON = PACK / "assets/rpghud/textures/icon"
SPRITES = PACK / "assets/minecraft/textures/gui/sprites"
PICTURES = PACK.parent / "pictures"

PIECES = (1, 2, 4, 8, 16, 32, 64)  # 채움을 이어 붙이는 조각의 너비

# 위에서 아래로 갈수록 바뀌는 색 네 개: 빛나는 윗줄, 위, 아래, 그늘진 아랫줄
FILLS = {
    "health": ((255, 150, 140), (232, 58, 58), (170, 20, 38), (112, 8, 26)),
    "danger": ((255, 226, 150), (255, 140, 60), (222, 62, 30), (150, 26, 16)),
    "trail": ((255, 255, 255), (255, 240, 200), (240, 212, 150), (200, 160, 100)),
    "heal": ((230, 255, 220), (150, 245, 140), (84, 206, 96), (40, 140, 60)),
    "shield": ((235, 250, 255), (150, 215, 255), (84, 160, 240), (40, 100, 190)),
    "elite": ((255, 236, 150), (250, 184, 60), (204, 116, 20), (138, 66, 6)),
    "exp": ((226, 255, 150), (150, 226, 60), (84, 160, 34), (44, 96, 20)),
}


def save(image, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def column(name, height):
    light, top, bottom, dark = FILLS[name]
    image = Image.new("RGB", (1, height))
    for y in range(height):
        t = y / max(1, height - 1)
        image.putpixel((0, y), tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)))
    edge = max(1, height // 8)
    for y in range(edge):
        image.putpixel((0, y), light)
        image.putpixel((0, height - 1 - y), dark)
    return image


def pieces(strip, widths=PIECES):
    """너비가 다른 조각을 한 줄에 하나씩 넣은 그림. strip은 세로로 자른 한 줄."""
    height = strip.height
    sheet = Image.new("RGBA", (max(widths) * 2, height * len(widths)))
    for row, width in enumerate(widths):
        sheet.paste(strip.resize((width * 2, height)), (0, row * height))
    return sheet


def panel(width, height, border=(214, 176, 96), dark_border=(120, 84, 34), radius=4):
    """금색 테두리를 두른 어두운 판. 크기는 픽셀."""
    image = Image.new("RGBA", (width, height))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle([0, 0, width - 1, height - 1], radius, fill=(10, 9, 14, 255))
    draw.rounded_rectangle([1, 1, width - 2, height - 2], radius - 1, fill=dark_border + (255,))
    draw.rounded_rectangle([1, 1, width - 2, height // 2], radius - 1, fill=border + (255,))
    draw.rounded_rectangle([2, 2, width - 3, height - 3], max(1, radius - 2), fill=(10, 9, 14, 255))
    draw.rectangle([4, 4, width - 5, height - 5], fill=(38, 26, 34, 255))
    draw.rectangle([4, 4, width - 5, 5], fill=(22, 14, 20, 255))
    return image


def health_bar():
    # 81x12칸. 안쪽은 77x8칸이고, 왼쪽 9칸은 하트가 덮는다. 테두리는 pictures/bar_frame.png다
    gloss = Image.new("RGBA", (162, 24))
    draw = ImageDraw.Draw(gloss)
    draw.rectangle([4, 6, 157, 9], fill=(255, 255, 255, 38))
    for part in (1, 2, 3):  # 25%마다 눈금
        x = 4 + 18 + round(136 * part / 4)
        draw.rectangle([x, 4, x, 19], fill=(0, 0, 0, 90))
    save(gloss, HUD / "health_gloss.png")
    pen = icons.Pen()
    icons.heart(pen, (240, 60, 66), 1.32, 8, 8.4)
    pen.circle(5.0, 5.4, 1.2, (255, 235, 235), 0)
    save(pen.image.resize((30, 30), Image.LANCZOS), HUD / "health_heart.png")
    for name in ("health", "danger", "trail", "heal", "exp"):
        save(pieces(column(name, 16)), HUD / f"health_{name}.png")
    save(pieces(column("shield", 6)), HUD / "health_shield.png")


def exp_bar():
    """체력바와 같은 크기. 10%마다 눈금이 있다."""
    gloss = Image.new("RGBA", (162, 24))
    draw = ImageDraw.Draw(gloss)
    draw.rectangle([4, 6, 157, 9], fill=(255, 255, 255, 38))
    for part in range(1, 10):
        x = 4 + round(154 * part / 10)
        draw.rectangle([x, 4, x, 19], fill=(0, 0, 0, 70))
    save(gloss, HUD / "exp_gloss.png")


def monster_bar():
    """64x8칸. 월드에 떠 있는 글자는 그림을 겹치면 어느 것이 앞인지 정해지지 않으므로, 테두리까지 든 조각을 옆으로 잇는다."""
    kinds = {"monster": (panel(128, 16, (190, 190, 200), (90, 90, 104), 3), "health"),
             "elite": (panel(128, 16, (255, 206, 90), (150, 96, 20), 3), "elite")}
    for kind, (frame, color) in kinds.items():
        save(frame.crop((0, 0, 4, 16)), HUD / f"{kind}_left.png")
        save(frame.crop((124, 0, 128, 16)), HUD / f"{kind}_right.png")
        empty = frame.crop((64, 0, 65, 16))
        for name, fill in (("empty", None), ("health", color), ("trail", "trail")):
            strip = empty.copy()
            if fill:
                strip.paste(column(fill, 8), (0, 4))
            save(pieces(strip, PIECES[:-1]), HUD / f"{kind}_{name}.png")


DIGITS = {
    "0": "111101101101111", "1": "010110010010111", "2": "111001111100111", "3": "111001111001111", "4": "101101111001001",
    "5": "111100111001111", "6": "111100111101111", "7": "111001001001001", "8": "111101111101111", "9": "111101111001111",
    "m": "000111111101101", "/": "001001010100100", "+": "000010111010000",
}


def digits():
    """버프의 남은 시간에 쓰는 3x5 숫자. 검은 테두리까지 5x7칸."""
    sheet = Image.new("RGBA", (10 * len(DIGITS), 14))
    for index, rows in enumerate(DIGITS.values()):
        small = Image.new("RGBA", (5, 7))
        dots = [(i % 3 + 1, i // 3 + 1) for i, on in enumerate(rows) if on == "1"]
        for x, y in dots:
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    small.putpixel((x + dx, y + dy), (12, 10, 16, 255))
        for x, y in dots:
            small.putpixel((x, y), (255, 255, 255, 255))
        sheet.paste(small.resize((10, 14), Image.NEAREST), (index * 10, 0))
    save(sheet, HUD / "digits.png")


def icon_overlays():
    # 시간이 지난 만큼 위에서부터 어두워진다. 1칸부터 13칸까지
    sheet = Image.new("RGBA", (32, 32 * 13))
    for step in range(1, 14):
        ImageDraw.Draw(sheet).rectangle([3, 32 * (step - 1) + 3, 28, 32 * (step - 1) + 2 + step * 2], fill=(6, 6, 14, 150))
    save(sheet, HUD / "icon_shade.png")
    blink = Image.new("RGBA", (32, 32))
    ImageDraw.Draw(blink).rounded_rectangle([1, 1, 30, 30], 4, fill=(255, 255, 255, 120))
    save(blink, HUD / "icon_blink.png")
    # 단계: 위쪽 테두리에 얹는 보석 1~3개
    for tier in (1, 2, 3):
        pen = icons.Pen()
        for i in range(tier):
            x = 8 + (i - (tier - 1) / 2) * 3.6
            pen.poly([(x, 0.6), (x + 1.7, 2.3), (x, 4.0), (x - 1.7, 2.3)], icons.GOLD, 0.6)
        save(pen.image.resize((32, 32), Image.LANCZOS), HUD / f"icon_tier_{tier}.png")


BOSS_BARS = {
    "red": FILLS["health"], "yellow": FILLS["elite"], "blue": FILLS["shield"], "green": FILLS["heal"],
    "white": ((255, 255, 255), (226, 230, 238), (168, 176, 190), (110, 118, 134)),
    "purple": ((240, 200, 255), (186, 104, 240), (116, 40, 180), (70, 16, 120)),
    "pink": ((255, 220, 240), (250, 130, 190), (206, 60, 134), (140, 26, 84)),
}


def boss_bars():
    # 182x5칸을 4배로 그린다
    width, height = 728, 20
    for color, (light, top, bottom, dark) in BOSS_BARS.items():
        back = Image.new("RGBA", (width, height))
        draw = ImageDraw.Draw(back)
        draw.rounded_rectangle([0, 0, width - 1, height - 1], 7, fill=(8, 8, 12, 255))
        draw.rounded_rectangle([1, 1, width - 2, height - 2], 6, fill=(196, 160, 88, 255))
        draw.rounded_rectangle([1, height // 2, width - 2, height - 2], 6, fill=(112, 80, 36, 255))
        draw.rounded_rectangle([4, 4, width - 5, height - 5], 3, fill=(24, 18, 26, 255))
        save(back, SPRITES / f"boss_bar/{color}_background.png")
        fill = Image.new("RGBA", (width, height))
        for y in range(5, height - 5):
            t = (y - 5) / (height - 11)
            row = light if y < 7 else dark if y > height - 8 else tuple(int(a + (b - a) * t) for a, b in zip(top, bottom))
            ImageDraw.Draw(fill).line([(5, y), (width - 6, y)], fill=row + (255,))
        save(fill, SPRITES / f"boss_bar/{color}_progress.png")


def vanilla_hearts():
    """바닐라 하트는 체력바 밑에 깔리는 붉은 칸으로 바꾼다. 체력바가 잠깐 안 보여도 남은 체력을 알 수 있다."""
    empty = Image.new("RGBA", (9, 9))
    for kind in ("container", "container_blinking", "container_hardcore", "container_hardcore_blinking"):
        save(empty, SPRITES / f"hud/heart/{kind}.png")
    for name in ("armor_empty", "armor_half", "armor_full"):
        save(empty, SPRITES / f"hud/{name}.png")
    colors = {"": "health", "poisoned_": "heal", "withered_": "danger", "frozen_": "shield", "absorbing_": "elite"}
    for prefix, color in colors.items():
        for hardcore in ("", "hardcore_"):
            for half, width in (("full", 9), ("half", 5)):
                cell = Image.new("RGBA", (9, 9))
                cell.paste(column(color, 5).resize((width, 5)), (0, 2))
                for blink in ("", "_blinking"):
                    save(cell, SPRITES / f"hud/heart/{prefix}{hardcore}{half}{blink}.png")


# ==========================================
# 메뉴 버튼의 글자
# ==========================================

# "메뉴"의 16x16 점 글자 두 개 (GNU Unifont, SIL OFL 1.1)
MENU_LABEL = ("0000000000123F9220922092209220F220922092209220921F92001200120012",
              "0000000010001000100010000FFC000000007FFF041004100410041004100410")


def menu_label():
    """메뉴 버튼에 얹는 글자. 한 점이 화면의 한 칸이다."""
    label = Image.new("RGBA", (33, 17))
    for shift, color in ((1, (30, 18, 8, 255)), (0, (255, 228, 150, 255))):
        for index, rows in enumerate(MENU_LABEL):
            for y in range(16):
                bits = int(rows[y * 4:y * 4 + 4], 16)
                for x in range(16):
                    if bits >> 15 - x & 1:
                        label.putpixel((index * 16 + x + shift, y + shift), color)
    return label


def main():
    for name in icons.ICONS:
        save(icons.draw(name), ICON / f"{name}.png")
    health_bar()
    exp_bar()
    monster_bar()
    digits()
    icon_overlays()
    boss_bars()
    vanilla_hearts()
    save(menu_label(), PICTURES / "menu_label.png")
    cover = icons.tile("boss")
    pen = icons.Pen()
    icons.heart(pen, icons.RED, 1.15, 8, 8.6)
    cover.alpha_composite(pen.image)
    save(cover.resize((128, 128), Image.LANCZOS), PACK / "pack.png")


if __name__ == "__main__":
    main()
