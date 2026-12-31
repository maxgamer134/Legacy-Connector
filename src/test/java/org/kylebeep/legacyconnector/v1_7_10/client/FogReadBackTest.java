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

    @Test
    void theFramesOwnModePutBackIsNoFogOfTheMods() {
        LegacyFog.begin();
        LegacyFog.fog(LegacyFog.GL_FOG_MODE, LegacyFog.GL_EXP);
        LegacyFog.end();
        LegacyFog.fog(LegacyFog.GL_FOG_MODE, LegacyFog.GL_EXP);
        assertNull(LegacyFog.worldFog());
    }
}
