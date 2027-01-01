package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
}
