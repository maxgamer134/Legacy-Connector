package org.kylepitcock.legacyconnector.v1_19_2.client.model;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/**
 * The model baker of the bake in progress, for 1.18.2 and 1.19.2 models.
 *
 * <p>Up to 1.19.2, models and geometries were baked with the {@code ModelBakery}; 1.19.3 gave them a {@code ModelBaker} instead, which is where the calls
 * they make on the bakery ({@code getModel}, {@code bake}) live now. The layer passes them no bakery (null) and keeps the baker of the bake in progress
 * per thread; forward stage C turns their bakery calls into {@link #getModel}/{@link #bake}.</p>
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

    /** The baker of the bake in progress on this thread, or null outside one. */
    public static ModelBaker current() {
        return BAKER.get();
    }

    // --- ATM8 client gaps
    /**
     * The baker of the bake in progress, else (a mod's handler of the baking events, which 1.19.2 handed the bakery: a model built there asks it for its
     * parts) a baker over that bakery, its sprites from the atlases the reload has stitched by then. Null bakery outside baking: as {@link #baker()}.
     */
    public static ModelBaker baker(ModelBakery bakery) {
        ModelBaker baker = BAKER.get();
        if (baker != null || bakery == null) return baker != null ? baker : baker();
        return bakery.new ModelBakerImpl((location, material) -> material.sprite(), ModelBakery.MISSING_MODEL_VARIANT);
    }
    // --- END ATM8 client gaps

    /** {@code bakery.getModel(location)}. */
    public static UnbakedModel getModel(ModelBakery bakery, ResourceLocation location) {
        return baker(bakery).getModel(location);
    }

    /** {@code bakery.bake(location, state, sprites)}. */
    public static BakedModel bake(ModelBakery bakery, ResourceLocation location, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
        return baker(bakery).bake(location, state, sprites);
    }

    /** {@code bakery.bake(location, state)}. */
    public static BakedModel bake(ModelBakery bakery, ResourceLocation location, ModelState state) {
        ModelBaker baker = baker(bakery);
        return baker.bake(location, state, baker.getModelTextureGetter());
    }
}
