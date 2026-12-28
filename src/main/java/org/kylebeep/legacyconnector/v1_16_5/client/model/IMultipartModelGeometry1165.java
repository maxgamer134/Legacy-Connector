package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.model.IModelBuilder;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelGeometry1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelGeometryPart1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182;

/**
 * Forge 36's {@code IMultipartModelGeometry} (gone in Forge 41): a geometry made of named parts, each adding its quads when the model configuration shows
 * it ({@code getPartVisibility}); baked into one model of the vanilla kind through {@link IModelBuilder}.
 */
public interface IMultipartModelGeometry1165<T extends IMultipartModelGeometry1165<T>> extends IModelGeometry1182<T> {
    @Override
    Collection<? extends IModelGeometryPart1182> getParts();

    @Override
    Optional<? extends IModelGeometryPart1182> getPart(String name);

    default void addQuads(IModelConfiguration1182 owner, IModelBuilder<?> modelBuilder, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState modelTransform, Identifier modelLocation) {
        for (IModelGeometryPart1182 part : getParts()) {
            if (owner.getPartVisibility(part)) part.addQuads(owner, modelBuilder, bakery, spriteGetter, modelTransform, modelLocation);
        }
    }

    @Override
    default BakedModel bake(IModelConfiguration1182 owner, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelTransform,
            ItemOverrides overrides, Identifier modelLocation) {
        TextureAtlasSprite particle = spriteGetter.apply(owner.resolveTexture("particle"));
        IModelBuilder<?> builder = ModelLoaderRegistry1182.modelBuilderOf(owner, overrides, particle);
        addQuads(owner, builder, bakery, spriteGetter, modelTransform, modelLocation);
        return builder.build();
    }

    @Override
    default Collection<SpriteId> getTextures(IModelConfiguration1182 owner, Function<Identifier, UnbakedModel> modelGetter,
            Set<Pair<String, String>> missingTextureErrors) {
        Set<SpriteId> combined = new LinkedHashSet<>();
        for (IModelGeometryPart1182 part : getParts()) combined.addAll(part.getTextures(owner, modelGetter, missingTextureErrors));
        return combined;
    }
}
