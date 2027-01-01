package org.kylebeep.legacyconnector.v1_7_10.gui;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * Modern {@link Container} view of a legacy {@link IInventory}. Item stacks are shared, not copied: a legacy
 * inventory stores legacy stack views whose backing modern stack is exactly what this returns.
 * Also used for hopper/comparator/capability access to legacy inventories.
 */
public final class LegacyInventoryContainer implements net.minecraft.world.WorldlyContainer {
    /** One view per inventory while anybody holds the view. The view holds its inventory (a tile entity, a player), so the map must not hold the view. */
    private static final Map<IInventory, LegacyInventoryContainer> VIEWS =
            new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();
    /** What a slot stands on that a mod gave no inventory (Thermal Expansion's augment slots). */
    private static final LegacyInventoryContainer NONE = new LegacyInventoryContainer(null);
    private final IInventory inv;

    private LegacyInventoryContainer(IInventory inv) {
        this.inv = inv;
    }

    /**
     * What a chest window shows: a chest of the game itself, also a double one a mod put together, where there is one. Such a chest counts who looks in and
     * asks the windows for it, which it finds by its own container: over a view of it the lid stayed shut.
     */
    public static net.minecraft.world.Container shown(IInventory inv) {
        var single = gameChest(inv);
        if (single != null) return single;
        if (inv instanceof legacyconnector.v1_7_10.net.minecraft.inventory.InventoryLargeChest large) {
            var first = gameChest(large.mcc$upper());
            var second = gameChest(large.mcc$lower());
            if (first != null && second != null) return new net.minecraft.world.CompoundContainer(first, second);
        }
        return of(inv);
    }

    private static net.minecraft.world.level.block.entity.ChestBlockEntity gameChest(IInventory inv) {
        return inv instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest chest
                && chest.mcc$container() instanceof net.minecraft.world.level.block.entity.ChestBlockEntity game ? game : null;
    }

    public static LegacyInventoryContainer of(IInventory inv) {
        return inv == null ? NONE : VIEWS.computeIfAbsent(inv, LegacyInventoryContainer::new);
    }

    /** The inventory, null for a slot that has none. */
    public IInventory legacy() {
        return inv;
    }

    @Override
    public int getContainerSize() {
        return inv == null ? 0 : inv.getSizeInventory();
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0, n = getContainerSize(); i < n; i++) if (inv.getStackInSlot(i) != null) return false;
        return true;
    }

    @Override
    public net.minecraft.world.item.ItemStack getItem(int slot) {
        return inv == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(inv.getStackInSlot(slot));
    }

    @Override
    public net.minecraft.world.item.ItemStack removeItem(int slot, int amount) {
        return inv == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(inv.decrStackSize(slot, amount));
    }

    @Override
    public net.minecraft.world.item.ItemStack removeItemNoUpdate(int slot) {
        return inv == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(inv.getStackInSlotOnClosing(slot));
    }

    @Override
    public void setItem(int slot, net.minecraft.world.item.ItemStack stack) {
        if (inv != null) inv.setInventorySlotContents(slot, ItemStack.mcc$wrap(stack));
    }

    @Override
    public int getMaxStackSize() {
        return inv == null ? 64 : inv.getInventoryStackLimit();
    }

    /**
     * The modern game and modern mods take from a stack itself and then say that the container changed, where old code asked for {@code decrStackSize}. That put
     * nothing into a slot it emptied; the mod's own inventory would still hold a stack of 0.
     */
    @Override
    public void setChanged() {
        if (inv == null) return;
        for (int i = 0, n = inv.getSizeInventory(); i < n; i++) {
            ItemStack there = inv.getStackInSlot(i);
            if (there != null && there.mcc$usedUpByGame()) inv.setInventorySlotContents(i, null);
        }
        inv.markDirty();
    }

    @Override
    public boolean stillValid(Player player) {
        return inv == null || inv.isUseableByPlayer((EntityPlayer) EntityBridge.wrap(player));
    }

    /**
     * A chest window (EntityPlayer.displayGUIChest) tells its container when a player opens and closes it, as 1.7.10's ContainerChest did
     * through openInventory/closeInventory: a tile entity counting its viewers (Witchery's leech chest, whose lid opens while somebody looks
     * in) never saw one.
     */
    @Override
    public void startOpen(Player player) {
        if (inv != null) inv.openInventory();
    }

    @Override
    public void stopOpen(Player player) {
        if (inv != null) inv.closeInventory();
    }

    @Override
    public boolean canPlaceItem(int slot, net.minecraft.world.item.ItemStack stack) {
        return inv != null && inv.isItemValidForSlot(slot, ItemStack.mcc$wrap(stack));
    }

    // Sided access: hoppers and item pipes honour the slots a legacy ISidedInventory offers on each face.
    private static final int[] NO_SLOTS = new int[0];

    @Override
    public int[] getSlotsForFace(net.minecraft.core.Direction face) {
        if (inv instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory sided) {
            int[] slots = sided.getAccessibleSlotsFromSide(face.get3DDataValue());
            return slots == null ? NO_SLOTS : slots;
        }
        int[] all = new int[getContainerSize()];
        for (int i = 0; i < all.length; i++) all[i] = i;
        return all;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction face) {
        if (inv instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory sided) {
            return sided.canInsertItem(slot, ItemStack.mcc$wrap(stack), face == null ? 0 : face.get3DDataValue());
        }
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction face) {
        if (inv instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory sided) {
            return sided.canExtractItem(slot, ItemStack.mcc$wrap(stack), face == null ? 0 : face.get3DDataValue());
        }
        return true;
    }

    @Override
    public void clearContent() {
        for (int i = 0, n = getContainerSize(); i < n; i++) inv.setInventorySlotContents(i, null);
    }
}
