package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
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

    private static final ModelResourceLocation KNOWN = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("m", "known"));
    private static final ModelResourceLocation UNKNOWN = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("m", "unknown"));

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

    /** On a resource reload the game's manager still has the last bake: neither its missing model nor its other models are the new bake's. */
    @Test
    void theLastBakeIsNotAskedDuringTheNext() {
        BakedModel lastMissing = model(), last = model(), freshMissing = model(), fresh = model();
        Map<ModelResourceLocation, BakedModel> manager = Map.of(KNOWN, last);
        java.util.function.Function<ModelResourceLocation, BakedModel> asked = location -> manager.getOrDefault(location, lastMissing);
        Map<ModelResourceLocation, BakedModel> baking = new HashMap<>(Map.of(ModelBakery.MISSING_MODEL_VARIANT, freshMissing));
        assertNull(Models1122.modelOf(baking, asked, lastMissing, UNKNOWN));
        assertNull(Models1122.modelOf(baking, asked, lastMissing, KNOWN));
        baking.put(KNOWN, fresh);
        assertSame(fresh, Models1122.modelOf(baking, asked, lastMissing, KNOWN));
    }

    @Test
    void betweenBakesTheManagerAnswers() {
        BakedModel lastMissing = model(), last = model();
        Map<ModelResourceLocation, BakedModel> manager = Map.of(KNOWN, last);
        assertSame(last, Models1122.modelOf(null, location -> manager.getOrDefault(location, lastMissing), lastMissing, KNOWN));
        assertNull(Models1122.modelOf(null, location -> manager.getOrDefault(location, lastMissing), lastMissing, UNKNOWN));
        assertNull(Models1122.modelOf(null, location -> null, null, KNOWN)); // before the first bake
        assertNull(Models1122.modelOf(null, null, null, KNOWN)); // before there is a manager
    }
}
