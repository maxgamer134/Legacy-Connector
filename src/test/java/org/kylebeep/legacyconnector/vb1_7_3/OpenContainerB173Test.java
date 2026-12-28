package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerInventory;
import legacyconnector.vb1_7_3.net.minecraft.screen.CraftingScreenHandler;
import legacyconnector.vb1_7_3.net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The open container Beta code finds while one of the game's windows is open. */
class OpenContainerB173Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        VanillaB173.init();
    }

    @Test
    void chest() {
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(5, new ItemStack(Items.DIAMOND, 3));
        var view = assertInstanceOf(GenericContainerScreenHandler.class,
                OpenContainerB173.create(new PlayerInventory(null), ChestMenu.threeRows(7, new Inventory(null), chest)));
        assertEquals(63, view.slots.size());
        assertEquals(3, view.rows);
        assertEquals(7, view.syncId);
        var stack = view.getSlot(5).getStack();
        assertSame(stack, view.getSlot(5).getStack());
        stack.count = 2; // Beta code changes the stack itself
        OpenContainerB173.flush(view);
        assertEquals(2, chest.getItem(5).getCount());
        view.getSlot(5).setStack(null);
        assertTrue(chest.getItem(5).isEmpty());
        chest.setItem(6, new ItemStack(Items.GOLD_INGOT));
        assertEquals(266, view.getSlot(6).getStack().itemId);
        chest.setItem(6, ItemStack.EMPTY);
        assertNull(view.getSlot(6).getStack());
    }

    @Test
    void craftingTableAndAWindowBetaDidNotHave() {
        var bench = assertInstanceOf(CraftingScreenHandler.class, OpenContainerB173.create(player(), new CraftingMenu(1, new Inventory(null))));
        assertEquals(46, bench.slots.size());
        assertEquals(9, bench.input.size());
        assertSame(bench, bench.input.handler);
        assertEquals(41, OpenContainerB173.create(player(), new HopperMenu(2, new Inventory(null))).slots.size());
    }

    @Test
    void dispenser() {
        var tile = new net.minecraft.world.level.block.entity.DispenserBlockEntity(net.minecraft.core.BlockPos.ZERO,
                net.minecraft.world.level.block.Blocks.DISPENSER.defaultBlockState());
        tile.setItem(4, new ItemStack(Items.DIAMOND, 3));
        var view = assertInstanceOf(legacyconnector.vb1_7_3.net.minecraft.screen.DispenserScreenHandler.class,
                OpenContainerB173.create(player(), new net.minecraft.world.inventory.DispenserMenu(3, new Inventory(null), tile)));
        assertEquals(45, view.slots.size());
        assertEquals(3, view.getSlot(4).getStack().count);
        var trap = assertInstanceOf(legacyconnector.vb1_7_3.net.minecraft.block.entity.DispenserBlockEntity.class, BlockEntityViewsB173.wrap(tile));
        var saved = new legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound();
        trap.writeNbt(saved);
        assertEquals("Trap", saved.getString("id"));
        assertEquals(1, saved.getList("Items").size());
        assertEquals(264, trap.getItemToDispense().itemId);
        assertEquals(2, tile.getItem(4).getCount());
        BlockEntityViewsB173.flush();
    }

    private static PlayerInventory player() {
        try {
            var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            var actor = (PlayerViewB173) ((sun.misc.Unsafe) f.get(null)).allocateInstance(PlayerViewB173.class);
            return new PlayerInventory(actor);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void furnaceTimes() {
        var state = net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState();
        var from = new net.minecraft.world.level.block.entity.FurnaceBlockEntity(net.minecraft.core.BlockPos.ZERO, state);
        var level = org.kylebeep.legacyconnector.FurnaceLevel.create(); // a new input asks for its recipe and starts the cooking over
        var source = BlockEntityViewsB173.wrap(from);
        from.setLevel(level);
        from.setItem(0, new ItemStack(Items.IRON_ORE, 3));
        var saved = new legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound();
        source.writeNbt(saved);
        saved.putShort("BurnTime", (short) 90);
        saved.putShort("CookTime", (short) 40);
        var tile = new net.minecraft.world.level.block.entity.FurnaceBlockEntity(net.minecraft.core.BlockPos.ZERO, state);
        tile.setLevel(level);
        for (int i = 0; i < 2; i++) { // the second time the furnace has the same times already, with another input
            tile.setLevel(null); // the test's level has no legacy view
            var view = BlockEntityViewsB173.wrap(tile);
            tile.setLevel(level);
            view.readNbt(saved);
            BlockEntityViewsB173.flush();
            var now = tile.saveWithoutMetadata(net.minecraft.core.RegistryAccess.EMPTY);
            assertEquals(90, now.getShortOr("BurnTime", (short) 0));
            assertEquals(40, now.getShortOr("CookTime", (short) 0));
            tile.setItem(0, new ItemStack(Items.GOLD_ORE));
            org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.setInt(tile,
                    net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.class, "cookingProgress", 40);
        }
    }
}
