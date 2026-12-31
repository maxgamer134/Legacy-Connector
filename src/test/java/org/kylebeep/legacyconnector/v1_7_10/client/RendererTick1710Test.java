package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The count 1.7.10's renderer took up each tick, which mods read for rain and snow of their own (the fog's light: OldFogColorTest). */
class RendererTick1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theTicksAreTheGames() throws Exception {
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        GameRenderer game = Allocated.of(GameRenderer.class);
        var count = GameRenderer.class.getDeclaredField("confusionAnimationTick");
        count.setAccessible(true);
        count.set(game, 77);
        renderer.mcc$tick(game);
        assertEquals(77, renderer.rendererUpdateCount);
    }
}
