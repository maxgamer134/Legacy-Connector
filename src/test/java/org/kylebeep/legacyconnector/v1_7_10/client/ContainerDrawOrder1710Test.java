package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OrderGui1710;

/**
 * The order of 1.7.10's {@code GuiContainer.drawScreen}: background layer, buttons, slots, foreground. The hosting screen cannot draw without a graphics
 * context; the window here is what it draws there, in the game's order (renderBg, the slots, renderLabels).
 */
class ContainerDrawOrder1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void window(OrderGui1710 gui) {
        gui.mcc$window = (x, y, partial) -> {
            gui.mcc$drawBackground(partial, x, y);
            gui.drawn.add("slots");
            gui.mcc$drawForeground(x, y);
        };
    }

    @Test
    void buttonsLieUnderTheSlotsAndTheForeground() {
        OrderGui1710 gui = new OrderGui1710();
        window(gui);
        gui.drawScreen(0, 0, 0.0F);
        assertEquals(List.of("before", "background", "button", "slots", "foreground", "after"), gui.drawn);
    }

    /** With a popup open a GUI hands a pointer beside the window to its super call, so that no button under the popup lights up. */
    @Test
    void theWindowGetsThePointerTheGuiHandsOn() {
        OrderGui1710 gui = new OrderGui1710();
        window(gui);
        gui.popup = true;
        gui.drawScreen(5, 6, 0.0F);
        assertEquals(List.of("background -1000,-1000", "button -1000,-1000", "foreground -1000,-1000"), gui.pointers);
    }

    @Test
    void withoutAWindowOnlyButtonsAreDrawn() {
        OrderGui1710 gui = new OrderGui1710();
        gui.drawScreen(0, 0, 0.0F);
        gui.mcc$drawBackground(0.0F, 0, 0); // the host's own call, outside drawScreen: the layer alone
        assertEquals(List.of("before", "button", "after", "background"), gui.drawn);
    }

    @Test
    void aWindowThatNeverCallsItsSuperIsToldApart() {
        assertTrue(SuperCalls.made(OrderGui1710.class, "drawScreen", "(IIF)V"));
        assertFalse(SuperCalls.made(OrderGui1710.Alone.class, "drawScreen", "(IIF)V"));
    }
}
