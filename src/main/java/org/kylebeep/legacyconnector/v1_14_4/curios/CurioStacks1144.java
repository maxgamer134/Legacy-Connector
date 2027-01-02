package org.kylebeep.legacyconnector.v1_14_4.curios;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Curios 1.x's {@code CurioStackHandler}, one slot type's stacks: the installed Curios' own, read and written through. */
public class CurioStacks1144 extends ItemStackHandler {
    private final IItemHandlerModifiable worn;

    public CurioStacks1144() {
        this(new ItemStackHandler(0));
    }

    public CurioStacks1144(IItemHandlerModifiable worn) {
        super(0);
        this.worn = worn;
    }

    @Override
    public int getSlots() {
        return worn.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return worn.getStackInSlot(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        worn.setStackInSlot(slot, stack);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return worn.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return worn.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return worn.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return worn.isItemValid(slot, stack);
    }
}
