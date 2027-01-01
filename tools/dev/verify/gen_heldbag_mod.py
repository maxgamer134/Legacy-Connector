#!/usr/bin/env python3
"""Builds the test mod of scenario heldbag1710: a Minecraft 1.7.10 mod of our own (SRG names) with a bag, an item whose container stays open only
while the held stack is the very ItemStack object it was opened from, as RedPower's Canvas Bag asks (KyleBeep/Legacy-Connector#310).

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_heldbag_mod.py <out dir>      (writes <out dir>/lctestbag-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import os
import subprocess
import sys
import tempfile
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # it is run with -I (suite_jars.download)
from gen_dimension_swap_mod import tool  # noqa: E402

STUBS = {
    "cpw/mods/fml/common/Mod": "package cpw.mods.fml.common; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface Mod { "
                               "String modid(); String name() default \"\"; String version() default \"\"; "
                               "@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) @interface EventHandler {} }",
    "cpw/mods/fml/common/event/FMLInitializationEvent": "package cpw.mods.fml.common.event; public class FMLInitializationEvent {}",
    "cpw/mods/fml/common/registry/GameRegistry": "package cpw.mods.fml.common.registry; public class GameRegistry { "
                                                 "public static void registerItem(net.minecraft.item.Item item, String name) {} }",
    "cpw/mods/fml/common/network/IGuiHandler": "package cpw.mods.fml.common.network; public interface IGuiHandler { "
                                               "Object getServerGuiElement(int id, net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x, int y, int z); "
                                               "Object getClientGuiElement(int id, net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x, int y, int z); }",
    "cpw/mods/fml/common/network/NetworkRegistry": "package cpw.mods.fml.common.network; public enum NetworkRegistry { INSTANCE; "
                                                   "public void registerGuiHandler(Object mod, IGuiHandler handler) {} }",
    "net/minecraft/world/World": "package net.minecraft.world; public class World {}",
    "net/minecraft/item/ItemStack": "package net.minecraft.item; public class ItemStack {}",
    "net/minecraft/item/Item": "package net.minecraft.item; public class Item { public Item func_77655_b(String name) { return this; } "
                               "public ItemStack func_77659_a(ItemStack s, net.minecraft.world.World w, net.minecraft.entity.player.EntityPlayer p) { return s; } }",
    "net/minecraft/entity/player/InventoryPlayer": "package net.minecraft.entity.player; public class InventoryPlayer { "
                                                   "public net.minecraft.item.ItemStack func_70448_g() { return null; } }",
    "net/minecraft/entity/player/EntityPlayer": "package net.minecraft.entity.player; public class EntityPlayer { public InventoryPlayer field_71071_by; "
                                                "public void openGui(Object mod, int id, net.minecraft.world.World w, int x, int y, int z) {} }",
    "net/minecraft/inventory/Container": "package net.minecraft.inventory; public abstract class Container { "
                                         "public abstract boolean func_75145_c(net.minecraft.entity.player.EntityPlayer p); }",
    "net/minecraft/client/gui/inventory/GuiContainer": "package net.minecraft.client.gui.inventory; public abstract class GuiContainer { "
                                                       "public GuiContainer(net.minecraft.inventory.Container c) {} "
                                                       "protected abstract void func_146976_a(float part, int mouseX, int mouseY); }",
}

MOD = {
    "lctest/bag/BagMod": """package lctest.bag;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.GameRegistry;

@Mod(modid = "lctestbag", name = "LcTestBag", version = "1.0")
public class BagMod {
    public static BagMod instance;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        instance = this;
        GameRegistry.registerItem(new ItemLcBag().func_77655_b("lctestbag"), "bag");
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new BagGuis());
    }
}""",
    "lctest/bag/ItemLcBag": """package lctest.bag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemLcBag extends Item {
    public ItemStack func_77659_a(ItemStack stack, World world, EntityPlayer player) {
        player.openGui(BagMod.instance, 0, world, 0, 0, 0);
        return stack;
    }
}""",
    "lctest/bag/BagGuis": """package lctest.bag;
import cpw.mods.fml.common.network.IGuiHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public class BagGuis implements IGuiHandler {
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return new ContainerLcBag(player.field_71071_by.func_70448_g());
    }
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return new GuiLcBag(new ContainerLcBag(player.field_71071_by.func_70448_g()));
    }
}""",
    "lctest/bag/ContainerLcBag": """package lctest.bag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

public class ContainerLcBag extends Container {
    private final ItemStack bag;
    public ContainerLcBag(ItemStack bag) { this.bag = bag; }
    public boolean func_75145_c(EntityPlayer player) { return player.field_71071_by.func_70448_g() == bag; }
}""",
    "lctest/bag/GuiLcBag": """package lctest.bag;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;

public class GuiLcBag extends GuiContainer {
    public GuiLcBag(Container container) { super(container); }
    protected void func_146976_a(float part, int mouseX, int mouseY) {}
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
        jar = os.path.join(out, "lctestbag-1.0.jar")
        with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
            for name in MOD:
                z.write(os.path.join(classes, name + ".class"), name + ".class")
            z.writestr("mcmod.info", '[{"modid":"lctestbag","name":"LcTestBag","version":"1.0","mcversion":"1.7.10"}]')
        print(jar)


if __name__ == "__main__":
    main(sys.argv[1])
