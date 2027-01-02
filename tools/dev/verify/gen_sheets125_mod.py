#!/usr/bin/env python3
"""Builds the test mod of scenario sheets125: a Minecraft 1.2.5 jar mod of our own, in that game's notch names, that numbers its sprite sheets the way a jar mod
with edited game classes does (#937). Its copies of Item and Block add a sheet number with a setter and a getter, its copy of a renderer builds
"/gui/items" + n + ".png" and "/terrain" + n + ".png" from the getters. It has an item on sheet 1 of items, a block on sheet 1 of terrain, and a block whose
picture it drew into a place of its own copy of terrain.png that the game left empty. Each picture is one colored tile.

The class files are compiled against stand-ins of the game's and ModLoader's classes written here (names and descriptors only; of the game's, only the three
edited classes go into the jar).

    py -3 tools/dev/verify/gen_sheets125_mod.py <out dir>      (writes <out dir>/lctestsheet-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import os
import struct
import subprocess
import sys
import tempfile
import zipfile
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # it is run with -I (suite_jars.download)
from gen_dimension_swap_mod import tool  # noqa: E402

STUBS = {
    "BaseMod": "public abstract class BaseMod { public abstract String getVersion(); public abstract void load(); }",
    "ModLoader": "public class ModLoader { public static void registerBlock(pb b) {} }",
    "acn": "public class acn {}",
}

# the jar's copies of game classes: Block, Item and a renderer, with what the mod added to them
EDITED = {
    "pb": """public class pb {
    public static pb[] m;
    public acn cd;
    public int textureID;
    public pb(int id, int icon, acn material) {}
    public pb a(String name) { return this; }
    public pb setBlockTextureID(int sheet) { textureID = sheet; return this; }
    public int getBlockTextureID() { return textureID; }
}""",
    "yr": """public class yr {
    public int textureID;
    public yr(int id) {}
    public yr a(String name) { return this; }
    public yr c(int column, int row) { return this; }
    public yr setItemTextureID(int sheet) { textureID = sheet; return this; }
    public int getItemTextureID() { return textureID; }
}""",
    "cw": """public class cw {
    public String itemSheet(yr item) { return "/gui/items" + item.getItemTextureID() + ".png"; }
    public String blockSheet(pb block) { return "/terrain" + block.getBlockTextureID() + ".png"; }
}""",
}

MOD = {
    "mod_LcTestSheet": """public class mod_LcTestSheet extends BaseMod {
    public String getVersion() { return "1.0"; }
    public void load() {
        acn wood = pb.m[5].cd;
        new yr(6100).a("lcSheetItem").c(11, 1).setItemTextureID(1);
        pb one = new BlockLcSheet(180, 3, wood).a("lcSheetBlock").setBlockTextureID(1);
        pb drawn = new BlockLcSheet(181, 26, wood).a("lcSheetDrawn");
        ModLoader.registerBlock(one);
        ModLoader.registerBlock(drawn);
    }
}""",
    "BlockLcSheet": """public class BlockLcSheet extends pb {
    public BlockLcSheet(int id, int icon, acn material) { super(id, icon, material); }
}""",
}

# file in the jar -> the tile that is drawn and its color
SHEETS = {"gui/items1.png": (27, (255, 0, 255)), "terrain1.png": (3, (0, 255, 255)), "terrain.png": (26, (255, 128, 0))}


def sheet(tile, color):
    """A 256x256 RGBA PNG, transparent but for one 16x16 tile."""
    rows = bytearray()
    for y in range(256):
        rows.append(0)
        for x in range(256):
            rows.extend(color + (255,) if x // 16 == tile % 16 and y // 16 == tile // 16 else (0, 0, 0, 0))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 256, 256, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(bytes(rows))) + chunk(b"IEND", b"")


def write(folder, name, source):
    path = os.path.join(folder, name + ".java")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(source + "\n")
    return path


def main(out):
    with tempfile.TemporaryDirectory() as tmp:
        sources = [write(os.path.join(tmp, "src"), n, s) for n, s in list(STUBS.items()) + list(EDITED.items()) + list(MOD.items())]
        classes = os.path.join(tmp, "classes")
        subprocess.run([tool("javac"), "-nowarn", "--release", "8", "-d", classes] + sources, check=True)
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, "lctestsheet-1.0.jar")
        with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
            for name in list(EDITED) + list(MOD):
                z.write(os.path.join(classes, name + ".class"), name + ".class")
            for name, (tile, color) in SHEETS.items():
                z.writestr(name, sheet(tile, color))
        print(jar)


if __name__ == "__main__":
    main(sys.argv[1])
