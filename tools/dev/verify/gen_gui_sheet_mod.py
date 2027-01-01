#!/usr/bin/env python3
"""Builds the test mod of scenario guisheet1710: a Minecraft 1.7.10 mod of our own (SRG names) with the two things KyleBeep/Legacy-Connector#797 is about.

- Its own textures/gui/widgets.png under assets/minecraft, twice as large as the game's: the button is green on its left half and orange on its right one, white
  under the mouse, the hotbar is violet. All else on the sheet is empty.
- A mob whose model is one box without thickness: red on the front, blue on the back.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_gui_sheet_mod.py <out dir>      (writes lctestsheets-1.0.jar; needs JDK 21's javac)
"""
import importlib.util
import os
import struct
import subprocess
import sys
import tempfile
import zipfile
import zlib

# generators are run with python -I, which leaves this folder out of the import path: the one neighbour this needs is named
_spec = importlib.util.spec_from_file_location("gen_throw_mod", os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_throw_mod.py"))
_throw = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_throw)
javac, stub = _throw.javac, _throw.stub

N = "net.minecraft."
ENTITY, WORLD, RESOURCE, MODEL = N + "entity.Entity", N + "world.World", N + "util.ResourceLocation", N + "client.model.ModelBase"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"

STUBS = dict([
    stub("net/minecraft/util/ResourceLocation", "public ResourceLocation(String d, String p) {}"),
    stub("net/minecraft/world/World"),
    stub("net/minecraft/entity/Entity", kind="abstract class"),
    stub("net/minecraft/entity/EntityLivingBase", kind="abstract class", extends=ENTITY),
    stub("net/minecraft/entity/EntityLiving", kind="abstract class", extends=N + "entity.EntityLivingBase"),
    stub("net/minecraft/entity/EntityCreature", "public EntityCreature(%s w) {}" % WORLD, "abstract class", N + "entity.EntityLiving"),
    stub("net/minecraft/client/model/ModelBase", "public int field_78090_t, field_78089_u;"
         " public void func_78088_a(%s e, float a, float b, float c, float d, float f, float s) {}" % ENTITY, "abstract class"),
    stub("net/minecraft/client/model/ModelRenderer", "public ModelRenderer(ModelBase m, int u, int v) {}"
         " public ModelRenderer func_78789_a(float x, float y, float z, int w, int h, int d) { return this; } public void func_78785_a(float s) {}"),
    stub("net/minecraft/client/renderer/entity/Render", "protected abstract %s func_110775_a(%s e);" % (RESOURCE, ENTITY), "abstract class"),
    stub("net/minecraft/client/renderer/entity/RenderLiving", "public RenderLiving(%s m, float s) {}" % MODEL, "abstract class", N + "client.renderer.entity.Render"),
    ("cpw/mods/fml/common/Mod.java", "package cpw.mods.fml.common;\n" + RUNTIME + "\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  " + RUNTIME + " @interface EventHandler {}\n}\n"),
    ("cpw/mods/fml/common/SidedProxy.java", "package cpw.mods.fml.common;\n" + RUNTIME + "\npublic @interface SidedProxy { String clientSide(); String serverSide(); }\n"),
    stub("cpw/mods/fml/common/event/FMLPreInitializationEvent"),
    stub("cpw/mods/fml/common/registry/EntityRegistry",
         "public static void registerModEntity(Class<? extends %s> c, String n, int id, Object mod, int range, int every, boolean velocity) {}" % ENTITY),
    stub("cpw/mods/fml/client/registry/RenderingRegistry",
         "public static void registerEntityRenderingHandler(Class<? extends %s> c, %sclient.renderer.entity.Render r) {}" % (ENTITY, N)),
])

MOD = {
    "lctest/sheets/LcSheets.java": """package lctest.sheets;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

@Mod(modid = "lctestsheets", name = "LC GUI sheet", version = "1.0")
public class LcSheets {
    @SidedProxy(clientSide = "lctest.sheets.LcClient", serverSide = "lctest.sheets.LcProxy")
    public static LcProxy proxy;

    @Mod.EventHandler
    public void pre(FMLPreInitializationEvent event) {
        EntityRegistry.registerModEntity(EntityFlatMan.class, "flatman", 1, this, 80, 3, false);
        proxy.renderers();
    }
}
""",
    "lctest/sheets/LcProxy.java": """package lctest.sheets;
public class LcProxy {
    public void renderers() {}
}
""",
    "lctest/sheets/LcClient.java": """package lctest.sheets;
public class LcClient extends LcProxy {
    @Override public void renderers() {
        cpw.mods.fml.client.registry.RenderingRegistry.registerEntityRenderingHandler(EntityFlatMan.class, new RenderFlatMan());
    }
}
""",
    "lctest/sheets/EntityFlatMan.java": """package lctest.sheets;
public class EntityFlatMan extends net.minecraft.entity.EntityCreature {
    public EntityFlatMan(net.minecraft.world.World world) { super(world); }
}
""",
    "lctest/sheets/ModelFlatMan.java": """package lctest.sheets;
import net.minecraft.client.model.ModelRenderer;

public class ModelFlatMan extends net.minecraft.client.model.ModelBase {
    private final ModelRenderer body;

    public ModelFlatMan() {
        field_78090_t = 64;
        field_78089_u = 32;
        body = new ModelRenderer(this, 16, 16).func_78789_a(-5, 8, 0, 10, 13, 0);
    }

    @Override public void func_78088_a(net.minecraft.entity.Entity e, float a, float b, float c, float d, float f, float scale) { body.func_78785_a(scale); }
}
""",
    "lctest/sheets/RenderFlatMan.java": """package lctest.sheets;
import net.minecraft.util.ResourceLocation;

public class RenderFlatMan extends net.minecraft.client.renderer.entity.RenderLiving {
    private static final ResourceLocation SKIN = new ResourceLocation("lctestsheets", "flatman.png");
    public RenderFlatMan() { super(new ModelFlatMan(), 0.3F); }
    @Override protected ResourceLocation func_110775_a(net.minecraft.entity.Entity e) { return SKIN; }
}
""",
}


def picture(width, height, parts):
    """A PNG: transparent but for the parts (x, y, width, height, (r, g, b))."""
    rows = [bytearray(width * 4) for _ in range(height)]
    for x, y, w, h, color in parts:
        for row in rows[y:y + h]:
            row[x * 4:(x + w) * 4] = bytes(color + (255,)) * w

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"".join(b"\x00" + bytes(r) for r in rows))) + chunk(b"IEND", b""))


RESOURCES = {
    "mcmod.info": b'[{"modid": "lctestsheets", "name": "LC GUI sheet", "version": "1.0", "mcversion": "1.7.10"}]',
    "assets/minecraft/textures/gui/widgets.png": picture(512, 512, [
        (0, 0, 364, 44, (120, 0, 200)), (0, 132, 200, 40, (0, 150, 0)), (200, 132, 200, 40, (230, 120, 0)), (0, 172, 400, 40, (255, 255, 255))]),
    "assets/lctestsheets/flatman.png": picture(64, 32, [(16, 16, 10, 13, (255, 0, 0)), (26, 16, 10, 13, (0, 0, 255))]),
}


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    os.makedirs(sys.argv[1], exist_ok=True)
    files = dict(RESOURCES)
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        sources = {**STUBS, **MOD}
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        for rel in MOD:
            name = rel[:-5] + ".class"
            with open(os.path.join(classes, name), "rb") as f:
                files[name] = f.read()
    out = os.path.join(sys.argv[1], "lctestsheets-1.0.jar")
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in sorted(files.items()):
            z.writestr(name, data)
    print(out)


if __name__ == "__main__":
    main()
