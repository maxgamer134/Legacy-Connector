package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import legacyconnector.v1_12_2.org.lwjgl.opengl.GL11;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog;

/** What mods' world renderers read of the 1.12.2 client's frame, with the values the game gave it. */
class WorldState1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        // the client class asks for the game folder
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    private static Object field(Class<?> owner, Object of, String name) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }

    private static void set(Class<?> owner, Object of, String name, Object value) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(of, value);
    }

    /** EntityRenderer's constructor: -dz / distance and dx / distance for each of 32 by 32 columns, the viewer's own without a direction. */
    @Test
    void theRainTablesAreThoseOfTheConstructor() throws Exception {
        EntityRenderer renderer = new EntityRenderer(null, null);
        float[] x = (float[]) field(EntityRenderer.class, renderer, "rainXCoords");
        float[] y = (float[]) field(EntityRenderer.class, renderer, "rainYCoords");
        assertEquals(1024, x.length);
        assertEquals(0F, x[16 << 5 | 17], 0F);
        assertEquals(1F, y[16 << 5 | 17], 0F);
        assertEquals(-1F, x[17 << 5 | 16], 0F);
        assertEquals(0F, y[17 << 5 | 16], 0F);
        assertEquals(0.70710677F, x[0], 1.0E-6F);
        assertEquals(-0.70710677F, y[0], 1.0E-6F);
        assertTrue(Float.isNaN(x[16 << 5 | 16]) && Float.isNaN(y[16 << 5 | 16]));
        assertNotNull(field(EntityRenderer.class, renderer, "random"));
    }

    /** updateRenderer: a tenth of the way to the light at the eyes each tick, mixed with the view distance; the boss darkening and tick count beside it. */
    @Test
    void theFogBrightnessFollowsTheLightAtTheEyes() throws Exception {
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        var game = Allocated.of(net.minecraft.client.renderer.GameRenderer.class);
        Allocated.set(game, net.minecraft.client.renderer.GameRenderer.class, "confusionAnimationTick", 7);
        set(net.minecraft.client.renderer.GameRenderer.class, game, "darkenWorldAmount", 0.5F);
        set(net.minecraft.client.renderer.GameRenderer.class, game, "darkenWorldAmountO", 0.45F);
        renderer.mcc$tick(0.2F, 16, game);
        assertEquals(0.06F, (float) field(EntityRenderer.class, renderer, "fogColor1"), 1.0E-6F);
        renderer.mcc$tick(0.2F, 16, game);
        assertEquals(0.06F, (float) field(EntityRenderer.class, renderer, "fogColor2"), 1.0E-6F);
        assertEquals(0.114F, (float) field(EntityRenderer.class, renderer, "fogColor1"), 1.0E-6F);
        assertEquals(7, renderer.rendererUpdateCount);
        assertEquals(0.5F, (float) field(EntityRenderer.class, renderer, "bossColorModifier"), 0F);
        assertEquals(0.45F, (float) field(EntityRenderer.class, renderer, "bossColorModifierPrev"), 0F);
    }

    /** GL_COLOR_CLEAR_VALUE answers the frame's fog colour, or what legacy code set since. */
    @Test
    void theClearColourIsReadBack() throws Exception {
        var out = java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
        try {
            LegacyFog.keepClearColor(0.75F, 0.5F, 1F, 0F);
            GL11.glGetFloat(3106, out);
            assertEquals(0.75F, out.get(0), 0F);
            assertEquals(0.5F, out.get(1), 0F);
            assertEquals(1F, out.get(2), 0F);
            assertEquals(0F, out.get(3), 0F);
            GL11.glClearColor(0.25F, 0F, 0F, 1F);
            assertEquals(0.25F, GL11.glGetFloat(3106), 0F);
        } finally {
            set(LegacyFog.class, null, "clearColor", null);
        }
    }
}
