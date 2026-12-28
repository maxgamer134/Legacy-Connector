package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A lazily baked model registry answers the missing model for a name it does not know; to a lookup during the bake that is no model. */
class BakingLookup1122Test {
    /** The names of models start the game's registries: asked without the list of mods they fail, and every later test of the run with them. */
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static BakedModel model() {
        return (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class},
                (p, m, a) -> m.getName().equals("hashCode") ? System.identityHashCode(p) : m.getName().equals("equals") ? p == a[0] : null);
    }

    private static final ModelResourceLocation KNOWN = ModelResourceLocation.standalone(Identifier.fromNamespaceAndPath("m", "known"));
    private static final ModelResourceLocation UNKNOWN = ModelResourceLocation.standalone(Identifier.fromNamespaceAndPath("m", "unknown"));

    @Test
    void theMissingModelOfALazyRegistryIsNoModel() {
        BakedModel missing = model(), known = model();
        Map<ModelResourceLocation, BakedModel> lazy = new HashMap<>() {
            @Override
            public BakedModel get(Object key) {
                return getOrDefault(key, missing);
            }
        };
        lazy.put(ModelBakery.MISSING_MODEL_VARIANT, missing);
        lazy.put(KNOWN, known);
        assertSame(known, CustomModels1122.present(lazy, KNOWN));
        assertNull(CustomModels1122.present(lazy, UNKNOWN));
    }

    @Test
    void anAbsentModelOfTheGamesMapIsNoModel() {
        BakedModel known = model();
        Map<ModelResourceLocation, BakedModel> map = new HashMap<>(Map.of(KNOWN, known));
        assertSame(known, CustomModels1122.present(map, KNOWN));
        assertNull(CustomModels1122.present(map, UNKNOWN));
        assertNull(CustomModels1122.present(null, KNOWN));
    }
}
