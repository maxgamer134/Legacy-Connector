package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * What 1.12.2's chunk renderer asked a block each time it drew it: the layers ({@code canRenderInLayer}, {@code getRenderLayer}), the actual and the
 * extended state. A mod's own model asks them already ({@link Models1122.ModernView}); a block drawn with a plain json model was asked for its layers
 * once, when the assets were written, and for the states not at all, though mods work out there what their colour handler or renderer reads next.
 * Only the models of blocks that override one of the methods are wrapped.
 */
final class AskedPerMesh1122 {
    private static final Class<?> S = IBlockState.class, A = IBlockAccess.class, P = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;

    private AskedPerMesh1122() {}

    static boolean actual(Block block) {
        return Legacy1122Block.overrides(block, "getActualState", S, A, P);
    }

    static boolean extended(Block block) {
        return Legacy1122Block.overrides(block, "getExtendedState", S, A, P);
    }

    /** Whether the block's layers may differ from one question to the next: a method that only returns one layer never does. */
    static boolean layers(Block block) {
        if (Legacy1122Block.overrides(block, "canRenderInLayer", S, BlockRenderLayer.class) || Legacy1122Block.overrides(block, "canRenderInLayer", BlockRenderLayer.class)) return true;
        // the game's leaves answer with the graphics level they were told, and a mod tells its own
        if (!Legacy1122Block.overrides(block, "getRenderLayer")) return block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves;
        for (Class<?> c = block.getClass(); c != null && c != Block.class; c = c.getSuperclass()) {
            if (OwnMethods.declares(c, "getRenderLayer")) {
                return !OwnMethods.onlyReturns(c, "getRenderLayer", "()" + BlockRenderLayer.class.descriptorString());
            }
        }
        return false;
    }

    /** The layers the block accepts now, a bit for each. */
    static int asked(IBlockState state) {
        int mask = 0;
        for (BlockRenderLayer layer : BlockRenderLayer.values()) if (state.getBlock().canRenderInLayer(state, layer)) mask |= 1 << layer.ordinal();
        return mask;
    }

    /**
     * Leaves are drawn in the layer they name, always: with fast graphics that is the solid one, which their model never is, because its textures have
     * holes ({@code Assets1122.renderTypeOf}). Any other block keeps its model's type until its answer changes.
     */
    private static boolean leaves(Block block) {
        return block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves
                || block.getMaterialLegacy() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.LEAVES;
    }

    /** Wraps the models of the blocks concerned, after every other step has put its own. */
    static void wrap(Map<ModelResourceLocation, BakedModel> models) {
        for (Block block : Registries1122.BLOCKS.getValues()) {
            if (!(block.mcc$modern instanceof Legacy1122Block modern)) continue;
            try {
                boolean layers = layers(block), actual = actual(block), extended = extended(block);
                if (!layers && !actual && !extended) continue;
                for (int meta = 0; meta < 16; meta++) {
                    BlockState state = SubtypeBlocks1122.canonical(modern.stateForMeta(meta));
                    ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                    BakedModel model = models.get(location);
                    BakedModel asking = of(model, block, state, layers, actual, extended);
                    if (asking != model) models.put(location, asking);
                }
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("preparing the questions to " + block.getRegistryName(), e);
            }
        }
    }

    /** The model that asks what {@code model} does not ask itself; {@code model} when nothing is left. */
    static BakedModel of(BakedModel model, Block block, BlockState state, boolean layers, boolean actual, boolean extended) {
        if (model == null || model instanceof View || model instanceof Models1122.ModernView || model instanceof CustomRenderTypeModels1122.View) return model;
        if (model instanceof ActualStateModels1122.View) actual = extended = false;
        if (Models1122.asksLayers(model)) layers = false;
        if (!layers && !actual && !extended) return model;
        return new View(model, block, !layers ? -1 : leaves(block) ? 0 : asked(StatesBridge1122.toLegacy(state)), actual || extended);
    }

    static final class View extends BakedModelWrapper<BakedModel> {
        private final Block legacy;
        /** The layers the block accepted when the model was baked, whose render types it has; 0: none, every answer counts; -1: not asked. */
        private final int baked;
        private final boolean states;

        View(BakedModel model, Block legacy, int baked, boolean states) {
            super(model);
            this.legacy = legacy;
            this.baked = baked;
            this.states = states;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
            if (states) {
                try {
                    IBlockState stored = StatesBridge1122.toLegacy(state);
                    if (stored != null && stored.getBlock() == legacy) {
                        var access = WorldBridge1122.access(level);
                        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ());
                        IBlockState actual = legacy.getActualState(stored, access, at);
                        legacy.getExtendedState(actual == null ? stored : actual, access, at);
                    }
                } catch (RuntimeException | LinkageError e) {
                    RenderErrors1122.report("asking a legacy block for its actual/extended state", e);
                }
            }
            return super.getModelData(level, pos, state, modelData);
        }

        /** A model made of parts gives only those of the asked layer, and knows its own alone: another layer than that one gets the quads of it. */
        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType type) {
            if (baked >= 0 && state != null && type != null) {
                // a random of its own: the caller's picks the variants
                List<RenderType> own = super.getRenderTypes(state, RandomSource.create(42L), data).asList();
                if (own.size() == 1) type = own.get(0);
            }
            return super.getQuads(state, side, rand, data, type);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            ChunkRenderTypeSet own = super.getRenderTypes(state, rand, data);
            if (baked < 0 || state == null) return own;
            final int now;
            try {
                IBlockState stored = StatesBridge1122.toLegacy(state);
                if (stored == null || stored.getBlock() != legacy) return own;
                now = asked(stored);
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("asking a legacy block for its layers", e);
                return own;
            }
            // a model with parts in several layers has its quads in these alone
            if (now == baked || own.asList().size() > 1) return own;
            List<RenderType> types = legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk.mcc$types(layer -> (now & 1 << layer.ordinal()) != 0);
            return types.isEmpty() ? ChunkRenderTypeSet.none() : ChunkRenderTypeSet.of(types);
        }
    }
}
