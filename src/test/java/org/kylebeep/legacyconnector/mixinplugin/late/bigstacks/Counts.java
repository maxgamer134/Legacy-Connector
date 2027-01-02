package org.kylebeep.legacyconnector.mixinplugin.late.bigstacks;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** Runs in a JVM of its own on the game's classes with the layer's mixins: an item that stacks to 8192, with and without a coremod that raises the inventories. */
public final class Counts {
    private Counts() {}

    private static void line(String name, Object value) {
        System.out.println("HIT " + name + "=" + value);
    }

    private static int held(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        return n;
    }

    /** As a hopper takes up what lies on it: in and left. */
    private static String takenUp(Container into, int count) {
        ItemStack left = HopperBlockEntity.addItem(null, into, new ItemStack(Items.STICK, count), null);
        return held(into) + " left " + left.getCount();
    }

    private static HopperBlockEntity hopper() {
        return new HopperBlockEntity(BlockPos.ZERO, Blocks.HOPPER.defaultBlockState());
    }

    /** A modern mod's inventory with a limit of its own. */
    private static final class Shelf extends SimpleContainer {
        Shelf() {
            super(1);
        }

        @Override
        public int getMaxStackSize() {
            return 16;
        }
    }

    public static void run() throws Exception {
        GameForTests.entities();
        var meta = new JsonObject();
        meta.addProperty("modernId", "raises");
        var mod = new LegacyModRecord("1.12.2", "raises", "example.Main", null, null, meta);
        mod.mainClass = Hooks.class;
        var add = LegacyMods.class.getDeclaredMethod("add", LegacyModRecord.class);
        add.setAccessible(true);
        add.invoke(null, mod);
        Items.STICK.components = DataComponentMap.builder().addAll(Items.STICK.components()).set(DataComponents.MAX_STACK_SIZE, 8192).build();
        Class.forName(ItemEntity.class.getName()); // their mixins fit, or the class does not load
        Class.forName(Containers.class.getName());

        var chest = new SimpleContainer(1);
        line("simple", chest.getMaxStackSize());
        line("player", new Inventory(null).getMaxStackSize());
        line("hopper", hopper().getMaxStackSize());
        var barrel = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        line("barrel", barrel.getMaxStackSize());
        line("shelf", new Shelf().getMaxStackSize());
        chest.setItem(0, new ItemStack(Items.STICK, 5000));
        line("set", held(chest));
        var handler = new ItemStackHandler(1);
        line("handler", handler.getSlotLimit(0) + " left " + handler.insertItem(0, new ItemStack(Items.STICK, 5000), false).getCount());
        line("taken up", takenUp(hopper(), 2000));
        line("taken up more", takenUp(hopper(), 50000));
        line("taken up usual", takenUp(hopper(), 64));
        line("pearls", new ItemStack(Items.ENDER_PEARL).getMaxStackSize() + " of " + chest.getMaxStackSize(new ItemStack(Items.ENDER_PEARL)));
    }
}
