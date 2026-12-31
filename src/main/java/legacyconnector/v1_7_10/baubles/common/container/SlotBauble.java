package legacyconnector.v1_7_10.baubles.common.container;

import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import legacyconnector.v1_7_10.baubles.api.expanded.IBaubleExpanded;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * A slot of the Baubles inventory screen: holds only baubles of the slot's kind that the player may equip, one at a time, and gives one back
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
        this.mcc$type = BaubleExpandedSlots.typeName(type);
    }

    /** Baubles Expanded: no name is its "unknown" kind, which no bauble has. */
    public SlotBauble(IInventory inventory, String type, int slot, int x, int y) {
        super(inventory, slot, x, y);
        this.baubleSlot = slot;
        this.mcc$type = type == null ? "unknown" : type;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof IBauble bauble)) return false;
        // the kind first: a bauble of another kind is not asked whether it may be put on
        if (!isOfKind(bauble, stack)) return false;
        // Baubles cast the inventory to its own class for the player; a mod's other inventory knows none, so there only the kind decides
        return !(inventory instanceof InventoryBaubles own) || own.player == null || bauble.canEquip(stack, own.player);
    }

    private boolean isOfKind(IBauble bauble, ItemStack stack) {
        if (mcc$type == null) return true;
        if (bauble instanceof IBaubleExpanded expanded) {
            String[] types = expanded.getBaubleTypes(stack);
            if (types != null) for (String t : types) if (mcc$type.equals(t)) return true;
            return false;
        }
        return mcc$type.equals(BaubleExpandedSlots.typeName(bauble.getBaubleType(stack)));
    }

    @Override
    public boolean canTakeStack(EntityPlayer player) {
        ItemStack stack = getStack();
        if (stack == null) return false;
        // Baubles cast the item unchecked; a slot of the Curios view can hold a modern curio, which has no say here
        return !(stack.getItem() instanceof IBauble bauble) || bauble.canUnequip(stack, player);
    }

    @Override
    public int getSlotStackLimit() {
        return 1;
    }

    public int mcc$baubleSlot() {
        return baubleSlot;
    }
}
