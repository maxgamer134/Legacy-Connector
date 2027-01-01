package legacyconnector.v1_12_2.baubles.api.cap;

import legacyconnector.v1_12_2.baubles.api.IBauble;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler;

/** Baubles' slots of one player. Putting a stack in or taking it out here calls no bauble: a slot of a screen or the mod's own code does that. */
public class BaublesContainer extends ItemStackHandler implements IBaublesItemHandler {
    private static final int BAUBLE_SLOTS = 7;
    private boolean[] changed = new boolean[BAUBLE_SLOTS];
    private boolean blockEvents;
    /** Weak: the player's own container is kept with the player. */
    private java.lang.ref.WeakReference<EntityLivingBase> player;

    public BaublesContainer() {
        super(BAUBLE_SLOTS);
    }

    @Override
    public void setSize(int size) {
        super.setSize(Math.max(size, BAUBLE_SLOTS));
        changed = java.util.Arrays.copyOf(changed, stacks.size());
    }

    private EntityLivingBase wearer() {
        return player == null ? null : player.get();
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack, EntityLivingBase player) {
        if (stack == null || stack.isEmpty()) return false;
        IBauble bauble = BaublesCapabilities.mcc$bauble(stack);
        return bauble != null && bauble.canEquip(stack, player) && bauble.getBaubleType(stack).hasSlot(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        if (stack == null || stack.isEmpty() || isItemValidForSlot(slot, stack, wearer())) super.setStackInSlot(slot, stack == null ? ItemStack.EMPTY : stack);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return isItemValidForSlot(slot, stack, wearer()) ? super.insertItem(slot, stack, simulate) : stack;
    }

    @Override
    public boolean isEventBlocked() {
        return blockEvents;
    }

    @Override
    public void setEventBlock(boolean blockEvents) {
        this.blockEvents = blockEvents;
    }

    @Override
    protected void onContentsChanged(int slot) {
        setChanged(slot, true);
    }

    @Override
    public boolean isChanged(int slot) {
        return changed[slot];
    }

    @Override
    public void setChanged(int slot, boolean change) {
        changed[slot] = change;
    }

    @Override
    public void setPlayer(EntityLivingBase player) {
        this.player = player == null ? null : new java.lang.ref.WeakReference<>(player);
    }
}
