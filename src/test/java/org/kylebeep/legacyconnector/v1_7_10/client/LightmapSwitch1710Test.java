package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.FloatBuffer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@code EntityRenderer.enableLightmap}/{@code disableLightmap}: the GL state 1.7.10's calls left, on the emulated texture units. */
class LightmapSwitch1710Test {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int TORCH = 16 | 32 << 16;

    private Object otherRenderThread;

    // The shim Minecraft's static instance reads the game directory, and the renderers it builds read the client only on a client dist:
    // both are set here (server side, as ClientCameraZoomTest does), and the renderer is made before this thread is named the render thread.
    private static net.neoforged.api.distmarker.Dist before;
    private static EntityRenderer renderer;

    @BeforeAll
    static void serverSide(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        var loaderDist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        loaderDist.setAccessible(true);
        if (loaderDist.get(null) == null) loaderDist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
        setEnvironmentDist(net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        renderer = new EntityRenderer();
    }

    @org.junit.jupiter.api.AfterAll
    static void restoreSide() throws Exception {
        setEnvironmentDist(before);
    }

    @SuppressWarnings("removal")
    private static void setEnvironmentDist(net.neoforged.api.distmarker.Dist d) throws Exception {
        var uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        u.putObjectVolatile(u.staticFieldBase(field), u.staticFieldOffset(field), d);
    }

    /** Another test of the same JVM may have named its own thread the render thread. */
    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    @BeforeEach
    void thisIsTheRenderThread() throws ReflectiveOperationException {
        otherRenderThread = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 16.0F, 32.0F);
    }

    @AfterEach
    void theOtherRenderThreadAgain() throws ReflectiveOperationException {
        renderThread().set(null, otherRenderThread);
        RenderContext.color(1, 1, 1, 1);
        RenderContext.resetState();
    }

    private static float[] colour() {
        FloatBuffer out = FloatBuffer.allocate(4);
        RenderContext.currentColor(out);
        return out.array();
    }

    @Test
    void whatIsDrawnWithTheLightmapOffIsFullBrightAndTakesItsLightAgainAfterwards() {
        assertEquals(TORCH, RenderContext.vertexLight());
        renderer.disableLightmap(0.5D);
        assertEquals(FULL_BRIGHT, RenderContext.vertexLight(), "Tessellator and glBegin geometry");
        assertEquals(FULL_BRIGHT, RenderContext.lightOrForced(), "ModelRenderer boxes");
        assertTrue(RenderContext.onDefaultTextureUnit());
        assertTrue(RenderContext.texture2dEnabled(), "the main unit keeps its texture");
        renderer.enableLightmap(0.5D);
        assertEquals(TORCH, RenderContext.vertexLight());
        assertEquals(TORCH, RenderContext.lightOrForced());
        assertTrue(RenderContext.onDefaultTextureUnit());
    }

    @Test
    void theSrgNamesDoTheSame() {
        renderer.func_78483_a(0.5D);
        assertEquals(FULL_BRIGHT, RenderContext.vertexLight());
        renderer.func_78463_b(0.5D);
        assertEquals(TORCH, RenderContext.vertexLight());
    }

    @Test
    void switchingItOnLeavesAWhiteColourAndDropsTheUnitsOwnTexture() {
        RenderContext.color(0.25F, 0.5F, 0.75F, 0.5F);
        renderer.disableLightmap(0.5D);
        assertArrayEquals(new float[] {0.25F, 0.5F, 0.75F, 0.5F}, colour(), "off leaves the colour alone");
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        RenderContext.noteUnitTexture(77);
        assertFalse(RenderContext.onDefaultTextureUnit());
        renderer.enableLightmap(0.5D);
        assertArrayEquals(new float[] {1, 1, 1, 1}, colour());
        assertEquals(0, RenderContext.unitTexture(1), "the game's lightmap again");
        assertTrue(RenderContext.onDefaultTextureUnit());
    }
}
