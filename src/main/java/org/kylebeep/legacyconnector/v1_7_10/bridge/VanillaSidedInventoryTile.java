package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;

/**
 * Legacy view of a modern block entity whose slots depend on the face ({@link WorldlyContainer}: brewing stands, shulker boxes, modern
 * mods' machines): legacy pipes and hoppers ask {@link ISidedInventory}, and a plain inventory would let them reach every slot from any side.
 */
public class VanillaSidedInventoryTile extends VanillaInventoryTile implements ISidedInventory {
    private WorldlyContainer sided;

    public VanillaSidedInventoryTile(WorldlyContainer inv) {
        super(inv);
        this.sided = inv;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof WorldlyContainer container)) return;
        sided = container;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return slots(sided, side);
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return insert(sided, slot, stack, side);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return extract(sided, slot, stack, side);
    }

    /** Legacy side numbers are modern {@code Direction} 3D data values (0 down, 1 up, 2 north, 3 south, 4 west, 5 east). */
    static Direction face(int side) {
        return Direction.from3DDataValue(side);
    }

    public static int[] slots(WorldlyContainer c, int side) {
        return c.getSlotsForFace(face(side)).clone();
    }

    public static boolean insert(WorldlyContainer c, int slot, ItemStack stack, int side) {
        return c.canPlaceItemThroughFace(slot, ItemStack.mcc$toModern(stack), face(side));
    }

    public static boolean extract(WorldlyContainer c, int slot, ItemStack stack, int side) {
        return c.canTakeItemThroughFace(slot, ItemStack.mcc$toModern(stack), face(side));
    }
}
