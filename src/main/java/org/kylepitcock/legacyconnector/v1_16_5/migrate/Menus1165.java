package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 1.16 {@code Container} members that 1.17's menu state ids replaced (forward stage A1): the client set slots without a state id, synchronised
 * per player and counted transactions with {@code backup}.
 */
public final class Menus1165 {
    private Menus1165() {}

    /** The menu's current state id: {@code menu.setItem(slot, stack)} becomes {@code setItem(slot, stateId, stack)} (an =args row). */
    public static int stateId(AbstractContainerMenu menu) {
        return menu.getStateId();
    }

    private static final java.lang.reflect.Field STATE_ID = stateIdField();

    private static java.lang.reflect.Field stateIdField() {
        try {
            java.lang.reflect.Field f = AbstractContainerMenu.class.getDeclaredField("stateId");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * The slot of a 1.16 {@code setItem(slot, stack)} override called by 1.17's {@code setItem(slot, stateId, stack)} (a bridge; the client's slot
     * packet): the menu takes the packet's state id first, as vanilla's own {@code setItem} does, so the mod's override (and its super call, which
     * keeps the menu's current id) leaves the client in step with the server. With an old id every click made the server resend the whole menu.
     */
    public static int slotWithState(Object menu, int slot, int stateId) {
        if (STATE_ID != null && menu instanceof AbstractContainerMenu m) {
            try {
                STATE_ID.setInt(m, stateId);
            } catch (IllegalAccessException | RuntimeException ignored) {
                // the old id stays: the server resends the menu, as before
            }
        }
        return slot;
    }

    /** {@code menu.setAll(stacks)}: 1.17's {@code initializeContents} with the current state id and carried stack. */
    public static void setAll(AbstractContainerMenu menu, List<ItemStack> stacks) {
        menu.initializeContents(menu.getStateId(), stacks, menu.getCarried());
    }

    /** {@code menu.backup(inventory)}: the transaction counter became the state id. */
    public static short backup(AbstractContainerMenu menu, Inventory inventory) {
        return (short) menu.incrementStateId();
    }

    /** {@code menu.isSynched(player)}: 1.17 dropped the per-player sync flag; every listening player is in sync. */
    public static boolean isSynched(AbstractContainerMenu menu, Player player) {
        return true;
    }

    /** {@code menu.setSynched(player, synched)}: nothing to record since 1.17. */
    public static void setSynched(AbstractContainerMenu menu, Player player, boolean synched) {}

    /**
     * {@code Container.getQuickCraftSlotCount(slots, type, stack, slotStackSize)}: set the stack's count to what one slot gets from a drag of this type,
     * plus what the slot held. 1.17's {@code getQuickCraftPlaceCount} answers the first part.
     */
    public static void getQuickCraftSlotCount(Set<Slot> slots, int type, ItemStack stack, int slotStackSize) {
        stack.setCount(AbstractContainerMenu.getQuickCraftPlaceCount(slots, type, stack) + slotStackSize);
    }
}
