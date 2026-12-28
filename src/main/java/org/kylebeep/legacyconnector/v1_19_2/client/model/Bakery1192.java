package org.kylebeep.legacyconnector.v1_19_2.client.model;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;

/**
 * The model baker of the bake in progress, for 1.18.2 and 1.19.2 models.
 *
 * <p>Up to 1.19.2, models and geometries were baked with the {@code ModelBakery}; 1.19.3 gave them a {@code ModelBaker} instead, which is where the calls
 * they make on the bakery ({@code getModel}, {@code bake}) live now. The layer passes them the bakery the baker belongs to ({@link #bakeryOf}; null
 * for a baker of no bakery) and keeps the baker of the bake in progress per thread; forward stage C turns their bakery calls into
 * {@link #getModel}/{@link #bake}.</p>
 */
public final class Bakery1192 {
    private static final ThreadLocal<ModelBaker> BAKER = new ThreadLocal<>();

    private Bakery1192() {}

    /** Runs {@code body} with {@code baker} as the baker of the bake in progress on this thread. */
    public static <T> T with(ModelBaker baker, Supplier<T> body) {
        ModelBaker before = BAKER.get();
        BAKER.set(baker);
        try {
            return body.get();
        } finally {
            if (before == null) BAKER.remove();
            else BAKER.set(before);
        }
    }

    /** The baker of the bake in progress on this thread. */
    public static ModelBaker baker() {
        ModelBaker baker = BAKER.get();
        if (baker == null) {
            throw new IllegalStateException("A 1.18.2/1.19.2 model asked the model bakery for a model outside of baking (1.19.3+ bakes through a ModelBaker)");
        }
        return baker;
    }

    /**
     * The bakery a 1.21.1 baker belongs to (vanilla's baker is an inner class of the bakery), or null. Legacy models get it in place of the bakery they
     * were baked with: a model that binds a method of it ({@code bakery::getModel}, which javac null-checks when the reference is made) failed on
     * null even though stage C sends the call itself to {@link #getModel}.
     */
    public static ModelBakery bakeryOf(ModelBaker baker) {
        if (baker == null) return null;
        java.lang.reflect.Field f = OUTER.get(baker.getClass());
        if (f == null) return null;
        try {
            return (ModelBakery) f.get(baker);
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    private static final ClassValue<java.lang.reflect.Field> OUTER = new ClassValue<>() {
        @Override
        protected java.lang.reflect.Field computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !ModelBakery.class.isAssignableFrom(f.getType())) continue;
                    try {
                        f.setAccessible(true);
                        return f;
                    } catch (RuntimeException e) {
                        return null;
                    }
                }
            }
            return null;
        }
    };

    /** The baker of the bake in progress on this thread, or null outside one. */
    public static ModelBaker current() {
        return BAKER.get();
    }

    // --- ATM8 client gaps
    /**
     * The baker of the bake in progress, else (a mod's handler of the baking events, which 1.19.2 handed the bakery: a model built there asks it for its
     * parts) a baker over that bakery, its sprites from the atlases the reload has stitched by then (the bake's texture getter, {@code BakeTextures}). A
     * null bakery is that of the bake whose event runs ({@link #known}); outside baking: as {@link #baker()}.
     */
    public static ModelBaker baker(ModelBakery bakery) {
        ModelBaker baker = BAKER.get();
        bakery = known(bakery);
        if (baker != null || bakery == null) return baker != null ? baker : baker();
        // the sprites: the bake's own texture getter while a legacy bake handler runs (BakeTextures; the model manager installs the new atlases only
        // after the bake, so material.sprite() would throw "atlas is not initialized"), the installed atlas otherwise
        return bakery.new ModelBakerImpl((location, material) -> org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.sprite(material), ModelBakery.MISSING_MODEL_VARIANT);
    }
    // --- END ATM8 client gaps

    /**
     * {@code bakery}, or for null the bakery of the bake whose event a legacy handler runs in: a mod that takes the bakery with a mixin where the model
     * manager made it (a method 1.21.1 does not have, so the mixin is left out) holds none when its handler bakes with it.
     */
    private static ModelBakery known(ModelBakery bakery) {
        return bakery != null ? bakery : org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.bakery();
    }

    /** {@code bakery.getModel(location)}. */
    public static UnbakedModel getModel(ModelBakery bakery, Identifier location) {
        bakery = known(bakery);
        // a block state variant or item model location (1.20.1 and older: a ModelResourceLocation was a Identifier and the bakery answered its
        // top-level model); 1.21.1 keeps those apart from the model files
        if (bakery != null && location instanceof org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation) {
            UnbakedModel top = bakery.topLevelModels.get(org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat.modern(location));
            if (top != null) return top;
        }
        return baker(bakery).getModel(location);
    }

    /** {@code bakery.bake(location, state, sprites)}. */
    public static BakedModel bake(ModelBakery bakery, Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
        return baker(bakery).bake(location, state, sprites);
    }

    /** {@code bakery.bake(location, state)}. */
    public static BakedModel bake(ModelBakery bakery, Identifier location, ModelState state) {
        ModelBaker baker = baker(bakery);
        return baker.bake(location, state, baker.getModelTextureGetter());
    }
}
