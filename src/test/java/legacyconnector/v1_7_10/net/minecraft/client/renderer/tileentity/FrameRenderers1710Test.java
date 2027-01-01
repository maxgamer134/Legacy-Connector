package legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderItemInFrameEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10 had the item frame's and the wither skull's renderer in the tile entity renderers' package: mods cast to those names. */
class FrameRenderers1710Test {
    // the shim's client reads the game directory, and the renderers it builds ask a real client only on a client dist: both are set here,
    // whatever an earlier test of the JVM left (as in ClientCameraZoomTest)
    private static net.neoforged.api.distmarker.Dist before;

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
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
    void theFrameRendererHasItsBackgroundIcon() {
        // drawn with the game's sprite: itemframe_background is block/item_frame now
        assertEquals("minecraft:block/item_frame", RenderItemFrame.INSTANCE.field_94147_f.mcc$modernName());
        assertEquals("itemframe_background", RenderItemFrame.INSTANCE.field_94147_f.getIconName());
    }

    @Test
    void theEventNamesTheClassOf1710() throws Exception {
        assertEquals(RenderItemFrame.class, RenderItemInFrameEvent.class.getField("renderer").getType());
    }

    @Test
    void theLayersOldNamesAreTheSameRenderers() {
        assertTrue(RenderItemFrame.class.isAssignableFrom(legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItemFrame.class));
        assertTrue(RenderWitherSkull.class.isAssignableFrom(legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderWitherSkull.class));
    }
}
