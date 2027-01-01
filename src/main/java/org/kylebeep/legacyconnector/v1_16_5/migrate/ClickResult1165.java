package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/**
 * 1.16's {@code Container.slotClick} result, which {@code PlayerController.windowClick} ({@code MultiPlayerGameMode.handleInventoryMouseClick})
 * returned; 1.17 made both void. 1.16 answered (checked in the 1.16.5 game classes) for a plain or right click ({@code PICKUP}, button 0 or 1, no
 * drag going on) on a slot a copy of the stack it held before the click; for a shift click ({@code QUICK_MOVE}) a copy of the last stack
 * {@code transferStackInSlot} moved while the slot still held that item (empty when one move emptied it); anything else empty. The shift click
 * result is recorded where 1.21.1's loop tests the same condition ({@code ContainerClickResult1165Mixin}). A menu whose class overrides the click
 * answers what the override returned, which its bridge hands to {@link #answered}.
 */
public final class ClickResult1165 {
    private static final ThreadLocal<ItemStack[]> RECORDING = new ThreadLocal<>();

    private ClickResult1165() {}

    /** What a click under way answers: the stack found before it, or the one the shift click loop records. */
    private record Click(ItemStack[] answer, ItemStack[] outer, boolean records) {}

    /** Before the 1.21.1 click: what is needed to answer what 1.16's {@code slotClick} returned for it ({@link #finish}). */
    public static Object start(AbstractContainerMenu menu, int slot, int button, ClickType type, net.minecraft.world.entity.player.Player player) {
        ItemStack[] answer = {ItemStack.EMPTY};
        boolean plain = menu != null && (button == 0 || button == 1) && slot >= 0 && slot < menu.slots.size() && !dragging(menu);
        if (plain && type == ClickType.PICKUP) {
            ItemStack before = menu.getSlot(slot).getItem();
            if (!before.isEmpty()) answer[0] = before.copy();
        } else if (plain && type == ClickType.QUICK_MOVE) {
            Click click = new Click(answer, RECORDING.get(), true);
            RECORDING.set(answer);
            return click;
        }
        return new Click(answer, null, false);
    }

    /** After the click: its 1.16 result. */
    public static ItemStack finish(Object started) {
        Click click = (Click) started;
        if (click.records()) RECORDING.set(click.outer());
        return click.answer()[0];
    }

    /** A whole click a mod makes, whose answer an override of the menu's class decides. */
    private static final class Whole {
        final AbstractContainerMenu menu;
        final Whole outer = WHOLE.get();
        boolean answered;
        ItemStack answer;

        Whole(AbstractContainerMenu menu) {
            this.menu = menu;
        }
    }

    private static final ThreadLocal<Whole> WHOLE = new ThreadLocal<>();

    /** A menu's own 1.16 click, reached through the game's void one, returned {@code answer}: the mod that made the click gets it. */
    public static void answered(ItemStack answer, Object menu) {
        for (Whole w = WHOLE.get(); w != null; w = w.outer) {
            if (w.menu != menu) continue;
            w.answered = true;
            w.answer = answer;
            return;
        }
    }

    /** Runs {@code click} (the 1.21.1 click) and answers what 1.16's {@code slotClick} returned for it. */
    public static ItemStack around(AbstractContainerMenu menu, int slot, int button, ClickType type, Runnable click) {
        Whole whole = new Whole(menu);
        Object started = start(menu, slot, button, type, null);
        WHOLE.set(whole);
        ItemStack out = ItemStack.EMPTY;
        try {
            click.run();
        } finally {
            out = finish(started);
            if (whole.outer == null) WHOLE.remove();
            else WHOLE.set(whole.outer);
        }
        return whole.answered ? whole.answer : out;
    }

    /** The shift click loop found the slot still holding the moved item: 1.16 kept a copy of the moved stack as the result. */
    public static void quickMoved(ItemStack moved) {
        ItemStack[] last = RECORDING.get();
        if (last != null) last[0] = moved.copy();
    }

    /** Apart: the loader may start this class before the game's classes can load, and only a click needs the field. */
    private static final class Drag {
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
    }

    private static boolean dragging(AbstractContainerMenu menu) {
        return Drag.QUICKCRAFT_STATUS != null && (int) Drag.QUICKCRAFT_STATUS.get(menu) != 0;
    }
}
