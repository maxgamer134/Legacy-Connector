package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.systems.RenderSystem;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ICustomModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Minecraft.refreshResources} had told every listener when it returned. */
class AskedRefresh1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theListenersAreToldBeforeTheCallReturns() throws Exception {
        var thread = RenderSystem.class.getDeclaredField("renderThread");
        thread.setAccessible(true);
        Object before = thread.get(null);
        thread.set(null, Thread.currentThread());
        try {
            var manager = new SimpleReloadableResourceManager();
            int[] told = {0};
            manager.registerReloadListener(m -> told[0]++);
            assertEquals(1, told[0], "when it registers");
            manager.mcc$asked();
            assertEquals(2, told[0]);
            manager.mcc$reloaded();
            assertEquals(3, told[0]);
        } finally {
            thread.set(null, before);
        }
    }

    /** A model loader is told before the models load and not again after they baked (#138: the signal probe lost its panel). */
    @Test
    void aModelLoaderIsNotToldAgainAfterTheModelsBaked() throws Exception {
        var thread = RenderSystem.class.getDeclaredField("renderThread");
        thread.setAccessible(true);
        Object before = thread.get(null);
        thread.set(null, Thread.currentThread());
        try {
            var manager = new SimpleReloadableResourceManager();
            int[] told = {0};
            manager.registerReloadListener(new ICustomModelLoader() {
                @Override public void onResourceManagerReload(IResourceManager m) { told[0]++; }
                @Override public boolean accepts(ResourceLocation location) { return false; }
                @Override public IModel loadModel(ResourceLocation location) { return null; }
            });
            assertEquals(1, told[0], "when it registers");
            manager.mcc$reloading();
            assertEquals(2, told[0], "as the reload starts");
            manager.mcc$reloaded();
            assertEquals(2, told[0], "not after its models baked");
        } finally {
            thread.set(null, before);
        }
    }
}
