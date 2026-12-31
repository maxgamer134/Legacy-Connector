package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.DeltaTracker;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.util.Declared;

/** EntityRenderer.updateCameraAndRender of 1.7.10 hands its {@code timer.renderPartialTicks} on to drawScreen: how far the tick is, not how long the frame. */
class ScreenPartialTicks1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Moving extends GuiScreen {
        float given = -1;

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            given = partialTicks;
        }
    }

    @Test
    void aScreenIsToldHowFarTheTickIs() throws Exception {
        assertEquals(0.05F, LegacyScreen.partialTicks(0.05F), "no game");
        try (var game = new RunningGame()) {
            var timer = Allocated.of(DeltaTracker.Timer.class);
            Declared.openField(DeltaTracker.Timer.class, "deltaTickResidual").setFloat(timer, 0.75F);
            Declared.openField(DeltaTracker.Timer.class, "deltaTicks").setFloat(timer, 0.05F);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "timer", timer);
            var screen = Allocated.of(Moving.class);
            ModernViews1710.compose(screen, () -> {}, 0, 0, 0.05F);
            assertEquals(0.75F, screen.given);
        }
    }
}
