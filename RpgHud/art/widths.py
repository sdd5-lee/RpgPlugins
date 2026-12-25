"""글자의 너비 표(widths.bin)를 만든다. 액션바의 글은 가운데로 맞춰지므로, 서버가 글의 너비를 알아야 체력바를 같은 자리에 그린다.

실행: python3 RpgHud/art/widths.py <클라이언트 jar> <unifont.hex>
마인크래프트의 글꼴이 바뀌면 다시 만든다. 값은 다음 글자까지의 칸 수이고, 128을 더한 글자는 유니폰트다(굵게 하면 0.5칸 넓어진다).
"""
import io
import json
import sys
import zipfile
from pathlib import Path

from PIL import Image

RESOURCES = Path(__file__).resolve().parent.parent / "src/main/resources"
# unifont.json의 size_overrides. 글자의 왼쪽과 오른쪽 끝을 정해 둔 범위
OVERRIDES = [(0x3001, 0x30FF, 0, 15), (0x3200, 0x9FFF, 0, 15), (0x1100, 0x11FF, 0, 15), (0x3130, 0x318F, 0, 15),
             (0xAC00, 0xD7AF, 1, 15), (0xF900, 0xFAFF, 0, 15), (0xFF01, 0xFF5E, 0, 15)]


def unifont(path, table):
    for line in open(path):
        code, bits = line.strip().split(":")
        code = int(code, 16)
        if code > 0xFFFF:
            continue
        digits = len(bits) // 16
        columns = 0
        for i in range(16):
            columns |= int(bits[i * digits:(i + 1) * digits], 16)
        size = digits * 4
        used = [i for i in range(size) if columns >> (size - 1 - i) & 1]
        left, right = (used[0], used[-1]) if used else (0, size - 1)
        for start, end, l, r in OVERRIDES:
            if start <= code <= end:
                left, right = l, r
        table[code] = 128 + (right - left + 1) // 2 + 1


def bitmaps(jar, table):
    providers = json.loads(jar.read("assets/minecraft/font/include/default.json"))["providers"]
    for provider in reversed(providers):  # 앞에 적힌 것이 이긴다
        rows = provider["chars"]
        image = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/" + provider["file"].split(":")[1]))).convert("RGBA")
        alpha = image.getchannel("A")
        width, height = image.width // len(rows[0]), image.height // len(rows)
        scale = provider.get("height", 8) / height
        for y, row in enumerate(rows):
            for x, char in enumerate(row):
                if char == "\0" or ord(char) > 0xFFFF:
                    continue
                box = alpha.crop((x * width, y * height, (x + 1) * width, (y + 1) * height)).getbbox()
                table[ord(char)] = int(0.5 + (box[2] if box else 0) * scale) + 1


def main():
    table = bytearray(0x10000)
    unifont(sys.argv[2], table)
    bitmaps(zipfile.ZipFile(sys.argv[1]), table)
    table[ord(" ")] = 4
    table[0x200C] = 0
    (RESOURCES / "widths.bin").write_bytes(table)


if __name__ == "__main__":
    main()
