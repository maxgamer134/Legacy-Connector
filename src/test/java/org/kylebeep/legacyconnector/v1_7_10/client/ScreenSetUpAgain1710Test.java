package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngameMenu;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code setWorldAndResolution} of the object a mod has for one of the game's screens sets the shown screen up again, as it did when the two were one. */
class ScreenSetUpAgain1710Test {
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
    private static final class View extends GuiIngameMenu implements ModernViews1710.View {
        private final Screen modern;

        View(Screen modern) {
            this.modern = modern;
        }

        @Override
        public Screen modern() {
            return modern;
        }
    }

    @Test
    void theViewSetsTheGamesScreenUp() {
        var shown = new Shown();
        GuiScreen view = new View(shown);
        assertEquals(true, ModernViews1710.setUpAgain(view, shown, 320, 240));
        assertEquals(1, shown.laidOut);
        assertEquals("320 240", shown.width + " " + shown.height);
        assertEquals(false, ModernViews1710.setUpAgain(view, new Shown(), 320, 240), "another screen is shown");
        assertEquals(false, ModernViews1710.setUpAgain(view, null, 320, 240));
        assertEquals(false, ModernViews1710.setUpAgain(new GuiIngameMenu(), shown, 320, 240), "not opened");
        assertEquals(1, shown.laidOut);
    }

    /** The object a mod made and opened is not the view the events carry: it stands for the shown screen all the same. */
    @Test
    void soDoesTheScreenAModMade() {
        var shown = new Shown();
        var made = new GuiIngameMenu();
        assertEquals(shown, ModernViews1710.made(shown, made));
        assertEquals(true, ModernViews1710.setUpAgain(made, shown, 320, 240));
        assertEquals(1, shown.laidOut);
        assertEquals(false, ModernViews1710.setUpAgain(made, new Shown(), 320, 240), "another screen is shown");
        assertEquals(false, ModernViews1710.setUpAgain(new GuiIngameMenu(), shown, 320, 240), "another object");
    }
}
