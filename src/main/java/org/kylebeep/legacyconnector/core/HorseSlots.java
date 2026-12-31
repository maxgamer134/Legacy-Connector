package org.kylebeep.legacyconnector.core;

import net.minecraft.world.Container;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The inventory of one of the game's horses in the old order: saddle, armour, then the bags. The game keeps the armour outside of it. */
public record HorseSlots(AbstractHorse horse) implements Container {
    private Container of(int slot) {
        return slot == 1 ? horse.getBodyArmorAccess() : horse.getInventory();
    }

    private static int at(int slot) {
        return slot == 0 ? 0 : slot - 1; // the armour is the only one of its container
    }

    private boolean has(int slot) {
        return slot >= 0 && slot < getContainerSize();
    }

    @Override
    public int getContainerSize() {
        return horse.getInventory().getContainerSize() + 1;
    }

    @Override
    public boolean isEmpty() {
        return horse.getInventory().isEmpty() && horse.getBodyArmorAccess().isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return has(slot) ? of(slot).getItem(at(slot)) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return has(slot) ? of(slot).removeItem(at(slot), amount) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return has(slot) ? of(slot).removeItemNoUpdate(at(slot)) : ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (has(slot)) of(slot).setItem(at(slot), stack);
    }

    @Override
    public void setChanged() {
        horse.getInventory().setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return horse.getInventory().stillValid(player);
    }

    @Override
    public void clearContent() {
        horse.getInventory().clearContent();
        horse.getBodyArmorAccess().clearContent();
    }
}
