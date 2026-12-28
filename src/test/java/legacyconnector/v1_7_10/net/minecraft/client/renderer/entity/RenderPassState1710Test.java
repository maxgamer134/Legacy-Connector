package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;

/**
 * RendererLivingEntity.doRender of 1.7.10 (its bytecode): every drawn pass ends with glDisable(GL_BLEND) and glEnable(GL_ALPHA_TEST), so a pass that
 * glows as a spider's eyes do (additive, no alpha test, nothing switched back) reaches neither the next one nor the held item.
 */
class RenderPassState1710Test {
    // the shim's client reads the game directory, and a renderer asks a real client only on a client dist: both are set here, whatever an
    // earlier test of the JVM left (as in FrameRenderers1710Test)
    private static net.neoforged.api.distmarker.Dist before;

    @BeforeAll
    static void game(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        org.kylebeep.legacyconnector.GameForTests.boot();
                var loaderDist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        loaderDist.setAccessible(true);
        if (loaderDist.get(null) == null) loaderDist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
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

    private static final class TwoLayers extends RendererLivingEntity {
        TwoLayers() {
            super(new ModelBase() {}, 0);
            setRenderPassModel(new ModelBase() {
                @Override
                public void render(Entity entity, float a, float b, float c, float d, float e, float f) {
                    RenderTrace.event("layer");
                }
            });
        }

        @Override
        public ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }
    }

    private static Object trace(String method) throws Exception {
        var m = RenderTrace.class.getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(null);
    }

    /** The calls of the end of a pass, by name and argument. */
    private static List<String> endOf(int result) throws Exception {
        TwoLayers renderer = new TwoLayers();
        List<String> calls = new java.util.ArrayList<>();
        trace("start");
        try {
            renderer.mcc$finishPass(result, null, 0, 0, 0, 0, 0, 0, 0.0625F, 0);
        } finally {
            for (Object op : (List<?>) trace("stop")) calls.add(((RenderTrace.Op) op).name() + java.util.Arrays.toString(((RenderTrace.Op) op).args()));
        }
        return calls;
    }

    @Test
    void aPassEndsSolidAndAlphaTested() throws Exception {
        assertEquals(List.of("GL11.glDisable[3042]", "GL11.glEnable[3008]"), endOf(1));
    }

    @Test
    void itsSecondLayerStillHasTheStateOfThePass() throws Exception {
        assertEquals(List.of("layer[]", "GL11.glDisable[3042]", "GL11.glEnable[3008]"), endOf(17));
    }
}
