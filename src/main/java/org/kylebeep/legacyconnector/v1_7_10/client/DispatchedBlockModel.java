package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.model.data.ModelData;
import net.minecraft.util.TriState;

/**
 * A block its generated model shows, in a pack where a coremod may draw any block in 1.7.10's dispatcher ({@code RenderBlocks.renderBlockByRenderType}): each
 * mesh asks the coremod's handler first, as the dispatcher did. What it drew is shown through {@link IsbrhBlockModel}; a block it leaves alone is the
 * generated model in every respect (render types, ambient occlusion, data). Made only while such a handler is there.
 */
final class DispatchedBlockModel extends BakedModelWrapper<BakedModel> {
    private final IsbrhBlockModel drawn;

    DispatchedBlockModel(BakedModel original, Block block, int renderId) {
        super(original);
        this.drawn = new IsbrhBlockModel(original, block, renderId, VanillaBlockRenderers.DISPATCH);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData base) {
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
            if (!quads.isEmpty()) return quads.get(0).materialInfo().sprite();
        }
        return super.getParticleIcon(data);
    }
}
