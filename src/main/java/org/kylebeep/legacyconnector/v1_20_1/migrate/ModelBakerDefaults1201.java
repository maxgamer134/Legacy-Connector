package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;

/**
 * NeoForge's {@code IModelBakerExtension} methods for a 1.20.1 mod's own {@link ModelBaker} (a wrapper a model hands to its parts while baking), which
 * implements only what 1.20.1 asked for: {@code getModel} and {@code bake(location, state)} (Forge: plus {@code bake(location, state, sprites)} and the
 * texture getter). Reached from {@code mc-defaults.tsv}; client only.
 */
public final class ModelBakerDefaults1201 {
    private ModelBakerDefaults1201() {}

    /** 1.20.1 bakers had no top-level (blockstate variant) models to hand out. */
    public static UnbakedModel getTopLevelModel(Object baker, ModelResourceLocation location) {
        return null;
    }

    /** The model at {@code location} (the baker's own {@code getModel}) baked with the given sprites, as the game's baker does. */
    public static BakedModel bake(Object baker, Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
        ModelBaker self = (ModelBaker) baker;
        UnbakedModel model = self.getModel(location);
        return model == null ? null : model.bake(self, sprites, state);
    }

    /** A model baked through this baker without caching (what the game's baker does for it). */
    public static BakedModel bakeUncached(Object baker, UnbakedModel model, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
        return model.bake((ModelBaker) baker, sprites, state);
    }

    /** The block atlas lookup (what {@code SpriteId.sprite()} reads). */
    public static Function<SpriteId, TextureAtlasSprite> getModelTextureGetter(Object baker) {
        return SpriteId::sprite;
    }
}
