package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** glGet of the fog during the world answers what the frame's fog events left, as GL kept it. */
class FogReadBackTest {
    private Object threadBefore;

    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    @BeforeEach
    void onTheRenderThread() throws ReflectiveOperationException {
        threadBefore = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
    }

    @AfterEach
    void reset() throws ReflectiveOperationException {
        LegacyFog.begin();
        LegacyFog.fog(LegacyFog.GL_FOG_DENSITY, 1.0F);
        LegacyFog.end();
        LegacyFog.begin();
        LegacyFog.end();
        LegacyFog.settle();
        LegacyFog.resetWorld();
        renderThread().set(null, threadBefore);
    }

    @Test
    void aDensityStaysUntilTheNext() {
        LegacyFog.begin();
        LegacyFog.fog(LegacyFog.GL_FOG_MODE, LegacyFog.GL_EXP2);
        LegacyFog.fog(LegacyFog.GL_FOG_DENSITY, 0.25F);
        LegacyFog.end();
        assertEquals(0.25F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
        assertEquals(LegacyFog.GL_EXP2, LegacyFog.current(LegacyFog.GL_FOG_MODE));
        LegacyFog.begin(); // the next frame's fog is linear again
        LegacyFog.end();
        assertEquals(0.25F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
        assertEquals(0x2601, LegacyFog.current(LegacyFog.GL_FOG_MODE));
    }

    /** setupFog inside a mod's fluid: GL kept the density after the world was drawn, when the frame's own range is gone. */
    @Test
    void theDensityInsideAFluidStays() {
        LegacyFog.inFluid(0.1F);
        LegacyFog.settle();
        assertEquals(0.1F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
        assertEquals(LegacyFog.GL_EXP, LegacyFog.current(LegacyFog.GL_FOG_MODE));
        LegacyFog.inFluid(0.01F); // water breathing; a mod's handler was there and set nothing
        LegacyFog.begin();
        LegacyFog.end();
        LegacyFog.settle();
        assertEquals(0.01F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
        assertEquals(LegacyFog.GL_EXP, LegacyFog.current(LegacyFog.GL_FOG_MODE));
        LegacyFog.settle(); // out of it: linear fog, which leaves the density
        assertEquals(0.01F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
        assertEquals(0x2601, LegacyFog.current(LegacyFog.GL_FOG_MODE));
    }

    /** The game's own water and lava: the fog event of the frame is all there is. */
    @Test
    void theDensityInsideTheGamesFluids() throws ReflectiveOperationException {
        var game = new org.kylebeep.legacyconnector.RunningGame();
        try {
            settled(net.minecraft.world.level.material.FogType.WATER);
            assertEquals(0.1F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
            assertEquals(LegacyFog.GL_EXP, LegacyFog.current(LegacyFog.GL_FOG_MODE));
            settled(net.minecraft.world.level.material.FogType.LAVA);
            assertEquals(2.0F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
            settled(net.minecraft.world.level.material.FogType.NONE); // out of it: linear fog, which leaves the density
            assertEquals(2.0F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
            assertEquals(0x2601, LegacyFog.current(LegacyFog.GL_FOG_MODE));
        } finally {
            game.close();
        }
        assertEquals(0.07F, LegacyFog.waterDensity(false, 1, true), 1.0E-6F);
        assertEquals(0.05F, LegacyFog.waterDensity(true, 3, true));
        assertEquals(0.01F, LegacyFog.waterDensity(true, 3, false));
    }

    private static void settled(net.minecraft.world.level.material.FogType type) {
        LegacyFog.settled(new net.neoforged.neoforge.client.event.ViewportEvent.RenderFog(net.minecraft.client.renderer.FogRenderer.FogMode.FOG_TERRAIN, type,
                new net.minecraft.client.Camera(), 0.0F, 0.0F, 96.0F, com.mojang.blaze3d.shaders.FogShape.SPHERE));
    }

    /** ForgeHooksClient.getFogDensity came before the fluids. */
    @Test
    void aDensityOfAnEventComesBeforeTheFluids() {
        LegacyFog.inFluid(0.1F);
        LegacyFog.begin();
        LegacyFog.fog(LegacyFog.GL_FOG_MODE, LegacyFog.GL_EXP2);
        LegacyFog.fog(LegacyFog.GL_FOG_DENSITY, 0.25F);
        LegacyFog.end();
        LegacyFog.settle();
        assertEquals(0.25F, LegacyFog.current(LegacyFog.GL_FOG_DENSITY));
        assertEquals(LegacyFog.GL_EXP2, LegacyFog.current(LegacyFog.GL_FOG_MODE));
    }

    @Test
    void theFramesOwnModePutBackIsNoFogOfTheMods() {
        LegacyFog.begin();
        LegacyFog.fog(LegacyFog.GL_FOG_MODE, LegacyFog.GL_EXP);
        LegacyFog.end();
        LegacyFog.fog(LegacyFog.GL_FOG_MODE, LegacyFog.GL_EXP);
        assertNull(LegacyFog.worldFog());
    }
}
