package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's own screens under their 1.12.2 class, their buttons under the ids 1.12.2 gave them. */
class OldButtonIds1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aButtonHasTheNumberItHadOnThatScreen() {
        Screen list = new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(null);
        assertEquals(4, OldButtonIds1122.of(list, "selectServer.direct"));
        assertEquals(0, OldButtonIds1122.of(list, "gui.back"));
        assertNull(OldButtonIds1122.of(list, "menu.singleplayer"));
        assertEquals(1, OldButtonIds1122.of(new net.minecraft.client.gui.screens.DeathScreen(Component.literal("fell"), false), "deathScreen.titleScreen"));
        // a screen with no row, and a text that is another button's on another screen
        assertNull(OldButtonIds1122.of(new net.minecraft.client.gui.screens.AlertScreen(() -> {}, Component.empty(), Component.empty()), "gui.done"));
    }

    /** The one old screen with the key list, Reset All and Done is two screens today. */
    @Test
    void bothControlsScreensAreTheOldOne() {
        Screen keys = new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(null, null);
        assertEquals(200, OldButtonIds1122.of(keys, "gui.done"));
        assertEquals(201, OldButtonIds1122.of(keys, "controls.resetAll"));
        for (Screen screen : new Screen[] {keys, new net.minecraft.client.gui.screens.options.controls.ControlsScreen(null, null)}) {
            var view = assertInstanceOf(GuiControls.class, ModernScreens1122.viewOf(screen));
            assertSame(screen, assertInstanceOf(ScreenEvents1122.Modern.class, view).mcc$modern());
        }
    }
}
