#!/usr/bin/env python3
"""Builds the two test mods of scenario provider-light-1710-1122 (#316): a Forge 1.7.10 jar and a Forge 1.12.2 jar, in SRG names, of our own code. Each has a
dimension with the overworld's land (3161 in 1.7.10, 3162 in 1.12.2) whose provider answers the light of its world itself, as The Betweenlands' does:

- ``getSunBrightness`` gives ``LcSunProvider.sun``; below zero it leaves the answer to the game;
- in 1.12.2 ``getSkyRenderer`` gives, while ``LcSunProvider.sky`` is set, a sky of twelve half-transparent stripes in the south: one display list, called in
  twelve colours a frame, as The Betweenlands' sky calls its dome;
- ... and while ``LcSky.clouds`` is set, the game's own fancy clouds instead, drawn by ``RenderGlobal.renderClouds`` as The Betweenlands' sky does for what
  is seen through its rift. The camera is given and their age is ``LcSky.age``, so two pictures are equal; ``LcSky.nanos`` and ``calls`` time the call;
- ``generateLightBrightnessTable`` fills the table with the game's own curve times ``LcSunProvider.scale``; ``refill()`` does it again later.

    py -3 tools/dev/verify/gen_sun_mod.py <out dir>      (writes <out dir>/lctestsun1710-1.0.jar and lctestsun1122-1.0.jar; needs JDK 21's javac)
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
javac, stub = _throw.javac, _throw.stub

RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"
PROVIDER = """package lctest.%(pkg)s;
public class LcSunProvider extends net.minecraft.world.WorldProvider {
    public static volatile float sun = -1.0F, scale = 1.0F;
    %(name)s
    %(sky)s
    public float getSunBrightness(float partial) { return sun < 0.0F ? super.getSunBrightness(partial) : sun; }
    @Override protected void func_76556_a() {
        for (int i = 0; i < 16; i++) { float f = 1.0F - i / 15.0F; field_76573_f[i] = (1.0F - f) / (f * 3.0F + 1.0F) * scale; }
    }
    public void refill() { func_76556_a(); }
}
"""
MOD = """package lctest.%(pkg)s;
@%(fml)s.Mod(modid = "lctest%(pkg)s", name = "LC sun %(mc)s", version = "1.0")
public class LcSun {
    %(field)s
    @%(fml)s.Mod.EventHandler public void init(%(fml)s.event.FMLInitializationEvent e) {
        %(register)s
    }
}
"""

SKY = """package lctest.sun1122;
import org.lwjgl.opengl.GL11;
public class LcSky extends net.minecraftforge.client.IRenderHandler {
    private int list;
    public static volatile boolean clouds; public static volatile int age; public static volatile long nanos, calls;
    private static void clouds(net.minecraft.client.Minecraft mc) {
        net.minecraft.client.renderer.RenderGlobal game = mc.field_71438_f;
        game.field_72773_u = age;
        GL11.glDisable(2912);
        mc.field_71474_y.field_74345_l = 2;
        long from = System.nanoTime();
        game.func_180447_b(0.0F, 2, 100.3, 64.0, 40.7);
        nanos += System.nanoTime() - from; calls++;
        mc.field_71474_y.field_74345_l = 0;
        GL11.glEnable(2912);
    }
    /** A picture thrown onto the stripes from the camera, as The Betweenlands' rift does: generated coordinates through the camera's own matrices. */
    public static volatile boolean projected;
    private static final java.nio.FloatBuffer PLANE = floats(4), MATRIX = floats(16), VIEW = floats(16);
    private static java.nio.FloatBuffer floats(int n) { return java.nio.ByteBuffer.allocateDirect(n * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer(); }
    private static void project(net.minecraft.client.Minecraft mc, boolean on) {
        if (on) {
            GL11.glEnable(3553);
            mc.field_71446_o.func_110577_a(new net.minecraft.util.ResourceLocation("textures/gui/advancements/backgrounds/stone.png"));
            MATRIX.clear(); GL11.glGetFloat(2983, MATRIX); MATRIX.rewind();
            VIEW.clear(); GL11.glGetFloat(2982, VIEW); VIEW.rewind();
        }
        for (int i = 0; i < 4; i++) {
            if (!on) { GL11.glDisable(3168 + i); continue; }
            GL11.glTexGeni(8192 + i, 9472, 9216);
            PLANE.clear();
            for (int k = 0; k < 4; k++) PLANE.put(k == i ? 1.0F : 0.0F);
            PLANE.flip();
            GL11.glTexGen(8192 + i, 9474, PLANE);
            GL11.glEnable(3168 + i);
        }
        GL11.glMatrixMode(5890);
        if (on) {
            GL11.glPushMatrix(); GL11.glLoadIdentity(); GL11.glTranslatef(0.5F, 0.5F, 0); GL11.glScalef(0.5F, 0.5F, 1);
            GL11.glMultMatrix(MATRIX); GL11.glMultMatrix(VIEW);
        } else GL11.glPopMatrix();
        GL11.glMatrixMode(5888);
        if (!on) GL11.glDisable(3553);
    }
    @Override public void render(float partial, net.minecraft.client.multiplayer.WorldClient world, net.minecraft.client.Minecraft mc) {
        if (clouds) { GL11.glPushMatrix(); clouds(mc); GL11.glPopMatrix(); return; }
        if (list == 0) {
            list = GL11.glGenLists(1);
            GL11.glNewList(list, 4864);
            GL11.glBegin(7);
            for (int i = 0; i < 30; i++) {
                GL11.glVertex3f(0, 5 + i, 50); GL11.glVertex3f(5, 5 + i, 50); GL11.glVertex3f(5, 6 + i, 50); GL11.glVertex3f(0, 6 + i, 50);
            }
            GL11.glEnd();
            GL11.glEndList();
        }
        GL11.glDisable(3553); GL11.glDisable(2912); GL11.glDisable(2884); GL11.glEnable(3042); GL11.glBlendFunc(770, 771); GL11.glDepthMask(false);
        if (projected) project(mc, true);
        for (int i = 0; i < 12; i++) {
            GL11.glColor4f(i & 1, i >> 1 & 1, i >> 2 & 1, 0.4F + 0.04F * i);
            GL11.glPushMatrix();
            GL11.glTranslatef(-36 + 6 * i, 0, 0);
            GL11.glCallList(list);
            GL11.glPopMatrix();
        }
        if (projected) project(mc, false);
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glDepthMask(true); GL11.glDisable(3042); GL11.glEnable(2884); GL11.glEnable(2912); GL11.glEnable(3553);
    }
}
"""


def version(mc, pkg, fml, name, provider, dimensions, extra, field, register, sky=""):
    path = fml.replace(".", "/")
    values = {"mc": mc, "pkg": pkg, "fml": fml, "name": name, "field": field, "register": register, "sky": sky}
    stubs = [
        stub("net/minecraft/world/WorldProvider", "%s public float getSunBrightness(float p) { return 1.0F; } protected void func_76556_a() {} %s"
             % ("protected final float[] field_76573_f = null;" if mc == "1.12.2" else "public float[] field_76573_f;", provider), "abstract class"),
        stub("net/minecraftforge/common/DimensionManager", dimensions),
        stub(path + "/event/FMLInitializationEvent"),
        (path + "/Mod.java", "package %s;\n%s\npublic @interface Mod {\n  String modid(); String name(); String version();\n  %s @interface EventHandler {}\n}\n"
         % (fml, RUNTIME, RUNTIME)),
    ] + extra
    sources = [("lctest/%s/LcSunProvider.java" % pkg, PROVIDER % values), ("lctest/%s/LcSun.java" % pkg, MOD % values)]
    if sky:
        sources.append(("lctest/%s/LcSky.java" % pkg, SKY))
    return pkg, mc, dict(stubs + sources)


VERSIONS = [
    version("1.7.10", "sun1710", "cpw.mods.fml.common", 'public String func_80007_l() { return "LC Sun 1710"; }', "public abstract String func_80007_l();",
            "public static boolean registerProviderType(int id, Class<? extends net.minecraft.world.WorldProvider> c, boolean keep) { return true; }"
            " public static void registerDimension(int id, int type) {}", [], "",
            "net.minecraftforge.common.DimensionManager.registerProviderType(3161, LcSunProvider.class, false);"
            " net.minecraftforge.common.DimensionManager.registerDimension(3161, 3161);"),
    version("1.12.2", "sun1122", "net.minecraftforge.fml.common", "public net.minecraft.world.DimensionType func_186058_p() { return LcSun.type; }",
            "public abstract DimensionType func_186058_p(); public net.minecraftforge.client.IRenderHandler getSkyRenderer() { return null; }",
            "public static void registerDimension(int id, net.minecraft.world.DimensionType type) {}",
            [stub("net/minecraft/world/DimensionType", "public static DimensionType register(String name, String suffix, int id,"
                  " Class<? extends WorldProvider> c, boolean keep) { return null; }"),
             stub("net/minecraft/client/multiplayer/WorldClient"),
             stub("net/minecraft/client/Minecraft", "public net.minecraft.client.renderer.RenderGlobal field_71438_f;"
                  " public net.minecraft.client.settings.GameSettings field_71474_y; public net.minecraft.client.renderer.texture.TextureManager field_71446_o;"),
             stub("net/minecraft/client/renderer/texture/TextureManager", "public void func_110577_a(net.minecraft.util.ResourceLocation r) {}"),
             stub("net/minecraft/util/ResourceLocation", "public ResourceLocation(String s) {}"),
             stub("net/minecraft/client/settings/GameSettings", "public int field_74345_l;"),
             stub("net/minecraft/client/renderer/RenderGlobal", "public int field_72773_u; public void func_180447_b(float p, int s, double x, double y, double z) {}"),
             stub("net/minecraftforge/client/IRenderHandler", "public abstract void render(float p, net.minecraft.client.multiplayer.WorldClient w,"
                  " net.minecraft.client.Minecraft mc);", "abstract class"),
             stub("org/lwjgl/opengl/GL11", "".join("public static native %s;" % m for m in (
                 "int glGenLists(int n)", "void glNewList(int l, int m)", "void glEndList()", "void glCallList(int l)", "void glBegin(int m)", "void glEnd()",
                 "void glVertex3f(float x, float y, float z)", "void glDisable(int c)", "void glEnable(int c)", "void glBlendFunc(int s, int d)",
                 "void glDepthMask(boolean on)", "void glColor4f(float r, float g, float b, float a)", "void glPushMatrix()", "void glPopMatrix()",
                 "void glTranslatef(float x, float y, float z)", "void glScalef(float x, float y, float z)", "void glMatrixMode(int m)", "void glLoadIdentity()",
                 "void glMultMatrix(java.nio.FloatBuffer b)", "void glGetFloat(int p, java.nio.FloatBuffer b)", "void glTexGeni(int c, int p, int v)",
                 "void glTexGen(int c, int p, java.nio.FloatBuffer b)")))],
            "public static net.minecraft.world.DimensionType type;",
            'type = net.minecraft.world.DimensionType.register("lcsun1122", "_lcsun", 3162, LcSunProvider.class, false);'
            " net.minecraftforge.common.DimensionManager.registerDimension(3162, type);",
            "public static volatile boolean sky; private net.minecraftforge.client.IRenderHandler stripes; public net.minecraftforge.client.IRenderHandler"
            " getSkyRenderer() { if (!sky) return super.getSkyRenderer(); if (stripes == null) stripes = new LcSky(); return stripes; }"),
]


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    os.makedirs(sys.argv[1], exist_ok=True)
    for pkg, mc, sources in VERSIONS:
        out = os.path.join(sys.argv[1], "lctest%s-1.0.jar" % pkg)
        with tempfile.TemporaryDirectory() as tmp:
            src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
            for rel, text in sources.items():
                path = os.path.join(src, rel)
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "w", encoding="utf-8") as f:
                    f.write(text)
            subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources],
                           check=True)
            with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
                z.writestr("mcmod.info", '[{"modid": "lctest%s", "name": "LC sun %s", "version": "1.0", "mcversion": "%s"}]' % (pkg, mc, mc))
                for name in sorted(os.listdir(os.path.join(classes, "lctest", pkg))):
                    z.write(os.path.join(classes, "lctest", pkg, name), "lctest/%s/%s" % (pkg, name))
        print(out)


if __name__ == "__main__":
    main()
