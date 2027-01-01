package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's picture in place of the game's loading screen closes when the game's would have. */
class LoadingStandInTest {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static Screen picture() {
        return new Screen(Component.literal("a mod's picture")) {};
    }

    @Test
    void itIsOverWhenTheGroundIsThereOrAfterHalfAMinute() {
        assertFalse(LoadingStandIn.over(false, 29_000));
        assertTrue(LoadingStandIn.over(true, 0));
        assertTrue(LoadingStandIn.over(false, 30_001));
    }

    @Test
    void onlyAPictureForTheLoadingScreenCounts() {
        ReceivingLevelScreen loading = new ReceivingLevelScreen(() -> false, ReceivingLevelScreen.Reason.OTHER);
        Screen other = picture(), after = picture(), instead = picture();
        LoadingStandIn.answered(new ScreenEvent.Opening(null, other), picture());
        LoadingStandIn.answered(new ScreenEvent.Opening(loading, loading), after);
        assertFalse(LoadingStandIn.isUp(after), "what a mod opens when the loading screen closes stays");
        LoadingStandIn.answered(new ScreenEvent.Opening(other, loading), instead);
        assertTrue(LoadingStandIn.isUp(instead));
        assertFalse(LoadingStandIn.isUp(other));
        assertFalse(LoadingStandIn.isUp(null));
    }
}
