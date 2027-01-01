#!/usr/bin/env python3
"""Builds the test mod of scenario falling-builder1122: a Forge 1.12.2 jar, in SRG names, of our own code (#788).

- ``lctestbuild:builder``, a falling block (as MCreator's "has gravity" makes them), asks for an update tick when it is placed. The tick calls the game's first and then takes
  the block away and puts gold two blocks above its place: the structure generators of Exploration Expansion are blocks of this kind. ``LcBuilder.builds`` counts.
- ``lctestbuild:sand``, a falling block that does nothing else, has to fall as ever.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_falling_builder_mod.py <out dir>      (writes <out dir>/lctestbuild-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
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

N = "net.minecraft."
WORLD, POS, STATE, BLOCK = N + "world.World", N + "util.math.BlockPos", N + "block.state.IBlockState", N + "block.Block"
FML = "net/minecraftforge/fml/common/"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"

STUBS = dict([
    stub("net/minecraft/world/World", "public final boolean field_72995_K = false; public void func_175684_a(%s p, %s b, int d) {}"
         " public boolean func_175698_g(%s p) { return false; } public boolean func_175656_a(%s p, %s s) { return false; }" % (POS, BLOCK, POS, POS, STATE)),
    stub("net/minecraft/util/math/BlockPos", "public BlockPos func_177981_b(int n) { return null; } public int func_177956_o() { return 0; }"),
    stub("net/minecraft/block/state/IBlockState", "", "interface"),
    stub("net/minecraft/block/material/Material"),
    stub("net/minecraft/block/Block", "public Block(%sblock.material.Material m) {} public final %s func_176223_P() { return null; }"
         " public void func_176213_c(%s w, %s p, %s s) {} public void func_180650_b(%s w, %s p, %s s, java.util.Random r) {} public int func_149738_a(%s w) { return 10; }"
         % (N, STATE, WORLD, POS, STATE, WORLD, POS, STATE, WORLD), "class", "net.minecraftforge.registries.IForgeRegistryEntry.Impl<Block>"),
    stub("net/minecraft/block/BlockFalling", "public BlockFalling() { super(null); }", "class", BLOCK),
    stub("net/minecraft/init/Blocks", "public static final %s field_150340_R = null;" % BLOCK),
    ("net/minecraftforge/registries/IForgeRegistryEntry.java", "package net.minecraftforge.registries;\npublic interface IForgeRegistryEntry<V> {\n"
     "  class Impl<T extends IForgeRegistryEntry<T>> implements IForgeRegistryEntry<T> { public final T setRegistryName(String name) { return null; } }\n}\n"),
    stub("net/minecraftforge/registries/IForgeRegistry", "void register(V value);", "interface", generics="<V extends IForgeRegistryEntry<V>>"),
    stub(FML + "registry/ForgeRegistries", "public static final net.minecraftforge.registries.IForgeRegistry<%s> BLOCKS = null;" % BLOCK),
    stub(FML + "event/FMLPreInitializationEvent"),
    (FML + "Mod.java", "package net.minecraftforge.fml.common;\n" + RUNTIME + "\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  " + RUNTIME + " @interface EventHandler {}\n}\n"),
])

SOURCES = {
    "lctest/build/LcBuilder.java": """package lctest.build;
import java.util.Random;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
public class LcBuilder extends net.minecraft.block.BlockFalling {
    public static int builds;
    @Override public void func_176213_c(World w, BlockPos p, IBlockState s) {
        super.func_176213_c(w, p, s);
        w.func_175684_a(p, this, func_149738_a(w));
    }
    @Override public void func_180650_b(World w, BlockPos p, IBlockState s, Random r) {
        super.func_180650_b(w, p, s, r);
        w.func_175698_g(p);
        w.func_175656_a(p.func_177981_b(2), net.minecraft.init.Blocks.field_150340_R.func_176223_P());
        builds++;
        System.out.println("LCBUILD at " + p.func_177956_o());
    }
}
""",
    "lctest/build/LcSand.java": """package lctest.build;
public class LcSand extends net.minecraft.block.BlockFalling {
}
""",
    "lctest/build/LcBuild.java": """package lctest.build;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
@Mod(modid = "lctestbuild", name = "LC falling builder", version = "1.0")
public class LcBuild {
    @Mod.EventHandler public void pre(net.minecraftforge.fml.common.event.FMLPreInitializationEvent e) {
        ForgeRegistries.BLOCKS.register(new LcBuilder().setRegistryName("builder"));
        ForgeRegistries.BLOCKS.register(new LcSand().setRegistryName("sand"));
    }
}
""",
}

RESOURCES = {
    "mcmod.info": b'[{"modid": "lctestbuild", "name": "LC falling builder", "version": "1.0", "mcversion": "1.12.2"}]',
    "pack.mcmeta": b'{"pack": {"pack_format": 3, "description": "lctestbuild"}}',
}
for block, colour in (("builder", (255, 0, 255)), ("sand", (0, 255, 255))):
    RESOURCES["assets/lctestbuild/blockstates/%s.json" % block] = ('{"variants": {"normal": {"model": "lctestbuild:%s"}}}' % block).encode()
    RESOURCES["assets/lctestbuild/models/block/%s.json" % block] = ('{"parent": "block/cube_all", "textures": {"all": "lctestbuild:blocks/%s"}}' % block).encode()
    RESOURCES["assets/lctestbuild/textures/blocks/%s.png" % block] = png(*colour)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.join(sys.argv[1], "lctestbuild-1.0.jar")
    os.makedirs(sys.argv[1], exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        sources = dict(STUBS)
        sources.update(SOURCES)
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for name, data in sorted(RESOURCES.items()):
                z.writestr(name, data)
            for name in sorted(os.listdir(os.path.join(classes, "lctest", "build"))):
                z.write(os.path.join(classes, "lctest", "build", name), "lctest/build/" + name)
    print(out)


if __name__ == "__main__":
    main()
