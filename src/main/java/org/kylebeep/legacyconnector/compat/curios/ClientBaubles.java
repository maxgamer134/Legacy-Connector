package org.kylebeep.legacyconnector.compat.curios;

import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** What a client does when the server says that a worn bauble changed. Uses no class of Curios. */
final class ClientBaubles {
    private ClientBaubles() {}

    /**
     * Takes off what the client was last told is in the slot and puts {@code now} on. Not what the slot holds: Curios sends the stack too, and
     * then the slot has the new one already.
     */
    static void changed(WornTold told, Object wearer, Object key, IInventory slots, int slot, ItemStack now, EntityPlayer player, boolean calls) {
        ItemStack before = ItemStack.mcc$wrap(told.told(wearer, key));
        if (calls && before != null && before.getItem() instanceof IBauble bauble) bauble.onUnequipped(before, player);
        slots.setInventorySlotContents(slot, now);
        told.settle(wearer, key, ItemStack.mcc$toModern(now));
        if (calls && now != null && now.getItem() instanceof IBauble bauble) bauble.onEquipped(now, player);
    }
}
