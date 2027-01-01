package legacyconnector.v1_7_10.baubles.common.container;

import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import legacyconnector.v1_7_10.baubles.api.expanded.IBaubleExpanded;
import legacyconnector.v1_7_10.baubles.common.BaublesConfig;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * A slot of the Baubles inventory screen: holds only baubles of the slot's kind that the player may equip, one at a time unless the pack allows more, and gives one back
 * only when the bauble agrees to come off. Baubles names the kind with a {@link BaubleType}, Baubles Expanded with its type name.
 */
public class SlotBauble extends Slot {
    private final int baubleSlot;
    /** Baubles Expanded's name of the slot's kind; null for a slot made without one, which takes every bauble. */
    private final String mcc$type;

    public SlotBauble(IInventory inventory, int baubleSlot, int x, int y) {
        super(inventory, baubleSlot, x, y);
        this.baubleSlot = baubleSlot;
        this.mcc$type = null;
    }

    /** Baubles. */
    public SlotBauble(IInventory inventory, BaubleType type, int slot, int x, int y) {
        super(inventory, slot, x, y);
        this.baubleSlot = slot;
        this.mcc$type = BaubleExpandedSlots.getTypeFromBaubleType(type);
    }

    /** Baubles Expanded: no name is its "unknown" kind, which no bauble has. */
    public SlotBauble(IInventory inventory, String type, int slot, int x, int y) {
        super(inventory, slot, x, y);
        this.baubleSlot = slot;
        this.mcc$type = type == null ? "unknown" : type;
    }

    /** Baubles Expanded's name of the slot's kind. */
    public String getSlotType() {
        return mcc$type == null ? "unknown" : mcc$type;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof IBauble bauble)) return false;
        // the kind first: a bauble of another kind is not asked whether it may be put on
        if (!isOfKind(bauble, stack)) return false;
        // Baubles cast the inventory to its own class for the player; a mod's other inventory knows none, so there only the kind decides
        if (!(inventory instanceof InventoryBaubles own)) return true;
        var player = own.player == null ? null : own.player.get();
        return player == null || bauble.canEquip(stack, player);
    }

    private boolean isOfKind(IBauble bauble, ItemStack stack) {
        if (mcc$type == null) return true;
        if (bauble instanceof IBaubleExpanded expanded) {
            String[] types = expanded.getBaubleTypes(stack);
            if (types != null) for (String t : types) if (BaublesConfig.canTypeFitSlot(t, mcc$type)) return true;
            return false;
        }
        return BaublesConfig.canTypeFitSlot(BaubleExpandedSlots.getTypeFromBaubleType(bauble.getBaubleType(stack)), mcc$type);
    }

    @Override
    public boolean canTakeStack(EntityPlayer player) {
        ItemStack stack = getStack();
        if (stack == null) return false;
        // Baubles cast the item unchecked; a slot of the Curios view can hold a modern curio, which has no say here
        return !(stack.getItem() instanceof IBauble bauble) || bauble.canUnequip(stack, player);
    }

    @Override
    public void onSlotChanged() {
        super.onSlotChanged();
        ItemStack stack = getStack();
        if (stack == null || !(stack.getItem() instanceof IBaubleExpanded bauble) || !(inventory instanceof InventoryBaubles own)) return;
        var player = own.player == null ? null : own.player.get();
        if (player != null) bauble.onSlotContentsChanged(stack, player);
    }

    @Override
    public int getSlotStackLimit() {
        return BaublesConfig.getStackLimitForSlotType(mcc$type);
    }

    public int mcc$baubleSlot() {
        return baubleSlot;
    }
}
