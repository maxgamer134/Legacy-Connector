package org.kylebeep.legacyconnector.api.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 tile that is an inventory and offers no item handler: the hopper of 1.12.2 used the inventory itself (TileEntityHopper.pullItems). */
class OldInventories1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** Two slots; only bread goes into the first. */
    public static class Table extends TileEntity implements IInventory {
        final InventoryBasic held = new InventoryBasic("table", false, 2);

        @Override public int getSizeInventory() { return held.getSizeInventory(); }
        @Override public boolean isEmpty() { return held.isEmpty(); }
        @Override public ItemStack getStackInSlot(int index) { return held.getStackInSlot(index); }
        @Override public ItemStack decrStackSize(int index, int count) { return held.decrStackSize(index, count); }
        @Override public ItemStack removeStackFromSlot(int index) { return held.removeStackFromSlot(index); }
        @Override public void setInventorySlotContents(int index, ItemStack stack) { held.setInventorySlotContents(index, stack); }
        @Override public int getInventoryStackLimit() { return 16; }
        @Override public void markDirty() {}
        @Override public boolean isUsableByPlayer(EntityPlayer player) { return true; }
        @Override public void openInventory(EntityPlayer player) {}
        @Override public void closeInventory(EntityPlayer player) {}
        @Override public boolean isItemValidForSlot(int index, ItemStack stack) { return index == 1 || org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack).is(Items.BREAD); }
        @Override public int getField(int id) { return 0; }
        @Override public void setField(int id, int value) {}
        @Override public int getFieldCount() { return 0; }
        @Override public void clear() { held.clear(); }
        @Override public String getName() { return "table"; }
        @Override public boolean hasCustomName() { return false; }
        @Override public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() { return held.getDisplayName(); }
    }

    /** In from above, out from below. */
    public static class Oven extends Table implements ISidedInventory {
        @Override public int[] getSlotsForFace(EnumFacing side) { return new int[] {side == EnumFacing.DOWN ? 1 : 0}; }
        @Override public boolean canInsertItem(int index, ItemStack stack, EnumFacing direction) { return direction == EnumFacing.UP; }
        @Override public boolean canExtractItem(int index, ItemStack stack, EnumFacing direction) { return direction == EnumFacing.DOWN; }
    }

    /** An oven with a handler of its own on the sides named, each with as many slots as three and the side's index; none without a side. */
    public static class Handled extends Oven {
        final java.util.Map<EnumFacing, ItemStackHandler> own = new java.util.EnumMap<>(EnumFacing.class);

        Handled(EnumFacing... sides) {
            for (EnumFacing side : sides) own.put(side, new ItemStackHandler(3 + side.getIndex()));
        }

        @Override
        public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
            return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? facing != null && own.containsKey(facing) : super.hasCapability(capability, facing);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            if (capability != CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return super.getCapability(capability, facing);
            return facing == null ? null : (T) own.get(facing);
        }
    }

    private static net.minecraft.world.item.ItemStack bread(int count) {
        return new net.minecraft.world.item.ItemStack(Items.BREAD, count);
    }

    @Test
    void anInventoryTakesItemsByItsOwnRules() {
        Table table = new Table();
        var items = BuiltinAdapters.items1122(table, Direction.UP, null);
        assertNotNull(items);
        assertEquals(2, items.getSlots());
        assertEquals(4, items.insertItem(0, bread(20), false).getCount(), "the inventory holds 16");
        assertEquals(16, table.getStackInSlot(0).getCount());
        assertEquals(3, items.insertItem(0, new net.minecraft.world.item.ItemStack(Items.APPLE, 3), false).getCount(), "not in this slot");
        assertEquals(5, items.extractItem(0, 5, false).getCount());
        assertEquals(11, table.getStackInSlot(0).getCount());
        assertNotNull(BuiltinAdapters.items1122(table, null, null));
    }

    @Test
    void aSidedOneAlsoByItsSides() {
        Oven oven = new Oven();
        var above = BuiltinAdapters.items1122(oven, Direction.UP, null);
        assertEquals(1, above.getSlots());
        assertTrue(above.insertItem(0, bread(2), false).isEmpty());
        assertEquals(2, oven.getStackInSlot(0).getCount());
        assertTrue(above.extractItem(0, 1, false).isEmpty(), "nothing comes out above");
        assertEquals(2, BuiltinAdapters.items1122(oven, Direction.NORTH, null).insertItem(0, bread(2), false).getCount(), "nothing goes in at the side");
        oven.setInventorySlotContents(1, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(bread(1)));
        assertEquals(1, BuiltinAdapters.items1122(oven, Direction.DOWN, null).extractItem(0, 1, false).getCount());
    }

    @Test
    void handlersOfAllSidesAreTheOnlyOnes() {
        Handled tile = new Handled(EnumFacing.values());
        for (EnumFacing side : EnumFacing.values()) {
            var items = BuiltinAdapters.items1122(tile, Direction.from3DDataValue(side.getIndex()), null);
            assertEquals(3 + side.getIndex(), items.getSlots(), "its own handler at " + side);
            assertTrue(items.insertItem(0, bread(1), false).isEmpty());
            assertEquals(1, tile.own.get(side).getStackInSlot(0).getCount(), "it arrives there");
        }
        assertTrue(tile.isEmpty(), "nothing went into the inventory beside them");
        assertNull(BuiltinAdapters.items1122(tile, null, null), "without a side the items would show twice");
    }

    /** 1.12.2's hopper asked the side it touches for a handler (VanillaInventoryCodeHooks.getItemHandler) and used the inventory by that side when there was none. */
    @Test
    void aSideWithoutAHandlerIsTheInventorysSide() {
        Handled tile = new Handled(EnumFacing.NORTH, EnumFacing.EAST);
        assertEquals(5, BuiltinAdapters.items1122(tile, Direction.NORTH, null).getSlots());
        assertEquals(8, BuiltinAdapters.items1122(tile, Direction.EAST, null).getSlots());
        var above = BuiltinAdapters.items1122(tile, Direction.UP, null);
        assertEquals(1, above.getSlots());
        assertTrue(above.insertItem(0, bread(2), false).isEmpty());
        assertEquals(2, tile.getStackInSlot(0).getCount(), "into the inventory's slot for that side");
        assertTrue(above.extractItem(0, 1, false).isEmpty(), "nothing comes out above");
        tile.setInventorySlotContents(1, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(bread(1)));
        assertEquals(1, BuiltinAdapters.items1122(tile, Direction.DOWN, null).extractItem(0, 1, false).getCount());
        assertEquals(2, BuiltinAdapters.items1122(tile, Direction.WEST, null).insertItem(0, bread(2), false).getCount(), "the inventory lets nothing in at that side");
        assertNull(BuiltinAdapters.items1122(tile, null, null));
    }

    @Test
    void aTileWithoutItemsHasNone() {
        assertNull(BuiltinAdapters.items1122(new TileEntity() {}, Direction.UP, null));
    }
}
