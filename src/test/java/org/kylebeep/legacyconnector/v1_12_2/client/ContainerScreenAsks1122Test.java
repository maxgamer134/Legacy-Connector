package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.HoverGui1122;

/** What the old container screen asked itself, the hosting screen asks it: whether the mouse is over a slot, and whether the game stops. */
class ContainerScreenAsks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static AbstractContainerScreen<?> hosting(Object gui) throws ReflectiveOperationException {
        var screen = Allocated.of(LegacyContainerScreen1122.class);
        Allocated.set(screen, LegacyContainerScreen1122.class, "legacy", gui);
        Allocated.set(screen, AbstractContainerScreen.class, "leftPos", 100);
        Allocated.set(screen, AbstractContainerScreen.class, "topPos", 50);
        return screen;
    }

    @Test
    void theMouseIsOverASlotWhenTheScreenSaysSo() throws ReflectiveOperationException {
        var gui = Allocated.of(HoverGui1122.class);
        gui.mcc$setOrigin(100, 50);
        var screen = hosting(gui);
        var ask = AbstractContainerScreen.class.getDeclaredMethod("isHovering", int.class, int.class, int.class, int.class, double.class, double.class);
        ask.setAccessible(true);
        assertTrue((boolean) ask.invoke(screen, 8, 18, 16, 16, 110.5, 70.5));
        assertFalse((boolean) ask.invoke(screen, 8, 18, 16, 16, 140.5, 70.5), "beside the slot");
        gui.drawer = true;
        assertFalse((boolean) ask.invoke(screen, 8, 18, 16, 16, 110.5, 70.5), "under the drawer");
        assertTrue((boolean) ask.invoke(screen, 98, 18, 16, 16, 200.5, 70.5), "beside the drawer");
    }

    @Test
    void theScreenSaysWhetherTheGameStops() throws ReflectiveOperationException {
        var gui = Allocated.of(HoverGui1122.class);
        var screen = hosting(gui);
        assertFalse(screen.isPauseScreen());
        gui.pauses = true;
        assertTrue(screen.isPauseScreen());
    }

    @Test
    void withoutAScreenOfTheModItIsTheGames() throws ReflectiveOperationException {
        assertFalse(hosting(null).isPauseScreen());
    }
}
