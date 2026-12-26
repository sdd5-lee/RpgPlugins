"""받은 그림을 플러그인에 넣을 크기로 줄인다. 실행: python3 RpgHud/art/pictures.py <그림 폴더>

폴더와 그 아래 폴더에서 이름이 같은 그림을 찾아 둘레의 투명한 곳을 잘라 내고 긴 변을 1024픽셀까지 줄인다.
게임의 크기와 자리에 맞추는 일은 Pictures.java가 하므로, 줄이지 않고 넣어도 모양은 같다. 플러그인 파일의 크기만 줄인다.
"""
import sys
from pathlib import Path

from PIL import Image

PICTURES = Path(__file__).resolve().parent.parent / "src/main/resources/pictures"
LARGEST = 1024
FAINT = 24
WHOLE = {"menu_icons"}  # 칸의 자리로 나누는 그림은 둘레를 자르지 않는다
OWN = {"menu_label"}  # hud.py가 그리는 것


def shrink(path):
    image = Image.open(path).convert("RGBA")
    if path.stem not in WHOLE:
        image = image.crop(image.getchannel("A").point(lambda a: 255 if a >= FAINT else 0).getbbox())
    scale = min(1, LARGEST / max(image.size))
    size = tuple(max(1, round(side * scale)) for side in image.size)
    return image.convert("RGBa").resize(size, Image.LANCZOS).convert("RGBA")


def main():
    names = {path.stem for path in PICTURES.glob("*.png")} - OWN
    found = {path.stem: path for path in sorted(Path(sys.argv[1]).rglob("*.png")) if path.stem in names}
    for name, path in found.items():
        shrink(path).save(PICTURES / f"{name}.png", optimize=True)
    print("넣은 그림:", ", ".join(sorted(found)) or "없음")
    print("없는 그림:", ", ".join(sorted(names - set(found))) or "없음")


if __name__ == "__main__":
    main()
