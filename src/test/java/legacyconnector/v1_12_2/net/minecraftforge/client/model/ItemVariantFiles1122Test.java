package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;

/** An item's extra model is asked of the game when it has a file, and when nobody makes it; not when only a mod's loader does. */
class ItemVariantFiles1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Takes one file name, as a loader of models made in code does. */
    private static final class Loader implements ICustomModelLoader {
        @Override
        public boolean accepts(ResourceLocation location) {
            return location.getNamespace().equals("codemod") && location.getPath().equals("models/item/builtin/card");
        }

        @Override
        public IModel loadModel(ResourceLocation location) {
            return ModelLoaderRegistry.getMissingModel();
        }

        @Override
        public void onResourceManagerReload(IResourceManager manager) {}
    }

    @Test
    void aModelMadeInCodeIsNotAskedOfTheGame() {
        ClientRegistrations1122.addModelLoader(new Loader());
        ModelLoader.registerItemVariants(new Item(), new ModelResourceLocation("codemod:builtin/card", "inventory"),
                new ModelResourceLocation("codemod:plain", "inventory"), new ModelResourceLocation("codemod:forgotten", "inventory"));
        var resources = (ResourceManager) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ResourceManager.class}, (proxy, method, args) ->
                method.getName().equals("getResource") && args[0].toString().equals("codemod:models/item/plain.json")
                        ? Optional.of(new Resource(null, () -> java.io.InputStream.nullInputStream())) : Optional.empty());
        var files = ModelLoader.mcc$itemVariantFiles(resources).stream().map(Object::toString).toList();
        assertFalse(files.contains("codemod:item/builtin/card"));
        assertTrue(files.contains("codemod:item/plain"));
        assertTrue(files.contains("codemod:item/forgotten"), "missing for real: the game says so");
        assertTrue(ModelLoader.mcc$allItemVariantModels().containsValue(net.minecraft.resources.Identifier.parse("codemod:item/builtin/card")),
                "the mod's lookups still find it by name");
    }
}
