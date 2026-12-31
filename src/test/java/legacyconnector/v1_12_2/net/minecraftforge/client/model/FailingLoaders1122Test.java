package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collection;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;

/** Forge 14.23.5's words for a model loader that gives nothing, the missing model or an exception ({@code ModelLoaderRegistry.getModel}). */
class FailingLoaders1122Test {
    private final ICustomModelLoader loader = new ICustomModelLoader() {
        @Override
        public boolean accepts(ResourceLocation at) {
            return at.getNamespace().equals("failingloaders");
        }

        @Override
        public IModel loadModel(ResourceLocation at) throws Exception {
            if (at.getPath().endsWith("thrown")) throw new IllegalStateException("broken");
            return at.getPath().endsWith("missing") ? ModelLoaderRegistry.getMissingModel() : null;
        }

        @Override
        public void onResourceManagerReload(IResourceManager manager) {}

        @Override
        public String toString() {
            return "TestLoader";
        }
    };

    @AfterEach
    void remove() throws Exception {
        var loaders = ClientRegistrations1122.class.getDeclaredField("MODEL_LOADERS");
        loaders.setAccessible(true);
        ((Collection<?>) loaders.get(null)).removeIf(o -> o == loader);
    }

    private static ModelLoaderRegistry.LoaderException fails(String path) {
        return assertThrows(ModelLoaderRegistry.LoaderException.class, () -> ModelLoaderRegistry.getModel(new ResourceLocation("failingloaders", path)));
    }

    @Test
    void theyAreForges() {
        GameForTests.boot();
        ModelLoaderRegistry.registerLoader(loader);
        assertEquals("Loader TestLoader returned null while loading model failingloaders:nothing", fails("nothing").getMessage());
        assertEquals("Loader TestLoader returned missing model while loading model failingloaders:missing", fails("missing").getMessage());
        var thrown = fails("thrown");
        assertEquals("Exception loading model failingloaders:thrown with loader TestLoader, skipping", thrown.getMessage());
        assertEquals("broken", thrown.getCause().getMessage());
        assertSame(ModelLoaderRegistry.getMissingModel(), ModelLoaderRegistry.getModelOrMissing(new ResourceLocation("failingloaders", "nothing")));
    }
}
