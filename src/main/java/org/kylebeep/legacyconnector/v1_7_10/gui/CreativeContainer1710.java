package org.kylebeep.legacyconnector.v1_7_10.gui;

import java.util.AbstractList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainerCreative;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * The game's creative menu as the creative container mods know ({@code ((ContainerCreative) gui.inventorySlots).itemList}, and the same object in
 * {@code player.openContainer}): the slots are the window's, and the list is the one it shows, so what a mod adds to it appears there. Client only.
 */
final class CreativeContainer1710 extends GuiContainerCreative.ContainerCreative implements ModernMenuView1710 {
    private final CreativeModeInventoryScreen.ItemPickerMenu modern;

    CreativeContainer1710(AbstractContainerMenu menu) {
        this.modern = (CreativeModeInventoryScreen.ItemPickerMenu) menu;
        this.windowId = modern.containerId;
        this.mcc$menu = modern;
        this.itemList = stacks(modern.items);
        mcc$sync();
    }

    /** A modern list of stacks as the legacy list of them. */
    static List<ItemStack> stacks(List<net.minecraft.world.item.ItemStack> items) {
        return new AbstractList<ItemStack>() {
            @Override
            public int size() {
                return items.size();
            }

            @Override
            public ItemStack get(int index) {
                return ItemStack.mcc$wrap(items.get(index));
            }

            @Override
            public ItemStack set(int index, ItemStack value) {
                return ItemStack.mcc$wrap(items.set(index, ItemStack.mcc$toModern(value)));
            }

            @Override
            public void add(int index, ItemStack value) {
                items.add(index, ItemStack.mcc$toModern(value));
            }

            @Override
            public ItemStack remove(int index) {
                return ItemStack.mcc$wrap(items.remove(index));
            }

            @Override
            public void clear() {
                items.clear();
            }
        };
    }

    @Override
    public void scrollTo(float position) {
        modern.scrollTo(position);
    }

    @Override
    public AbstractContainerMenu mcc$modern() {
        return modern;
    }

    @Override
    public void mcc$sync() {
        MenuParts1710.addSlots(this, modern, null);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return MenuParts1710.transfer(modern, player, index);
    }

    @Override
    public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
        return MenuParts1710.click(this, modern, slotId, button, mode, player);
    }

    @Override
    public void detectAndSendChanges() {
        modern.broadcastChanges();
        if (crafters.isEmpty()) return;
        mcc$sync();
        mcc$notifyCrafters();
    }

    @Override
    public void mcc$tickCrafters() {
        if (!crafters.isEmpty()) detectAndSendChanges();
    }

    /** The modern menu keeps what lies in it. */
    @Override
    public void onContainerClosed(EntityPlayer player) {
    }

    @Override
    public void onCraftMatrixChanged(IInventory inventory) {
    }
}
