#!/usr/bin/env python3
"""Builds the test mods of scenario castle164 (#747): two Minecraft 1.6.4 ModLoader mods of our own in one jar, in that game's notch names. One places
iron ore, as ore mods do; the other builds a hollow box of planks into the rock at y 30 to 36 of every fourth chunk, with no chest in it: a building whose
walls the split deep layer took for ores.

The class files are compiled against stand-ins of the game's and ModLoader's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_castle_mod.py <out dir>      (writes <out dir>/lctestcastle-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import os
import subprocess
import sys
import tempfile
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # it is run with -I (suite_jars.download)
from gen_dimension_swap_mod import tool  # noqa: E402

STUBS = {
    # abw World; c is setBlock(x, y, z, id), f is setBlock(x, y, z, id, meta, flags)
    "BaseMod": "public abstract class BaseMod { public abstract String getVersion(); public abstract void load(); "
               "public void generateSurface(abw world, java.util.Random random, int x, int z) {} }",
    "abw": "public class abw { public boolean c(int x, int y, int z, int id) { return false; } "
           "public boolean f(int x, int y, int z, int id, int meta, int flags) { return false; } }",
}

MOD = {
    "mod_LcTestCastle": """public class mod_LcTestCastle extends BaseMod {
    public String getVersion() { return "1.0"; }
    public void load() {}
    public void generateSurface(abw world, java.util.Random random, int x, int z) {
        if (((x >> 4) & 3) != 0 || ((z >> 4) & 3) != 0) return;
        for (int dx = 0; dx < 12; dx++) {
            for (int dy = 0; dy < 7; dy++) {
                for (int dz = 0; dz < 12; dz++) {
                    boolean wall = dx == 0 || dx == 11 || dy == 0 || dy == 6 || dz == 0 || dz == 11;
                    world.c(x + 2 + dx, 30 + dy, z + 2 + dz, wall ? 5 : 0);
                }
            }
        }
        // a door as old generators write it: its id twice, one above the other, without the upper half's bit 8
        world.c(x + 7, 31, z + 7, 64);
        world.c(x + 7, 32, z + 7, 64);
        // and one as ItemDoor places it: it stays as it is
        world.f(x + 4, 31, z + 7, 64, 1, 2);
        world.f(x + 4, 32, z + 7, 64, 8, 2);
    }
}""",
    "mod_LcTestOres": """public class mod_LcTestOres extends BaseMod {
    public String getVersion() { return "1.0"; }
    public void load() {}
    public void generateSurface(abw world, java.util.Random random, int x, int z) {
        for (int i = 0; i < 20; i++) world.c(x + random.nextInt(16), random.nextInt(24), z + random.nextInt(16), 15);
    }
}""",
}


def write(folder, name, source):
    path = os.path.join(folder, name + ".java")
    with open(path, "w", encoding="utf-8") as f:
        f.write(source + "\n")
    return path


def main(out):
    with tempfile.TemporaryDirectory() as tmp:
        sources = [write(tmp, n, s) for n, s in list(STUBS.items()) + list(MOD.items())]
        classes = os.path.join(tmp, "classes")
        subprocess.run([tool("javac"), "-nowarn", "--release", "8", "-d", classes] + sources, check=True)
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, "lctestcastle-1.0.jar")
        with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
            # without it the jar's few references read as 1.4.7's names
            z.writestr("mcmod.info", '[{"modid": "lctestcastle", "name": "LcTestCastle", "mcversion": "1.6.4", "version": "1.0"}]')
            for name in MOD:
                z.write(os.path.join(classes, name + ".class"), name + ".class")
        print(jar)


if __name__ == "__main__":
    main(sys.argv[1])
