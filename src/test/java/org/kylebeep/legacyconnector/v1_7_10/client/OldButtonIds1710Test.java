package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The buttons of the game's own screens under the ids 1.7.10 gave them: the same text can have another number on another screen. */
class OldButtonIds1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aButtonHasTheNumberItHadOnThatScreen() {
        Screen list = new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(null);
        assertEquals(4, OldButtonIds1710.of(list, "selectServer.direct"));
        assertEquals(0, OldButtonIds1710.of(list, "gui.back"));
        assertNull(OldButtonIds1710.of(list, "menu.singleplayer"));
        Screen pause = new net.minecraft.client.gui.screens.PauseScreen(true);
        assertEquals(1, OldButtonIds1710.of(pause, "menu.returnToMenu"));
        assertEquals(12, OldButtonIds1710.of(pause, "fml.menu.mods"));
        // Quit was 4, not Singleplayer's 1
        assertEquals(4, OldButtonIds1710.IDS.get(net.minecraft.client.gui.screens.TitleScreen.class).get("menu.quit"));
        assertEquals(6, OldButtonIds1710.IDS.get(net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class).get("selectWorld.edit"));
        assertNull(OldButtonIds1710.of(new net.minecraft.client.gui.screens.AlertScreen(() -> {}, Component.empty(), Component.empty()), "gui.done"));
    }

    @Test
    void aSettingIsFoundWithoutItsValue() {
        assertEquals("options.difficulty", OldButtonIds1710.textKey(CommonComponents.optionNameValue(Component.translatable("options.difficulty"), Component.translatable("options.difficulty.hard"))));
        assertEquals("", OldButtonIds1710.textKey(Component.literal("Mods")));
    }
}
