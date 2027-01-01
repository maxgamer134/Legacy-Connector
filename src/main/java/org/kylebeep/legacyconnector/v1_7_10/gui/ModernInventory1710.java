package org.kylebeep.legacyconnector.v1_7_10.gui;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.Container;

/** A modern inventory that is no block entity (an anvil's inputs, a client's chest) as a 1.7.10 {@link IInventory}: what lies in the one lies in the other. */
public class ModernInventory1710 implements IInventory {
    /** Held weakly: a view holds its container, which the map would otherwise keep for good. */
    private static final Map<Container, WeakReference<ModernInventory1710>> VIEWS = new WeakHashMap<>();
    private final Container modern;

    protected ModernInventory1710(Container modern) {
        this.modern = modern;
    }

    /** One view per container, so slots of one inventory name the same object. */
    public static ModernInventory1710 of(Container modern) {
        synchronized (VIEWS) {
            var known = VIEWS.get(modern);
            ModernInventory1710 view = known == null ? null : known.get();
            if (view == null) VIEWS.put(modern, new WeakReference<>(view = new ModernInventory1710(modern)));
            return view;
        }
    }

    @Override
    public int getSizeInventory() {
        return org.kylebeep.legacyconnector.core.inventory.Slotless.slots(modern);
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot < 0 || slot >= modern.getContainerSize() ? null : ItemStack.mcc$inSlot(modern.getItem(slot));
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        return ItemStack.mcc$take(modern, slot, amount);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return ItemStack.mcc$wrap(modern.removeItemNoUpdate(slot));
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        modern.setItem(slot, ItemStack.mcc$toModern(stack));
    }

    @Override
    public String getInventoryName() {
        return modern instanceof net.minecraft.world.Nameable n ? n.getName().getString() : "container";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return modern instanceof net.minecraft.world.Nameable n && n.hasCustomName();
    }

    /** 1.7.10's limit was 64 (the modern default is 99). */
    @Override
    public int getInventoryStackLimit() {
        return Math.min(64, modern.getMaxStackSize());
    }

    @Override
    public void markDirty() {
        modern.setChanged();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return !(player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p) || modern.stillValid(p);
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return modern.canPlaceItem(slot, ItemStack.mcc$toModern(stack));
    }
}
