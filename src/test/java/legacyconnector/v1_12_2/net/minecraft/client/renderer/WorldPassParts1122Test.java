package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.FogRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.glsl.ExpFogSource;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog;

/** 1.12.2 {@code EntityRenderer}'s parts of a world pass, which mods with a view of their own call, and the legacy fog they leave. */
class WorldPassParts1122Test {
    private float start, end;
    private Object thread;

    /** The thread the game draws on; every test class of the run shares it. */
    private static java.lang.reflect.Field renderThread() throws Exception {
        var f = RenderSystem.class.getDeclaredField("renderThread");
        f.setAccessible(true);
        return f;
    }
    private float[] colour;
    private float[] level;

    @BeforeEach
    void frame() throws Exception {
        thread = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        start = RenderSystem.getShaderFogStart();
        end = RenderSystem.getShaderFogEnd();
        colour = RenderSystem.getShaderFogColor().clone();
        RenderSystem.setShaderFogStart(100.0F);
        RenderSystem.setShaderFogEnd(128.0F);
        RenderSystem.setShaderFogColor(0.5F, 0.5F, 0.5F, 1.0F);
        // the colour of the frame's fog, which the game works out once per frame and 1.12.2 kept in fogColorRed and the two others
        level = new float[] {FogRenderer.fogRed, FogRenderer.fogGreen, FogRenderer.fogBlue};
        FogRenderer.fogRed = FogRenderer.fogGreen = FogRenderer.fogBlue = 0.5F;
        LegacyFog.resetWorld();
    }

    @AfterEach
    void back() throws Exception {
        LegacyFog.resetWorld();
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
        RenderSystem.setShaderFogColor(colour[0], colour[1], colour[2], colour[3]);
        FogRenderer.fogRed = level[0];
        FogRenderer.fogGreen = level[1];
        FogRenderer.fogBlue = level[2];
        renderThread().set(null, thread);
    }

    @Test
    void thePartsAreThere() throws Exception {
        assertNotNull(EntityRenderer.class.getDeclaredMethod("setupFog", int.class, float.class));
        assertNotNull(EntityRenderer.class.getDeclaredMethod("updateFogColor", float.class));
        assertNotNull(EntityRenderer.class.getDeclaredMethod("hurtCameraEffect", float.class));
        assertNotNull(EntityRenderer.class.getDeclaredMethod("renderRainSnow", float.class));
        assertNotNull(EntityRenderer.class.getDeclaredMethod("renderCloudsCheck", RenderGlobal.class, float.class, int.class, double.class, double.class, double.class));
    }

    @Test
    void theFramesOwnRangeIsNoFogOfTheMod() {
        LegacyFog.setRange(100.0F, 128.0F);
        assertNull(LegacyFog.worldFog());
    }

    @Test
    void theChunksOfTheViewHaveItsFogAndTheFrameKeepsItsOwn() {
        LegacyFog.setRange(12.0F, 48.0F);
        LegacyFog.under(() -> assertArrayEquals(new float[] {12.0F, 48.0F}, new float[] {RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd()}));
        assertArrayEquals(new float[] {100.0F, 128.0F}, new float[] {RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd()});
    }

    /** {@code setupFogColor(true)}: glFog(GL_FOG_COLOR, 0 0 0 1), whatever the mod had set; {@code false} takes the three fields as they are. */
    @Test
    void theFogColourSetUpIsBlackOrThatOfTheFields() throws Exception {
        var renderer = org.kylebeep.legacyconnector.Allocated.of(EntityRenderer.class);
        GlStateManager.glFog(2918, java.nio.FloatBuffer.wrap(new float[] {0.9F, 0.1F, 0.1F, 1.0F}));
        renderer.setupFogColor(true);
        assertArrayEquals(new float[] {0.0F, 0.0F, 0.0F, 1.0F}, fogColour());
        EntityRenderer.mcc$set$fogColorRed(renderer, 0.25F);
        EntityRenderer.mcc$set$fogColorGreen(renderer, 0.75F);
        EntityRenderer.mcc$set$fogColorBlue(renderer, 1.0F);
        assertEquals(0.75F, EntityRenderer.mcc$get$fogColorGreen(renderer));
        renderer.setupFogColor(false);
        assertArrayEquals(new float[] {0.25F, 0.75F, 1.0F, 1.0F}, fogColour());
    }

    private static float[] fogColour() {
        var out = java.nio.FloatBuffer.allocate(4);
        LegacyFog.currentColor(out);
        return out.array();
    }

    private static float get(int name) {
        return legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glGetFloat(name);
    }

    @Test
    void aModReadsTheFogOfTheFluidItIsInAndPutsItBack() {
        for (boolean exp2 : new boolean[] {false, true}) {
            float[] range = ExpFogSource.range(exp2, 0.1F);
            RenderSystem.setShaderFogStart(range[0]);
            RenderSystem.setShaderFogEnd(range[1]);
            float density = get(LegacyFog.GL_FOG_DENSITY), mode = get(LegacyFog.GL_FOG_MODE);
            assertEquals(0.1F, density, 1.0E-5F);
            assertEquals(exp2 ? LegacyFog.GL_EXP2 : LegacyFog.GL_EXP, mode);
            LegacyFog.fog(LegacyFog.GL_FOG_DENSITY, 0.5F);
            assertEquals(0.5F, LegacyFog.worldFog().density(), 1.0E-4F);
            assertEquals(exp2 ? 5 : 4, LegacyFog.worldFog().mode(), "the mode it left as it was");
            LegacyFog.fog(LegacyFog.GL_FOG_DENSITY, density);
            LegacyFog.fog(LegacyFog.GL_FOG_MODE, mode);
            assertNull(LegacyFog.worldFog(), "the frame's fog again");
        }
        RenderSystem.setShaderFogStart(100.0F);
        assertEquals(1.0F, get(LegacyFog.GL_FOG_DENSITY), "the plain fog has GL's own");
    }

    @Test
    void theFogOfAFluidIsExponential() {
        float[] range = ExpFogSource.range(false, 0.1F);
        LegacyFog.setRange(range[0], range[1]);
        assertEquals(4, LegacyFog.worldFog().mode());
        assertEquals(0.1F, LegacyFog.worldFog().density(), 1.0E-4F);
        LegacyFog.under(() -> assertEquals(ExpFogSource.MARK_EXP, RenderSystem.getShaderFogStart()));
        range = ExpFogSource.range(true, 0.05F);
        LegacyFog.setRange(range[0], range[1]);
        assertEquals(5, LegacyFog.worldFog().mode());
        assertEquals(0.05F, LegacyFog.worldFog().density(), 1.0E-4F);
    }

    @Test
    void theColourOfTheViewIsReadBackAndTurnedBlackAndBack() throws Exception {
        assertEquals(0.5F, EntityRenderer.mcc$get$fogColorRed(null));
        LegacyFog.viewColor(0.2F, 0.4F, 0.6F);
        assertEquals(0.2F, EntityRenderer.mcc$get$fogColorRed(null));
        assertEquals(0.4F, EntityRenderer.mcc$get$fogColorGreen(null));
        assertEquals(0.6F, EntityRenderer.mcc$get$fogColorBlue(null));
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var renderer = (EntityRenderer) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(EntityRenderer.class);
        renderer.setupFogColor(true);
        assertEquals(0.0F, LegacyFog.worldFog().b());
        renderer.setupFogColor(false);
        assertEquals(0.6F, LegacyFog.worldFog().b(), 1.0E-4F);
        assertEquals(0.5F, RenderSystem.getShaderFogColor()[2], "the frame's own colour");
        LegacyFog.resetWorld();
        assertEquals(0.5F, EntityRenderer.mcc$get$fogColorRed(null), "the next frame has its own again");
    }

    @Test
    void theFormsOfTheVersionsBeforeAreThere() throws Exception {
        assertNotNull(EntityRenderer.class.getDeclaredMethod("renderCloudsCheck", RenderGlobal.class, float.class, int.class));
        assertNotNull(RenderGlobal.class.getMethod("renderClouds", float.class, int.class));
    }

    /** EntityRenderer.setupFogColor wrote GL_FOG_COLOR every time: a colour the mod had set before is gone then. */
    @Test
    void theWorldsColourComesBackAfterOneOfTheModsOwn() throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var renderer = (EntityRenderer) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(EntityRenderer.class);
        GlStateManager.glFog(2918, java.nio.FloatBuffer.wrap(new float[] {1.0F, 0.0F, 0.0F, 1.0F}));
        assertEquals(1.0F, LegacyFog.worldFog().r());
        renderer.setupFogColor(false);
        assertNull(LegacyFog.worldFog());
        assertEquals(0.5F, RenderSystem.getShaderFogColor()[0]);
    }

    /** A fog that ends right before the eye hides everything; rounded to none it hid nothing. */
    @Test
    void aFogThatEndsAtTheEyeStaysOne() {
        LegacyFog.setRange(0.0F, 0.01F);
        assertEquals(0.0F, LegacyFog.worldFog().start());
        assertEquals(0.01F, LegacyFog.worldFog().end(), 1.0E-3F);
        LegacyFog.setRange(0.0F, 47.9F);
        assertEquals(48.0F, LegacyFog.worldFog().end(), "a far one in steps of a quarter, for few render types");
    }

    /** What is drawn in the black fog may be handed to the graphics card when the frame has its own colour again. */
    @Test
    void theBlackFogIsNotToldByTheFramesColour() throws Exception {
        var renderer = org.kylebeep.legacyconnector.Allocated.of(EntityRenderer.class);
        renderer.setupFogColor(true);
        var fog = LegacyFog.worldFog();
        assertNotNull(fog);
        assertArrayEquals(new float[] {0.0F, 0.0F, 0.0F}, new float[] {fog.r(), fog.g(), fog.b()});
        renderer.setupFogColor(false);
        assertNull(LegacyFog.worldFog());
    }
}
