package org.kylebeep.legacyconnector.v1_18_2.client.model;

import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;

/** Forge 1.18.2's {@code IModelConfiguration} (Forge 41: {@code IGeometryBakingContext}): what a custom geometry knows about the model it bakes. */
public interface IModelConfiguration1182 {
    UnbakedModel getOwnerModel();

    String getModelName();

    boolean isTexturePresent(String name);

    SpriteId resolveTexture(String name);

    boolean isShadedInGui();

    boolean isSideLit();

    boolean useSmoothLighting();

    ItemTransforms getCameraTransforms();

    ModelState getCombinedTransform();

    default boolean getPartVisibility(IModelGeometryPart1182 part, boolean fallback) {
        return fallback;
    }

    default boolean getPartVisibility(IModelGeometryPart1182 part) {
        return getPartVisibility(part, true);
    }
}
