package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import testmod1122.OpenPanelGui;

/** A slot under a panel the old window has open is not under the pointer: the hosting screen asks the window, as the old one asked itself. */
class CoveredSlots1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static boolean over(boolean asked, int slotY, double x, double y) throws ReflectiveOperationException {
        var gui = Allocated.of(OpenPanelGui.class);
        gui.mcc$setOrigin(100, 50);
        var screen = Allocated.of(LegacyContainerScreen1122.class);
        Allocated.set(screen, LegacyContainerScreen1122.class, "legacy", gui);
        Allocated.set(screen, LegacyContainerScreen1122.class, "ownRegion", asked);
        Allocated.set(screen, AbstractContainerScreen.class, "leftPos", 100);
        Allocated.set(screen, AbstractContainerScreen.class, "topPos", 50);
        var ask = AbstractContainerScreen.class.getDeclaredMethod("isHovering", int.class, int.class, int.class, int.class, double.class, double.class);
        ask.setAccessible(true);
        return (boolean) ask.invoke(screen, 8, slotY, 16, 16, x, y);
    }

    @Test
    void theOverrideIsSeen() {
        assertTrue(LegacyMenu1122.overrides(allocated(), "isPointInRegion", int.class, int.class, int.class, int.class, int.class, int.class));
    }

    private static Object allocated() {
        try {
            return Allocated.of(OpenPanelGui.class);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aSlotUnderThePanelIsNotUnderThePointer() throws ReflectiveOperationException {
        assertTrue(over(true, 20, 115.5, 77.5), "a slot above the panel");
        assertFalse(over(true, 20, 140.5, 77.5), "beside that slot");
        assertFalse(over(true, 84, 115.5, 141.5), "a slot under the panel");
        assertTrue(over(false, 84, 115.5, 141.5), "a window that says nothing of its own keeps the game's answer");
    }
}
