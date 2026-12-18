package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.function.BiFunction;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

/**
 * Bridges the old sprite-getter function used by AlienEvo's static block model baker, and 1.20.1's {@code ModelBakery.cacheAndQueueDependencies} for
 * mixins that cache a model themselves.
 */
public final class ModelBakeryCompat {
    private ModelBakeryCompat() {}

    public static BiFunction<ResourceLocation, Material, TextureAtlasSprite> asBiFunction(
            ModelBakery.TextureGetter textureGetter) {
        return (location, material) ->
                textureGetter.get(ModelResourceLocation.standalone(location), material);
    }

    /**
     * 1.20.1's {@code cacheAndQueueDependencies(location, model)}: the model is the one for that location, and its dependencies load. A mixin that
     * replaced a block's or item's model at the old {@code loadModel} (a library rendering those blocks itself: the hook moved to {@code registerModel},
     * mixin-targets.tsv) hands a model location: then the model is the top-level model of that block state or item, as 1.20.1's {@code loadTopLevel} made
     * it from the cache. Any other location is a plain cached model.
     */
    public static void cacheAndQueueDependencies(ModelBakery bakery, ResourceLocation location, net.minecraft.client.resources.model.UnbakedModel model) {
        var access = (org.kylepitcock.legacyconnector.mixin.ModelBakeryModelsAccess) bakery;
        access.legacyconnector$unbakedCache().put(location, model);
        if (location instanceof LegacyModelResourceLocation) access.legacyconnector$topLevelModels().put(ModelLocationCompat.modern(location), model);
        for (ResourceLocation dependency : model.getDependencies()) {
            try {
                access.legacyconnector$getModel(dependency);
            } catch (RuntimeException e) {
                // a missing dependency bakes as the missing model, as on 1.20.1
            }
        }
    }
}
