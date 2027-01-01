#!/usr/bin/env python3
"""Builds the test mods of the scenarios chunk-unload-events-*: a Forge 1.7.10 and a Forge 1.12.2 jar of our own code that listens to ChunkEvent.Unload and
ChunkDataEvent.Save and, for the chunks named in LcUnload.CASES ("chunkX,chunkZ" -> event and act, "unload readBlock"), asks the world for a block or a tile
entity of the very chunk the event is about, or changes one. Each case acts once, for the unload of its chunk only. LcUnload.LOG keeps what it saw. In the
saving event it also puts a number of its own into the data, and LcUnload.READ keeps what came back of it when the chunk was loaded.

The marks at y=150 (offsets in the chunk): gold block 8,8 and a chest with 3 diamonds 10,8 stand there before; the mod writes a diamond block at 12,8 and at
15,8 (the chunk's edge), or a chest at 6,8 with 5 emeralds.

The class files are compiled against stand-ins of Forge's and Minecraft's classes written here (names and descriptors only; they stay out of the jars).

    py -3 tools/dev/verify/gen_unload_events_mod.py <out dir>      (writes lctestunload1710-1.0.jar and lctestunload1122-1.0.jar; needs JDK 21's javac)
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


def fml_stubs(fml, world, chunk):
    dotted = fml.replace("/", ".")
    mod, text = stub(fml + "Mod", "String modid(); String version() default \"\";\n" + RUNTIME + "@interface EventHandler {}", kind="@interface")
    subscribe, annotation = stub(fml + "eventhandler/SubscribeEvent", kind="@interface")
    return [
        (mod, text.replace("public @interface", RUNTIME + "public @interface", 1)),
        (subscribe, annotation.replace("public @interface", RUNTIME + "public @interface", 1)),
        stub(fml + "event/FMLInitializationEvent"),
        stub(fml + "eventhandler/Event"),
        stub(fml + "eventhandler/EventBus", "public void register(Object o) {}"),
        stub("net/minecraftforge/common/MinecraftForge", "public static final " + dotted + "eventhandler.EventBus EVENT_BUS = null;"),
        stub("net/minecraftforge/event/world/WorldEvent", world, extends=dotted + "eventhandler.Event"),
        stub("net/minecraftforge/event/world/ChunkEvent", "public net.minecraft.world.chunk.Chunk getChunk() { return null; }\n"
             "public static class Unload extends ChunkEvent {}", extends="WorldEvent"),
        stub("net/minecraftforge/event/world/ChunkDataEvent", "public net.minecraft.nbt.NBTTagCompound getData() { return null; }\n"
             "public static class Load extends ChunkDataEvent {}\npublic static class Save extends ChunkDataEvent {}", extends="ChunkEvent"),
        stub("net/minecraft/world/chunk/Chunk", "public final int field_76635_g = Integer.parseInt(\"0\"), %s = Integer.parseInt(\"0\");" % chunk),
        stub("net/minecraft/nbt/NBTTagCompound", "public void func_74768_a(String key, int value) {}\npublic int func_74762_e(String key) { return 0; }"),
        stub("net/minecraft/block/Block", "public final net.minecraft.block.state.IBlockState func_176223_P() { return null; }" if world.startswith("public net") else ""),
        stub("net/minecraft/init/Blocks", "public static net.minecraft.block.Block field_150340_R, field_150484_ah;\n"
             + ("public static net.minecraft.block.BlockChest field_150486_ae;")),
        stub("net/minecraft/block/BlockChest", extends="Block"),
        stub("net/minecraft/item/Item"),
        stub("net/minecraft/init/Items", "public static net.minecraft.item.Item field_151166_bC;"),
        stub("net/minecraft/tileentity/TileEntity"),
        stub("net/minecraft/inventory/IInventory", "net.minecraft.item.ItemStack func_70301_a(int slot);\nvoid func_70299_a(int slot, net.minecraft.item.ItemStack s);",
             kind="interface"),
    ]


STUBS = {
    "1710": dict(fml_stubs("cpw/mods/fml/common/", "public final net.minecraft.world.World world = null;", "field_76647_h") + [
        stub("net/minecraft/item/ItemStack", "public int field_77994_a;\npublic ItemStack(net.minecraft.item.Item i, int n) {}"),
        stub("net/minecraft/world/World", "public boolean field_72995_K;\npublic net.minecraft.block.Block func_147439_a(int x, int y, int z) { return null; }\n"
             "public net.minecraft.tileentity.TileEntity func_147438_o(int x, int y, int z) { return null; }\n"
             "public boolean func_147465_d(int x, int y, int z, net.minecraft.block.Block b, int meta, int flags) { return false; }"),
    ]),
    "1122": dict(fml_stubs("net/minecraftforge/fml/common/", "public net.minecraft.world.World getWorld() { return null; }", "field_76647_h") + [
        stub("net/minecraft/util/math/BlockPos", "public BlockPos(int x, int y, int z) {}"),
        stub("net/minecraft/block/state/IBlockState", "net.minecraft.block.Block func_177230_c();", kind="interface"),
        stub("net/minecraft/item/ItemStack", "public ItemStack(net.minecraft.item.Item i, int n) {}\npublic int func_190916_E() { return 0; }"),
        stub("net/minecraft/world/World", "public final boolean field_72995_K = Boolean.parseBoolean(\"\");\n"
             "public net.minecraft.block.state.IBlockState func_180495_p(net.minecraft.util.math.BlockPos p) { return null; }\n"
             "public net.minecraft.tileentity.TileEntity func_175625_s(net.minecraft.util.math.BlockPos p) { return null; }\n"
             "public boolean func_180501_a(net.minecraft.util.math.BlockPos p, net.minecraft.block.state.IBlockState s, int flags) { return false; }"),
    ]),
}

ACCESS = {
    "1710": """private static World world(ChunkEvent e) { return e.world; }
    private static Block block(World w, int x, int z) { return w.func_147439_a(x, 150, z); }
    private static Object tile(World w, int x, int z) { return w.func_147438_o(x, 150, z); }
    private static void set(World w, int x, int z, Block b) { w.func_147465_d(x, 150, z, b, 0, 3); }
    private static int count(ItemStack s) { return s == null ? 0 : s.field_77994_a; }""",
    "1122": """private static net.minecraft.util.math.BlockPos at(int x, int z) { return new net.minecraft.util.math.BlockPos(x, 150, z); }
    private static World world(ChunkEvent e) { return e.getWorld(); }
    private static Block block(World w, int x, int z) { return w.func_180495_p(at(x, z)).func_177230_c(); }
    private static Object tile(World w, int x, int z) { return w.func_175625_s(at(x, z)); }
    private static void set(World w, int x, int z, Block b) { w.func_180501_a(at(x, z), b.func_176223_P(), 3); }
    private static int count(ItemStack s) { return s == null ? 0 : s.func_190916_E(); }""",
}

SOURCE = """package lctest.unload%(tag)s;

import %(fml)s.Mod;
import %(fml)s.event.FMLInitializationEvent;
import %(fml)s.eventhandler.SubscribeEvent;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;

@Mod(modid = "lctestunload%(tag)s", version = "1.0")
public class LcUnload {
    /** By "chunkX,chunkZ": what to do, what was seen, the saving events after the unload event, and the number read back from the data. */
    public static final Map<String, String> CASES = new ConcurrentHashMap<String, String>(), LOG = new ConcurrentHashMap<String, String>();
    public static final Map<String, Integer> SAVES = new ConcurrentHashMap<String, Integer>(), READ = new ConcurrentHashMap<String, Integer>();

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
    }

    private static String key(ChunkEvent e) {
        return e.getChunk().field_76635_g + "," + e.getChunk().field_76647_h;
    }

    @SubscribeEvent
    public void unload(ChunkEvent.Unload event) {
        if (world(event).field_72995_K || !CASES.containsKey(key(event)) || SAVES.containsKey(key(event))) return;
        SAVES.put(key(event), 0);
        act("unload", event);
    }

    @SubscribeEvent
    public void save(ChunkDataEvent.Save event) {
        Integer before = SAVES.get(key(event));
        if (before == null) return;
        SAVES.put(key(event), before + 1);
        if (before > 0) return;
        event.getData().func_74768_a("lctestunload", 41);
        act("save", event);
        event.getData().func_74768_a("lctestunload", 42);
    }

    @SubscribeEvent
    public void load(ChunkDataEvent.Load event) {
        if (CASES.containsKey(key(event))) READ.put(key(event), event.getData().func_74762_e("lctestunload"));
    }

    private static void act(String when, ChunkEvent event) {
        String todo = CASES.get(key(event));
        if (!todo.startsWith(when + " ")) return;
        World w = world(event);
        int x = event.getChunk().field_76635_g * 16, z = event.getChunk().field_76647_h * 16 + 8;
        String saw = "";
        if (todo.endsWith("readBlock")) {
            saw = block(w, x + 8, z) == Blocks.field_150340_R ? "gold" : "no gold";
        } else if (todo.endsWith("readTile")) {
            Object tile = tile(w, x + 10, z);
            saw = tile instanceof IInventory ? "chest " + count(((IInventory) tile).func_70301_a(0)) : "no chest";
        } else if (todo.endsWith("writeBlock")) {
            set(w, x + 12, z, Blocks.field_150484_ah);
            set(w, x + 15, z, Blocks.field_150484_ah);
            saw = block(w, x + 12, z) == Blocks.field_150484_ah ? "written" : "not written";
        } else if (todo.endsWith("writeTile")) {
            set(w, x + 6, z, Blocks.field_150486_ae);
            Object tile = tile(w, x + 6, z);
            if (tile instanceof IInventory) ((IInventory) tile).func_70299_a(0, new ItemStack(Items.field_151166_bC, 5));
            saw = tile instanceof IInventory ? "filled" : "no chest";
        }
        LOG.put(key(event), saw);
    }

    %(access)s
}
"""
FAMILIES = {
    "1710": {"tag": "1710", "fml": "cpw.mods.fml.common", "access": ACCESS["1710"], "mc": "1.7.10"},
    "1122": {"tag": "1122", "fml": "net.minecraftforge.fml.common", "access": ACCESS["1122"], "mc": "1.12.2"},
}


def build(tag, out):
    family = FAMILIES[tag]
    work = tempfile.mkdtemp(prefix="lctestunload-")
    try:
        src, classes = os.path.join(work, "src"), os.path.join(work, "classes")
        sources = dict(STUBS[tag])
        sources["lctest/unload%s/LcUnload.java" % tag] = SOURCE % family
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        # Java 6 class files are what 1.7.10 ran, and JDK 21 writes none older than 8: the original server runs on Java 8
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        jar = os.path.join(out, "lctestunload%s-1.0.jar" % tag)
        with zipfile.ZipFile(jar, "w") as z:
            z.writestr("mcmod.info", '[{"modid":"lctestunload%s","name":"LC test unload events","version":"1.0","mcversion":"%s"}]' % (tag, family["mc"]))
            z.writestr("pack.mcmeta", '{"pack":{"pack_format":%d,"description":"lctestunload"}}' % (1 if tag == "1710" else 3))
            z.write(os.path.join(classes, "lctest", "unload" + tag, "LcUnload.class"), "lctest/unload%s/LcUnload.class" % tag)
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


if __name__ == "__main__":
    main()
