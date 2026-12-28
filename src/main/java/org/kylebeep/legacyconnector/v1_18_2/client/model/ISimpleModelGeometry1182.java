package org.kylebeep.legacyconnector.v1_18_2.client.model;

import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.model.IModelBuilder;

/**
 * Forge 1.16.5 / 1.18.2's {@code ISimpleModelGeometry} (Forge 41+: {@code SimpleUnbakedGeometry}):
 * builds a {@link BakedModel} via {@link IModelBuilder} and delegates quad emission to {@link #addQuads}.
 */
public interface ISimpleModelGeometry1182<T extends ISimpleModelGeometry1182<T>> extends IModelGeometry1182<T> {
    @Override
    default BakedModel bake(IModelConfiguration1182 owner, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState modelTransform, ItemOverrides overrides, Identifier modelLocation) {
        TextureAtlasSprite particle = spriteGetter.apply(owner.resolveTexture("particle"));
        IModelBuilder<?> builder = ModelLoaderRegistry1182.modelBuilderOf(owner, overrides, particle);
        addQuads(owner, builder, bakery, spriteGetter, modelTransform, modelLocation);
        return builder.build();
    }

    void addQuads(IModelConfiguration1182 owner, IModelBuilder<?> modelBuilder, ModelBakery bakery,
            Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelTransform, Identifier modelLocation);
}
