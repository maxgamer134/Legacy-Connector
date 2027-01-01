package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The fields 1.12.2's renderer counted up each tick, which mods read for fog of their own. */
class RendererTick1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static float of(EntityRenderer renderer, String name) throws Exception {
        var f = EntityRenderer.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.getFloat(renderer);
    }

    private static void set(GameRenderer game, String name, Object value) throws Exception {
        var f = GameRenderer.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(game, value);
    }

    @Test
    void theFogFollowsTheLightAtTheEyes() throws Exception {
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        GameRenderer game = Allocated.of(GameRenderer.class);
        renderer.mcc$tick(0.5F, 8, game);
        // 0.5 * (1 - 8 / 32) + 8 / 32 = 0.625, a tenth of the way each tick
        assertEquals(0.0625F, of(renderer, "fogColor1"), 1.0E-6F);
        assertEquals(0.0F, of(renderer, "fogColor2"));
        renderer.mcc$tick(0.5F, 8, game);
        assertEquals(0.11875F, of(renderer, "fogColor1"), 1.0E-6F);
        assertEquals(0.0625F, of(renderer, "fogColor2"), 1.0E-6F);
        for (int i = 0; i < 200; i++) renderer.mcc$tick(0.5F, 8, game);
        assertEquals(0.625F, of(renderer, "fogColor1"), 1.0E-4F);
    }

    @Test
    void theBossSkyAndTheTicksAreTheGames() throws Exception {
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        GameRenderer game = Allocated.of(GameRenderer.class);
        set(game, "confusionAnimationTick", 77);
        set(game, "darkenWorldAmount", 0.4F);
        set(game, "darkenWorldAmountO", 0.35F);
        renderer.mcc$tick(1.0F, 12, game);
        assertEquals(77, renderer.rendererUpdateCount);
        assertEquals(0.4F, of(renderer, "bossColorModifier"));
        assertEquals(0.35F, of(renderer, "bossColorModifierPrev"));
    }
}
