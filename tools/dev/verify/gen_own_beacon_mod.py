#!/usr/bin/env python3
"""Builds the test mod of scenario ownbeacon1122-screen: a Forge 1.12.2 jar with one block, a subclass of 1.12.2's BlockBeacon that keeps everything
of it (tile entity, pyramid, effects, screen). No mod at hand does that: Atum's own beacon (scenario atum1122-radiant-beacon) has a beam only.

    py -3 tools/dev/verify/gen_own_beacon_mod.py <out dir>      (writes <out dir>/lctestbeacon-1.0.jar)

Needs JDK 21's javac and jar (JAVA_HOME or PATH). Forge's and the game's types are stand-ins that only give javac the names and shapes of 1.12.2
(SRG names, as in a released jar); they stay out of the jar. The jar is a test fixture: keep it in a gitignored test-mods-* folder, never commit it.
"""
import os
import shutil
import subprocess
import sys
import tempfile

STUBS = {
    "net/minecraft/block/Block.java": """package net.minecraft.block;
public class Block extends net.minecraftforge.registries.IForgeRegistryEntry.Impl<Block> { public Block func_149663_c(String name) { return this; } }
""",
    "net/minecraft/block/BlockBeacon.java": "package net.minecraft.block;\npublic class BlockBeacon extends Block { public BlockBeacon() {} }\n",
    "net/minecraft/item/Item.java": "package net.minecraft.item;\npublic class Item extends net.minecraftforge.registries.IForgeRegistryEntry.Impl<Item> {}\n",
    "net/minecraft/item/ItemBlock.java": """package net.minecraft.item;
public class ItemBlock extends Item { public ItemBlock(net.minecraft.block.Block block) {} }
""",
    "net/minecraftforge/registries/IForgeRegistryEntry.java": """package net.minecraftforge.registries;
public interface IForgeRegistryEntry<V> {
    class Impl<T extends IForgeRegistryEntry<T>> implements IForgeRegistryEntry<T> { public final T setRegistryName(String mod, String name) { return null; } }
}
""",
    "net/minecraftforge/registries/IForgeRegistry.java": """package net.minecraftforge.registries;
public interface IForgeRegistry<V extends IForgeRegistryEntry<V>> { void register(V value); }
""",
    "net/minecraftforge/event/RegistryEvent.java": """package net.minecraftforge.event;
import net.minecraftforge.registries.*;
public class RegistryEvent<T extends IForgeRegistryEntry<T>> {
    public static class Register<T extends IForgeRegistryEntry<T>> extends RegistryEvent<T> { public IForgeRegistry<T> getRegistry() { return null; } }
}
""",
    "net/minecraftforge/common/MinecraftForge.java": """package net.minecraftforge.common;
public class MinecraftForge { public static final net.minecraftforge.fml.common.eventhandler.EventBus EVENT_BUS = null; }
""",
    "net/minecraftforge/fml/common/eventhandler/EventBus.java": """package net.minecraftforge.fml.common.eventhandler;
public class EventBus { public void register(Object target) {} }
""",
    "net/minecraftforge/fml/common/eventhandler/SubscribeEvent.java": """package net.minecraftforge.fml.common.eventhandler;
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
public @interface SubscribeEvent {}
""",
    "net/minecraftforge/fml/common/event/FMLPreInitializationEvent.java": """package net.minecraftforge.fml.common.event;
public class FMLPreInitializationEvent {}
""",
    "net/minecraftforge/fml/common/Mod.java": """package net.minecraftforge.fml.common;
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE)
public @interface Mod {
    String modid();
    String name() default "";
    String version() default "";
    String acceptedMinecraftVersions() default "";
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
    @interface EventHandler {}
}
""",
}

SOURCES = {
    "lctest/beacon/OwnBeacon.java": """package lctest.beacon;
public class OwnBeacon extends net.minecraft.block.BlockBeacon {}
""",
    "lctest/beacon/LcTestBeacon.java": """package lctest.beacon;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
@Mod(modid = "lctestbeacon", name = "LC test: a beacon of its own", version = "1.0", acceptedMinecraftVersions = "[1.12.2]")
public class LcTestBeacon {
    private static final OwnBeacon BEACON = new OwnBeacon();
    @Mod.EventHandler
    public void preInit(net.minecraftforge.fml.common.event.FMLPreInitializationEvent event) {
        BEACON.setRegistryName("lctestbeacon", "beacon");
        BEACON.func_149663_c("lctestbeacon.beacon");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }
    @SubscribeEvent
    public void blocks(RegistryEvent.Register<Block> event) { event.getRegistry().register(BEACON); }
    @SubscribeEvent
    public void items(RegistryEvent.Register<Item> event) {
        ItemBlock item = new ItemBlock(BEACON);
        item.setRegistryName("lctestbeacon", "beacon");
        event.getRegistry().register(item);
    }
}
""",
}

FILES = {
    "mcmod.info": '[{"modid": "lctestbeacon", "name": "LC test: a beacon of its own", "version": "1.0", "mcversion": "1.12.2"}]\n',
    "assets/lctestbeacon/blockstates/beacon.json": '{"variants": {"normal": {"model": "beacon"}}}\n',
    "assets/lctestbeacon/models/item/beacon.json": '{"parent": "block/beacon"}\n',
    "assets/lctestbeacon/lang/en_us.lang": "tile.lctestbeacon.beacon.name=Own Beacon\n",
}


def tool(name):
    home = os.environ.get("JAVA_HOME")
    for ext in ("", ".exe"):
        if home and os.path.isfile(os.path.join(home, "bin", name + ext)):
            return os.path.join(home, "bin", name + ext)
    return shutil.which(name) or sys.exit(name + " not found: set JAVA_HOME to JDK 21")


def write(root, files):
    for rel, text in files.items():
        p = os.path.join(root, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.abspath(sys.argv[1])
    work = tempfile.mkdtemp(prefix="lctestbeacon-")
    try:
        src, classes = os.path.join(work, "src"), os.path.join(work, "classes")
        write(src, {**STUBS, **SOURCES})
        subprocess.run([tool("javac"), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes]
                       + [os.path.join(src, rel) for rel in {**STUBS, **SOURCES}], check=True)
        shutil.rmtree(os.path.join(classes, "net"))  # the stand-ins: the game has the real ones
        write(classes, FILES)
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, "lctestbeacon-1.0.jar")
        if os.path.exists(jar):
            os.remove(jar)
        subprocess.run([tool("jar"), "cf", jar, "-C", classes, "."], check=True)
        print(jar)
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main()
