#!/usr/bin/env python3
"""Paints the observateur texture and writes the two item models.

Run from the repo root. Output lands in src/main/resources/pack/.
The figure is built in the item-model grid, where 16 units are one block.
Feet sit on y=0, and the south face (+Z) is the one turned toward the player.
"""

import json
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PACK = ROOT / "src" / "main" / "resources" / "pack"
TEXTURE = PACK / "assets" / "regard" / "textures" / "entity" / "observateur.png"
MODELS = PACK / "assets" / "regard" / "models" / "entity"

W = H = 64

HEAD_TILT = {"angle": -22.5, "axis": "z", "origin": [0, 33, 0]}
SCREAM_TILT = {"angle": 22.5, "axis": "x", "origin": [0, 36, 0]}


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))


def clamp_color(r, g, b, a=255):
    return (
        max(0, min(255, int(r))),
        max(0, min(255, int(g))),
        max(0, min(255, int(b))),
        a,
    )


def noise(x, y):
    n = (x * 73 + y * 19) ^ (x * 131 + y * 17)
    return ((n * 1103515245 + 12345) >> 8) & 255


def flesh(x, y):
    n = noise(x, y)
    r = 176 + (n % 23) - 14
    g = 162 + ((n // 3) % 19) - 12
    b = 146 + ((n // 5) % 15) - 10
    if noise(x // 2, y // 3) < 36:
        r, g, b = r - 48, g - 34, b - 18
    if noise(x + 4, y // 2) < 16:
        r, g, b = 58, 50, 48
    if (x + y * 3) % 17 == 0:
        r, g, b = r - 20, g - 8, b - 16
    return clamp_color(r, g, b)


def paint_base(img):
    for y in range(H):
        for x in range(W):
            img[y][x] = flesh(x, y)


def put(img, x, y, color):
    if 0 <= x < W and 0 <= y < H:
        img[y][x] = color


def fill(img, x0, y0, x1, y1, color):
    for y in range(y0, y1):
        for x in range(x0, x1):
            put(img, x, y, color)


def paint_face(img):
    """9x12 face at (0, 0). Two uneven sockets and a cut that is not quite a smile."""
    skin = (214, 204, 190, 255)
    pale = (232, 224, 210, 255)
    shadow = (92, 74, 70, 255)
    hole = (18, 12, 14, 255)
    bruise = (112, 78, 86, 255)
    cut = (28, 8, 12, 255)
    fill(img, 0, 0, 9, 12, skin)
    for x in range(9):
        put(img, x, 0, pale)
        put(img, x, 1, pale)
    for x in range(1, 8):
        put(img, x, 2, shadow)
    # Left socket sits higher than the right one.
    fill(img, 1, 3, 3, 6, hole)
    fill(img, 5, 4, 8, 7, hole)
    put(img, 2, 4, bruise)
    put(img, 6, 5, bruise)
    for x in range(9):
        put(img, x, 8, mix(skin, shadow, 0.35))
    for x in range(1, 8):
        put(img, x, 9, cut)
    put(img, 0, 9, skin)
    put(img, 8, 9, cut)
    put(img, 7, 10, bruise)
    put(img, 2, 11, shadow)


def paint_back_face(img):
    """A second, unfinished face on the back of the skull, at (10, 0)."""
    skin = (198, 186, 172, 255)
    hole = (12, 8, 10, 255)
    seam = (70, 48, 52, 255)
    fill(img, 10, 0, 19, 12, skin)
    fill(img, 13, 3, 16, 7, hole)
    for y in range(1, 11):
        put(img, 12, y, seam)
    for x in range(11, 17):
        put(img, x, 9, seam)


def paint_eye(img):
    pale = (246, 236, 224, 255)
    coal = (150, 28, 24, 255)
    core = (48, 6, 8, 255)
    fill(img, 56, 0, 60, 4, pale)
    fill(img, 57, 1, 59, 3, coal)
    put(img, 57, 1, core)
    put(img, 58, 2, core)


def paint_black(img):
    fill(img, 62, 62, 64, 64, (8, 6, 8, 255))


def paint_body_marks(img):
    rib = (86, 70, 66, 255)
    pit = (42, 32, 34, 255)
    # Torso front is (0, 24) size 6x17.
    for row in (27, 30, 33, 36):
        for x in range(1, 5):
            put(img, x, row, rib)
    fill(img, 2, 31, 4, 35, pit)
    # Arm ends, regions start at y=16.
    for x in range(40, 46):
        put(img, x, 37, (48, 36, 34, 255))
        put(img, x, 38, (36, 28, 28, 255))


def write_png(path, img):
    raw = b"".join(b"\x00" + bytes(channel for pixel in row for channel in pixel) for row in img)
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", W, H, 8, 6, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(png)


def element(box_from, box_to, faces, rotation=None, shade=True, texture="#skin"):
    painted = {}
    for face, uv in faces.items():
        painted[face] = {"uv": uv, "texture": texture}
    node = {"from": box_from, "to": box_to, "shade": shade, "faces": painted}
    if rotation is not None:
        node["rotation"] = rotation
    return node


def body_elements():
    return [
        element([-3, 0, -2], [-1, 16, 2], {
            "south": [48, 16, 50, 32],
            "north": [48, 16, 50, 32],
            "east": [50, 16, 54, 32],
            "west": [50, 16, 54, 32],
            "up": [48, 12, 50, 16],
            "down": [48, 12, 50, 16],
        }),
        element([1, 0, -2], [3, 16, 2], {
            "south": [48, 16, 50, 32],
            "north": [48, 16, 50, 32],
            "east": [50, 16, 54, 32],
            "west": [50, 16, 54, 32],
            "up": [48, 12, 50, 16],
            "down": [48, 12, 50, 16],
        }),
        element([-3, 15, -2], [3, 32, 2], {
            "south": [0, 24, 6, 41],
            "north": [6, 24, 12, 41],
            "east": [12, 24, 16, 41],
            "west": [12, 24, 16, 41],
            "up": [0, 41, 6, 45],
            "down": [6, 41, 12, 45],
        }),
        element([-5, 9, -1], [-3, 31, 1], {
            "south": [40, 16, 42, 38],
            "north": [42, 16, 44, 38],
            "east": [44, 16, 46, 38],
            "west": [44, 16, 46, 38],
            "up": [40, 14, 42, 16],
            "down": [42, 38, 44, 40],
        }),
        element([3, 5, -1], [5, 32, 1], {
            "south": [40, 16, 42, 43],
            "north": [42, 16, 44, 43],
            "east": [44, 16, 46, 43],
            "west": [44, 16, 46, 43],
            "up": [40, 14, 42, 16],
            "down": [42, 43, 44, 45],
        }),
    ]


def head_elements(rotation, mouth):
    eyes = [
        element([-3.2, 39.2, 4.05], [-1.1, 41.3, 4.62], {
            "south": [56, 0, 60, 4],
            "north": [56, 0, 60, 4],
            "east": [56, 0, 58, 4],
            "west": [56, 0, 58, 4],
            "up": [56, 0, 60, 2],
            "down": [56, 0, 60, 2],
        }, rotation, shade=False, texture="#eye"),
        element([0.4, 37.4, 4.05], [3.1, 40.6, 4.7], {
            "south": [56, 0, 60, 4],
            "north": [56, 0, 60, 4],
            "east": [56, 0, 58, 4],
            "west": [56, 0, 58, 4],
            "up": [56, 0, 60, 2],
            "down": [56, 0, 60, 2],
        }, rotation, shade=False, texture="#eye"),
        element([-1.1, 38.4, -4.7], [1.2, 40.4, -4.05], {
            "south": [56, 0, 60, 4],
            "north": [56, 0, 60, 4],
            "east": [56, 0, 58, 4],
            "west": [56, 0, 58, 4],
            "up": [56, 0, 60, 2],
            "down": [56, 0, 60, 2],
        }, rotation, shade=False, texture="#eye"),
    ]
    return [
        element([-1, 31, -1], [1, 34, 1], {
            "south": [20, 0, 22, 3],
            "north": [22, 0, 24, 3],
            "east": [24, 0, 26, 3],
            "west": [26, 0, 28, 3],
            "up": [20, 3, 22, 5],
            "down": [22, 3, 24, 5],
        }, rotation),
        element([-4, 32, -4], [5, 44, 4], {
            "south": [0, 0, 9, 12],
            "north": [10, 0, 19, 12],
            "east": [20, 0, 28, 12],
            "west": [28, 0, 36, 12],
            "up": [0, 13, 9, 21],
            "down": [10, 13, 19, 21],
        }, rotation),
        element(mouth[0], mouth[1], {
            "south": [62, 62, 64, 64],
            "north": [62, 62, 64, 64],
            "east": [62, 62, 64, 64],
            "west": [62, 62, 64, 64],
            "up": [62, 62, 64, 64],
            "down": [62, 62, 64, 64],
        }, rotation),
        *eyes,
    ]


def model(elements):
    return {
        "textures": {
            "skin": "regard:entity/observateur",
            "eye": "regard:entity/observateur",
        },
        "ambientocclusion": False,
        "elements": elements,
    }


def main():
    img = [[(0, 0, 0, 255) for _ in range(W)] for _ in range(H)]
    paint_base(img)
    paint_face(img)
    paint_back_face(img)
    paint_eye(img)
    paint_black(img)
    paint_body_marks(img)
    write_png(TEXTURE, img)

    calm_mouth = ([-2.2, 35.15, 4.0], [2.4, 36.15, 4.55])
    scream_mouth = ([-1.6, 33.6, 3.2], [2.2, 39.2, 4.7])
    calm = model(body_elements() + head_elements(HEAD_TILT, calm_mouth))
    scream = model(body_elements() + head_elements(SCREAM_TILT, scream_mouth))
    MODELS.mkdir(parents=True, exist_ok=True)
    (MODELS / "observateur.json").write_text(json.dumps(calm, indent=2) + "\n", encoding="utf-8")
    (MODELS / "observateur_cri.json").write_text(json.dumps(scream, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {TEXTURE.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
