package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.common.collect.MapMaker;
import java.util.Map;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * Baubles' slots (amulet, two rings, belt and what mods add through Baubles Expanded) held in memory per player, for packs that have the Baubles API (shaded in
 * mods such as Extra Utilities) but neither Baubles nor Curios: {@code BaublesApi.getBaubles} used to return null there and
 * Thaumcraft's runic shielding crashed every tick. Not persisted; with Curios installed the Curios-backed inventory is used.
 */
public final class PlainBaubles implements IInventory {
    /** By the player object itself: the client's and the server's object of one player count as equal (same entity id). */
    private static final Map<EntityPlayer, PlainBaubles> BY_PLAYER = new MapMaker().weakKeys().makeMap();
    private final ItemStack[] slots = new ItemStack[legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots.slotsCurrentlyUsed()];

    private PlainBaubles() {}

    public static IInventory of(EntityPlayer player) {
        return BY_PLAYER.computeIfAbsent(player, p -> new PlainBaubles());
    }

    @Override public int getSizeInventory() { return slots.length; }
    @Override public ItemStack getStackInSlot(int slot) { return slot >= 0 && slot < slots.length ? slots[slot] : null; }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ItemStack s = getStackInSlot(slot);
        if (s == null) return null;
        if (ItemStack.mcc$get$stackSize(s) <= amount) {
            slots[slot] = null;
            return s;
        }
        ItemStack out = s.splitStack(amount);
        if (ItemStack.mcc$get$stackSize(s) == 0) slots[slot] = null;
        return out;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack s = getStackInSlot(slot);
        if (s != null) slots[slot] = null;
        return s;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot >= 0 && slot < slots.length) slots[slot] = stack;
    }

    @Override public String getInventoryName() { return "Baubles"; }
    @Override public boolean hasCustomInventoryName() { return false; }
    @Override public int getInventoryStackLimit() { return 1; }
    @Override public void markDirty() {}
    @Override public boolean isUseableByPlayer(EntityPlayer p) { return true; }
    @Override public void openInventory() {}
    @Override public void closeInventory() {}
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return takes(slot, stack); }

    /** Whether the stack is a bauble of the slot's kind. */
    public static boolean takes(int slot, ItemStack stack) {
        if (slot < 0 || slot >= legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots.slotsCurrentlyUsed()
                || stack == null || !(stack.getItem() instanceof IBauble b)) return false;
        if (b instanceof legacyconnector.v1_7_10.baubles.api.expanded.IBaubleExpanded ex) {
            String[] names = ex.getBaubleTypes(stack);
            if (names != null && names.length > 0) {
                String here = legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots.getSlotType(slot);
                for (String n : names) if (legacyconnector.v1_7_10.baubles.common.BaublesConfig.canTypeFitSlot(n, here)) return true;
                return false;
            }
        }
        legacyconnector.v1_7_10.baubles.api.BaubleType type = b.getBaubleType(stack);
        return type != null && (type.hasSlot(slot) || legacyconnector.v1_7_10.baubles.common.BaublesConfig.canTypeFitSlot(type.getTypeName(),
                legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots.getSlotType(slot)));
    }
}
