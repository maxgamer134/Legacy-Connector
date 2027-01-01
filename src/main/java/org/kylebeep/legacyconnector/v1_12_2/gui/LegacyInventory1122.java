package org.kylebeep.legacyconnector.v1_12_2.gui;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** Modern {@link net.minecraft.world.Container} view of a 1.12.2 {@link IInventory} (what the modern slots of a legacy menu belong to). */
public final class LegacyInventory1122 implements net.minecraft.world.Container {
    /** One view per inventory while anybody holds the view. The view holds its inventory (a tile entity, a player), so the map must not hold the view. */
    private static final Map<IInventory, LegacyInventory1122> VIEWS =
            new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();
    private static final LegacyInventory1122 NONE = new LegacyInventory1122(null);
    private final IInventory inv;
    /** What the slots last handed out, by slot (null: nothing since the slot was set or emptied). */
    private Handed[] handed = new Handed[0];

    /** A slot's legacy stack, the modern one made of it, and the count both had. */
    private record Handed(ItemStack legacy, net.minecraft.world.item.ItemStack modern, int count) {}

    private LegacyInventory1122(IInventory inv) {
        this.inv = inv;
    }

    public static LegacyInventory1122 of(IInventory inv) {
        return inv == null ? NONE : VIEWS.computeIfAbsent(inv, LegacyInventory1122::new);
    }

    public IInventory legacy() {
        return inv;
    }

    @Override
    public int getContainerSize() {
        return inv == null ? 0 : inv.getSizeInventory();
    }

    @Override
    public boolean isEmpty() {
        return inv == null || inv.isEmpty();
    }

    /**
     * The game changes the count of the stack a slot holds and then says that something changed (a shift-click onto a stack that lies there already). 1.12.2
     * handed out the stack itself; this one is made of it, so its new count goes back: at {@link #setChanged}, or when the slot is read again.
     */
    @Override
    public net.minecraft.world.item.ItemStack getItem(int slot) {
        if (inv == null) return net.minecraft.world.item.ItemStack.EMPTY;
        keepCount(slot);
        ItemStack held = inv.getStackInSlot(slot);
        var modern = Stacks1122.toModern(held);
        if (modern.isEmpty()) forget(slot);
        else {
            if (slot >= handed.length) handed = java.util.Arrays.copyOf(handed, Math.max(slot + 1, inv.getSizeInventory()));
            handed[slot] = new Handed(held, modern, modern.getCount());
        }
        return modern;
    }

    /** Gives the legacy stack the count the game gave the modern one, unless the mod put another stack there or counted itself since. */
    private void keepCount(int slot) {
        Handed last = slot >= 0 && slot < handed.length ? handed[slot] : null;
        if (last == null || last.count >= 0) return;
        handed[slot] = null;
        if (inv.getStackInSlot(slot) == last.legacy && last.legacy.getCount() == last.count) last.legacy.setCount(last.modern.getCount());
    }

    private void forget(int slot) {
        if (slot >= 0 && slot < handed.length) handed[slot] = null;
    }

    @Override
    public net.minecraft.world.item.ItemStack removeItem(int slot, int amount) {
        if (inv != null) keepCount(slot);
        forget(slot);
        return inv == null ? net.minecraft.world.item.ItemStack.EMPTY : Stacks1122.toModern(inv.decrStackSize(slot, amount));
    }

    @Override
    public net.minecraft.world.item.ItemStack removeItemNoUpdate(int slot) {
        if (inv != null) keepCount(slot);
        forget(slot);
        return inv == null ? net.minecraft.world.item.ItemStack.EMPTY : Stacks1122.toModern(inv.removeStackFromSlot(slot));
    }

    @Override
    public void setItem(int slot, net.minecraft.world.item.ItemStack stack) {
        forget(slot);
        if (inv != null) inv.setInventorySlotContents(slot, Stacks1122.fromModern(stack));
    }

    @Override
    public int getMaxStackSize() {
        return inv == null ? 64 : inv.getInventoryStackLimit();
    }

    @Override
    public void setChanged() {
        if (inv == null) return;
        for (int i = 0; i < handed.length; i++) keepCount(i);
        inv.markDirty();
    }

    @Override
    public boolean stillValid(Player player) {
        return inv == null || EntityBridge1122.wrap(player) instanceof EntityPlayer p && inv.isUsableByPlayer(p);
    }

    /** A chest's lid, sound and number of users: 1.12.2's containers told the inventory when they were made and closed. */
    @Override
    public void startOpen(Player player) {
        if (inv != null && EntityBridge1122.wrap(player) instanceof EntityPlayer p) inv.openInventory(p);
    }

    @Override
    public void stopOpen(Player player) {
        if (inv != null && EntityBridge1122.wrap(player) instanceof EntityPlayer p) inv.closeInventory(p);
    }

    @Override
    public boolean canPlaceItem(int slot, net.minecraft.world.item.ItemStack stack) {
        return inv != null && inv.isItemValidForSlot(slot, Stacks1122.fromModern(stack));
    }

    @Override
    public void clearContent() {
        handed = new Handed[0];
        if (inv != null) inv.clear();
    }
}
