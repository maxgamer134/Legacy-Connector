package org.kylebeep.legacyconnector.v1_16_5.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelMap;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat;

/** Forge 36's model manager held the new bake while {@code ModelBakeEvent} ran: the answers that would be null come from it, on that thread only. */
class BakeView1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static BakedModel model() {
        return (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class}, (p, m, a) -> switch (m.getName()) {
            case "equals" -> p == a[0];
            case "hashCode" -> System.identityHashCode(p);
            default -> null;
        });
    }

    @Test
    void theBakeAnswersWhileItsEventRuns() throws Exception {
        BakedModel missing = model();
        BakedModel stone = model();
        ModelResourceLocation stoneLocation = new ModelResourceLocation(Identifier.withDefaultNamespace("stone"), "");
        Map<ModelResourceLocation, BakedModel> bake = new HashMap<>();
        bake.put(ModelBakery.MISSING_MODEL_VARIANT, missing);
        bake.put(stoneLocation, stone);
        assertNull(BakeView1165.missing(), "no event: the manager's own answer");
        AtomicReference<BakedModel> otherThread = new AtomicReference<>(stone);
        BakeView1165.during(bake, () -> {
            assertSame(missing, BakeView1165.missing());
            assertSame(stone, BakeView1165.model(stoneLocation));
            assertSame(missing, BakeView1165.model(new ModelResourceLocation(Identifier.withDefaultNamespace("nothing"), "")));
            Thread t = new Thread(() -> otherThread.set(BakeView1165.missing()));
            t.start();
            try {
                t.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
        assertNull(otherThread.get(), "another thread (the render thread during a reload) keeps the manager's answers");
        assertNull(BakeView1165.model(stoneLocation), "after the event");
    }

    /** What a hook answers where the old manager took the baked models: the bakery's map as the mod sees it, or a map of its own. */
    @Test
    void theAnsweredModelsKeepTheGamesKeys() {
        ModelResourceLocation stone = new ModelResourceLocation(Identifier.withDefaultNamespace("stone"), "axis=y"),
                chair = ModelResourceLocation.standalone(Identifier.fromNamespaceAndPath("mod", "block/chair"));
        Map<ModelResourceLocation, BakedModel> models = new HashMap<>(Map.of(ModelBakery.MISSING_MODEL_VARIANT, model(), stone, model(), chair, model()));
        Map<ModelResourceLocation, BakedModel> before = Map.copyOf(models);
        // a mod asked for the item's model by name, which the game bakes for the item as well: two records with one old name
        ModelResourceLocation item = ModelResourceLocation.inventory(Identifier.fromNamespaceAndPath("mod", "cup")),
                asked = ModelResourceLocation.standalone(Identifier.fromNamespaceAndPath("mod", "item/cup"));
        var event = new net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional(new java.util.HashSet<>());
        ModelLocationCompat.registerAdditional(event, ModelLocationCompat.legacy(item));
        models.put(item, model());
        models.put(asked, model());
        before = Map.copyOf(models);
        BakedModel own = model();
        check(models, before, stone, own);
    }

    private static void check(Map<ModelResourceLocation, BakedModel> models, Map<ModelResourceLocation, BakedModel> before, ModelResourceLocation stone, BakedModel own) {
        BakeView1165.during(models, () -> {
            for (Map<Identifier, BakedModel> answer : java.util.List.of(new LegacyModelMap(models), new HashMap<>(new LegacyModelMap(models)))) {
                BakeView1165.take(answer);
                assertEquals(before, models);
            }
            Map<Identifier, BakedModel> changed = new HashMap<>(new LegacyModelMap(models));
            changed.put(ModelLocationCompat.legacy(stone), own);
            BakeView1165.take(changed);
            assertSame(before.get(ModelBakery.MISSING_MODEL_VARIANT), BakeView1165.missing());
        });
        assertEquals(before.keySet(), models.keySet());
        assertSame(own, models.get(stone));
    }
}
