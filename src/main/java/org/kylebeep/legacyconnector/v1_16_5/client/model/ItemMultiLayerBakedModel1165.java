package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelConfiguration1182;

/**
 * Forge 36's {@code ItemMultiLayerBakedModel}: an item model of several layers, each drawn with its own render type. NeoForge draws such a model through
 * its render passes: each layer is a pass that answers its render type ({@code getRenderPasses}/{@code getRenderTypes}); Forge 36's
 * {@code getLayerModels()} still answers the pairs.
 */
public class ItemMultiLayerBakedModel1165 implements BakedModel {
    private final boolean smoothLighting;
    private final boolean shadedInGui;
    private final boolean sideLit;
    private final TextureAtlasSprite particle;
    private final ItemOverrides overrides;
    private final ImmutableList<Pair<BakedModel, RenderType>> layerModels;
    private final ImmutableMap<ItemDisplayContext, Transformation> cameraTransforms;
    private final List<BakedModel> passes;

    public ItemMultiLayerBakedModel1165(boolean smoothLighting, boolean shadedInGui, boolean sideLit, TextureAtlasSprite particle, ItemOverrides overrides,
            ImmutableMap<ItemDisplayContext, Transformation> cameraTransforms, ImmutableList<Pair<BakedModel, RenderType>> layerModels) {
        this.smoothLighting = smoothLighting;
        this.shadedInGui = shadedInGui;
        this.sideLit = sideLit;
        this.particle = particle;
        this.overrides = overrides;
        this.cameraTransforms = cameraTransforms;
        this.layerModels = layerModels;
        List<BakedModel> list = new ArrayList<>(layerModels.size());
        for (Pair<BakedModel, RenderType> layer : layerModels) list.add(new Layer(layer.getFirst(), layer.getSecond()));
        this.passes = List.copyOf(list);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        List<BakedQuad> quads = new ArrayList<>();
        for (Pair<BakedModel, RenderType> layer : layerModels) quads.addAll(layer.getFirst().getQuads(state, side, random));
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType renderType) {
        List<BakedQuad> quads = new ArrayList<>();
        for (Pair<BakedModel, RenderType> layer : layerModels) {
            if (renderType == null || renderType == layer.getSecond()) quads.addAll(layer.getFirst().getQuads(state, side, random, data, renderType));
        }
        return quads;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return smoothLighting;
    }

    @Override
    public boolean isGui3d() {
        return shadedInGui;
    }

    @Override
    public boolean usesBlockLight() {
        return sideLit;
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

    public BakedModel handlePerspective(ItemDisplayContext context, PoseStack pose) {
        return PerspectiveMapWrapper1165.handlePerspective(this, cameraTransforms, context, pose);
    }

    public boolean doesHandlePerspectives() {
        return true;
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        return PerspectiveMapWrapper1165.mirrored(this, pose, leftHand, p -> handlePerspective(context, p));
    }

    public boolean isLayered() {
        return true;
    }

    public List<Pair<BakedModel, RenderType>> getLayerModels(ItemStack stack, boolean fabulous) {
        return layerModels;
    }

    public ImmutableList<Pair<BakedModel, RenderType>> getLayerModels() {
        return layerModels;
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return passes;
    }

    public static Builder builder(IModelConfiguration1182 owner, TextureAtlasSprite particle, ItemOverrides overrides,
            ImmutableMap<ItemDisplayContext, Transformation> cameraTransforms) {
        return new Builder(owner, particle, overrides, cameraTransforms);
    }

    /** One layer as a render pass: its quads with its render type. */
    static final class Layer extends BakedModelWrapper<BakedModel> {
        private final RenderType renderType;
        private final List<RenderType> renderTypes;

        Layer(BakedModel model, RenderType renderType) {
            super(model);
            this.renderType = renderType;
            this.renderTypes = renderType == null ? List.of() : List.of(renderType);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return renderType == null ? originalModel.getRenderTypes(stack, fabulous) : renderTypes;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }
    }

    public static class Builder {
        private final ImmutableList.Builder<Pair<BakedModel, RenderType>> builder = ImmutableList.builder();
        private final List<BakedQuad> quads = new ArrayList<>();
        private final ItemOverrides overrides;
        private final ImmutableMap<ItemDisplayContext, Transformation> cameraTransforms;
        private final IModelConfiguration1182 owner;
        private TextureAtlasSprite particle;
        private RenderType lastRt;

        private Builder(IModelConfiguration1182 owner, TextureAtlasSprite particle, ItemOverrides overrides,
                ImmutableMap<ItemDisplayContext, Transformation> cameraTransforms) {
            this.owner = owner;
            this.particle = particle;
            this.overrides = overrides;
            this.cameraTransforms = cameraTransforms;
        }

        private void addLayer(RenderType rt, List<BakedQuad> layerQuads) {
            BakedModel model = new BakedItemModel1165(ImmutableList.copyOf(layerQuads), particle, ImmutableMap.of(), ItemOverrides.EMPTY, true,
                    owner == null || owner.isSideLit());
            builder.add(Pair.of(model, rt));
        }

        private void flush() {
            if (!quads.isEmpty()) {
                addLayer(lastRt, quads);
                quads.clear();
            }
        }

        public Builder setParticle(TextureAtlasSprite particleSprite) {
            this.particle = particleSprite;
            return this;
        }

        public Builder addLayer(BakedModel model, RenderType rt) {
            flush();
            builder.add(Pair.of(model, rt));
            return this;
        }

        public Builder addQuads(RenderType rt, BakedQuad... quadsToAdd) {
            if (rt != lastRt) {
                flush();
                lastRt = rt;
            }
            Collections.addAll(quads, quadsToAdd);
            return this;
        }

        public Builder addQuads(RenderType rt, Collection<BakedQuad> quadsToAdd) {
            if (rt != lastRt) {
                flush();
                lastRt = rt;
            }
            quads.addAll(quadsToAdd);
            return this;
        }

        public BakedModel build() {
            flush();
            boolean smooth = owner == null || owner.useSmoothLighting();
            boolean gui3d = owner != null && owner.isShadedInGui();
            boolean sideLit = owner == null || owner.isSideLit();
            return new ItemMultiLayerBakedModel1165(smooth, gui3d, sideLit, particle, overrides, cameraTransforms, builder.build());
        }
    }
}
