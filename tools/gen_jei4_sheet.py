#!/usr/bin/env python3
"""Draws the recipe backgrounds of JEI 4's (1.12.2) vanilla categories into jei4_gui_vanilla.png.

The layer's own drawing; only the places on the sheet are JEI 4's, since categories of mods cut their pieces out by number. The furnace flame
(82, 114) and arrow (82, 128) that are on the sheet already stay as they are; the empty ones are their outlines.

Usage: py -3 tools/gen_jei4_sheet.py
"""
import os
import struct
import zlib

SHEET = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "legacyconnector", "textures", "gui", "jei4_gui_vanilla.png")
SIZE = 256
DARK, LIGHT, FILL, EMPTY = (55, 55, 55, 255), (255, 255, 255, 255), (139, 139, 139, 255), (150, 150, 150, 255)


def read(path):
    data = open(path, "rb").read()
    at, raw = 8, b""
    while at < len(data):
        n, kind = struct.unpack(">I4s", data[at:at + 8])
        if kind == b"IHDR":
            w, h, depth, colour = struct.unpack(">IIBB", data[at + 8:at + 18])
            assert (w, h, depth, colour) == (SIZE, SIZE, 8, 6), "expected a 256x256 RGBA sheet"
        if kind == b"IDAT":
            raw += data[at + 8:at + 8 + n]
        at += n + 12
    raw = zlib.decompress(raw)
    rows, before, step = [], bytearray(SIZE * 4), SIZE * 4 + 1
    for y in range(SIZE):
        mode, line = raw[y * step], bytearray(raw[y * step + 1:(y + 1) * step])
        for i in range(len(line)):
            a, b, c = line[i - 4] if i >= 4 else 0, before[i], before[i - 4] if i >= 4 else 0
            p = a + b - c
            paeth = min((abs(p - a), 0, a), (abs(p - b), 1, b), (abs(p - c), 2, c))[2]
            line[i] = (line[i] + (0, a, b, (a + b) // 2, paeth)[mode]) & 255
        rows.append(line)
        before = line
    return [[tuple(row[x * 4:x * 4 + 4]) for x in range(SIZE)] for row in rows]


def write(path, px):
    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    raw = b"".join(b"\0" + b"".join(bytes(p) for p in row) for row in px)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def main():
    px = read(SHEET)

    def rect(x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                px[j][i] = c

    def slot(x, y, size=18):
        rect(x, y, size, size, FILL)
        rect(x, y, size - 1, 1, DARK)
        rect(x, y, 1, size - 1, DARK)
        rect(x + 1, y + size - 1, size - 1, 1, LIGHT)
        rect(x + size - 1, y + 1, 1, size - 1, LIGHT)

    def shape(u, v, w, h, x, y, c=EMPTY):
        """The outline of a piece of the sheet, filled with one colour."""
        for j in range(h):
            for i in range(w):
                if px[v + j][u + i][3] > 0:
                    px[y + j][x + i] = c

    rect(0, 0, 125, 114, (0, 0, 0, 0))
    rect(0, 114, 82, 54, (0, 0, 0, 0))
    rect(0, 168, 125, 18, (0, 0, 0, 0))
    rect(240, 0, 16, 16, (0, 0, 0, 0))

    # brewing, the moving pieces first: arrow downwards (64, 0), bubbles (73, 0), heat (64, 29)
    rect(67, 0, 3, 22, (220, 220, 220, 255))
    for j in range(6):
        rect(64 + min(j, 4), 22 + j, 9 - 2 * min(j, 4), 1, (220, 220, 220, 255))
    for n, (x, y, s) in enumerate(((3, 1, 3), (8, 4, 2), (5, 8, 3), (1, 12, 2), (7, 14, 3), (3, 18, 3), (8, 21, 2), (4, 25, 3))):
        rect(73 + x, y, s, s, (190, 215, 255, 255))
        rect(73 + x, y, 1, 1, LIGHT)
    rect(64, 29, 18, 4, (240, 170, 40, 255))
    rect(64, 29, 18, 1, (255, 225, 120, 255))
    # the brewing page itself is drawn one pixel lower than it lies here
    slot(0, 35)
    slot(23, 42)
    slot(46, 35)
    slot(23, 1)
    rect(31, 19, 2, 23, DARK)
    rect(18, 33, 28, 2, DARK)
    shape(64, 29, 18, 4, 5, 29)
    shape(64, 0, 9, 28, 42, 1)

    # crafting (0, 60)
    for i in range(9):
        slot(i % 3 * 18, 60 + i // 3 * 18)
    shape(82, 128, 24, 17, 60, 60 + 19)
    slot(90, 60 + 14, 26)

    # smelting (0, 114); the fuel page is its lower left part
    slot(0, 114)
    shape(82, 114, 14, 14, 1, 134)
    slot(0, 150)
    shape(82, 128, 24, 17, 24, 132)
    slot(56, 128, 26)

    # anvil (0, 168)
    slot(0, 168)
    rect(32, 170, 3, 13, EMPTY)
    rect(27, 175, 13, 3, EMPTY)
    slot(49, 168)
    shape(82, 128, 24, 17, 75, 168)
    slot(107, 168)

    # the sign of the information page (240, 0)
    for j in range(16):
        for i in range(16):
            d = (i - 7.5) ** 2 + (j - 7.5) ** 2
            if d <= 60:
                px[j][240 + i] = (60, 110, 200, 255) if d <= 44 else (30, 60, 120, 255)
    rect(247, 3, 2, 2, LIGHT)
    rect(247, 6, 2, 7, LIGHT)
    write(SHEET, px)


if __name__ == "__main__":
    main()
