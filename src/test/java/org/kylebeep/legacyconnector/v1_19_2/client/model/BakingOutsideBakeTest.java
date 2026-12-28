package org.kylebeep.legacyconnector.v1_19_2.client.model;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat;

/**
 * Legacy model code run from the baking events, outside a bake (ATM8 client runs 19 and 20): a write into {@code BakingCompleted.getModels()} reaches the
 * model manager (NeoForge hands out a read-only view; 1.19.2/1.20.1 gave the manager's own map), and a bakery call made there is answered by a baker over
 * the bakery the mod was handed. The game objects are made without their constructors (which load models and registries) and get only the fields used.
 */
class BakingOutsideBakeTest {
    private static final sun.misc.Unsafe UNSAFE = unsafe();

    /** ModelBakery's static fields read the built-in registries (as the 1.12.2 block tests set up the game). */
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static sun.misc.Unsafe unsafe() {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            return (sun.misc.Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T bare(Class<T> type) throws Exception {
        return (T) UNSAFE.allocateInstance(type);
    }

    @SuppressWarnings("deprecation")
    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        UNSAFE.putObject(target, UNSAFE.objectFieldOffset(f), value);
    }

    private static <T> T proxy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (p, m, a) -> m.getName().equals("hashCode") ? System.identityHashCode(p) : m.getName().equals("equals") ? p == a[0] : null));
    }

    @Test
    void aLegacyWriteIntoBakingCompletedReachesTheModelManager() throws Exception {
        Map<ModelResourceLocation, BakedModel> topLevel = new HashMap<>();
        ModelBakery bakery = bare(ModelBakery.class);
        set(bakery, "bakedTopLevelModels", topLevel);
        ModelManager manager = bare(ModelManager.class);
        set(manager, "bakedRegistry", topLevel); // what ModelManager.apply does before it posts the event
        ModelEvent.BakingCompleted event = new ModelEvent.BakingCompleted(manager, Collections.unmodifiableMap(topLevel), bakery);

        Identifier id = Identifier.fromNamespaceAndPath("mod", "cable_dynamic");
        BakedModel added = proxy(BakedModel.class);
        ModelLocationCompat.models(event).put(id, added);

        assertSame(added, manager.getModel(ModelResourceLocation.standalone(id)));
    }

    @Test
    void aBakeryCallOutsideABakeUsesABakerOverThatBakery() throws Exception {
        Identifier id = Identifier.fromNamespaceAndPath("mod", "item/gem");
        UnbakedModel part = proxy(UnbakedModel.class);
        Map<Identifier, UnbakedModel> cache = new HashMap<>();
        cache.put(id, part);
        ModelBakery bakery = bare(ModelBakery.class);
        set(bakery, "unbakedCache", cache);

        ModelBaker baker = Bakery1192.baker(bakery);
        assertNotNull(baker);
        assertSame(part, Bakery1192.getModel(bakery, id), "the bakery's own model, as 1.19.2's bakery.getModel answered");
    }

    @Test
    void theBakerInProgressWins() throws Exception {
        ModelBaker inProgress = proxy(ModelBaker.class);
        ModelBakery bakery = bare(ModelBakery.class);
        assertSame(inProgress, Bakery1192.with(inProgress, () -> Bakery1192.baker(bakery)));
    }

    @Test
    void anItemOverridesSuperCallOutsideABakeGetsABaker() throws Exception {
        ModelBakery bakery = bare(ModelBakery.class);
        assertNotNull(org.kylebeep.legacyconnector.v1_19_2.migrate.ClientGaps1192.baker(bakery), "a baker over the bakery");
        ModelBaker none = org.kylebeep.legacyconnector.v1_19_2.migrate.ClientGaps1192.baker(null);
        assertNotNull(none, "1.21.1's ItemOverrides constructor reads the baker's sprite getter");
        assertNotNull(none.getModelTextureGetter());
    }

    /** A 1.21.1 model that answers its baker: what the helper handed it. */
    public static class BakerEcho implements UnbakedModel {
        ModelBaker seen;

        @Override
        public java.util.Collection<Identifier> getDependencies() {
            return java.util.List.of();
        }

        @Override
        public void resolveParents(java.util.function.Function<Identifier, UnbakedModel> resolver) {}

        @Override
        public BakedModel bake(ModelBaker baker, java.util.function.Function<net.minecraft.client.resources.model.sprite.SpriteId,
                net.minecraft.client.renderer.texture.TextureAtlasSprite> spriteGetter, net.minecraft.client.renderer.block.dispatch.ModelState state) {
            seen = baker;
            return null;
        }
    }

    @Test
    void aLegacyBakeCallOutsideABakeGetsABakerOverItsBakery() throws Exception {
        // a BakingCompleted handler baking a model with the event's bakery: model.bake(bakery, sprites, state, location) of 1.19.2
        ModelBakery bakery = bare(ModelBakery.class);
        BakerEcho model = new BakerEcho();
        UnbakedModels1192.callBake(model, bakery, m -> null, null, Identifier.fromNamespaceAndPath("mod", "x"));
        assertNotNull(model.seen, "the 1.21.1 bake got a baker over the bakery the mod passed");
    }

    @Test
    void aHandlerOfTheBakeEventWithoutABakeryGetsTheEventsBakery() throws Exception {
        Identifier id = Identifier.fromNamespaceAndPath("mod", "item/gem");
        UnbakedModel part = proxy(UnbakedModel.class);
        ModelBakery bakery = bare(ModelBakery.class);
        set(bakery, "unbakedCache", new HashMap<>(Map.of(id, part)));
        ModelEvent.ModifyBakingResult event = new ModelEvent.ModifyBakingResult(new HashMap<>(), m -> null, bakery);

        UnbakedModel[] seen = {null};
        org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.during(event, () -> seen[0] = Bakery1192.getModel(null, id));

        assertSame(part, seen[0]);
        assertThrows(IllegalStateException.class, () -> Bakery1192.getModel(null, id), "the bakery is forgotten after the event");
    }

    @Test
    void noBakeAndNoBakeryStillThrows() {
        assertThrows(IllegalStateException.class, () -> Bakery1192.baker(null));
        assertThrows(IllegalStateException.class, Bakery1192::baker);
    }
}
