package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * 1.16's {@code Container.slotClick} result, which {@code PlayerController.windowClick} ({@code MultiPlayerGameMode.handleInventoryMouseClick})
 * returned; 1.17 made both void. 1.16 answered (checked in the 1.16.5 game classes) for a plain or right click ({@code PICKUP}, button 0 or 1, no
 * drag going on) on a slot a copy of the stack it held before the click; for a shift click ({@code QUICK_MOVE}) a copy of the last stack
 * {@code transferStackInSlot} moved while the slot still held that item (empty when one move emptied it); anything else empty. The shift click
 * result is recorded where 1.21.1's loop tests the same condition ({@code ContainerClickResult1165Mixin}).
 */
public final class ClickResult1165 {
    private static final ThreadLocal<ItemStack[]> RECORDING = new ThreadLocal<>();
    private static final VarHandle QUICKCRAFT_STATUS;

    static {
        VarHandle h = null;
        try {
            h = MethodHandles.privateLookupIn(AbstractContainerMenu.class, MethodHandles.lookup()).findVarHandle(AbstractContainerMenu.class, "quickcraftStatus", int.class);
        } catch (ReflectiveOperationException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("AbstractContainerMenu layout changed: a click during a drag is answered as without one", e);
        }
        QUICKCRAFT_STATUS = h;
    }

    private ClickResult1165() {}

    /** Runs {@code click} (the 1.21.1 click) and answers what 1.16's {@code slotClick} returned for it. */
    public static ItemStack around(AbstractContainerMenu menu, int slot, int button, ContainerInput type, Runnable click) {
        boolean plain = menu != null && (button == 0 || button == 1) && !dragging(menu) && slot >= 0 && slot < menu.slots.size();
        if (plain && type == ContainerInput.PICKUP) {
            ItemStack before = menu.getSlot(slot).getItem();
            ItemStack out = before.isEmpty() ? ItemStack.EMPTY : before.copy();
            click.run();
            return out;
        }
        if (plain && type == ContainerInput.QUICK_MOVE) {
            ItemStack[] last = {ItemStack.EMPTY};
            ItemStack[] outer = RECORDING.get();
            RECORDING.set(last);
            try {
                click.run();
            } finally {
                RECORDING.set(outer);
            }
            return last[0];
        }
        click.run();
        return ItemStack.EMPTY;
    }

    /** The shift click loop found the slot still holding the moved item: 1.16 kept a copy of the moved stack as the result. */
    public static void quickMoved(ItemStack moved) {
        ItemStack[] last = RECORDING.get();
        if (last != null) last[0] = moved.copy();
    }

    private static boolean dragging(AbstractContainerMenu menu) {
        return QUICKCRAFT_STATUS != null && (int) QUICKCRAFT_STATUS.get(menu) != 0;
    }
}
