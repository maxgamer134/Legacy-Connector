package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import javax.vecmath.Matrix4f;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.apache.commons.lang3.tuple.Pair;
import org.kylebeep.legacyconnector.v1_16_5.client.model.BakedItemModel1165;

/** Forge 28's {@code BakedItemModel}: {@link BakedItemModel1165} with {@link TRSRTransformation1144}s. */
public class BakedItemModel1144 extends BakedItemModel1165 {
    private final ImmutableMap<ItemDisplayContext, TRSRTransformation1144> oldTransforms;

    public BakedItemModel1144(ImmutableList<BakedQuad> quads, TextureAtlasSprite particle, ImmutableMap<ItemDisplayContext, TRSRTransformation1144> transforms,
            ItemOverrides overrides) {
        this(quads, particle, transforms, overrides, true);
    }

    public BakedItemModel1144(ImmutableList<BakedQuad> quads, TextureAtlasSprite particle, ImmutableMap<ItemDisplayContext, TRSRTransformation1144> transforms,
            ItemOverrides overrides, boolean untransformed) {
        super(quads, particle, PerspectiveMapWrapper1144.toModern(transforms), overrides, untransformed, false);
        this.oldTransforms = transforms;
    }

    public Pair<? extends BakedModel, Matrix4f> handlePerspective(ItemDisplayContext context) {
        BakedModel drawn = context == ItemDisplayContext.GUI && guiModel != null ? guiModel : this;
        return PerspectiveMapWrapper1144.handlePerspective(drawn, oldTransforms, context);
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        return Perspective1144.apply(handlePerspective(context), pose, leftHand);
    }
}
