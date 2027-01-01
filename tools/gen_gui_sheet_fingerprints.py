#!/usr/bin/env python3
"""Writes src/main/resources/legacyconnector/legacy/gui-sheet-fingerprints.txt, by which ModGuiSheets knows the parts of a mod's own
textures/gui/widgets.png and icons.png that are still Minecraft's old art. Fingerprints only, never pixels.

One line per part and picture: <sheet> <x> <y> <width> <height> <hash>, the hash being the first 16 hex digits of the SHA-1 over every pixel of
the part as big-endian ARGB, row by row, fully transparent pixels as 0. The parts are the ones ModGuiSheets.java and LegacyGuiIcons.java list; the
unit test checks that each of them has a line.

usage: tools/gen_gui_sheet_fingerprints.py <client jar> [<client jar> ...]   (1.6.4, 1.7.10, 1.12.2, 1.13.2, 1.14.4, 1.16.5 and 1.20.1)"""
import hashlib, io, os, sys, zipfile
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "legacyconnector", "legacy", "gui-sheet-fingerprints.txt")


def widgets():
    yield 0, 0, 182, 22
    yield 0, 22, 24, 23
    for y in (46, 66, 86):
        yield 0, y, 200, 20
    yield 24, 22, 29, 24
    yield 53, 22, 29, 24
    for y in (146, 166, 186):
        yield 0, y, 20, 20
        yield 20, y, 20, 20


def icons():
    yield 0, 0, 15, 15
    for y in (0, 45):
        for x in [16, 25] + list(range(52, 196, 9)):
            yield x, y, 9, 9
    for x in (16, 25, 34, 52, 88, 97):
        yield x, 9, 9, 9
    for x in (16, 25):
        yield x, 18, 9, 9
    for x in (16, 52, 61, 88, 97, 133):
        yield x, 27, 9, 9
    for y in (64, 69, 74, 84, 89):
        yield 0, y, 182, 5
    yield 0, 94, 18, 18
    yield 18, 94, 18, 18
    yield 36, 94, 16, 4
    yield 52, 94, 16, 4
    yield 68, 94, 16, 16
    for y in range(176, 217, 8):
        yield 0, y, 10, 8
    for y in range(176, 209, 8):
        yield 10, y, 10, 8


def main():
    lines = []
    for jar in sys.argv[1:]:
        with zipfile.ZipFile(jar) as z:
            for sheet, parts in (("widgets", widgets()), ("icons", icons())):
                image = Image.open(io.BytesIO(z.read("assets/minecraft/textures/gui/%s.png" % sheet))).convert("RGBA")
                assert image.size == (256, 256), (jar, sheet, image.size)
                for x, y, w, h in parts:
                    data = bytearray()
                    raw = image.crop((x, y, x + w, y + h)).tobytes()
                    for i in range(0, len(raw), 4):
                        r, g, b, a = raw[i:i + 4]
                        data += bytes((a, r, g, b)) if a else b"\0\0\0\0"
                    line = "%s %d %d %d %d %s" % (sheet, x, y, w, h, hashlib.sha1(bytes(data)).hexdigest()[:16])
                    if line not in lines:
                        lines.append(line)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("# written by tools/gen_gui_sheet_fingerprints.py\n" + "\n".join(lines) + "\n")
    print(len(lines), "fingerprints")


if __name__ == "__main__":
    main()
