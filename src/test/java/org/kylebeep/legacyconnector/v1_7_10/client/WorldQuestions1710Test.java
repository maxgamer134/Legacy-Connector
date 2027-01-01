package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** The graphical test says yes to the game's questions about the world it opens, and to no other. */
class WorldQuestions1710Test {
    @Test
    void questionsOnTheWayIntoAWorld() {
        for (String key : new String[] {"selectWorld.warning.experimental.title", "selectWorld.warning.deprecated.title", "selectWorld.warning.lowDiskSpace.title",
                "dataPack.validation.failed", "multiplayer.texturePrompt.failure.line1"}) {
            assertTrue(WorldScreenshotTest.asksAboutTheWorld(ConfirmScreen.class, Component.translatable(key)), key);
        }
        assertTrue(WorldScreenshotTest.asksAboutTheWorld(BackupConfirmScreen.class, Component.translatable("selectWorld.backupQuestion.experimental")));
        assertTrue(WorldScreenshotTest.asksAboutTheWorld(ConfirmExperimentalFeaturesScreen.class, Component.translatable("selectWorld.experimental.title")));
    }

    @Test
    void otherQuestionsAreLeftOpen() {
        assertFalse(WorldScreenshotTest.asksAboutTheWorld(ConfirmScreen.class, Component.literal("Do it?")));
        assertFalse(WorldScreenshotTest.asksAboutTheWorld(ConfirmScreen.class, Component.translatable("somemod.really")));
        assertFalse(WorldScreenshotTest.asksAboutTheWorld(ConfirmScreen.class, Component.translatable("selectWorld.deleteQuestion")));
        assertFalse(WorldScreenshotTest.asksAboutTheWorld(ConfirmLinkScreen.class, Component.translatable("chat.link.confirm")));
    }
}
