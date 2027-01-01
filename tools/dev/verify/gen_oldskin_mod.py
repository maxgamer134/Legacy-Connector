#!/usr/bin/env python3
"""Builds the test mod of scenario oldskin152 (#786): a Minecraft 1.5.2 ModLoader mod of our own, in that game's notch names, with a set of armor whose texture
prefix comes from ModLoader.addArmor (files armor/lc_1.png and lc_2.png in the jar) and mob/pig.png, wolf.png and zombie.png that replace the game's. The
pictures are drawn here. A second jar, lctestplain, is the same mod without the mob files, for the pictures of the game's own. A third jar, lctestskinb173, is a Beta 1.7.3 ModLoader mod (no metadata, `mod_LcTestSkinB`) with the three mob files (scenario
oldskin-b173).

    py -3 tools/dev/verify/gen_oldskin_mod.py <out dir>      (writes <out dir>/lctestskin-1.0.jar, lctestplain-1.0.jar and lctestskinb173-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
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
    "ModLoader": "public class ModLoader { public static int addArmor(String prefix) { return 0; } }",
    # wk Item, uo ItemArmor, uq EnumArmorMaterial (c: IRON); wk.b is setUnlocalizedName
    "wk": "public class wk { public wk b(String name) { return this; } }",
    "uq": "public enum uq { c }",
    "uo": "public class uo extends wk { public uo(int id, uq material, int renderIndex, int armorType) {} }",
}

MOD = {
    "mod_LcTestSkin": """public class mod_LcTestSkin extends BaseMod {
    public static wk helmet, chest, legs, boots;
    public String getVersion() { return "1.0"; }
    public void load() {
        int armor = ModLoader.addArmor("lc");
        helmet = new uo(5100, uq.c, armor, 0).b("lcHelmet");
        chest = new uo(5101, uq.c, armor, 1).b("lcChest");
        legs = new uo(5102, uq.c, armor, 2).b("lcLegs");
        boots = new uo(5103, uq.c, armor, 3).b("lcBoots");
    }
}""",
}


def png(width, height, color):
    """A checkerboard of 2 px squares of the color and black."""
    rows = b"".join(b"\0" + b"".join(bytes(color if (x // 2 + y // 2) % 2 == 0 else (0, 0, 0)) + b"\xff" for x in range(width)) for y in range(height))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b"")


def main(out):
    with tempfile.TemporaryDirectory() as tmp:
        sources = []
        for name, source in list(STUBS.items()) + list(MOD.items()):
            sources.append(os.path.join(tmp, name + ".java"))
            with open(sources[-1], "w", encoding="utf-8") as f:
                f.write(source + "\n")
        classes = os.path.join(tmp, "classes")
        subprocess.run([tool("javac"), "-nowarn", "--release", "8", "-d", classes] + sources, check=True)
        os.makedirs(out, exist_ok=True)
        for jarname in ("lctestskin", "lctestplain"):
            jar = os.path.join(out, jarname + "-1.0.jar")
            with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
                z.writestr("mcmod.info", '[{"modid": "lctestskin", "name": "LcTestSkin", "mcversion": "1.5.2", "version": "1.0"}]')
                z.write(os.path.join(classes, "mod_LcTestSkin.class"), "mod_LcTestSkin.class")
                z.writestr("armor/lc_1.png", png(64, 32, (0, 255, 255)))
                z.writestr("armor/lc_2.png", png(64, 32, (255, 255, 0)))
                if jarname == "lctestskin":
                    z.writestr("mob/pig.png", png(64, 32, (255, 0, 255)))
                    z.writestr("mob/wolf.png", png(64, 32, (0, 255, 0)))
                    z.writestr("mob/zombie.png", png(64, 32, (255, 0, 0)))
            print(jar)
        print(beta(tmp, out))


def beta(tmp, out):
    """The Beta 1.7.3 jar: a mod_* class on that game's BaseMod (its own stub, apart from 1.5.2's) and the mob files."""
    sources = []
    for name, source in (("BaseMod", "public abstract class BaseMod { public abstract String Version(); }"),
                         ("mod_LcTestSkinB", 'public class mod_LcTestSkinB extends BaseMod { public String Version() { return "1.0"; } }')):
        folder = os.path.join(tmp, "b173")
        os.makedirs(folder, exist_ok=True)
        sources.append(os.path.join(folder, name + ".java"))
        with open(sources[-1], "w", encoding="utf-8") as f:
            f.write(source + "\n")
    classes = os.path.join(tmp, "b173", "classes")
    subprocess.run([tool("javac"), "-nowarn", "--release", "8", "-d", classes] + sources, check=True)
    jar = os.path.join(out, "lctestskinb173-1.0.jar")
    with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
        z.write(os.path.join(classes, "mod_LcTestSkinB.class"), "mod_LcTestSkinB.class")
        z.writestr("mob/pig.png", png(64, 32, (255, 0, 255)))
        z.writestr("mob/wolf.png", png(64, 32, (0, 255, 0)))
        z.writestr("mob/zombie.png", png(64, 32, (255, 0, 0)))
    return jar


if __name__ == "__main__":
    main(sys.argv[1])
