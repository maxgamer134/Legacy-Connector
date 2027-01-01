#!/usr/bin/env python3
"""Builds the test mod of scenario shelf125: a Minecraft 1.2.5 ModLoader mod of our own, in that game's notch names, with a block whose tile entity holds two
stacks and whose tile entity renderer draws them above the block: a flat icon from items.png or terrain.png (Tessellator) and, for a block, renderBlockAsItem.
Single player of 1.2.5 had one world, so such a mod sends nothing to a client: the stacks the server holds have to reach the client's tile entity.

The class files are compiled against stand-ins of the game's and ModLoader's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_shelf_mod.py <out dir>      (writes <out dir>/lctestshelf-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import os
import subprocess
import sys
import tempfile
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # it is run with -I (suite_jars.download)
from gen_dimension_swap_mod import tool  # noqa: E402

STUBS = {
    # pb Block, agy BlockContainer, acn Material, kw TileEntity, aar TileEntitySpecialRenderer, aan ItemStack, yr Item, adz Tessellator, vl RenderBlocks
    "BaseMod": "public abstract class BaseMod { public abstract String getVersion(); public abstract void load(); }",
    "ModLoader": "public class ModLoader { public static void registerBlock(pb b) {} public static void registerTileEntity(Class c, String n, aar r) {} }",
    "acn": "public class acn {}",
    "pb": "public class pb { public static pb[] m; public int bN; public acn cd; public boolean a() { return true; } public int d() { return 0; } }",
    "agy": "public abstract class agy extends pb { protected agy(int id, int icon, acn material) {} public abstract kw u_(); }",
    "kw": "public class kw {}",
    "aar": "public abstract class aar { public abstract void a(kw t, double x, double y, double z, float part); protected void a(String texture) {} }",
    "aan": "public class aan { public int c; public int b() { return 0; } public int i() { return 0; } public yr a() { return null; } }",
    "yr": "public class yr { public static yr[] e; public boolean c() { return false; } public int b(int damage, int pass) { return 0; } }",
    "adz": "public class adz { public static adz a; public void b() {} public void b(float x, float y, float z) {} "
           "public void a(double x, double y, double z, double u, double v) {} public int a() { return 0; } }",
    "vl": "public class vl { public void a(pb block, int meta, float brightness) {} public static boolean a(int renderType) { return true; } }",
    "org/lwjgl/opengl/GL11": "package org.lwjgl.opengl; public class GL11 { public static void glPushMatrix() {} public static void glPopMatrix() {} "
                             "public static void glTranslatef(float x, float y, float z) {} public static void glDisable(int c) {} public static void glEnable(int c) {} public static void glColor4f(float r, float g, float b, float a) {} }",
}

MOD = {
    "mod_LcTestShelf": """public class mod_LcTestShelf extends BaseMod {
    public String getVersion() { return "1.0"; }
    public void load() {
        pb planks = pb.m[5];
        ModLoader.registerBlock(new BlockLcShelf(178, planks.bN, planks.cd));
        ModLoader.registerTileEntity(TileLcShelf.class, "LcTestShelf", new RenderLcShelf());
    }
}""",
    "BlockLcShelf": """public class BlockLcShelf extends agy {
    public BlockLcShelf(int id, int icon, acn material) { super(id, icon, material); }
    public kw u_() { return new TileLcShelf(); }
    // no opaque cube (isOpaqueCube), as a shelf: a tile entity renderer is lit by its own position, which is dark inside a solid block
    public boolean a() { return false; }
}""",
    "TileLcShelf": """public class TileLcShelf extends kw {
    public aan[] items = new aan[4];
}""",
    "RenderLcShelf": """import org.lwjgl.opengl.GL11;
public class RenderLcShelf extends aar {
    private final vl blocks = new vl();
    public void a(kw tile, double x, double y, double z, float part) {
        TileLcShelf shelf = (TileLcShelf) tile;
        for (int i = 0; i < shelf.items.length; i++) {
            aan stack = shelf.items[i];
            if (stack == null) continue;
            if (yr.e[stack.c] == null) continue;
            GL11.glPushMatrix();
            // the second two sit a row above the first two
            GL11.glTranslatef((float) x + 0.25F + 0.5F * (i % 2), (float) y + 1.5F + 0.6F * (i / 2), (float) z + 0.5F);
            // as Risugami's Shelf draws them: a block of a three dimensional render type as a block, everything else (a lever, a torch) as its flat icon
            if (stack.c < 256 && vl.a(pb.m[stack.c].d())) {
                a("/terrain.png");
                blocks.a(pb.m[stack.c], stack.i(), 1.0F);
            } else {
                a(stack.c < 256 ? "/terrain.png" : "/gui/items.png");
                int color = stack.a().c() ? stack.a().b(stack.i(), 1) : yr.e[stack.c].b(stack.i(), 0);
                GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
                icon(stack.b());
            }
            GL11.glPopMatrix();
        }
    }
    private void icon(int index) {
        double u = index % 16 / 16.0, v = index / 16 / 16.0, d = 1 / 16.0;
        adz t = adz.a;
        GL11.glDisable(2896);
        t.b();
        t.a(-0.4, -0.4, 0, u + d, v + d);
        t.a(0.4, -0.4, 0, u, v + d);
        t.a(0.4, 0.4, 0, u, v);
        t.a(-0.4, 0.4, 0, u + d, v);
        t.a(-0.4, 0.4, 0, u + d, v);
        t.a(0.4, 0.4, 0, u, v);
        t.a(0.4, -0.4, 0, u, v + d);
        t.a(-0.4, -0.4, 0, u + d, v + d);
        t.a();
        GL11.glEnable(2896);
    }
}""",
}


def write(folder, name, source):
    path = os.path.join(folder, name + ".java")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(source + "\n")
    return path


def main(out):
    with tempfile.TemporaryDirectory() as tmp:
        sources = [write(os.path.join(tmp, "src"), n, s) for n, s in list(STUBS.items()) + list(MOD.items())]
        classes = os.path.join(tmp, "classes")
        subprocess.run([tool("javac"), "-nowarn", "--release", "8", "-d", classes] + sources, check=True)
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, "lctestshelf-1.0.jar")
        with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
            for name in MOD:
                z.write(os.path.join(classes, name + ".class"), name + ".class")
        print(jar)


if __name__ == "__main__":
    main(sys.argv[1])
