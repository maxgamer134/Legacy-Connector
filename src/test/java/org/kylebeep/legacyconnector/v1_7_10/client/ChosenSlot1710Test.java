package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.HoverGui1710;

/** Which slot a click is for: the one the window names, also where two lie over each other or one lies beside the window. */
class ChosenSlot1710Test {
    /** Two windows over each other: the second slot is the one on top. */
    public static class Stacked extends HoverGui1710 {
        Slot top;

        @Override
        public Slot getSlotAtPosition(int x, int y) {
            return isMouseOverSlot(top, x, y) ? top : super.getSlotAtPosition(x, y);
        }
    }

    private static Slot slot(int number, int x, int y) {
        Slot s = new Slot(null, number, x, y);
        s.slotNumber = number;
        return s;
    }

    @SuppressWarnings("unchecked")
    private static <T extends GuiContainer> T window(T gui, Slot... slots) {
        gui.mcc$setOrigin(100, 50);
        gui.inventorySlots = new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        gui.inventorySlots.inventorySlots.addAll(List.of(slots));
        return gui;
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Slot chosen(GuiContainer gui, int x, int y) throws ReflectiveOperationException {
        var choose = GuiContainer.class.getDeclaredMethod("mcc$choose", int.class, int.class);
        choose.setAccessible(true);
        gui.mcc$clicks.begin();
        choose.invoke(gui, x, y);
        return gui.mcc$chosen;
    }

    @Test
    void theSlotOnTopIsTheOneNamed() throws ReflectiveOperationException {
        Slot under = slot(0, 20, 20), top = slot(1, 24, 20);
        var gui = window(new Stacked(), under, top);
        gui.top = top;
        assertSame(top, chosen(gui, 130, 75));
        assertNull(chosen(gui, 121, 75), "only the lower one is there: the pointer decides");
    }

    @Test
    void aSlotBesideTheWindowIsASlot() throws ReflectiveOperationException {
        var gui = window(new HoverGui1710(), slot(7, -40, 20));
        var id = GuiContainer.class.getDeclaredMethod("mcc$clickedId", Slot.class, int.class, int.class);
        id.setAccessible(true);
        assertEquals(7, id.invoke(gui, gui.inventorySlots.inventorySlots.get(0), 65, 75));
        assertEquals(-999, id.invoke(gui, null, 65, 75), "beside the window and on no slot");
    }
}
