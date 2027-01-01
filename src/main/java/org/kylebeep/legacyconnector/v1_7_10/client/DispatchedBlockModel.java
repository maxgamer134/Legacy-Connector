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
 * generated model in every respect (render types, ambient occlusion, data). Made only while such a handler is there.
 */
final class DispatchedBlockModel extends BakedModelWrapper<BakedModel> {
    private final IsbrhBlockModel drawn;
    /** The block to compare icons for before anything is drawn; null when a coremod has to be asked at every place. */
    private final Block byIcons;

    DispatchedBlockModel(BakedModel original, Block block, int renderId, ISimpleBlockRenderingHandler inFront) {
        super(original);
        this.drawn = new IsbrhBlockModel(original, block, renderId, inFront);
        this.byIcons = inFront == VanillaBlockRenderers.OTHER_ICONS
                && !org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.BLOCK_DRAWN.active() ? block : null;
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
        return IsbrhBlockModel.drew(data) ? drawn.getQuads(state, side, rand, data, renderType) : super.getQuads(state, side, rand, data, renderType);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return IsbrhBlockModel.drew(data) ? drawn.getRenderTypes(state, rand, data) : super.getRenderTypes(state, rand, data);
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        return IsbrhBlockModel.drew(data) ? drawn.useAmbientOcclusion(state, data, renderType) : super.useAmbientOcclusion(state, data, renderType);
    }

    /** The bits of a broken block: of what is seen there. */
    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        if (IsbrhBlockModel.drew(data)) {
            List<BakedQuad> quads = drawn.getQuads(null, null, RandomSource.create(42L), data, null);
            if (!quads.isEmpty()) return quads.get(0).getSprite();
        }
        return super.getParticleIcon(data);
    }
}
