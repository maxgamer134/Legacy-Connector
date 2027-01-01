package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngameMenu;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code setWorldAndResolution} of the object a mod has for one of the game's screens sets the shown screen up again, as it did when the two were one. */
class ScreenSetUpAgain1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A game screen that counts how often it is laid out. */
    private static final class Shown extends Screen {
        int laidOut;

        Shown() {
            super(Component.literal("screen"));
            width = 400;
            height = 300;
        }

        @Override
        protected void repositionElements() {
            laidOut++;
        }
    }

    /** What mods see of it. */
    private static final class View extends GuiIngameMenu implements ScreenEvents1122.Modern {
        private final Screen modern;

        View(Screen modern) {
            this.modern = modern;
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {}
    }

    @Test
    void theViewSetsTheGamesScreenUp() {
        var shown = new Shown();
        GuiScreen view = new View(shown);
        assertEquals(true, ScreenEvents1122.setUpAgain(view, shown, 320, 240));
        assertEquals(1, shown.laidOut);
        assertEquals("320 240", shown.width + " " + shown.height);
        assertEquals(false, ScreenEvents1122.setUpAgain(view, new Shown(), 320, 240), "another screen is shown");
        assertEquals(false, ScreenEvents1122.setUpAgain(view, null, 320, 240));
        assertEquals(false, ScreenEvents1122.setUpAgain(new GuiIngameMenu(), shown, 320, 240), "not opened");
        assertEquals(1, shown.laidOut);
    }

    @Test
    void theScreenAModMadeIsTheOneItsHooksHearOf() {
        var shown = new Shown();
        GuiScreen view = new View(shown), made = new GuiIngameMenu();
        assertSame(view, ScreenEvents1122.made(shown, view), "the game opened it itself");
        assertSame(shown, ScreenEvents1122.twin(shown, made));
        view.setGuiSize(400, 300);
        assertSame(made, ScreenEvents1122.made(shown, view));
        assertSame(view.mcc$buttons(), made.mcc$buttons());
        assertEquals("400 300", made.width + " " + made.height);
        assertEquals(true, ScreenEvents1122.setUpAgain(made, shown, 320, 240));
        assertEquals(1, shown.laidOut);
    }
}
