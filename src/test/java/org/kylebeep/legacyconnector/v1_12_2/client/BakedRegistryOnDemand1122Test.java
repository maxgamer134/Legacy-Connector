package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The bake event's registry over a map that answers the missing model for every name: a mod sees no model under a name nobody registered, as in 1.12. */
class BakedRegistryOnDemand1122Test {
    @BeforeAll
    static void game() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static BakedModel model(String name) {
        return (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class}, (self, method, args) -> switch (method.getName()) {
            case "hashCode" -> System.identityHashCode(self);
            case "equals" -> self == args[0];
            case "toString" -> name;
            case "getQuads" -> List.of();
            case "getOverrides" -> legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides.EMPTY;
            case "isCustomRenderer", "isGui3d", "usesBlockLight", "useAmbientOcclusion" -> false;
            default -> null;
        });
    }

    /** Lists nothing and is not empty, as a map that bakes on demand. */
    private static Map<legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> lazy(BakedModel missing) {
        Map<legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> put = new HashMap<>();
        return new java.util.AbstractMap<>() {
            @Override
            public BakedModel get(Object key) {
                return put.getOrDefault(key, missing);
            }

            @Override
            public BakedModel put(legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation key, BakedModel value) {
                return put.put(key, value);
            }

            @Override
            public boolean isEmpty() {
                return false;
            }

            @Override
            public Set<Entry<legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation, BakedModel>> entrySet() {
                return Set.of();
            }
        };
    }

    @Test
    void aNameNobodyRegisteredHasNoModelUntilOneIsPut() {
        BakedModel missing = model("missing");
        var models = lazy(missing);
        models.put(ModelBakery.MISSING_MODEL_VARIANT, missing);
        var registry = new BakedRegistry1122(models);
        var name = new ModelResourceLocation("lctest:item/crab_item", "inventory");
        assertNull(registry.getObject(name));
        assertFalse(registry.containsKey(name));
        registry.putObject(name, Models1122.legacy(model("crab")));
        assertNotNull(registry.getObject(name));
    }

    @Test
    void aRegisteredItemWithoutAModelHasTheMissingOne() {
        BakedModel missing = model("missing");
        var models = lazy(missing);
        models.put(ModelBakery.MISSING_MODEL_VARIANT, missing);
        assertNotNull(new BakedRegistry1122(models).getObject(new ModelResourceLocation("minecraft:stick", "inventory")));
    }

    @Test
    void aMapOfAllModelsAnswersAsBefore() {
        BakedModel missing = model("missing");
        Map<legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> all = new HashMap<>();
        all.put(ModelBakery.MISSING_MODEL_VARIANT, missing);
        assertNull(new BakedRegistry1122(all).getObject(new ModelResourceLocation("lctest:item/crab_item", "inventory")));
        all.put(legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation.inventory(net.minecraft.resources.Identifier.parse("lctest:broken")), missing);
        assertNotNull(new BakedRegistry1122(all).getObject(new ModelResourceLocation("lctest:broken", "inventory")));
    }
}
