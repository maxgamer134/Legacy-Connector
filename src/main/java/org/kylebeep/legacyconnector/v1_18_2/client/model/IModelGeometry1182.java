package org.kylebeep.legacyconnector.v1_18_2.client.model;

import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.Collections;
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

/**
 * Forge 1.18.2's {@code IModelGeometry} (Forge 41: {@code IUnbakedGeometry}). The {@code ModelBakery} a geometry gets while baking is null:
 * calls on it go to the baker of the bake in progress ({@link Geometry1182#getModel}, {@link Geometry1182#bake}).
 */
public interface IModelGeometry1182<T extends IModelGeometry1182<T>> {
    default Collection<? extends IModelGeometryPart1182> getParts() {
        return Collections.emptyList();
    }

    default Optional<? extends IModelGeometryPart1182> getPart(String name) {
        return Optional.empty();
    }

    BakedModel bake(IModelConfiguration1182 owner, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelTransform,
            ItemOverrides overrides, Identifier modelLocation);

    Collection<SpriteId> getTextures(IModelConfiguration1182 owner, Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors);
}
