package legacyconnector.v1_12_2.baubles.common.container;

import legacyconnector.v1_12_2.baubles.api.IBauble;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities;
import legacyconnector.v1_12_2.baubles.api.cap.IBaublesItemHandler;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.items.SlotItemHandler;

/** Baubles: a container slot over one slot of the player's Baubles handler (an addon's own screen, e.g. a bauble box, reuses it). */
public class SlotBauble extends SlotItemHandler {
    private final int baubleSlot;
    private final EntityPlayer player;

    public SlotBauble(EntityPlayer player, IBaublesItemHandler itemHandler, int slot, int x, int y) {
        super(itemHandler, slot, x, y);
        this.baubleSlot = slot;
        this.player = player;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return ((IBaublesItemHandler) getItemHandler()).isItemValidForSlot(baubleSlot, stack, player);
    }

    @Override
    public boolean canTakeStack(EntityPlayer playerIn) {
        ItemStack stack = getStack();
        if (stack.isEmpty()) return false;
        IBauble bauble = BaublesCapabilities.mcc$bauble(stack);
        // a slot of the Curios view can hold a modern curio, which has no say here
        return bauble == null || bauble.canUnequip(stack, playerIn);
    }

    private boolean blocked() {
        return ((IBaublesItemHandler) getItemHandler()).isEventBlocked();
    }

    @Override
    public ItemStack onTake(EntityPlayer playerIn, ItemStack stack) {
        if (!getHasStack() && !blocked()) {
            IBauble bauble = BaublesCapabilities.mcc$bauble(stack);
            if (bauble != null) bauble.onUnequipped(stack, playerIn);
        }
        super.onTake(playerIn, stack);
        return stack;
    }

    @Override
    public void putStack(ItemStack stack) {
        ItemStack worn = getStack();
        if (!worn.isEmpty() && !ItemStack.areItemStacksEqual(stack, worn) && !blocked()) {
            IBauble bauble = BaublesCapabilities.mcc$bauble(worn);
            if (bauble != null) bauble.onUnequipped(worn, player);
        }
        ItemStack before = getStack().copy();
        super.putStack(stack);
        worn = getStack();
        if (!worn.isEmpty() && !ItemStack.areItemStacksEqual(before, worn) && !blocked()) {
            IBauble bauble = BaublesCapabilities.mcc$bauble(worn);
            if (bauble != null) bauble.onEquipped(worn, player);
        }
    }

    @Override
    public int getSlotStackLimit() {
        return 1;
    }
}
