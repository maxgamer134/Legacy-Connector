package org.kylebeep.legacyconnector.v1_18_2.client.model;

import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.model.IModelBuilder;

/** Forge 1.18.2's {@code IModelGeometryPart}: a named part of a geometry ({@link IModelConfiguration1182#getPartVisibility}). */
public interface IModelGeometryPart1182 {
    String name();

    /**
     * Forge 1.16.5 / 1.18.2's {@code addQuads}: the part's quads into the builder of the geometry baking it ({@code IMultipartModelGeometry}). Forge had
     * it abstract; a default here, since stand-ins of parts that only name themselves exist.
     */
    default void addQuads(IModelConfiguration1182 owner, IModelBuilder<?> modelBuilder, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState modelTransform, Identifier modelLocation) {
    }

    default Collection<SpriteId> getTextures(IModelConfiguration1182 owner, Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors) {
        return Collections.emptyList();
    }
}
