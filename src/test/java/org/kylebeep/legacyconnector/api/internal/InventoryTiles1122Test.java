package org.kylebeep.legacyconnector.api.internal;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.PlainInventoryTile1122;

/** 1.12.2's hoppers took any tile entity that is an {@code IInventory}; so do today's, which ask for an item handler. */
class InventoryTiles1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
    }

    @Test
    void aPlainInventoryIsAnItemHandler() {
        var tile = new PlainInventoryTile1122();
        for (Direction side : new Direction[] {null, Direction.UP, Direction.WEST}) {
            var handler = BuiltinAdapters.items1122(tile, side, null);
            assertNotNull(handler, "no handler at " + side);
            assertEquals(3, handler.getSlots());
        }
        var handler = BuiltinAdapters.items1122(tile, Direction.UP, null);
        assertTrue(handler.insertItem(0, new ItemStack(Items.DIRT, 5), true).isEmpty());
        assertTrue(tile.isEmpty(), "asked only");
        assertTrue(handler.insertItem(0, new ItemStack(Items.DIRT, 5), false).isEmpty());
        assertEquals(5, tile.slots[0].getCount());
        assertEquals(5, handler.insertItem(1, new ItemStack(Items.DIRT, 5), false).getCount(), "a slot the machine closes");
        var out = handler.extractItem(0, 2, false);
        assertSame(Items.DIRT, out.getItem());
        assertEquals(2, out.getCount());
        assertEquals(3, tile.slots[0].getCount());
    }

    @Test
    void aSidedInventoryKeepsItsSides() {
        var tile = new PlainInventoryTile1122.Sided();
        var above = BuiltinAdapters.items1122(tile, Direction.UP, null);
        var below = BuiltinAdapters.items1122(tile, Direction.DOWN, null);
        assertNotNull(above);
        assertNotNull(below);
        assertEquals(1, above.getSlots());
        assertTrue(above.insertItem(0, new ItemStack(Items.DIRT), false).isEmpty());
        assertEquals(1, tile.slots[0].getCount());
        assertTrue(above.extractItem(0, 1, false).isEmpty());
        tile.slots[2] = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK, 2);
        assertEquals(1, below.insertItem(0, new ItemStack(Items.STICK), false).getCount());
        assertSame(Items.STICK, below.extractItem(0, 1, false).getItem());
        assertEquals(0, BuiltinAdapters.items1122(tile, Direction.NORTH, null).getSlots());
        assertEquals(3, BuiltinAdapters.items1122(tile, null, null).getSlots());
    }

    /** NeoForge compares the handlers of one place; two of one side of one tile are the same. */
    @Test
    void askedTwiceItIsTheSame() {
        var tile = new PlainInventoryTile1122.Sided();
        var first = BuiltinAdapters.items1122(tile, Direction.UP, null);
        assertNotNull(first);
        assertEquals(first, BuiltinAdapters.items1122(tile, Direction.UP, null));
        assertNotEquals(first, BuiltinAdapters.items1122(tile, Direction.DOWN, null));
    }

    @Test
    void aHandlerOfItsOwnIsNotOfferedTwice() {
        var tile = new PlainInventoryTile1122.Own();
        assertEquals(7, BuiltinAdapters.items1122(tile, Direction.EAST, null).getSlots(), "its own");
        assertNull(BuiltinAdapters.items1122(tile, null, null), "the sideless view would hold the same items again");
        // 1.12.2's hopper tried the capability of its side and then the inventory
        assertEquals(3, BuiltinAdapters.items1122(tile, Direction.WEST, null).getSlots());
    }

    @Test
    void aTileWithoutAnInventoryHasNone() {
        assertNull(BuiltinAdapters.items1122(new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity() {}, Direction.UP, null));
    }
}
