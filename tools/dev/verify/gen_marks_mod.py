#!/usr/bin/env python3
"""Builds the test mods of the scenarios original-marks-*: a Forge 1.7.10 and a Forge 1.12.2 jar of our own code with one world generator, which counts its
runs per chunk (LcMarks.RUNS) and puts a gold block at y=180 of the chunk's middle, a diamond block where the gold one stands already. Run in the original
game first, it shows whether a converted world runs mods' generators again over the land that game populated (#770). A run for the deep layer below the old
floor is counted apart (LcMarks.DEEP): the layer makes it on purpose, and the frames that called the generator tell.

And those of the scenarios old-land-border-*: the same counting generator, which puts one bookshelf into its own chunk and into each of the eight around it
(LcMarks of lctest.reach1710 at y=200, of lctest.reach1122 at y=210), as a generator does that builds back over its chunk's edge.

The class files are compiled against stand-ins of Forge's and Minecraft's classes written here (names and descriptors only; they stay out of the jars).

    py -3 tools/dev/verify/gen_marks_mod.py <out dir>      (writes lctestmarks1710-1.0.jar, lctestmarks1122-1.0.jar and the two lctestreach jars; needs JDK 21's javac)
"""
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

def stub(name, body="", kind="class", extends="", implements="", generics=""):
    """One stand-in source: name is a binary name such as net/minecraft/world/entity/Entity."""
    package, simple = name.rsplit("/", 1)
    head = "public %s %s%s" % (kind, simple, generics)
    if extends:
        head += " extends " + extends
    if implements:
        head += " implements " + implements
    return name + ".java", "package %s;\n%s {\n%s\n}\n" % (package.replace("/", "."), head, body)


def javac():
    home = os.environ.get("JAVA_HOME")
    if home:
        for name in ("javac.exe", "javac"):
            path = os.path.join(home, "bin", name)
            if os.path.isfile(path):
                return path
    path = shutil.which("javac")
    if not path:
        sys.exit("javac not found: set JAVA_HOME to JDK 21")
    return path

RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) "


def fml_stubs(fml):
    dotted = fml.replace("/", ".")
    mod, text = stub(fml + "Mod", "String modid(); String version() default \"\";\n" + RUNTIME + "@interface EventHandler {}", kind="@interface")
    return [
        (mod, text.replace("public @interface", RUNTIME + "public @interface", 1)),
        stub(fml + "event/FMLInitializationEvent"),
        stub(fml + "registry/GameRegistry", "public static void registerWorldGenerator(" + dotted + "IWorldGenerator g, int weight) {}"),
    ]


STUBS = {
    "1710": dict(fml_stubs("cpw/mods/fml/common/") + [
        stub("cpw/mods/fml/common/IWorldGenerator", "void generate(java.util.Random r, int x, int z, net.minecraft.world.World w,\n"
             "net.minecraft.world.chunk.IChunkProvider g, net.minecraft.world.chunk.IChunkProvider p);", kind="interface"),
        stub("net/minecraft/world/chunk/IChunkProvider", kind="interface"),
        stub("net/minecraft/block/Block"),
        stub("net/minecraft/init/Blocks", "public static net.minecraft.block.Block field_150340_R, field_150484_ah, field_150342_X;"),
        stub("net/minecraft/world/World", "public net.minecraft.block.Block func_147439_a(int x, int y, int z) { return null; }\n"
             "public boolean func_147465_d(int x, int y, int z, net.minecraft.block.Block b, int meta, int flags) { return false; }"),
    ]),
    "1122": dict(fml_stubs("net/minecraftforge/fml/common/") + [
        stub("net/minecraftforge/fml/common/IWorldGenerator", "void generate(java.util.Random r, int x, int z, net.minecraft.world.World w,\n"
             "net.minecraft.world.gen.IChunkGenerator g, net.minecraft.world.chunk.IChunkProvider p);", kind="interface"),
        stub("net/minecraft/world/chunk/IChunkProvider", kind="interface"),
        stub("net/minecraft/world/gen/IChunkGenerator", kind="interface"),
        stub("net/minecraft/util/math/BlockPos", "public BlockPos(int x, int y, int z) {}"),
        stub("net/minecraft/block/state/IBlockState", "net.minecraft.block.Block func_177230_c();", kind="interface"),
        stub("net/minecraft/block/Block", "public final net.minecraft.block.state.IBlockState func_176223_P() { return null; }"),
        stub("net/minecraft/init/Blocks", "public static net.minecraft.block.Block field_150340_R, field_150484_ah, field_150342_X;"),
        stub("net/minecraft/world/World", "public net.minecraft.block.state.IBlockState func_180495_p(net.minecraft.util.math.BlockPos p) { return null; }\n"
             "public boolean func_180501_a(net.minecraft.util.math.BlockPos p, net.minecraft.block.state.IBlockState s, int flags) { return false; }"),
    ]),
}

MARK = {
    "1710": """int px = x * 16 + 8, pz = z * 16 + 8;
        world.func_147465_d(px, 180, pz, world.func_147439_a(px, 180, pz) == Blocks.field_150340_R ? Blocks.field_150484_ah : Blocks.field_150340_R, 0, 2);""",
    "1122": """net.minecraft.util.math.BlockPos at = new net.minecraft.util.math.BlockPos(x * 16 + 8, 180, z * 16 + 8);
        boolean again = world.func_180495_p(at).func_177230_c() == Blocks.field_150340_R;
        world.func_180501_a(at, (again ? Blocks.field_150484_ah : Blocks.field_150340_R).func_176223_P(), 2);""",
}

# one column a chunk, by where the chunk lies from the generator's: (chunk + d) * 16 + 7 + 3 * d
REACH = """if (runs == DEEP) return;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int px = (x + dx) * 16 + 7 + 3 * dx, pz = (z + dz) * 16 + 7 + 3 * dz;
            %s
        }"""
REACHES = {
    "1710": REACH % "world.func_147465_d(px, 200, pz, Blocks.field_150342_X, 0, 2);",
    "1122": REACH % "world.func_180501_a(new net.minecraft.util.math.BlockPos(px, 210, pz), Blocks.field_150342_X.func_176223_P(), 2);",
}

SOURCE = """package lctest.%(kind)s%(tag)s;

import %(fml)s.IWorldGenerator;
import %(fml)s.Mod;
import %(fml)s.event.FMLInitializationEvent;
import %(fml)s.registry.GameRegistry;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;

@Mod(modid = "lctest%(kind)s%(tag)s", version = "1.0")
public class LcMarks implements IWorldGenerator {
    /** Runs by "chunkX,chunkZ". */
    public static final Map<String, Integer> RUNS = new ConcurrentHashMap<String, Integer>(), DEEP = new ConcurrentHashMap<String, Integer>();

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        GameRegistry.registerWorldGenerator(this, 0);
    }

    @Override
    public void generate(Random random, int x, int z, World world, %(chunks)s generator, IChunkProvider provider) {
        Map<String, Integer> runs = RUNS;
        for (StackTraceElement frame : new Throwable().getStackTrace()) {
            if (frame.getClassName().contains("Deep") || frame.getMethodName().contains("Shifted")) runs = DEEP;
        }
        Integer before = runs.get(x + "," + z);
        runs.put(x + "," + z, before == null ? 1 : before + 1);
        %(mark)s
    }
}
"""
FAMILIES = {
    "1710": {"tag": "1710", "fml": "cpw.mods.fml.common", "chunks": "IChunkProvider", "mark": MARK["1710"], "mc": "1.7.10"},
    "1122": {"tag": "1122", "fml": "net.minecraftforge.fml.common", "chunks": "net.minecraft.world.gen.IChunkGenerator", "mark": MARK["1122"], "mc": "1.12.2"},
}


def build(tag, out, kind="marks"):
    family = dict(FAMILIES[tag], kind=kind)
    if kind == "reach":
        family["mark"] = REACHES[tag]
    name = "lctest" + kind + tag
    work = tempfile.mkdtemp(prefix="lctestmarks-")
    try:
        src, classes = os.path.join(work, "src"), os.path.join(work, "classes")
        sources = dict(STUBS[tag])
        sources["lctest/%s%s/LcMarks.java" % (kind, tag)] = SOURCE % family
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        # Java 6 class files are what 1.7.10 ran, and JDK 21 writes none older than 8: the original server runs on Java 8
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        jar = os.path.join(out, name + "-1.0.jar")
        with zipfile.ZipFile(jar, "w") as z:
            z.writestr("mcmod.info", '[{"modid":"%s","name":"LC test %s","version":"1.0","mcversion":"%s"}]' % (name, kind, family["mc"]))
            z.writestr("pack.mcmeta", '{"pack":{"pack_format":%d,"description":"lctestmarks"}}' % (1 if tag == "1710" else 3))
            z.write(os.path.join(classes, "lctest", kind + tag, "LcMarks.class"), "lctest/%s%s/LcMarks.class" % (kind, tag))
        print(jar)
    finally:
        shutil.rmtree(work, ignore_errors=True)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.abspath(sys.argv[1])
    os.makedirs(out, exist_ok=True)
    for tag in FAMILIES:
        build(tag, out)
        build(tag, out, "reach")


if __name__ == "__main__":
    main()
