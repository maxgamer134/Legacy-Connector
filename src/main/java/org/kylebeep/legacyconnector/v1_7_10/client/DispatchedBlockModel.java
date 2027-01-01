package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;

/**
 * A block its generated model shows in most places. In a pack where a coremod may draw any block in 1.7.10's dispatcher
 * ({@code RenderBlocks.renderBlockByRenderType}), each mesh asks the coremod's handler first, as the dispatcher did; grass of a mod is drawn by place where
 * snow lies on it ({@link VanillaBlockRenderers#OTHER_ICONS}). What the handler drew is shown through {@link IsbrhBlockModel}; a block it leaves alone is the
 * generated model in every respect (render types, ambient occlusion, data). Made only while such a handler is there. Where a handler only adds something of its own
 * ({@code CoremodSitesBlockRender.BLOCK_DRAWN_LAST}: covers on the block), the generated model is shown with it.
 */
final class DispatchedBlockModel extends BakedModelWrapper<BakedModel> {
    private final IsbrhBlockModel drawn;
    /** The block to compare icons for before anything is drawn; null when a coremod has to be asked at every place. */
    private final Block byIcons;

    DispatchedBlockModel(BakedModel original, Block block, int renderId, ISimpleBlockRenderingHandler inFront) {
        super(original);
        this.drawn = new IsbrhBlockModel(original, block, renderId, inFront);
        this.byIcons = inFront == VanillaBlockRenderers.OTHER_ICONS
                && !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.BLOCK_DRAWN.active()
                && !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.drawsLast(block) ? block : null;
    }

    private boolean modelAlone(BlockAndTintGetter level, BlockPos pos) {
        if (byIcons == null) return false;
        try {
            return !StateShapes1710.otherIcons(byIcons, BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            return false; // the drawing meets the same failure and reports it
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData base) {
        if (modelAlone(level, pos)) return super.getModelData(level, pos, state, base);
        ModelData data = drawn.getModelData(level, pos, state, base);
        return IsbrhBlockModel.drew(data) ? data : super.getModelData(level, pos, state, base);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType renderType) {
        if (!IsbrhBlockModel.drew(data)) return super.getQuads(state, side, rand, data, renderType);
        if (!IsbrhBlockModel.beside(data)) return drawn.getQuads(state, side, rand, data, renderType);
        // both answer with their faces for every layer they are asked for: each only in the layers it has, or a face is there twice
        List<BakedQuad> own = has(drawn, state, rand, data, renderType) ? drawn.getQuads(state, side, rand, data, renderType) : List.of();
        if (!has(originalModel, state, rand, data, renderType)) return own;
        List<BakedQuad> model = super.getQuads(state, side, rand, data, renderType);
        if (own.isEmpty()) return model;
        List<BakedQuad> both = new java.util.ArrayList<>(model);
        both.addAll(own);
        return both;
    }

    private static boolean has(BakedModel model, BlockState state, RandomSource rand, ModelData data, RenderType renderType) {
        return renderType == null || model.getRenderTypes(state, rand, data).contains(renderType);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        if (!IsbrhBlockModel.drew(data)) return super.getRenderTypes(state, rand, data);
        ChunkRenderTypeSet own = drawn.getRenderTypes(state, rand, data);
        return IsbrhBlockModel.beside(data) ? ChunkRenderTypeSet.union(super.getRenderTypes(state, rand, data), own) : own;
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        return IsbrhBlockModel.drew(data) && !IsbrhBlockModel.beside(data) ? drawn.useAmbientOcclusion(state, data, renderType) : super.useAmbientOcclusion(state, data, renderType);
    }

    /** The bits of a broken block: of what is seen there. */
    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        if (IsbrhBlockModel.drew(data) && !IsbrhBlockModel.beside(data)) {
            List<BakedQuad> quads = drawn.getQuads(null, null, RandomSource.create(42L), data, null);
            if (!quads.isEmpty()) return quads.get(0).getSprite();
        }
        return super.getParticleIcon(data);
    }
}
