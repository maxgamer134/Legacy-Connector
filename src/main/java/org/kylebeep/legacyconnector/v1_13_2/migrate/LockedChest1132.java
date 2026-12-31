package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Chests1144;

/**
 * The inventory 1.13's {@code BlockChest.getContainer} answered: both halves of a double chest as one, which a player could be shown. Null when
 * there is no chest there or it cannot be opened. The game has the inventory and the menu apart now.
 */
public final class LockedChest1132 implements LockableContainer1132, MenuProvider {
    private final Container inventory;
    private final MenuProvider menu;

    private LockedChest1132(Container inventory, MenuProvider menu) {
        this.inventory = inventory;
        this.menu = menu;
    }

    public static LockableContainer1132 of(ChestBlock chest, BlockState state, Level level, BlockPos pos, boolean allowBlocked) {
        Container inventory = (Container) Chests1144.combine(state, level, pos, allowBlocked, Chests1144.containers());
        MenuProvider menu = (MenuProvider) Chests1144.combine(state, level, pos, allowBlocked, Chests1144.menus());
        return inventory == null || menu == null ? null : new LockedChest1132(inventory, menu);
    }

    @Override
    public Component getDisplayName() {
        return menu.getDisplayName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return menu.createMenu(id, playerInventory, player);
    }

    @Override
    public int getContainerSize() {
        return inventory.getContainerSize();
    }

    @Override
    public boolean isEmpty() {
        return inventory.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return inventory.getItem(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        return inventory.removeItem(slot, count);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return inventory.removeItemNoUpdate(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        inventory.setItem(slot, stack);
    }

    @Override
    public int getMaxStackSize() {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.StackLimits1201.ofContainer(inventory);
    }

    @Override
    public void setChanged() {
        inventory.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return inventory.stillValid(player);
    }

    @Override
    public void startOpen(Player player) {
        inventory.startOpen(player);
    }

    @Override
    public void stopOpen(Player player) {
        inventory.stopOpen(player);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return inventory.canPlaceItem(slot, stack);
    }

    @Override
    public void clearContent() {
        inventory.clearContent();
    }
}
