package legacyconnector.v1_12_2.net.minecraftforge.items;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

public interface IItemHandler {
    int getSlots();

    ItemStack getStackInSlot(int slot);

    ItemStack insertItem(int slot, ItemStack stack, boolean simulate);

    ItemStack extractItem(int slot, int amount, boolean simulate);

    default int getSlotLimit(int slot) {
        return 64; // Forge added it in 1.11: a handler of an older jar holds a stack, as every slot did
    }

    /** Forge: whether the stack may go in the slot at all (before stack sizes); any stack by default. */
    default boolean isItemValid(int slot, ItemStack stack) {
        return true;
    }
}
