package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer;
import org.junit.jupiter.api.Test;

/** Verifies {@link ClientEvents1710#zoomedFov}, reflection access to {@link EntityRenderer#cameraZoom}/{@code camRoll}, and when {@code renderWorld} is a second view. */
class ClientCameraZoomTest {
    // The shim Minecraft's static instance reads the game directory, and the renderers it builds read the client only on a client dist.
    // Set both here (server side, as ItemRendererOverrideTest does) instead of relying on an earlier test of the JVM, then restore the dist.
    private static net.neoforged.api.distmarker.Dist before;

    @org.junit.jupiter.api.BeforeAll
    static void serverSide(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        var loaderDist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        loaderDist.setAccessible(true);
        if (loaderDist.get(null) == null) loaderDist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        before = net.neoforged.fml.loading.FMLEnvironment.dist;
        setEnvironmentDist(net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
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

    @Test
    void renderWorldIsASecondViewOnlyOutsideTheMainFrame() {
        // inside the main frame's world-drawn hooks the main view is drawn already: nothing to draw, nothing touched (no GL here)
        boolean[] drew = {true};
        SecondView1710.inMainFrame(() -> drew[0] = SecondView1710.renderWorld(0.5F));
        assertEquals(false, drew[0]);
        // off the render thread (here: no render thread at all) a mod's call draws nothing and does not throw
        new EntityRenderer().renderWorld(0.5F, 0L);
        assertEquals(false, SecondView1710.renderWorld(0.5F));
    }

    @Test
    void computesZoomedFovAndGuardsInvalidValues() {
        assertEquals(70.0D, ClientEvents1710.zoomedFov(70.0D, 1.0D), 1e-6D);
        assertEquals(38.58D, ClientEvents1710.zoomedFov(70.0D, 2.0D), 0.1D);
        assertEquals(70.0D, ClientEvents1710.zoomedFov(70.0D, 0.0D), 1e-6D);
        assertEquals(70.0D, ClientEvents1710.zoomedFov(70.0D, Double.NaN), 1e-6D);
    }

    @Test
    void appliesCustomCameraEntityFovMultiplierAndGuardsInvalidValues() {
        assertEquals(70.0D, ClientEvents1710.applyCameraEntityFov(70.0D, 1.0F), 1e-6D);
        assertEquals(17.5D, ClientEvents1710.applyCameraEntityFov(70.0D, 0.25F), 1e-6D);
        assertEquals(0.5D, ClientEvents1710.applyCameraEntityFov(10.0D, 0.02F), 1e-6D);
        assertEquals(70.0D, ClientEvents1710.applyCameraEntityFov(70.0D, 0.0F), 1e-6D);
        assertEquals(70.0D, ClientEvents1710.applyCameraEntityFov(70.0D, -1.0F), 1e-6D);
        assertEquals(70.0D, ClientEvents1710.applyCameraEntityFov(70.0D, Float.NaN), 1e-6D);
        assertEquals(70.0D, ClientEvents1710.applyCameraEntityFov(70.0D, Float.POSITIVE_INFINITY), 1e-6D);
    }

    @Test
    void setsCameraZoomAndRollFieldsViaReflection() throws Exception {
        EntityRenderer er = new EntityRenderer();
        EntityRenderer.class.getField("cameraZoom").set(er, Float.valueOf(4.0F));
        assertEquals(4.0D, er.cameraZoom, 1e-6D);

        EntityRenderer.class.getField("camRoll").set(er, 15.5F);
        EntityRenderer.class.getField("prevCamRoll").set(er, 12.5F);
        assertEquals(15.5F, er.camRoll, 1e-6F);
        assertEquals(12.5F, er.prevCamRoll, 1e-6F);
    }

    @Test
    void honorsNonDefaultThirdPersonDistanceWithoutSubclass() {
        assertEquals(4.0F, LegacyRendererOverrides.resolveThirdPersonDistance(4.0F, 4.0F, false), 1e-6F);
        assertEquals(12.0F, LegacyRendererOverrides.resolveThirdPersonDistance(4.0F, 12.0F, false), 1e-6F);
        assertEquals(8.0F, LegacyRendererOverrides.resolveThirdPersonDistance(4.0F, 8.0F, true), 1e-6F);
        assertEquals(4.0F, LegacyRendererOverrides.resolveThirdPersonDistance(4.0F, 0.0F, true), 1e-6F);
    }

    /** {@code orientCamera}: {@code thirdPersonDistanceTemp + (thirdPersonDistance - thirdPersonDistanceTemp) * partial}. */
    @Test
    void thirdPersonDistanceMovesBetweenTicks() {
        assertEquals(4.0F, LegacyRendererOverrides.betweenTicks(4.0F, 8.0F, 0.0F), 1e-6F);
        assertEquals(5.0F, LegacyRendererOverrides.betweenTicks(4.0F, 8.0F, 0.25F), 1e-6F);
        assertEquals(8.0F, LegacyRendererOverrides.betweenTicks(4.0F, 8.0F, 1.0F), 1e-6F);
    }
}
