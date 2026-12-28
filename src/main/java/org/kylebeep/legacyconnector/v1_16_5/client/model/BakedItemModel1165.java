package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import java.util.List;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.model.data.ModelData;

/**
 * Forge 36's {@code BakedItemModel} (removed in Forge 41): a flat item model of unculled quads with its display transformations; an untransformed one
 * draws only its front face in the inventory ({@link BakedGuiItemModel}). Mods extend it, so its fields stay protected as in Forge 36.
 */
public class BakedItemModel1165 implements BakedModel {
    protected final ImmutableList<BakedQuad> quads;
    protected final TextureAtlasSprite particle;
    protected final ImmutableMap<ItemDisplayContext, Transformation> transforms;
    protected final ItemOverrides overrides;
    protected final BakedModel guiModel;
    protected final boolean isSideLit;

    public BakedItemModel1165(ImmutableList<BakedQuad> quads, TextureAtlasSprite particle, ImmutableMap<ItemDisplayContext, Transformation> transforms,
            ItemOverrides overrides, boolean untransformed, boolean isSideLit) {
        this.quads = quads;
        this.particle = particle;
        this.transforms = transforms;
        this.overrides = overrides;
        this.isSideLit = isSideLit;
        this.guiModel = untransformed && hasGuiIdentity(transforms) ? new BakedGuiItemModel<>(this) : null;
    }

    private static boolean hasGuiIdentity(ImmutableMap<ItemDisplayContext, Transformation> transforms) {
        Transformation gui = transforms.get(ItemDisplayContext.GUI);
        return gui == null || gui.isIdentity();
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    @Override
    public boolean isGui3d() {
        return false;
    }

    @Override
    public boolean usesBlockLight() {
        return isSideLit;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return particle;
    }

    @Override
    public ItemOverrides getOverrides() {
        return overrides;
    }

    @Override
    public ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return side == null ? quads : ImmutableList.of();
    }

    /** Forge 36's instance {@code handlePerspective(context, pose)}. */
    public BakedModel handlePerspective(ItemDisplayContext context, PoseStack pose) {
        if (context == ItemDisplayContext.GUI && guiModel != null) return guiModel.applyTransform(context, pose, false);
        return PerspectiveMapWrapper1165.handlePerspective(this, transforms, context, pose);
    }

    public boolean doesHandlePerspectives() {
        return true;
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        return PerspectiveMapWrapper1165.mirrored(this, pose, leftHand, p -> handlePerspective(context, p));
    }

    /** The inventory form of an untransformed {@link BakedItemModel1165}: its south-facing quads only. */
    public static class BakedGuiItemModel<T extends BakedItemModel1165> extends BakedModelWrapper<T> {
        private final ImmutableList<BakedQuad> quads;

        public BakedGuiItemModel(T originalModel) {
            super(originalModel);
            ImmutableList.Builder<BakedQuad> builder = ImmutableList.builder();
            for (BakedQuad quad : originalModel.quads) {
                if (quad.direction() == Direction.SOUTH) builder.add(quad);
            }
            this.quads = builder.build();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return side == null ? quads : ImmutableList.of();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType renderType) {
            return getQuads(state, side, random);
        }

        public BakedModel handlePerspective(ItemDisplayContext context, PoseStack pose) {
            if (context == ItemDisplayContext.GUI) return PerspectiveMapWrapper1165.handlePerspective(this, originalModel.transforms, context, pose);
            return originalModel.handlePerspective(context, pose);
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            return PerspectiveMapWrapper1165.mirrored(this, pose, leftHand, p -> handlePerspective(context, p));
        }
    }
}
