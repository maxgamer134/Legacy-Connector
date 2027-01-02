package org.kylebeep.legacyconnector.v1_12_2.gui;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainerCreative;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * The game's creative menu as 1.12.2's {@code GuiContainerCreative.ContainerCreative}, for {@code player.openContainer} and the creative screen's
 * {@code inventorySlots} alike: the slots are the window's, and {@code itemList} is the list it shows. Client only.
 */
final class ModernCreativeContainer1122 extends GuiContainerCreative.ContainerCreative implements ModernMenuView1122 {
    private final CreativeModeInventoryScreen.ItemPickerMenu modern;

    ModernCreativeContainer1122(AbstractContainerMenu menu) {
        super(null);
        this.modern = (CreativeModeInventoryScreen.ItemPickerMenu) menu;
        this.windowId = modern.containerId;
        mcc$attachModern(modern, new CreativeItems(modern.items));
        mcc$sync();
    }

    /** Legacy list operations act directly on the native creative menu's results. */
    private static final class CreativeItems extends NonNullList<ItemStack> {
        private final List<net.minecraft.world.item.ItemStack> items;

        CreativeItems(List<net.minecraft.world.item.ItemStack> items) {
            this.items = items;
        }

        @Override public int size() { return items.size(); }
        @Override public ItemStack get(int index) { return Stacks1122.view(items.get(index)); }
        @Override public ItemStack set(int index, ItemStack value) {
            return Stacks1122.fromModern(items.set(index, Stacks1122.toModern(java.util.Objects.requireNonNull(value))));
        }
        @Override public void add(int index, ItemStack value) {
            items.add(index, Stacks1122.toModern(java.util.Objects.requireNonNull(value)));
        }
        @Override public ItemStack remove(int index) { return Stacks1122.fromModern(items.remove(index)); }
        @Override public void clear() { items.clear(); }
    }

    @Override
    public AbstractContainerMenu mcc$modern() {
        return modern;
    }

    @Override
    public void mcc$sync() {
        MenuParts1122.addSlots(this, modern, null);
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickType, EntityPlayer player) {
        return ModernMenuView1122.click(this, modern, slotId, dragType, clickType, player);
    }

    @Override
    public void detectAndSendChanges() {
        modern.broadcastChanges();
        if (!listeners.isEmpty()) {
            mcc$sync();
            super.detectAndSendChanges();
        }
    }

    @Override
    public void mcc$tickListeners() {
        if (!listeners.isEmpty()) detectAndSendChanges();
    }

    /** The modern menu keeps what lies in it. */
    @Override
    public void onContainerClosed(EntityPlayer player) {
    }
}
