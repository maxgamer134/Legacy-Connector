package legacyconnector.v1_12_2.net.minecraftforge.items;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.Test;

/** An item handler of a jar older than the member Forge added ({@code getSlotLimit}, 1.11) answers as before it. */
class OldItemHandlerTest {
    @Test
    void aHandlerWithoutSlotLimitHoldsAStack() {
        IItemHandler old = new IItemHandler() {
            @Override
            public int getSlots() {
                return 1;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return null;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return null;
            }
        };
        assertEquals(64, old.getSlotLimit(0));
    }
}
