package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.SkeletonClothingLayer;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;

/**
 * 1.16's {@code StrayClothingLayer(parent)} (MCP {@code StayClothingLayer}): the stray's ragged outer layer over a skeleton model. 1.21.1 draws it
 * with the skeleton clothing layer given the stray's outer layer model and overlay texture, as the stray renderer does.
 */
@SuppressWarnings({"rawtypes", "unchecked"}) // raw like the legacy callers: the stand-in-supers audit reads one plain super name
public class StrayClothingLayer1165 extends SkeletonClothingLayer {
    private static final Identifier STRAY_CLOTHES = Identifier.withDefaultNamespace("textures/entity/skeleton/stray_overlay.png");

    public StrayClothingLayer1165(RenderLayerParent parent) {
        super(parent, Render1165.entityModels(), ModelLayers.STRAY_OUTER_LAYER, STRAY_CLOTHES);
    }
}
