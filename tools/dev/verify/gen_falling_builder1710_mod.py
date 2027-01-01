#!/usr/bin/env python3
"""Builds the test mod of scenario falling-builder1710: gen_falling_builder_mod.py's two falling blocks as a Minecraft 1.7.10 mod, in SRG names (#788).

- ``lctestbuild17:builder`` calls the game's update tick, then takes the block away and puts gold two blocks above its place. ``LcBuilder.builds`` counts.
- ``lctestbuild17:sand``, a falling block that does nothing else, has to fall as ever.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_falling_builder1710_mod.py <out dir>      (writes <out dir>/lctestbuild17-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import importlib.util
import os
import subprocess
import sys
import tempfile
import zipfile

# generators are run with python -I, which leaves this folder out of the import path: the one neighbour this needs is named
_spec = importlib.util.spec_from_file_location("gen_throw_mod", os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_throw_mod.py"))
_throw = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_throw)
javac, png, stub = _throw.javac, _throw.png, _throw.stub

BLOCK, WORLD = "net.minecraft.block.Block", "net.minecraft.world.World"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"
STUBS = dict([
    stub("net/minecraft/world/World", "public boolean field_72995_K; public void func_147464_a(int x, int y, int z, %s b, int d) {}"
         " public boolean func_147468_f(int x, int y, int z) { return false; } public boolean func_147449_b(int x, int y, int z, %s b) { return false; }" % (BLOCK, BLOCK)),
    stub("net/minecraft/block/Block", "public void func_149726_b(%s w, int x, int y, int z) {} public void func_149674_a(%s w, int x, int y, int z, java.util.Random r) {}"
         " public int func_149738_a(%s w) { return 10; } public Block func_149663_c(String n) { return this; } public Block func_149658_d(String n) { return this; }"
         % (WORLD, WORLD, WORLD)),
    stub("net/minecraft/block/BlockFalling", extends=BLOCK),
    stub("net/minecraft/init/Blocks", "public static final %s field_150340_R = null;" % BLOCK),
    stub("cpw/mods/fml/common/registry/GameRegistry", "public static %s registerBlock(%s b, String n) { return b; }" % (BLOCK, BLOCK)),
    stub("cpw/mods/fml/common/event/FMLPreInitializationEvent"),
    ("cpw/mods/fml/common/Mod.java", "package cpw.mods.fml.common;\n" + RUNTIME + "\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  " + RUNTIME + " @interface EventHandler {}\n}\n"),
])
SOURCES = {
    "lctest/build17/LcBuilder.java": """package lctest.build17;
import java.util.Random;
import net.minecraft.world.World;
public class LcBuilder extends net.minecraft.block.BlockFalling {
    public static int builds;
    @Override public void func_149726_b(World w, int x, int y, int z) {
        super.func_149726_b(w, x, y, z);
        w.func_147464_a(x, y, z, this, func_149738_a(w));
    }
    @Override public void func_149674_a(World w, int x, int y, int z, Random r) {
        super.func_149674_a(w, x, y, z, r);
        w.func_147468_f(x, y, z);
        w.func_147449_b(x, y + 2, z, net.minecraft.init.Blocks.field_150340_R);
        builds++;
        System.out.println("LCBUILD at " + y);
    }
}
""",
    "lctest/build17/LcSand.java": """package lctest.build17;
public class LcSand extends net.minecraft.block.BlockFalling {
}
""",
    "lctest/build17/LcBuild.java": """package lctest.build17;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.registry.GameRegistry;
@Mod(modid = "lctestbuild17", name = "LC falling builder", version = "1.0")
public class LcBuild {
    @Mod.EventHandler public void pre(cpw.mods.fml.common.event.FMLPreInitializationEvent e) {
        GameRegistry.registerBlock(new LcBuilder().func_149663_c("lcbuilder").func_149658_d("lctestbuild17:builder"), "builder");
        GameRegistry.registerBlock(new LcSand().func_149663_c("lcsand").func_149658_d("lctestbuild17:sand"), "sand");
    }
}
""",
}
RESOURCES = {
    "mcmod.info": b'[{"modid": "lctestbuild17", "name": "LC falling builder", "version": "1.0", "mcversion": "1.7.10"}]',
    "assets/lctestbuild17/textures/blocks/builder.png": png(255, 0, 255),
    "assets/lctestbuild17/textures/blocks/sand.png": png(0, 255, 255),
}


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.join(sys.argv[1], "lctestbuild17-1.0.jar")
    os.makedirs(sys.argv[1], exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        sources = {**STUBS, **SOURCES}
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for name, data in sorted(RESOURCES.items()):
                z.writestr(name, data)
            for name in sorted(SOURCES):
                z.write(os.path.join(classes, name[:-5] + ".class"), name[:-5] + ".class")
    print(out)


if __name__ == "__main__":
    main()
